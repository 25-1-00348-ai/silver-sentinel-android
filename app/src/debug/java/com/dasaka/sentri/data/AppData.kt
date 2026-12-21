package com.dasaka.sentri.data

import android.content.Context
import com.dasaka.sentri.BuildConfig
import java.io.File

/** Where debug builds get their data. The release version of this file has no demo data. */
object AppData {
    val isDemo: Boolean = BuildConfig.DEMO_DATA
    private val demoTransit by lazy { DemoTransitRepository() }

    fun repository(): TransitRepository =
        if (isDemo) demoTransit else ApiTransitRepository(BuildConfig.API_BASE_URL)

    fun cache(context: Context): TransitCache? =
        if (isDemo) null else FileTransitCache(File(context.cacheDir, "transit-cache.json"))

    fun accounts(): AccountRepository {
        val real = ApiAccountRepository(BuildConfig.API_BASE_URL)
        return if (isDemo) DemoAccountRepository(real, demoTransit) else real
    }

    /** Offered on the Account screen only in debug demo builds without a Google Web Client ID. */
    fun demoIdTokens(): IdTokenSource? =
        if (isDemo && BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) DemoIdTokenSource() else null
}
