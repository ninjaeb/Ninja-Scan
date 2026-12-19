package com.ninja.scan.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.ninja.scan.R
import com.ninja.scan.util.TextTranslator
import com.ninja.scan.util.TextTranslator.Lang
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private sealed interface TranslateState {
    data object Idle : TranslateState
    data object Working : TranslateState
    data class Done(val text: String) : TranslateState
    data class Failed(val message: String) : TranslateState
}

@Composable
private fun Lang.label(): String = stringResource(
    when (this) {
        Lang.English -> R.string.language_option_en
        Lang.Malay -> R.string.language_option_ms
        Lang.Chinese -> R.string.language_option_zh
    }
)

/** Translates a scan's recognized text on the device between English, Malay and Chinese. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TranslateTextDialog(text: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var from by remember { mutableStateOf(Lang.English) }
    var to by remember { mutableStateOf(Lang.Malay) }
    var state by remember { mutableStateOf<TranslateState>(TranslateState.Idle) }

    // Pre-select the detected language as the source and a sensible target.
    LaunchedEffect(text) {
        val detected = runCatching { TextTranslator.detect(text) }.getOrNull() ?: return@LaunchedEffect
        from = detected
        if (to == detected) to = Lang.entries.first { it != detected }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.translate_text)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.translate_from), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Lang.entries.forEach { lang ->
                        FilterChip(
                            selected = from == lang,
                            onClick = { from = lang; if (to == lang) to = Lang.entries.first { it != lang } },
                            label = { Text(lang.label()) },
                        )
                    }
                }
                Text(stringResource(R.string.translate_to), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Lang.entries.filter { it != from }.forEach { lang ->
                        FilterChip(
                            selected = to == lang,
                            onClick = { to = lang },
                            label = { Text(lang.label()) },
                        )
                    }
                }
                Text(
                    stringResource(R.string.translate_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                when (val s = state) {
                    TranslateState.Idle -> {}
                    TranslateState.Working -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(Modifier.padding(4.dp))
                        Text(stringResource(R.string.translate_working))
                    }
                    is TranslateState.Done -> SelectionContainer {
                        Text(
                            s.text,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState()),
                        )
                    }
                    is TranslateState.Failed -> Text(
                        stringResource(R.string.translate_failed, s.message),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            val done = state as? TranslateState.Done
            if (done != null) {
                Row {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(done.text))
                        Toast.makeText(context, R.string.text_copied, Toast.LENGTH_SHORT).show()
                    }) { Text(stringResource(R.string.copy)) }
                    TextButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, done.text)
                        }
                        context.startActivity(Intent.createChooser(send, context.getString(R.string.share)))
                    }) { Text(stringResource(R.string.share)) }
                }
            } else {
                TextButton(
                    enabled = state !is TranslateState.Working && text.isNotBlank(),
                    onClick = {
                        state = TranslateState.Working
                        scope.launch {
                            state = try {
                                TranslateState.Done(TextTranslator.translate(text, from, to))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                TranslateState.Failed(e.message ?: "unknown error")
                            }
                        }
                    },
                ) { Text(stringResource(R.string.translate_action)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}
