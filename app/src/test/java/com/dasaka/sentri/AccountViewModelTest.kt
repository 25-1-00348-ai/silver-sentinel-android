package com.dasaka.sentri

import com.dasaka.sentri.data.AccountRepository
import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.BadReplyException
import com.dasaka.sentri.data.IdTokenResult
import com.dasaka.sentri.data.IdTokenSource
import com.dasaka.sentri.data.Profile
import com.dasaka.sentri.data.ResponseKind
import com.dasaka.sentri.data.Session
import com.dasaka.sentri.ui.account.Account
import com.dasaka.sentri.ui.account.AccountBusyAction
import com.dasaka.sentri.ui.account.AccountViewModel
import com.dasaka.sentri.ui.account.ResponseProblem
import com.dasaka.sentri.ui.account.ResponseStatus
import com.dasaka.sentri.ui.account.SignInError
import com.dasaka.sentri.ui.account.SignInProblem
import com.dasaka.sentri.ui.account.needsNotice
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {
    private val notice = "2026-11-30"
    private fun profile(version: String? = notice, status: String = "active",
                        deleting: Boolean = false) =
        Profile("Rider", "contributor", status, null, null, version, deleting)

    private class FakeRepository(var profile: Profile) : AccountRepository {
        val calls = mutableListOf<String>()
        var signIn: (String) -> Session = { Session("tok-$it", false, profile) }
        var rejectToken: String? = null
        var accepted: String? = null

        override suspend fun signIn(idToken: String): Session {
            calls += "signIn:$idToken"
            return signIn.invoke(idToken)
        }

        override suspend fun profile(token: String): Profile {
            calls += "profile:$token"
            return profile
        }

        override suspend fun accept(token: String, noticeVersion: String) {
            calls += "accept:$token"
            if (token == rejectToken) throw ApiException("UNAUTHENTICATED", "Please sign in.")
            accepted = noticeVersion
            profile = profile.copy(privacyNoticeVersion = noticeVersion)
        }

        override suspend fun requestDeletion(token: String) {
            calls += "delete:$token"
            profile = profile.copy(deletionRequested = true)
        }

        var respond: (String) -> Unit = {}

        override suspend fun respond(token: String, reportUuid: String, kind: ResponseKind) {
            calls += "respond:$token:$reportUuid:${kind.apiValue}"
            if (token == rejectToken) throw ApiException("UNAUTHENTICATED", "Please sign in.")
            respond.invoke(reportUuid)
        }
    }

    private class FakeSource(var silent: IdTokenResult, var shown: IdTokenResult) : IdTokenSource {
        val asked = mutableListOf<Boolean>()
        var cleared = 0

        override suspend fun get(silent: Boolean): IdTokenResult {
            asked += silent
            return if (silent) this.silent else shown
        }

        override suspend fun clear() { cleared++ }
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun token(value: String) = IdTokenResult.Token(value)

    @Test
    fun theAppStartsCheckingThenSignsInSilentlyWhenGoogleRemembersTheRider() {
        val viewModel = AccountViewModel(FakeRepository(profile()))
        assertEquals(Account.Checking, viewModel.state.value)

        viewModel.start(FakeSource(token("g1"), IdTokenResult.Failed))

        assertEquals(Account.SignedIn(profile()), viewModel.state.value)
    }

    @Test
    fun withNoRememberedAccountTheRiderIsAGuestWithNoErrorShown() {
        val viewModel = AccountViewModel(FakeRepository(profile()))

        viewModel.start(FakeSource(IdTokenResult.NoAccount, IdTokenResult.Failed))

        assertEquals(Account.SignedOut(), viewModel.state.value)
    }

    @Test
    fun theSilentAttemptHappensOnlyOnce() {
        val source = FakeSource(IdTokenResult.NoAccount, IdTokenResult.Failed)
        val viewModel = AccountViewModel(FakeRepository(profile()))

        viewModel.start(source)
        viewModel.start(source)

        assertEquals(listOf(true), source.asked)
    }

    @Test
    fun tappingSignInShowsGoogleAndSignsIn() {
        val repository = FakeRepository(profile())
        val viewModel = AccountViewModel(repository)
        val source = FakeSource(IdTokenResult.NoAccount, token("g2"))
        viewModel.start(source)

        viewModel.signIn(source)

        assertEquals(Account.SignedIn(profile()), viewModel.state.value)
        assertEquals(listOf(true, false), source.asked)
        assertTrue("signIn:g2" in repository.calls)
    }

    @Test
    fun closingGoogleSheetIsNotAnError() {
        val viewModel = AccountViewModel(FakeRepository(profile()))

        viewModel.signIn(FakeSource(IdTokenResult.Failed, IdTokenResult.Cancelled))

        assertEquals(Account.SignedOut(), viewModel.state.value)
    }

    @Test
    fun googleProblemsAreExplained() {
        val cases = mapOf(
            IdTokenResult.NoAccount to SignInProblem.NO_GOOGLE_ACCOUNT,
            IdTokenResult.NotConfigured to SignInProblem.NOT_CONFIGURED,
            IdTokenResult.Failed to SignInProblem.GOOGLE_FAILED
        )
        cases.forEach { (result, problem) ->
            val viewModel = AccountViewModel(FakeRepository(profile()))
            viewModel.signIn(FakeSource(IdTokenResult.Failed, result))
            assertEquals(Account.SignedOut(SignInError(problem)), viewModel.state.value)
        }
    }

    @Test
    fun serverProblemsAreExplainedAndTheRiderCanTryAgain() {
        val repository = FakeRepository(profile())
        val viewModel = AccountViewModel(repository)
        val source = FakeSource(IdTokenResult.Failed, token("g"))
        val problems = listOf(
            IOException("offline") to SignInError(SignInProblem.OFFLINE),
            BadReplyException() to SignInError(SignInProblem.BAD_REPLY),
            ApiException("CONFLICT", "Already used.") to
                SignInError(SignInProblem.CONFLICT, "Already used."),
            ApiException("UNAVAILABLE", "Down.") to
                SignInError(SignInProblem.UNAVAILABLE, "Down."),
            ApiException("RATE_LIMITED", "Slow down.") to
                SignInError(SignInProblem.SERVER, "Slow down.")
        )
        problems.forEach { (error, expected) ->
            repository.signIn = { throw error }
            viewModel.signIn(source)
            assertEquals(Account.SignedOut(expected), viewModel.state.value)
        }

        repository.signIn = { Session("tok", false, profile()) }
        viewModel.signIn(source)
        assertEquals(Account.SignedIn(profile()), viewModel.state.value)
    }

    @Test
    fun aRiderWhoHasNotAcceptedTheCurrentNoticeCannotContributeYet() {
        assertTrue(profile(version = null).needsNotice(notice))
        assertTrue(profile(version = "2026-01-01").needsNotice(notice))
        assertFalse(profile(version = notice).needsNotice(notice))
        // A suspended or deleting account is shown its own message instead.
        assertFalse(profile(version = null, status = "suspended").needsNotice(notice))
        assertFalse(profile(version = null, deleting = true).needsNotice(notice))
    }

    @Test
    fun acceptingTheNoticeSavesItAndRefreshesTheProfile() {
        val repository = FakeRepository(profile(version = null))
        val viewModel = AccountViewModel(repository, notice)
        val source = FakeSource(token("g"), IdTokenResult.Failed)
        viewModel.start(source)

        viewModel.acceptNotice(source)

        assertEquals(notice, repository.accepted)
        assertEquals(Account.SignedIn(profile(version = notice)), viewModel.state.value)
    }

    @Test
    fun anExpiredSessionSignsInSilentlyOnceAndTriesAgain() {
        val repository = FakeRepository(profile(version = null))
        repository.rejectToken = "tok-g1"
        repository.signIn = { id -> Session(if (id == "g1") "tok-g1" else "tok-g2", false, profile(null)) }
        val source = FakeSource(token("g1"), IdTokenResult.Failed)
        val viewModel = AccountViewModel(repository, notice)
        viewModel.start(source)
        source.silent = token("g2")

        viewModel.acceptNotice(source)

        assertEquals(Account.SignedIn(profile(version = notice)), viewModel.state.value)
        assertEquals(listOf("accept:tok-g1", "signIn:g2", "accept:tok-g2"),
            repository.calls.filter { it.startsWith("accept") || it == "signIn:g2" })
    }

    @Test
    fun ifGoogleWillNotSignInAgainTheRiderIsToldTheirSignInEnded() {
        val repository = FakeRepository(profile(version = null))
        repository.rejectToken = "tok-g1"
        val source = FakeSource(token("g1"), IdTokenResult.Failed)
        val viewModel = AccountViewModel(repository, notice)
        viewModel.start(source)
        source.silent = IdTokenResult.NoAccount

        viewModel.acceptNotice(source)

        assertEquals(
            Account.SignedOut(SignInError(SignInProblem.SESSION_ENDED)),
            viewModel.state.value
        )
    }

    @Test
    fun aFailedActionKeepsTheRiderSignedInWithAMessage() {
        val repository = object : AccountRepository by FakeRepository(profile(version = null)) {
            override suspend fun accept(token: String, noticeVersion: String) =
                throw IOException("offline")
        }
        val source = FakeSource(token("g"), IdTokenResult.Failed)
        val viewModel = AccountViewModel(repository, notice)
        viewModel.start(source)

        viewModel.acceptNotice(source)

        assertEquals(
            Account.SignedIn(profile(version = null), error = SignInError(SignInProblem.OFFLINE)),
            viewModel.state.value
        )
    }

    @Test
    fun deletingTheAccountShowsTheDeletionNotice() {
        val repository = FakeRepository(profile())
        val source = FakeSource(token("g"), IdTokenResult.Failed)
        val viewModel = AccountViewModel(repository, notice)
        viewModel.start(source)

        viewModel.deleteAccount(source)

        val signedIn = viewModel.state.value as Account.SignedIn
        assertTrue(signedIn.profile.deletionRequested)
        assertFalse(signedIn.busy)
    }

    private fun signedInWith(repository: FakeRepository): Pair<AccountViewModel, FakeSource> {
        val source = FakeSource(token("g1"), IdTokenResult.Failed)
        val viewModel = AccountViewModel(repository, notice)
        viewModel.start(source)
        return viewModel to source
    }

    @Test
    fun stillTrueAndWrongAreSentWithTheSessionToken() {
        val repository = FakeRepository(profile())
        val (viewModel, source) = signedInWith(repository)

        viewModel.respond(source, "r1", ResponseKind.CONFIRM)
        viewModel.respond(source, "r2", ResponseKind.DISPUTE)

        assertEquals(
            mapOf(
                "r1" to ResponseStatus.Done(ResponseKind.CONFIRM),
                "r2" to ResponseStatus.Done(ResponseKind.DISPUTE)
            ),
            viewModel.responses.value
        )
        assertTrue("respond:tok-g1:r1:confirm" in repository.calls)
        assertTrue("respond:tok-g1:r2:dispute" in repository.calls)
    }

    @Test
    fun aGuestCannotRespond() {
        val repository = FakeRepository(profile())
        val viewModel = AccountViewModel(repository, notice)
        val source = FakeSource(IdTokenResult.NoAccount, IdTokenResult.Failed)
        viewModel.start(source)

        viewModel.respond(source, "r1", ResponseKind.CONFIRM)

        assertTrue(viewModel.responses.value.isEmpty())
        assertTrue(repository.calls.none { it.startsWith("respond") })
    }

    @Test
    fun theServersReasonsAreTurnedIntoProblems() {
        val reasons = mapOf(
            "OWN_REPORT" to ResponseProblem.OWN_REPORT,
            "REPORT_STALE" to ResponseProblem.STALE,
            "CONFLICT" to ResponseProblem.OPPOSITE,
            "NOT_FOUND" to ResponseProblem.NOT_FOUND,
            "CONSENT_REQUIRED" to ResponseProblem.CONSENT,
            "SUSPENDED" to ResponseProblem.SUSPENDED,
            "DELETION_PENDING" to ResponseProblem.DELETION_PENDING,
            "UNAVAILABLE" to ResponseProblem.UNAVAILABLE
        )
        reasons.forEach { (code, problem) ->
            val repository = FakeRepository(profile())
            repository.respond = { throw ApiException(code, "m") }
            val (viewModel, source) = signedInWith(repository)

            viewModel.respond(source, "r1", ResponseKind.CONFIRM)

            assertEquals(ResponseStatus.Problem(problem), viewModel.responses.value["r1"])
            // The rider stays signed in: only that one report had a problem.
            assertTrue(viewModel.state.value is Account.SignedIn)
        }
    }

    @Test
    fun otherServerAndNetworkProblemsAreShownAndCanBeRetried() {
        val repository = FakeRepository(profile())
        val (viewModel, source) = signedInWith(repository)

        repository.respond = { throw ApiException("RATE_LIMITED", "Slow down.") }
        viewModel.respond(source, "r1", ResponseKind.CONFIRM)
        assertEquals(
            ResponseStatus.Problem(ResponseProblem.OTHER, "Slow down."),
            viewModel.responses.value["r1"]
        )

        repository.respond = { throw IOException("offline") }
        viewModel.respond(source, "r1", ResponseKind.CONFIRM)
        assertEquals(ResponseStatus.Problem(ResponseProblem.OFFLINE), viewModel.responses.value["r1"])

        repository.respond = {}
        viewModel.respond(source, "r1", ResponseKind.DISPUTE)
        assertEquals(
            ResponseStatus.Done(ResponseKind.DISPUTE),
            viewModel.responses.value["r1"]
        )
    }

    @Test
    fun anExpiredSessionSignsInSilentlyOnceBeforeResponding() {
        val repository = FakeRepository(profile())
        repository.rejectToken = "tok-g1"
        repository.signIn = { id -> Session("tok-$id", false, profile()) }
        val (viewModel, source) = signedInWith(repository)
        source.silent = token("g2")

        viewModel.respond(source, "r1", ResponseKind.CONFIRM)

        assertEquals(ResponseStatus.Done(ResponseKind.CONFIRM), viewModel.responses.value["r1"])
        assertEquals(
            listOf("respond:tok-g1:r1:confirm", "signIn:g2", "respond:tok-g2:r1:confirm"),
            repository.calls.filter { it.startsWith("respond") || it == "signIn:g2" }
        )
    }

    @Test
    fun ifGoogleWillNotSignInAgainRespondingSignsTheRiderOut() {
        val repository = FakeRepository(profile())
        repository.rejectToken = "tok-g1"
        val (viewModel, source) = signedInWith(repository)
        source.silent = IdTokenResult.NoAccount

        viewModel.respond(source, "r1", ResponseKind.CONFIRM)

        assertEquals(
            Account.SignedOut(SignInError(SignInProblem.SESSION_ENDED)),
            viewModel.state.value
        )
        assertTrue(viewModel.responses.value.isEmpty())
    }

    @Test
    fun signingOutForgetsWhatTheRiderSaid() {
        val (viewModel, source) = signedInWith(FakeRepository(profile()))
        viewModel.respond(source, "r1", ResponseKind.CONFIRM)

        viewModel.signOut(source)

        assertTrue(viewModel.responses.value.isEmpty())
    }

    @Test
    fun signingOutForgetsTheTokenAndGoogleChoice() {
        val repository = FakeRepository(profile())
        val source = FakeSource(token("g"), IdTokenResult.Failed)
        val viewModel = AccountViewModel(repository, notice)
        viewModel.start(source)

        viewModel.signOut(source)
        viewModel.deleteAccount(source)

        assertEquals(Account.SignedOut(), viewModel.state.value)
        assertEquals(1, source.cleared)
        assertTrue(repository.calls.none { it.startsWith("delete") })
    }

    @Test
    fun restrictedOrUnconsentedAccountsCannotRespond() {
        listOf(
            profile(status = "suspended"),
            profile(deleting = true),
            profile(version = null)
        ).forEach { restricted ->
            val repository = FakeRepository(restricted)
            val (viewModel, source) = signedInWith(repository)

            viewModel.respond(source, "r1", ResponseKind.CONFIRM)

            assertTrue(viewModel.responses.value.isEmpty())
            assertTrue(repository.calls.none { it.startsWith("respond") })
        }
    }

    @Test
    fun signInMapsConflictAndUnavailableToDistinctProblems() {
        listOf(
            "CONFLICT" to SignInProblem.CONFLICT,
            "UNAVAILABLE" to SignInProblem.UNAVAILABLE
        ).forEach { (opCode, expected) ->
            val repository = FakeRepository(profile())
            repository.signIn = { throw ApiException(opCode, "msg") }
            val source = FakeSource(IdTokenResult.NoAccount, token("g"))
            val viewModel = AccountViewModel(repository, notice)

            viewModel.signIn(source)

            assertEquals(
                Account.SignedOut(SignInError(expected, "msg")),
                viewModel.state.value
            )
        }
    }

    @Test
    fun slowSilentStartDoesNotOverwriteInteractiveSignIn() {
        val silentGate = CompletableDeferred<IdTokenResult>()
        val source = object : IdTokenSource {
            override suspend fun get(silent: Boolean): IdTokenResult =
                if (silent) silentGate.await() else IdTokenResult.Token("fresh-token")
            override suspend fun clear() {}
        }
        val repository = FakeRepository(profile())
        val viewModel = AccountViewModel(repository, notice)

        viewModel.start(source)
        viewModel.signIn(source)
        silentGate.complete(IdTokenResult.NoAccount)

        assertTrue(viewModel.state.value is Account.SignedIn)
    }

    @Test
    fun googleFailureDetailIsPreservedInSignInError() {
        val repository = FakeRepository(profile())
        val source = FakeSource(
            IdTokenResult.NoAccount,
            IdTokenResult.FailedWithReason("16: Account reauth failed")
        )
        val viewModel = AccountViewModel(repository, notice)

        viewModel.signIn(source)

        assertEquals(
            Account.SignedOut(SignInError(SignInProblem.GOOGLE_FAILED, "16: Account reauth failed")),
            viewModel.state.value
        )
    }

    @Test
    fun signOutShowsSigningOutStateWhileClearingCredentials() {
        val clearGate = CompletableDeferred<Unit>()
        val source = object : IdTokenSource {
            override suspend fun get(silent: Boolean) = IdTokenResult.Token("tok")
            override suspend fun clear() { clearGate.await() }
        }
        val repository = FakeRepository(profile())
        val viewModel = AccountViewModel(repository, notice)
        viewModel.signIn(source)

        viewModel.signOut(source)
        assertEquals(Account.SigningOut, viewModel.state.value)

        clearGate.complete(Unit)
        assertEquals(Account.SignedOut(), viewModel.state.value)
    }

    @Test
    fun deleteAccountTracksDeletingBusyActionWhileInFlight() {
        val deleteGate = CompletableDeferred<Unit>()
        val base = FakeRepository(profile())
        val repository = object : AccountRepository by base {
            override suspend fun requestDeletion(token: String) {
                deleteGate.await()
            }
        }
        val source = FakeSource(IdTokenResult.NoAccount, token("g"))
        val viewModel = AccountViewModel(repository, notice)
        viewModel.signIn(source)

        viewModel.deleteAccount(source)
        val busyState = viewModel.state.value as Account.SignedIn
        assertTrue(busyState.busy)
        assertEquals(AccountBusyAction.DELETING_ACCOUNT, busyState.busyAction)

        deleteGate.complete(Unit)
        val doneState = viewModel.state.value as Account.SignedIn
        assertFalse(doneState.busy)
        assertEquals(null, doneState.busyAction)
    }
}
