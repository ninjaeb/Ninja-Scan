package com.ninja.scan.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ninja.scan.R
import com.ninja.scan.util.CompressionPlanner

/**
 * Lets the user pick a size limit (a preset or a custom value) and share a PDF
 * shrunk to fit under it — for portals and forms that reject large uploads.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ReduceSizeDialog(
    currentBytes: Long,
    onDismiss: () -> Unit,
    onConfirm: (targetBytes: Long) -> Unit,
) {
    val context = LocalContext.current
    var preset by remember { mutableStateOf<Long?>(CompressionPlanner.presetsBytes[1]) }
    var custom by remember { mutableStateOf("") }
    val customBytes = if (preset == null) CompressionPlanner.parseTargetBytes(custom) else null
    val target = preset ?: customBytes

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reduce_size)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(
                        R.string.reduce_size_current,
                        Formatter.formatShortFileSize(context, currentBytes),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CompressionPlanner.presetsBytes.forEach { bytes ->
                        FilterChip(
                            selected = preset == bytes,
                            onClick = { preset = bytes },
                            label = { Text(Formatter.formatShortFileSize(context, bytes)) },
                        )
                    }
                    FilterChip(
                        selected = preset == null,
                        onClick = { preset = null },
                        label = { Text(stringResource(R.string.reduce_size_custom)) },
                    )
                }
                if (preset == null) {
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { custom = it.take(10) },
                        singleLine = true,
                        label = { Text(stringResource(R.string.reduce_size_custom_hint)) },
                        isError = custom.isNotBlank() && customBytes == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Text(
                    stringResource(R.string.reduce_size_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = target != null, onClick = { target?.let(onConfirm) }) {
                Text(stringResource(R.string.reduce_size_share))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
