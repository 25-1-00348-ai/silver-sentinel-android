package com.dasaka.sentri.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasaka.sentri.data.AccountRepository
import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.BadReplyException
import com.dasaka.sentri.data.Favorite
import com.dasaka.sentri.data.FavoriteTarget
import com.dasaka.sentri.data.IdTokenResult
import com.dasaka.sentri.data.IdTokenSource
import com.dasaka.sentri.data.Profile
import com.dasaka.sentri.data.ReportDraft
import com.dasaka.sentri.data.ResponseKind
import com.dasaka.sentri.ui.browse.Loadable
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The privacy notice a rider must accept before contributing. It is the effective date of the
 * web Privacy Policy; change both together (silver-sentinel-specs/Design/auth/google-sign-in.md).
 */
const val PRIVACY_NOTICE_VERSION = "2026-11-30"
const val PRIVACY_URL = "https://silver-sentinel-web.vercel.app/privacy"
const val TERMS_URL = "https://silver-sentinel-web.vercel.app/terms"
const val COOKIES_URL = "https://silver-sentinel-web.vercel.app/cookies"
const val DATA_DELETION_URL = "https://silver-sentinel-web.vercel.app/data-deletion"

enum class SignInProblem {
    OFFLINE,
    BAD_REPLY,
    SERVER,
    CONFLICT,
    UNAVAILABLE,
    NOT_CONFIGURED,
    NO_GOOGLE_ACCOUNT,
    GOOGLE_FAILED,
    SESSION_ENDED
}

/** [message] is the server's own text, for [SignInProblem.SERVER]. */
data class SignInError(val problem: SignInProblem, val message: String? = null)

/** Thrown by [AccountViewModel.submitReport] when the session expired and silent re-auth failed. */
class SessionExpiredException : IOException("Session ended")

enum class AccountBusyAction { ACCEPTING_NOTICE, DELETING_ACCOUNT }

sealed interface Account {
    /** The one silent attempt at launch. */
    data object Checking : Account
    data class SignedOut(val error: SignInError? = null) : Account
    data object SigningIn : Account
    data object SigningOut : Account

    /** [busy] while accepting the notice or asking for deletion. */
    data class SignedIn(
        val profile: Profile,
        val busy: Boolean = false,
        val error: SignInError? = null,
        val busyAction: AccountBusyAction? = null
    ) : Account
}

/** True when the rider has not accepted the current notice, so cannot contribute yet. */
fun Profile.needsNotice(version: String = PRIVACY_NOTICE_VERSION): Boolean =
    !suspended && !deletionRequested && privacyNoticeVersion != version

interface AccountActions {
    /** One silent sign-in attempt; later calls do nothing. */
    fun start(source: IdTokenSource)
    fun signIn(source: IdTokenSource)
    fun signOut(source: IdTokenSource)
    fun acceptNotice(source: IdTokenSource)
    fun deleteAccount(source: IdTokenSource)

    /** Says whether a live report is still true ([ResponseKind.CONFIRM]), wrong, or flagged. */
    fun respond(source: IdTokenSource, reportUuid: String, kind: ResponseKind)

    /** Saves the rider's UI language (`en`, `fil`, or `ceb`) on the account when signed in. */
    fun updateLocale(source: IdTokenSource, locale: String) {}

    /** Reloads saved favorite routes and stops for the signed-in rider. */
    fun loadFavorites(source: IdTokenSource) {}

    /** Toggles a route or stop favorite for the signed-in rider. */
    fun toggleFavorite(source: IdTokenSource, targetType: FavoriteTarget, targetUuid: String) {}

    /** Removes a saved favorite by its uuid. */
    fun removeFavorite(source: IdTokenSource, favoriteUuid: String) {}
}

/**
 * Holds the session token in memory only: nothing is written to the phone. After the app is
 * closed, [start] asks Google for a new ID token without a screen.
 */
