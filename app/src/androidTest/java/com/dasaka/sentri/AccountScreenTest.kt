package com.dasaka.sentri

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dasaka.sentri.data.IdTokenResult
import com.dasaka.sentri.data.IdTokenSource
import com.dasaka.sentri.data.Profile
import com.dasaka.sentri.data.ResponseKind
import com.dasaka.sentri.ui.account.Account
import com.dasaka.sentri.ui.account.AccountActions
import com.dasaka.sentri.ui.account.AccountScreen
import com.dasaka.sentri.ui.account.PRIVACY_NOTICE_VERSION
import com.dasaka.sentri.ui.account.SignInError
import com.dasaka.sentri.ui.account.SignInProblem
import com.dasaka.sentri.ui.theme.TextSizeOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Account page for each state, with a recording stand-in for the real actions. */
@RunWith(AndroidJUnit4::class)
class AccountScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private class Recorder : AccountActions {
        val calls = mutableListOf<String>()
        override fun start(source: IdTokenSource) { calls += "start" }
        override fun signIn(source: IdTokenSource) { calls += "signIn" }
        override fun signOut(source: IdTokenSource) { calls += "signOut" }
        override fun acceptNotice(source: IdTokenSource) { calls += "accept" }
        override fun deleteAccount(source: IdTokenSource) { calls += "delete" }
        override fun respond(source: IdTokenSource, reportUuid: String, kind: ResponseKind) {
            calls += "respond:$reportUuid"
        }
    }

    private val unused = object : IdTokenSource {
        override suspend fun get(silent: Boolean) = IdTokenResult.Failed
        override suspend fun clear() {}
    }
    private val actions = Recorder()

    private fun show(state: Account) {
        compose.setContent { AccountScreen(state, actions, unused) }
    }

    private fun profile(
        version: String? = PRIVACY_NOTICE_VERSION,
        status: String = "active",
        reason: String? = null,
        appeal: String? = null,
        deleting: Boolean = false,
        name: String? = "Rider One"
    ) = Profile(name, "contributor", status, reason, appeal, version, deleting)

    @Test
    fun aGuestSeesWhySigningInIsOptionalAndCanTapTheButton() {
        show(Account.SignedOut())

        compose.onNodeWithText("Signing in is optional.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Sign in with Google").performClick()

        assertEquals(listOf("signIn"), actions.calls)
    }

    @Test
    fun problemsAreShownInWordsAboveTheButton() {
        show(Account.SignedOut(SignInError(SignInProblem.OFFLINE)))

        compose.onNodeWithText("Cannot reach the server. Check your connection.")
            .assertIsDisplayed()
        compose.onNodeWithText("Sign in with Google").assertIsDisplayed()
    }

    @Test
    fun theServersOwnMessageIsShown() {
        show(Account.SignedOut(SignInError(SignInProblem.SERVER, "Please sign in.")))

        compose.onNodeWithText("Please sign in.").assertIsDisplayed()
    }

    @Test
    fun aRiderWhoHasNotAcceptedTheNoticeIsAskedToBeforeTakingPart() {
        show(Account.SignedIn(profile(version = null)))

        compose.onNodeWithText("Signed in as Rider One").assertIsDisplayed()
        compose.onNodeWithText("Privacy notice").assertIsDisplayed()
        compose.onNodeWithText("Read the Privacy Policy").assertIsDisplayed()
        compose.onNodeWithText("I accept").performClick()

        assertEquals(listOf("accept"), actions.calls)
    }

    @Test
    fun aRiderWhoAcceptedSeesItAndCanSignOut() {
        show(Account.SignedIn(profile()))

        compose.onNodeWithText("Privacy notice accepted.").assertIsDisplayed()
        compose.onNodeWithText("I accept").assertDoesNotExist()
        compose.onNodeWithText("Sign out").performScrollTo().performClick()
        compose.onNodeWithText("Sign out of Sentri?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(emptyList<String>(), actions.calls)

        compose.onNodeWithText("Sign out").performScrollTo().performClick()
        compose.onNode(
            hasText("Sign out") and androidx.compose.ui.test.hasClickAction() and
                androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isDialog())
        ).performClick()

        assertEquals(listOf("signOut"), actions.calls)
    }

    @Test
    fun aSuspendedRiderSeesTheReasonAndWhereToAppeal() {
        show(Account.SignedIn(profile(status = "suspended", reason = "Spam",
            appeal = "appeal@example.org", version = null)))

        compose.onNodeWithText("Your account is suspended.").assertIsDisplayed()
        compose.onNodeWithText("Reason: Spam").assertIsDisplayed()
        compose.onNodeWithText("To appeal, email appeal@example.org.").assertIsDisplayed()
        compose.onNodeWithText("I accept").assertDoesNotExist()
    }

    @Test
    fun aRiderWaitingForDeletionSeesTheNoticeAndNoDeleteButton() {
        show(Account.SignedIn(profile(deleting = true)))

        compose.onNodeWithText("This account is scheduled for deletion.", substring = true)
            .assertIsDisplayed()
        compose.onNodeWithText("Delete my account").assertDoesNotExist()
    }

    @Test
    fun deletingAnAccountAsksForConfirmationFirst() {
        show(Account.SignedIn(profile()))

        compose.onNodeWithText("Delete my account").performScrollTo().performClick()
        compose.onNodeWithText("Delete your account?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(emptyList<String>(), actions.calls)

        compose.onNodeWithText("Delete my account").performClick()
        compose.onNode(hasText("Delete") and androidx.compose.ui.test.hasClickAction()
            and androidx.compose.ui.test.hasAnyAncestor(
                androidx.compose.ui.test.isDialog())).performClick()
        assertEquals(listOf("delete"), actions.calls)
    }

    @Test
    fun anUnnamedAccountStillSaysItIsSignedIn() {
        show(Account.SignedIn(profile(name = null)))

        compose.onNodeWithText("Signed in").assertIsDisplayed()
    }

    @Test
    fun privacyAndLegalLinksAreAccessibleAfterConsent() {
        show(Account.SignedIn(profile()))

        compose.onNodeWithText("Privacy and legal").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Privacy Policy").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Terms of Use").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Cookie Notice").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Data Deletion Info").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun displayCardLetsRiderAdjustTextSizeAndHighContrast() {
        var chosenSize = TextSizeOption.DEFAULT
        var highContrast = false
        compose.setContent {
            AccountScreen(
                state = Account.SignedOut(),
                actions = actions,
                source = unused,
                textSize = chosenSize,
                onChooseTextSize = { chosenSize = it },
                highContrast = highContrast,
                onToggleHighContrast = { highContrast = it }
            )
        }

        compose.onNodeWithText("Display").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Large").performScrollTo().performClick()
        assertEquals(TextSizeOption.LARGE, chosenSize)

        compose.onNodeWithText("High contrast").performScrollTo().performClick()
        assertTrue(highContrast)
    }
}
