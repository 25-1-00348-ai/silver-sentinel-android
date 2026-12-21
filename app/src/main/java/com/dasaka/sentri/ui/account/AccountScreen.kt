package com.dasaka.sentri.ui.account

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dasaka.sentri.R
import com.dasaka.sentri.data.IdTokenSource
import com.dasaka.sentri.data.Profile
import com.dasaka.sentri.ui.theme.AppLocale
import com.dasaka.sentri.ui.theme.SentriLogoBadge
import com.dasaka.sentri.ui.theme.SentriThemeDefaults
import com.dasaka.sentri.ui.theme.TextSizeOption
import com.dasaka.sentri.ui.theme.ThemeMode

/**
 * Sign in, privacy notice, language, theme, accessibility display settings, legal links,
 * and bottom-anchored account actions (sign out & red delete account with confirmation).
 */
@Composable
fun AccountScreen(
    state: Account,
    actions: AccountActions,
    source: IdTokenSource,
    locale: AppLocale? = null,
    onChooseLocale: ((AppLocale) -> Unit)? = null,
    themeMode: ThemeMode? = null,
    onChooseTheme: ((ThemeMode) -> Unit)? = null,
    textSize: TextSizeOption? = null,
    onChooseTextSize: ((TextSizeOption) -> Unit)? = null,
    highContrast: Boolean? = null,
    onToggleHighContrast: ((Boolean) -> Unit)? = null,
    /** Debug-only local demo sign-in when Google OAuth is not set up; null in release builds. */
    onDemoSignIn: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Smooth transition across Checking / SigningIn / SignedOut / SignedIn states.
        AnimatedContent(
            targetState = state,
            contentKey = { it::class },
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "accountAuthState"
        ) { current ->
            when (current) {
                Account.Checking -> Working(R.string.account_checking)
                Account.SigningIn -> Working(R.string.account_signing_in)
                Account.SigningOut -> Working(R.string.account_signing_out)
                is Account.SignedOut -> SignedOut(
                    state = current,
                    onSignIn = { actions.signIn(source) },
                    onDemoSignIn = onDemoSignIn
                )
                is Account.SignedIn -> SignedInHeader(current, actions, source)
            }
        }

        if (locale != null && onChooseLocale != null) {
            LanguageCard(locale, onChooseLocale)
        }
        if (themeMode != null && onChooseTheme != null) {
            ThemeCard(themeMode, onChooseTheme)
        }
        if ((textSize != null && onChooseTextSize != null) ||
            (highContrast != null && onToggleHighContrast != null)
        ) {
            DisplayCard(
                textSize = textSize,
                onChooseTextSize = onChooseTextSize,
                highContrast = highContrast,
                onToggleHighContrast = onToggleHighContrast
            )
        }
        LegalCard()

        // Account danger/exit actions stay cleanly at the bottom with clear separation.
        if (state is Account.SignedIn) {
            SignedInFooterActions(state, actions, source)
        }
    }
}

