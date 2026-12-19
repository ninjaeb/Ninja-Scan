package com.ninja.scan.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.ninja.scan.R
import com.ninja.scan.data.BusinessCard
import com.ninja.scan.util.QrContent

/** Shows what a scanned QR code / barcode contains, with the matching one-tap action. */
@Composable
fun QrResultDialog(
    content: QrContent,
    onDismiss: () -> Unit,
    /** Saves a scanned contact as a business card; null hides the button. */
    onSaveContact: ((BusinessCard) -> Unit)? = null,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    fun copy(text: String) {
        clipboard.setText(AnnotatedString(text))
        Toast.makeText(context, R.string.text_copied, Toast.LENGTH_SHORT).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.qr_result_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                SelectionContainer {
                    when (content) {
                        is QrContent.Wifi -> Column {
                            Text(stringResource(R.string.qr_wifi_name, content.ssid))
                            Text(
                                if (content.password.isEmpty()) {
                                    stringResource(R.string.qr_wifi_open)
                                } else {
                                    stringResource(R.string.qr_wifi_password, content.password)
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        is QrContent.Contact -> Column {
                            val card = content.card
                            Text(
                                card.name.ifBlank { card.company },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            listOf(card.jobTitle, card.company.takeIf { card.name.isNotBlank() }, card.phone, card.email, card.website)
                                .filterNotNull().filter { it.isNotBlank() }
                                .forEach {
                                    Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                        }
                        else -> Text(content.raw, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Column {
                when (content) {
                    is QrContent.Url -> TextButton(onClick = {
                        launch(context, Intent(Intent.ACTION_VIEW, Uri.parse(content.url)))
                        onDismiss()
                    }) { Text(stringResource(R.string.qr_open_link)) }
                    is QrContent.Email -> TextButton(onClick = {
                        launch(context, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${content.address}")))
                        onDismiss()
                    }) { Text(stringResource(R.string.qr_send_email)) }
                    is QrContent.Phone -> TextButton(onClick = {
                        launch(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:${content.number}")))
                        onDismiss()
                    }) { Text(stringResource(R.string.qr_call)) }
                    is QrContent.Wifi -> if (content.password.isNotEmpty()) {
                        TextButton(onClick = { copy(content.password) }) {
                            Text(stringResource(R.string.qr_copy_password))
                        }
                    }
                    is QrContent.Contact -> if (onSaveContact != null) {
                        TextButton(onClick = {
                            onSaveContact(content.card)
                            onDismiss()
                        }) { Text(stringResource(R.string.qr_save_contact)) }
                    }
                    is QrContent.Text -> Unit
                }
                if (content !is QrContent.Wifi) {
                    TextButton(onClick = { copy(content.raw) }) { Text(stringResource(R.string.copy)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
            }
        },
    )
}

private fun launch(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.qr_no_app, Toast.LENGTH_SHORT).show()
    }
}
