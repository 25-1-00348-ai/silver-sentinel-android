package com.dasaka.sentri.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasaka.sentri.data.AccountRepository
import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.BadReplyException
import com.dasaka.sentri.data.IdTokenResult
import com.dasaka.sentri.data.IdTokenSource
import com.dasaka.sentri.data.Profile
import com.dasaka.sentri.data.ResponseKind
import java.io.IOException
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

enum class SignInProblem {
    OFFLINE, BAD_REPLY, SERVER, NOT_CONFIGURED, NO_GOOGLE_ACCOUNT, GOOGLE_FAILED, SESSION_ENDED
}

/** [message] is the server's own text, for [SignInProblem.SERVER]. */
data class SignInError(val problem: SignInProblem, val message: String? = null)

sealed interface Account {
    /** The one silent attempt at launch. */
    data object Checking : Account
    data class SignedOut(val error: SignInError? = null) : Account
    data object SigningIn : Account

    /** [busy] while accepting the notice or asking for deletion. */
    data class SignedIn(
        val profile: Profile,
        val busy: Boolean = false,
        val error: SignInError? = null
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

    /** Says whether a live report is still true ([ResponseKind.CONFIRM]) or wrong. */
    fun respond(source: IdTokenSource, reportUuid: String, kind: ResponseKind)
}

/**
 * Holds the session token in memory only: nothing is written to the phone. After the app is
 * closed, [start] asks Google for a new ID token without a screen.
 */
class AccountViewModel(
    private val repository: AccountRepository,
    private val noticeVersion: String = PRIVACY_NOTICE_VERSION
) : ViewModel(), AccountActions {
    private val mutableState = MutableStateFlow<Account>(Account.Checking)
    val state: StateFlow<Account> = mutableState.asStateFlow()

    private val mutableResponses = MutableStateFlow<Map<String, ResponseStatus>>(emptyMap())

    /** What the rider has said about each report, by report id. Lost when the app closes. */
    val responses: StateFlow<Map<String, ResponseStatus>> = mutableResponses.asStateFlow()

    private var token: String? = null
    private var started = false

    /** Signing in again did not work, so the rider has to do it themself. */
    private class SessionEnded : Exception()

    override fun start(source: IdTokenSource) {
        if (started) return
        started = true
        viewModelScope.launch {
            val result = source.get(silent = true)
            // Nothing to say if there is no account to sign in with yet.
            if (result is IdTokenResult.Token) exchange(result.value) else {
                mutableState.value = Account.SignedOut()
            }
        }
    }

    override fun signIn(source: IdTokenSource) {
        if (mutableState.value is Account.SigningIn) return
        mutableState.value = Account.SigningIn
        viewModelScope.launch {
            when (val result = source.get(silent = false)) {
                is IdTokenResult.Token -> exchange(result.value)
                IdTokenResult.Cancelled -> mutableState.value = Account.SignedOut()
                IdTokenResult.NoAccount -> signedOut(SignInProblem.NO_GOOGLE_ACCOUNT)
                IdTokenResult.NotConfigured -> signedOut(SignInProblem.NOT_CONFIGURED)
                IdTokenResult.Failed -> signedOut(SignInProblem.GOOGLE_FAILED)
            }
        }
    }

    override fun signOut(source: IdTokenSource) {
        token = null
        mutableResponses.value = emptyMap()
        mutableState.value = Account.SignedOut()
        viewModelScope.launch { source.clear() }
    }

    override fun acceptNotice(source: IdTokenSource) {
        withSession(source) { t ->
            repository.accept(t, noticeVersion)
            repository.profile(t)
        }
    }

    override fun deleteAccount(source: IdTokenSource) {
        withSession(source) { t ->
            repository.requestDeletion(t)
            repository.profile(t)
        }
    }

    override fun respond(source: IdTokenSource, reportUuid: String, kind: ResponseKind) {
        if (mutableState.value !is Account.SignedIn) return
        if (mutableResponses.value[reportUuid] == ResponseStatus.Sending) return
        setResponse(reportUuid, ResponseStatus.Sending)
        viewModelScope.launch {
            try {
                authorized(source) { t -> repository.respond(t, reportUuid, kind) }
                setResponse(reportUuid, ResponseStatus.Done(kind))
            } catch (e: Exception) {
                if (e is SessionEnded || (e is ApiException && e.opCode == "UNAUTHENTICATED")) {
                    mutableResponses.value = emptyMap()
                    return@launch signedOut(SignInProblem.SESSION_ENDED)
                }
                setResponse(reportUuid, problemOf(e) ?: throw e)
            }
        }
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
            else -> ResponseStatus.Problem(ResponseProblem.OTHER, e.message)
        }
        is BadReplyException -> ResponseStatus.Problem(ResponseProblem.OTHER)
        is IOException -> ResponseStatus.Problem(ResponseProblem.OFFLINE)
        else -> null
    }

    private suspend fun exchange(idToken: String) {
        try {
            val session = repository.signIn(idToken)
            token = session.token
            mutableState.value = Account.SignedIn(session.profile)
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
    private fun withSession(source: IdTokenSource, block: suspend (String) -> Profile) {
        val current = mutableState.value as? Account.SignedIn ?: return
        if (current.busy) return
        mutableState.value = current.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                mutableState.value = Account.SignedIn(authorized(source, block))
            } catch (e: Exception) {
                if (e is SessionEnded || (e is ApiException && e.opCode == "UNAUTHENTICATED")) {
                    return@launch signedOut(SignInProblem.SESSION_ENDED)
                }
                val error = errorOf(e) ?: throw e
                mutableState.update {
                    (it as? Account.SignedIn)?.copy(busy = false, error = error) ?: it
                }
            }
        }
    }

    /** Null for anything that is not a network or server problem, so bugs are not hidden. */
    private fun errorOf(e: Exception): SignInError? = when (e) {
        is ApiException -> SignInError(SignInProblem.SERVER, e.message)
        is BadReplyException -> SignInError(SignInProblem.BAD_REPLY)
        is IOException -> SignInError(SignInProblem.OFFLINE)
        else -> null
    }
}
