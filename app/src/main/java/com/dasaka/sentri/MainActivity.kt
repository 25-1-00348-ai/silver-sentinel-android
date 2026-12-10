package com.dasaka.sentri

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dasaka.sentri.data.AppData
import com.dasaka.sentri.data.ApiAccountRepository
import com.dasaka.sentri.data.GoogleIdTokenSource
import com.dasaka.sentri.ui.account.AccountScreen
import com.dasaka.sentri.ui.account.AccountViewModel
import com.dasaka.sentri.ui.account.Reporting
import com.dasaka.sentri.ui.account.reportAccess
import com.dasaka.sentri.ui.browse.BrowseScreen
import com.dasaka.sentri.ui.browse.BrowseViewModel
import com.dasaka.sentri.ui.theme.SentriTheme

class MainActivity : ComponentActivity() {
    private val viewModel: BrowseViewModel by viewModels {
        viewModelFactory {
            initializer {
                BrowseViewModel(AppData.repository(), createSavedStateHandle())
            }
        }
    }

    private val accountViewModel: AccountViewModel by viewModels {
        viewModelFactory { initializer { AccountViewModel(ApiAccountRepository(BuildConfig.API_BASE_URL)) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Needs this Activity to show Google's account sheet.
        val idTokens = GoogleIdTokenSource(this, BuildConfig.GOOGLE_WEB_CLIENT_ID)
        accountViewModel.start(idTokens)
        setContent {
            SentriTheme {
                val state by viewModel.state.collectAsState()
                val account by accountViewModel.state.collectAsState()
                val responses by accountViewModel.responses.collectAsState()
                BrowseScreen(
                    state,
                    viewModel,
                    demoData = AppData.isDemo,
                    account = { AccountScreen(account, accountViewModel, idTokens) },
                    reporting = Reporting(account.reportAccess(), responses) { id, kind ->
                        accountViewModel.respond(idTokens, id, kind)
                    }
                )
            }
        }
    }
}
