package com.dasaka.sentri.data

import com.dasaka.sentri.BuildConfig

/** Release builds only ever use the API. */
object AppData {
    const val isDemo: Boolean = false

    fun repository(): TransitRepository = ApiTransitRepository(BuildConfig.API_BASE_URL)
}