@Composable
private fun Working(label: Int) {
    val text = stringResource(label)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(28.dp)
                    .semantics { contentDescription = text },
                strokeWidth = 3.dp
            )
            Text(text, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun SignedOut(
    state: Account.SignedOut,
    onSignIn: () -> Unit,
    onDemoSignIn: (() -> Unit)?
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SentriLogoBadge(size = 44.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Heading(R.string.account_signed_out_title)
                    Text(
                        stringResource(R.string.app_name),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                stringResource(R.string.account_signed_out_body),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            state.error?.let { ErrorBanner(it) }
            Button(
                onClick = onSignIn,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(R.string.account_sign_in))
            }
            if (onDemoSignIn != null) {
                OutlinedButton(
                    onClick = onDemoSignIn,
                    border = SentriThemeDefaults.buttonBorder(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = SentriThemeDefaults.colors.chipFill,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.account_demo_sign_in))
                }
                Text(
                    stringResource(R.string.account_demo_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SignedInHeader(
    state: Account.SignedIn,
    actions: AccountActions,
    source: IdTokenSource
) {
    val profile = state.profile
    val ext = SentriThemeDefaults.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = SentriThemeDefaults.cardBorder(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SentriLogoBadge(size = 40.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Heading(R.string.account_title)
                        Text(
                            profile.displayName?.let { stringResource(R.string.account_hello, it) }
                                ?: stringResource(R.string.account_hello_unnamed),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
                if (!profile.suspended && !profile.deletionRequested && !profile.needsNotice()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = ext.successContainer,
                        contentColor = ext.onSuccessContainer,
                        border = BorderStroke(ext.borderWidth, ext.success.copy(alpha = if (ext.highContrast) 1f else 0.4f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_status_ok),
                                contentDescription = null,
                                tint = ext.success,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                stringResource(R.string.consent_accepted),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
                state.error?.let { ErrorBanner(it) }
            }
        }
        when {
            profile.suspended -> Suspended(profile)
            profile.deletionRequested -> Notice(R.string.account_deletion_pending)
            profile.needsNotice() -> PrivacyNotice(state.busy) { actions.acceptNotice(source) }
        }
    }
}

@Composable
private fun SignedInFooterActions(
    state: Account.SignedIn,
    actions: AccountActions,
    source: IdTokenSource
) {
    val profile = state.profile
    val ext = SentriThemeDefaults.colors
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        OutlinedButton(
            onClick = { confirmSignOut = true },
            enabled = !state.busy,
            border = SentriThemeDefaults.buttonBorder(enabled = !state.busy),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
        ) {
            Text(stringResource(R.string.account_sign_out))
        }

        if (!profile.deletionRequested) {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = { confirmDelete = true },
                enabled = !state.busy,
                border = BorderStroke(ext.borderWidth, ext.danger),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = ext.dangerContainer,
                    contentColor = ext.onDangerContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_status_danger),
                    contentDescription = null,
                    tint = ext.danger,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    stringResource(R.string.account_delete),
                    color = ext.onDangerContainer,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            icon = {
                Icon(
                    painterResource(R.drawable.ic_status_warn),
                    contentDescription = null,
                    tint = ext.warning
                )
            },
            title = { Text(stringResource(R.string.sign_out_title)) },
            text = { Text(stringResource(R.string.sign_out_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmSignOut = false
                        actions.signOut(source)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = ext.warning)
                ) {
                    Text(stringResource(R.string.sign_out_confirm), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) {
                    Text(stringResource(R.string.delete_cancel))
                }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = {
                Icon(
                    painterResource(R.drawable.ic_status_danger),
                    contentDescription = null,
                    tint = ext.danger
                )
            },
            title = { Text(stringResource(R.string.delete_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.delete_body))
                    Text(
                        stringResource(R.string.delete_warning_note),
                        color = ext.danger,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        actions.deleteAccount(source)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = ext.danger)
                ) {
                    Text(stringResource(R.string.delete_confirm), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.delete_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageCard(selected: AppLocale, onChoose: (AppLocale) -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.language_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                stringResource(R.string.language_note),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    AppLocale.EN to R.string.language_en,
                    AppLocale.FIL to R.string.language_fil,
                    AppLocale.CEB to R.string.language_ceb
                ).forEach { (option, label) ->
                    val isChosen = selected == option
                    FilterChip(
                        selected = isChosen,
                        onClick = { onChoose(option) },
                        label = { Text(stringResource(label)) },
                        colors = SentriThemeDefaults.chipColors(),
                        border = SentriThemeDefaults.chipBorder(selected = isChosen)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeCard(selected: ThemeMode, onChoose: (ThemeMode) -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.theme_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                stringResource(R.string.theme_note),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    ThemeMode.SYSTEM to R.string.theme_system,
                    ThemeMode.LIGHT to R.string.theme_light,
                    ThemeMode.DARK to R.string.theme_dark
                ).forEach { (option, label) ->
                    val isChosen = selected == option
                    FilterChip(
                        selected = isChosen,
                        onClick = { onChoose(option) },
                        label = { Text(stringResource(label)) },
                        colors = SentriThemeDefaults.chipColors(),
                        border = SentriThemeDefaults.chipBorder(selected = isChosen)
                    )
                }
            }
        }
    }
}

/** Accessibility Display settings: multiplicative Text size with live preview + High contrast. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DisplayCard(
    textSize: TextSizeOption?,
    onChooseTextSize: ((TextSizeOption) -> Unit)?,
    highContrast: Boolean?,
    onToggleHighContrast: ((Boolean) -> Unit)?
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.display_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            if (textSize != null && onChooseTextSize != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.display_text_size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            TextSizeOption.DEFAULT to R.string.text_size_default,
                            TextSizeOption.LARGE to R.string.text_size_large,
                            TextSizeOption.EXTRA_LARGE to R.string.text_size_extra_large
                        ).forEach { (option, label) ->
                            val isChosen = textSize == option
                            FilterChip(
                                selected = isChosen,
                                onClick = { onChooseTextSize(option) },
                                label = { Text(stringResource(label)) },
                                colors = SentriThemeDefaults.chipColors(),
                                border = SentriThemeDefaults.chipBorder(selected = isChosen)
                            )
                        }
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = SentriThemeDefaults.colors.chipFill,
                        border = SentriThemeDefaults.cardBorder(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                stringResource(R.string.display_preview_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                stringResource(R.string.display_preview_sample),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            if (highContrast != null && onToggleHighContrast != null) {
                if (textSize != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable(role = Role.Switch) { onToggleHighContrast(!highContrast) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            stringResource(R.string.display_high_contrast),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            stringResource(R.string.display_high_contrast_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = highContrast,
                        onCheckedChange = onToggleHighContrast
                    )
                }
            }
        }
    }
}

@Composable
private fun LegalCard() {
    val uri = LocalUriHandler.current
    val items = listOf(
        R.string.legal_privacy to PRIVACY_URL,
        R.string.legal_terms to TERMS_URL,
        R.string.legal_cookies to COOKIES_URL,
        R.string.legal_data_deletion to DATA_DELETION_URL
    )
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.legal_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .semantics { heading() }
            )
            items.forEachIndexed { index, (label, url) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable(role = Role.Button) { runCatching { uri.openUri(url) } }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        painterResource(R.drawable.ic_chevron),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (index < items.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun Suspended(profile: Profile) {
    val ext = SentriThemeDefaults.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = ext.dangerContainer),
        border = BorderStroke(ext.borderWidth, ext.danger),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_status_danger),
                    contentDescription = null,
                    tint = ext.danger
                )
                Text(
                    stringResource(R.string.account_suspended),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ext.onDangerContainer
                )
            }
            profile.suspensionReason?.let {
                Text(stringResource(R.string.account_suspended_reason, it), color = ext.onDangerContainer)
            }
            profile.appealEmail?.let {
                Text(stringResource(R.string.account_appeal, it), color = ext.onDangerContainer)
            }
        }
    }
}

@Composable
private fun Notice(message: Int) {
    val ext = SentriThemeDefaults.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = ext.warningContainer),
        border = BorderStroke(ext.borderWidth, ext.warning),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_status_warn),
                contentDescription = null,
                tint = ext.warning
            )
            Text(stringResource(message), color = ext.onWarningContainer)
        }
    }
}

@Composable
private fun PrivacyNotice(busy: Boolean, onAccept: () -> Unit) {
    val uri = LocalUriHandler.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = SentriThemeDefaults.cardBorder(MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.consent_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Text(stringResource(R.string.consent_body))
            TextButton(onClick = { runCatching { uri.openUri(PRIVACY_URL) } }) {
                Text(stringResource(R.string.consent_read))
            }
            Button(
                onClick = onAccept,
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) { Text(stringResource(R.string.consent_accept)) }
        }
    }
}

@Composable
private fun ErrorBanner(error: SignInError) {
    val ext = SentriThemeDefaults.colors
    val message = when (error.problem) {
        SignInProblem.OFFLINE -> stringResource(R.string.error_offline)
        SignInProblem.BAD_REPLY -> stringResource(R.string.error_bad_reply)
        SignInProblem.CONFLICT -> stringResource(R.string.sign_in_err_conflict)
        SignInProblem.UNAVAILABLE -> stringResource(R.string.report_err_unavailable)
        SignInProblem.SERVER -> error.message ?: stringResource(R.string.error_bad_reply)
        SignInProblem.NOT_CONFIGURED -> stringResource(R.string.sign_in_not_configured)
        SignInProblem.NO_GOOGLE_ACCOUNT -> stringResource(R.string.sign_in_no_account)
        SignInProblem.GOOGLE_FAILED -> {
            val base = stringResource(R.string.sign_in_google_failed)
            error.message?.takeIf { it.isNotBlank() }?.let { "$base ($it)" } ?: base
        }
        SignInProblem.SESSION_ENDED -> stringResource(R.string.sign_in_session_ended)
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = ext.dangerContainer,
        contentColor = ext.onDangerContainer,
        border = BorderStroke(ext.borderWidth, ext.danger)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_status_danger),
                contentDescription = null,
                tint = ext.danger,
                modifier = Modifier.size(18.dp)
            )
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Heading(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() }
    )
}
