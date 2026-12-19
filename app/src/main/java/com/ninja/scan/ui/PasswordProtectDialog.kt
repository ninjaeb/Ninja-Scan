package com.ninja.scan.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.ninja.scan.R

private const val MIN_PASSWORD_LENGTH = 4
private const val MAX_PASSWORD_LENGTH = 32

/** True for printable ASCII only — the one character set every PDF reader agrees on. */
internal fun isPortablePdfPassword(password: String): Boolean =
    password.all { it.code in 0x20..0x7E }

/** Asks for a password (twice) before sharing an encrypted copy of the PDF. */
@Composable
fun PasswordProtectDialog(
    onDismiss: () -> Unit,
    onConfirm: (password: String) -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

    val error: Int? = when {
        password.isEmpty() && confirm.isEmpty() -> null
        password.length < MIN_PASSWORD_LENGTH -> R.string.password_too_short
        !isPortablePdfPassword(password) -> R.string.password_chars
        confirm.isNotEmpty() && confirm != password -> R.string.password_mismatch
        else -> null
    }
    val valid = password.length in MIN_PASSWORD_LENGTH..MAX_PASSWORD_LENGTH &&
        isPortablePdfPassword(password) && confirm == password

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.protect_pdf)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.protect_pdf_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { if (it.length <= MAX_PASSWORD_LENGTH) password = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.padding(top = 12.dp),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { if (it.length <= MAX_PASSWORD_LENGTH) confirm = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.confirm_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (error != null) {
                    Text(
                        stringResource(error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onConfirm(password) }) {
                Text(stringResource(R.string.share))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
