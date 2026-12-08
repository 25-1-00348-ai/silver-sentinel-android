package com.dasaka.sentri

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dasaka.sentri.data.ApiTransitRepository
import com.dasaka.sentri.ui.browse.BrowseScreen
import com.dasaka.sentri.ui.browse.BrowseViewModel
import com.dasaka.sentri.ui.theme.SentriTheme

class MainActivity : ComponentActivity() {
    private val viewModel: BrowseViewModel by viewModels {
        viewModelFactory {
            initializer { BrowseViewModel(ApiTransitRepository(BuildConfig.API_BASE_URL)) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SentriTheme {
                val state by viewModel.state.collectAsState()
                BrowseScreen(
                    state = state,
                    onOpenRoute = viewModel::openRoute,
                    onBack = viewModel::closeRoute,
                    onRetryRoutes = viewModel::loadRoutes,
                    onRetryStops = viewModel::retryStops
                )
            }
        }
    }
}
