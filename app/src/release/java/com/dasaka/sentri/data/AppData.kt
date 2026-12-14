package com.dasaka.sentri.data

import android.content.Context
import com.dasaka.sentri.BuildConfig
import java.io.File

/** Release builds only ever use the API. */
object AppData {
    const val isDemo: Boolean = false

    fun repository(): TransitRepository = ApiTransitRepository(BuildConfig.API_BASE_URL)

    fun cache(context: Context): TransitCache =
        FileTransitCache(File(context.cacheDir, "transit-cache.json"))

    fun accounts(): AccountRepository = ApiAccountRepository(BuildConfig.API_BASE_URL)

    fun demoIdTokens(): IdTokenSource? = null
}