class AccountViewModel(
    private val repository: AccountRepository,
    private val noticeVersion: String = PRIVACY_NOTICE_VERSION,
    private val mintUuid: () -> String = { UUID.randomUUID().toString() }
) : ViewModel(), AccountActions {
    private val mutableState = MutableStateFlow<Account>(Account.Checking)
    val state: StateFlow<Account> = mutableState.asStateFlow()

    private val mutableResponses = MutableStateFlow<Map<String, ResponseStatus>>(emptyMap())

    /** What the rider has said about each report, by report id. Lost when the app closes. */
    val responses: StateFlow<Map<String, ResponseStatus>> = mutableResponses.asStateFlow()

    private val mutableFavorites = MutableStateFlow<Loadable<Favorite>>(Loadable.Loaded(emptyList()))
    val favorites: StateFlow<Loadable<Favorite>> = mutableFavorites.asStateFlow()

    private val mutableFavoriteError = MutableStateFlow<SignInError?>(null)
    val favoriteError: StateFlow<SignInError?> = mutableFavoriteError.asStateFlow()

    private var token: String? = null
    private var started = false
    private var startJob: Job? = null

    /** Signing in again did not work, so the rider has to do it themself. */
    private class SessionEnded : Exception()

    override fun start(source: IdTokenSource) {
        if (started) return
        started = true
        startJob = viewModelScope.launch {
            val result = source.get(silent = true)
            // Never overwrite an active interactive sign-in or signed-in state.
            if (mutableState.value !is Account.Checking) return@launch
            if (result is IdTokenResult.Token) exchange(result.value, source) else {
                mutableState.value = Account.SignedOut()
            }
        }
    }

    override fun signIn(source: IdTokenSource) {
        if (mutableState.value is Account.SigningIn) return
        startJob?.cancel()
        mutableState.value = Account.SigningIn
        viewModelScope.launch {
            when (val result = source.get(silent = false)) {
                is IdTokenResult.Token -> exchange(result.value, source)
                IdTokenResult.Cancelled -> mutableState.value = Account.SignedOut()
                IdTokenResult.NoAccount -> signedOut(SignInProblem.NO_GOOGLE_ACCOUNT)
                IdTokenResult.NotConfigured -> signedOut(SignInProblem.NOT_CONFIGURED)
                IdTokenResult.Failed -> signedOut(SignInProblem.GOOGLE_FAILED)
                is IdTokenResult.FailedWithReason -> mutableState.value =
                    Account.SignedOut(SignInError(SignInProblem.GOOGLE_FAILED, result.detail))
            }
        }
    }

    override fun signOut(source: IdTokenSource) {
        startJob?.cancel()
        token = null
        mutableResponses.value = emptyMap()
        mutableFavorites.value = Loadable.Loaded(emptyList())
        mutableFavoriteError.value = null
        mutableState.value = Account.SigningOut
        viewModelScope.launch {
            try {
                source.clear()
            } finally {
                mutableState.value = Account.SignedOut()
            }
        }
    }

    override fun acceptNotice(source: IdTokenSource) {
        withSession(source, AccountBusyAction.ACCEPTING_NOTICE) { t ->
            repository.accept(t, noticeVersion)
            repository.profile(t)
        }
    }

    override fun deleteAccount(source: IdTokenSource) {
        withSession(source, AccountBusyAction.DELETING_ACCOUNT) { t ->
            repository.requestDeletion(t)
            repository.profile(t)
        }
    }

    override fun updateLocale(source: IdTokenSource, locale: String) {
        val current = mutableState.value as? Account.SignedIn ?: return
        if (current.profile.suspended || current.profile.deletionRequested) return
        viewModelScope.launch {
            try {
                authorized(source) { t -> repository.updateLocale(t, locale) }
                mutableState.update {
                    (it as? Account.SignedIn)?.copy(profile = it.profile.copy(locale = locale))
                        ?: it
                }
            } catch (e: Exception) {
                if (e is SessionEnded || (e is ApiException && e.opCode == "UNAUTHENTICATED")) {
                    endSession()
                }
                // Local UI switch still takes effect even if syncing the preference fails.
            }
        }
    }

    override fun loadFavorites(source: IdTokenSource) {
        val current = mutableState.value as? Account.SignedIn ?: return
        if (current.profile.suspended || current.profile.deletionRequested) return
        mutableFavorites.value = Loadable.Loading
        mutableFavoriteError.value = null
        viewModelScope.launch {
            try {
                val items = authorized(source) { t -> repository.favorites(t) }
                mutableFavorites.value = Loadable.Loaded(items)
            } catch (e: Exception) {
                if (e is SessionEnded || (e is ApiException && e.opCode == "UNAUTHENTICATED")) {
                    return@launch endSession()
                }
                mutableFavorites.value = when (e) {
                    is ApiException -> Loadable.Failed(e.message)
                    is BadReplyException -> Loadable.Failed(null, badReply = true)
                    is IOException -> Loadable.Failed(null)
                    else -> throw e
                }
            }
        }
    }

    override fun toggleFavorite(
        source: IdTokenSource,
        targetType: FavoriteTarget,
        targetUuid: String
    ) {
        val current = mutableState.value as? Account.SignedIn ?: return
        if (current.profile.suspended || current.profile.deletionRequested) return
        val existing = (mutableFavorites.value as? Loadable.Loaded)?.items?.find {
            it.targetType == targetType &&
                (if (targetType == FavoriteTarget.ROUTE) it.routeUuid else it.stopUuid) == targetUuid
        }
        if (existing != null) {
            removeFavorite(source, existing.uuid)
            return
        }
        val uuid = mintUuid()
        mutableFavoriteError.value = null
        viewModelScope.launch {
            try {
                authorized(source) { t ->
                    repository.addFavorite(t, uuid, targetType, targetUuid)
                }
                val added = Favorite(
                    uuid = uuid,
                    targetType = targetType,
                    routeUuid = if (targetType == FavoriteTarget.ROUTE) targetUuid else null,
                    stopUuid = if (targetType == FavoriteTarget.STOP) targetUuid else null
                )
                mutableFavorites.update { state ->
                    val items = (state as? Loadable.Loaded)?.items.orEmpty()
                    if (items.any { it.uuid == added.uuid }) state
                    else Loadable.Loaded(items + added)
                }
            } catch (e: Exception) {
                if (e is SessionEnded || (e is ApiException && e.opCode == "UNAUTHENTICATED")) {
                    return@launch endSession()
                }
                if (e is ApiException && e.opCode == "CONFLICT") {
                    loadFavorites(source)
                    return@launch
                }
                mutableFavoriteError.value = errorOf(e) ?: throw e
            }
        }
    }

    override fun removeFavorite(source: IdTokenSource, favoriteUuid: String) {
        val current = mutableState.value as? Account.SignedIn ?: return
        if (current.profile.suspended || current.profile.deletionRequested) return
        mutableFavoriteError.value = null
        viewModelScope.launch {
            try {
                authorized(source) { t -> repository.removeFavorite(t, favoriteUuid) }
                mutableFavorites.update { state ->
                    val items = (state as? Loadable.Loaded)?.items ?: return@update state
                    Loadable.Loaded(items.filterNot { it.uuid == favoriteUuid })
                }
            } catch (e: Exception) {
                if (e is SessionEnded || (e is ApiException && e.opCode == "UNAUTHENTICATED")) {
                    return@launch endSession()
                }
                mutableFavoriteError.value = errorOf(e) ?: throw e
            }
        }
    }

    override fun respond(source: IdTokenSource, reportUuid: String, kind: ResponseKind) {
        val current = mutableState.value as? Account.SignedIn ?: return
        if (current.profile.suspended ||
            current.profile.deletionRequested ||
            current.profile.needsNotice(noticeVersion)
        ) {
            return
        }
        if (mutableResponses.value[reportUuid] == ResponseStatus.Sending) return
        setResponse(reportUuid, ResponseStatus.Sending)
        viewModelScope.launch {
            try {
                authorized(source) { t -> repository.respond(t, reportUuid, kind) }
                setResponse(reportUuid, ResponseStatus.Done(kind))
            } catch (e: Exception) {
                if (e is SessionEnded || (e is ApiException && e.opCode == "UNAUTHENTICATED")) {
                    return@launch endSession()
                }
                setResponse(reportUuid, problemOf(e) ?: throw e)
            }
        }
    }

    /** Submits a rider report using the in-memory session token, refreshing silently once if needed. */
    suspend fun submitReport(source: IdTokenSource, report: ReportDraft) {
        if (mutableState.value !is Account.SignedIn) {
            throw SessionExpiredException()
        }
        try {
            authorized(source) { t -> repository.submitReport(t, report) }
        } catch (e: Exception) {
            if (e is SessionEnded || (e is ApiException && e.opCode == "UNAUTHENTICATED")) {
                endSession()
                throw SessionExpiredException()
            }
            throw e
        }
    }

    private fun endSession() {
        token = null
        mutableResponses.value = emptyMap()
        mutableFavorites.value = Loadable.Loaded(emptyList())
        mutableFavoriteError.value = null
        signedOut(SignInProblem.SESSION_ENDED)
    }

    private fun setResponse(reportUuid: String, status: ResponseStatus) {
        mutableResponses.update { it + (reportUuid to status) }
    }

    private fun problemOf(e: Exception): ResponseStatus.Problem? = when (e) {
        is ApiException -> when (e.opCode) {
            "OWN_REPORT" -> ResponseStatus.Problem(ResponseProblem.OWN_REPORT)
            "REPORT_STALE" -> ResponseStatus.Problem(ResponseProblem.STALE)
            "CONFLICT" -> ResponseStatus.Problem(ResponseProblem.OPPOSITE)
            "NOT_FOUND" -> ResponseStatus.Problem(ResponseProblem.NOT_FOUND)
            "CONSENT_REQUIRED" -> ResponseStatus.Problem(ResponseProblem.CONSENT)
            "SUSPENDED" -> ResponseStatus.Problem(ResponseProblem.SUSPENDED)
            "DELETION_PENDING" -> ResponseStatus.Problem(ResponseProblem.DELETION_PENDING)
            "UNAVAILABLE" -> ResponseStatus.Problem(ResponseProblem.UNAVAILABLE)
            else -> ResponseStatus.Problem(ResponseProblem.OTHER, e.message)
        }
        is BadReplyException -> ResponseStatus.Problem(ResponseProblem.OTHER)
        is IOException -> ResponseStatus.Problem(ResponseProblem.OFFLINE)
        else -> null
    }

    private suspend fun exchange(idToken: String, source: IdTokenSource) {
        try {
            val session = repository.signIn(idToken)
            token = session.token
            mutableState.value = Account.SignedIn(session.profile)
            if (!session.profile.suspended && !session.profile.deletionRequested) {
                loadFavorites(source)
            }
        } catch (e: Exception) {
            mutableState.value = Account.SignedOut(errorOf(e) ?: throw e)
        }
    }

    private fun signedOut(problem: SignInProblem) {
        mutableState.value = Account.SignedOut(SignInError(problem))
    }

    /**
     * Runs [block] with the session token. If the token has expired, signs in silently once and
     * tries again. Throws [SessionEnded] if Google will not sign the rider in again.
     */
    private suspend fun <T> authorized(source: IdTokenSource, block: suspend (String) -> T): T {
        try {
            return block(token ?: throw ApiException("UNAUTHENTICATED", ""))
        } catch (e: ApiException) {
            if (e.opCode != "UNAUTHENTICATED") throw e
            val again = source.get(silent = true) as? IdTokenResult.Token ?: throw SessionEnded()
            token = repository.signIn(again.value).token
            return block(token!!)
        }
    }

    /** Like [authorized], for actions that end with a fresh profile. */
    private fun withSession(
        source: IdTokenSource,
        action: AccountBusyAction,
        block: suspend (String) -> Profile
    ) {
        val current = mutableState.value as? Account.SignedIn ?: return
        if (current.busy) return
        mutableState.value = current.copy(busy = true, error = null, busyAction = action)
        viewModelScope.launch {
            try {
                mutableState.value = Account.SignedIn(authorized(source, block))
            } catch (e: Exception) {
                if (e is SessionEnded || (e is ApiException && e.opCode == "UNAUTHENTICATED")) {
                    return@launch endSession()
                }
                val error = errorOf(e) ?: throw e
                mutableState.update {
                    (it as? Account.SignedIn)?.copy(busy = false, error = error, busyAction = null)
                        ?: it
                }
            }
        }
    }

    /** Null for anything that is not a network or server problem, so bugs are not hidden. */
    private fun errorOf(e: Exception): SignInError? = when (e) {
        is ApiException -> when (e.opCode) {
            "CONFLICT" -> SignInError(SignInProblem.CONFLICT, e.message)
            "UNAVAILABLE" -> SignInError(SignInProblem.UNAVAILABLE, e.message)
            else -> SignInError(SignInProblem.SERVER, e.message)
        }
        is BadReplyException -> SignInError(SignInProblem.BAD_REPLY)
        is IOException -> SignInError(SignInProblem.OFFLINE)
        else -> null
    }
}
