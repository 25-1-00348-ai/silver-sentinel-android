package com.dasaka.sentri.data

import android.content.Context
import com.dasaka.sentri.BuildConfig
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Where debug builds get their data. */
object AppData {
    val isDemo: Boolean = BuildConfig.DEMO_DATA
    private val demoTransit by lazy { DemoTransitRepository() }
    private val fallbackTransit by lazy {
        FallbackTransitRepository(ApiTransitRepository(BuildConfig.API_BASE_URL), demoTransit)
    }

    fun repository(): TransitRepository = if (isDemo) demoTransit else fallbackTransit

    fun usingDemoData(): StateFlow<Boolean> =
        if (isDemo) MutableStateFlow(true) else fallbackTransit.usingDemo

    fun cache(context: Context): TransitCache? =
        if (isDemo) null else FileTransitCache(File(context.cacheDir, "transit-cache.json"))

    fun accounts(): AccountRepository {
        val real = ApiAccountRepository(BuildConfig.API_BASE_URL)
        return if (isDemo) DemoAccountRepository(real, demoTransit) else real
    }

    /** Offered in debug demo builds alongside Google Sign-In for local QA and offline testing. */
    fun demoIdTokens(): IdTokenSource? = if (isDemo) DemoIdTokenSource() else null
}
