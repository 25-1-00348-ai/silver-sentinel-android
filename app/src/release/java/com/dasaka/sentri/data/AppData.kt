package com.dasaka.sentri.data

import android.content.Context
import com.dasaka.sentri.BuildConfig
import java.io.File
import kotlinx.coroutines.flow.StateFlow

/**
 * Release builds talk to the live API first, and automatically show built-in Ormoc–Baybay demo
 * data (with the "Demo data" notice) if the live backend has no routes seeded yet.
 */
object AppData {
    const val isDemo: Boolean = false
    private val demoTransit by lazy { DemoTransitRepository() }
    private val fallbackTransit by lazy {
        FallbackTransitRepository(ApiTransitRepository(BuildConfig.API_BASE_URL), demoTransit)
    }

    fun repository(): TransitRepository = fallbackTransit

    fun usingDemoData(): StateFlow<Boolean> = fallbackTransit.usingDemo

    fun cache(context: Context): TransitCache =
        FileTransitCache(File(context.cacheDir, "transit-cache.json"))

    fun accounts(): AccountRepository = ApiAccountRepository(BuildConfig.API_BASE_URL)

    fun demoIdTokens(): IdTokenSource? = null
}
