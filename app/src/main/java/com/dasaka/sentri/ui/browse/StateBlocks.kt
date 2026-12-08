package com.dasaka.sentri.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dasaka.sentri.R

// The loading, failed and empty states shared by every list.

@Composable
fun LoadingBlock() {
    val label = stringResource(R.string.loading)
    Block { CircularProgressIndicator(Modifier.semantics { contentDescription = label }) }
}

@Composable
fun FailedBlock(failure: Loadable.Failed, onRetry: () -> Unit) {
    val fallback = if (failure.badReply) R.string.error_bad_reply else R.string.error_offline
    MessageBlock(
        failure.message ?: stringResource(fallback),
        stringResource(R.string.retry),
        onRetry
    )
}

@Composable
fun MessageBlock(message: String, action: String, onAction: () -> Unit) {
    Block {
        Text(message, textAlign = TextAlign.Center)
        Button(onClick = onAction) { Text(action) }
    }
}

@Composable
private fun Block(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        content()
    }
}
