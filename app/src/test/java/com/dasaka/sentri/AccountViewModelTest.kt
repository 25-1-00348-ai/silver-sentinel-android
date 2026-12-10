package com.dasaka.sentri

import com.dasaka.sentri.data.AccountRepository
import com.dasaka.sentri.data.ApiException
import com.dasaka.sentri.data.BadReplyException
import com.dasaka.sentri.data.IdTokenResult
import com.dasaka.sentri.data.IdTokenSource
import com.dasaka.sentri.data.Profile
import com.dasaka.sentri.data.Session
import com.dasaka.sentri.ui.account.Account
import com.dasaka.sentri.ui.account.AccountViewModel
import com.dasaka.sentri.ui.account.SignInError
import com.dasaka.sentri.ui.account.SignInProblem
import com.dasaka.sentri.ui.account.needsNotice
import java.io.IOException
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
                SignInError(SignInProblem.SERVER, "Already used.")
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
}
