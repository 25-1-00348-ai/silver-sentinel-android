package com.dasaka.sentri.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dasaka.sentri.R
import com.dasaka.sentri.data.IdTokenSource
import com.dasaka.sentri.data.Profile
import com.dasaka.sentri.ui.theme.AppLocale
import com.dasaka.sentri.ui.theme.ThemeMode

/** Sign in, the privacy notice, language and theme settings, sign out and account deletion. */
@Composable
fun AccountScreen(
    state: Account,
    actions: AccountActions,
    source: IdTokenSource,
    locale: AppLocale? = null,
    onChooseLocale: ((AppLocale) -> Unit)? = null,
    themeMode: ThemeMode? = null,
    onChooseTheme: ((ThemeMode) -> Unit)? = null,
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
        when (state) {
            Account.Checking -> Working(R.string.account_checking)
            Account.SigningIn -> Working(R.string.account_signing_in)
            is Account.SignedOut -> SignedOut(
                state = state,
                onSignIn = { actions.signIn(source) },
                onDemoSignIn = onDemoSignIn
            )
            is Account.SignedIn -> SignedIn(state, actions, source)
        }
        if (locale != null && onChooseLocale != null) {
            LanguageCard(locale, onChooseLocale)
        }
        if (themeMode != null && onChooseTheme != null) {
            ThemeCard(themeMode, onChooseTheme)
        }
        LegalCard()
    }
}

@Composable
private fun LegalCard() {
    val uri = LocalUriHandler.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.legal_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            listOf(
                R.string.legal_privacy to PRIVACY_URL,
                R.string.legal_terms to TERMS_URL,
                R.string.legal_cookies to COOKIES_URL,
                R.string.legal_data_deletion to DATA_DELETION_URL
            ).forEach { (label, url) ->
                TextButton(
                    onClick = { runCatching { uri.openUri(url) } },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(label), modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageCard(selected: AppLocale, onChoose: (AppLocale) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.language_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                stringResource(R.string.language_note),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    AppLocale.EN to R.string.language_en,
                    AppLocale.FIL to R.string.language_fil,
                    AppLocale.CEB to R.string.language_ceb
                ).forEach { (option, label) ->
                    FilterChip(
                        selected = selected == option,
                        onClick = { onChoose(option) },
                        label = { Text(stringResource(label)) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeCard(selected: ThemeMode, onChoose: (ThemeMode) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.theme_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                stringResource(R.string.theme_note),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    ThemeMode.SYSTEM to R.string.theme_system,
                    ThemeMode.LIGHT to R.string.theme_light,
                    ThemeMode.DARK to R.string.theme_dark
                ).forEach { (option, label) ->
                    FilterChip(
                        selected = selected == option,
                        onClick = { onChoose(option) },
                        label = { Text(stringResource(label)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun Working(label: Int) {
    val text = stringResource(label)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(Modifier.semantics { contentDescription = text })
        Text(text)
    }
}

@Composable
private fun SignedOut(
    state: Account.SignedOut,
    onSignIn: () -> Unit,
    onDemoSignIn: (() -> Unit)?
) {
    Heading(R.string.account_signed_out_title)
    Text(stringResource(R.string.account_signed_out_body))
    state.error?.let { ErrorText(it) }
    Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.account_sign_in))
    }
    if (onDemoSignIn != null) {
        OutlinedButton(onClick = onDemoSignIn, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.account_demo_sign_in))
        }
        Text(
            stringResource(R.string.account_demo_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SignedIn(state: Account.SignedIn, actions: AccountActions, source: IdTokenSource) {
    val profile = state.profile
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Heading(R.string.account_title)
    Text(
        profile.displayName?.let { stringResource(R.string.account_hello, it) }
            ?: stringResource(R.string.account_hello_unnamed),
        style = MaterialTheme.typography.titleMedium
    )
    when {
        profile.suspended -> Suspended(profile)
        profile.deletionRequested -> Notice(R.string.account_deletion_pending)
        profile.needsNotice() -> PrivacyNotice(state.busy) { actions.acceptNotice(source) }
        else -> Text(stringResource(R.string.consent_accepted))
    }
    state.error?.let { ErrorText(it) }
    OutlinedButton(
        onClick = { actions.signOut(source) },
        modifier = Modifier.fillMaxWidth()
    ) { Text(stringResource(R.string.account_sign_out)) }
    if (!profile.deletionRequested) {
        TextButton(
            onClick = { confirmDelete = true },
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.account_delete)) }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    actions.deleteAccount(source)
                }) { Text(stringResource(R.string.delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.delete_cancel))
                }
            }
        )
    }
}

@Composable
private fun Suspended(profile: Profile) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.account_suspended),
                style = MaterialTheme.typography.titleMedium
            )
            profile.suspensionReason?.let {
                Text(stringResource(R.string.account_suspended_reason, it))
            }
            profile.appealEmail?.let { Text(stringResource(R.string.account_appeal, it)) }
        }
    }
}

@Composable
private fun Notice(message: Int) {
    Card(Modifier.fillMaxWidth()) {
        Text(stringResource(message), modifier = Modifier.padding(16.dp))
    }
}

@Composable
private fun PrivacyNotice(busy: Boolean, onAccept: () -> Unit) {
    val uri = LocalUriHandler.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.consent_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            Text(stringResource(R.string.consent_body))
            TextButton(onClick = { runCatching { uri.openUri(PRIVACY_URL) } }) {
                Text(stringResource(R.string.consent_read))
            }
            Button(
                onClick = onAccept,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.consent_accept)) }
        }
    }
}

@Composable
private fun ErrorText(error: SignInError) {
    val message = when (error.problem) {
        SignInProblem.OFFLINE -> stringResource(R.string.error_offline)
        SignInProblem.BAD_REPLY -> stringResource(R.string.error_bad_reply)
        SignInProblem.CONFLICT -> stringResource(R.string.sign_in_err_conflict)
        SignInProblem.UNAVAILABLE -> stringResource(R.string.report_err_unavailable)
        SignInProblem.SERVER -> error.message ?: stringResource(R.string.error_bad_reply)
        SignInProblem.NOT_CONFIGURED -> stringResource(R.string.sign_in_not_configured)
        SignInProblem.NO_GOOGLE_ACCOUNT -> stringResource(R.string.sign_in_no_account)
        SignInProblem.GOOGLE_FAILED -> stringResource(R.string.sign_in_google_failed)
        SignInProblem.SESSION_ENDED -> stringResource(R.string.sign_in_session_ended)
    }
    Text(message, color = MaterialTheme.colorScheme.error)
}

@Composable
private fun Heading(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() }
    )
}
