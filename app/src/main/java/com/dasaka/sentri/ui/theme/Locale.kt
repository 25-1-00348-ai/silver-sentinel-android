package com.dasaka.sentri.ui.theme

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import java.util.Locale

/** Supported UI label languages (BR24 / AC-52). */
enum class AppLocale(val apiValue: String) {
    EN("en"),
    FIL("fil"),
    CEB("ceb");

    companion object {
        fun fromCode(code: String?): AppLocale =
            entries.find { it.apiValue.equals(code, ignoreCase = true) } ?: EN
    }
}

/**
 * Provides localized resources for [locale] immediately without restarting the Activity.
 * Keeps [LocalContext] pointing at the host Activity so ActivityResult and URI handlers still work.
 */
@Composable
fun LocalizedApp(locale: AppLocale, content: @Composable () -> Unit) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val localizedContext = remember(baseContext, baseConfig, locale) {
        val config = Configuration(baseConfig)
        config.setLocale(Locale.forLanguageTag(locale.apiValue))
        baseContext.createConfigurationContext(config)
    }
    CompositionLocalProvider(
        LocalConfiguration provides localizedContext.resources.configuration,
        LocalResources provides localizedContext.resources,
        content = content
    )
}
