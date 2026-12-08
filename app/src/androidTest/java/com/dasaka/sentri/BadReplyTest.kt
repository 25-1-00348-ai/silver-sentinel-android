package com.dasaka.sentri

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dasaka.sentri.data.ApiTransitRepository
import com.dasaka.sentri.ui.browse.BrowseScreen
import com.dasaka.sentri.ui.browse.BrowseViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The real repository with canned replies. Runs on a device because Android's JSON library
 * treats null differently from the one used by unit tests.
 */
@RunWith(AndroidJUnit4::class)
class BadReplyTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(reply: String) {
        val viewModel = BrowseViewModel(ApiTransitRepository("https://example.test", { reply }))
        compose.setContent {
            val state by viewModel.state.collectAsState()
            BrowseScreen(state, viewModel)
        }
    }

    private fun routes(vararg items: String) =
        """{"data":{"items":[${items.joinToString(",")}],"next_cursor":null},
            "feedback":{"opCode":"OK","message":"Done."}}"""

    private fun route(name: String) =
        """{"uuid":"r1","code":"C","name":$name,"origin_name":"A","destination_name":"B"}"""

    private val unexpected = "The server sent an unexpected reply. Try again later."

    @Test
    fun aRepeatedRouteIsListedOnce() {
        show(routes(route("\"Twice\""), route("\"Twice\"")))

        compose.onNodeWithText("Twice").assertIsDisplayed()
    }

    @Test
    fun aMissingNameIsNotShownAsTheWordNull() {
        show(routes(route("null")))

        compose.onNodeWithText(unexpected).assertIsDisplayed()
        compose.onNodeWithText("null").assertDoesNotExist()
    }

    @Test
    fun aWebPageInsteadOfDataIsNotCalledAConnectionProblem() {
        show("<html><body>Internal Server Error</body></html>")

        compose.onNodeWithText(unexpected).assertIsDisplayed()
    }

    @Test
    fun anUnauthorizedReplyShowsTheServerMessage() {
        show("""{"data":null,"feedback":{"opCode":"UNAUTHORIZED","message":"Please sign in."}}""")

        compose.onNodeWithText("Please sign in.").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertIsDisplayed()
    }
}
