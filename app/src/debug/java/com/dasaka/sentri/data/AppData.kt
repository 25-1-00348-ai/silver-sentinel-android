package com.dasaka.sentri.data

import com.dasaka.sentri.BuildConfig

/** Where debug builds get their data. The release version of this file has no demo data. */
object AppData {
    val isDemo: Boolean = BuildConfig.DEMO_DATA

    fun repository(): TransitRepository =
        if (isDemo) DemoTransitRepository() else ApiTransitRepository(BuildConfig.API_BASE_URL)
}
