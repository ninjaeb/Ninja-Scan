package com.ninja.scan.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.ninja.scan.R

/**
 * Shows the text recognized on a scan (the same OCR text that powers search)
 * and lets the user copy it, or share it as a .txt or Word file.
 */
@Composable
fun RecognizedTextDialog(
    text: String,
    onDismiss: () -> Unit,
    onShareTxt: () -> Unit,
    onShareDocx: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val trimmed = text.trim()
    var translating by remember { mutableStateOf(false) }
    if (translating) {
        TranslateTextDialog(text = trimmed, onDismiss = { translating = false })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.recognized_text)) },
        text = {
            if (trimmed.isEmpty()) {
                Text(
                    stringResource(R.string.recognized_text_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    // Selectable so a single paragraph can be copied too.
                    SelectionContainer {
                        Text(trimmed, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Column {
                if (trimmed.isNotEmpty()) {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(trimmed))
                        Toast.makeText(context, R.string.text_copied, Toast.LENGTH_SHORT).show()
                    }) { Text(stringResource(R.string.copy_text)) }
                    TextButton(onClick = onShareTxt) { Text(stringResource(R.string.share_as_txt)) }
                    TextButton(onClick = onShareDocx) { Text(stringResource(R.string.share_as_word)) }
                    TextButton(onClick = { translating = true }) { Text(stringResource(R.string.translate_text)) }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.padding(top = 0.dp)) {
                    Text(stringResource(R.string.close))
                }
            }
        },
    )
}
