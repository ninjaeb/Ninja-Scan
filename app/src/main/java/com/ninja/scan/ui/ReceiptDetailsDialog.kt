package com.ninja.scan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import com.ninja.scan.R
import com.ninja.scan.util.ParsedReceipt
import com.ninja.scan.util.ReceiptParser

/**
 * Shows the receipt fields read from the scan so the user can correct them
 * before they go into a spreadsheet. Amounts and the date are validated, and
 * Save is disabled while either is malformed.
 */
@Composable
fun ReceiptDetailsDialog(
    initial: ParsedReceipt,
    onDismiss: () -> Unit,
    onSave: (ParsedReceipt) -> Unit,
) {
    var merchant by remember { mutableStateOf(initial.merchant.orEmpty()) }
    var date by remember { mutableStateOf(ReceiptParser.formatDate(initial.dateMillis)) }
    var currency by remember { mutableStateOf(initial.currency.orEmpty()) }
    var total by remember { mutableStateOf(initial.totalCents?.let(ReceiptParser::formatCents).orEmpty()) }
    var tax by remember { mutableStateOf(initial.taxCents?.let(ReceiptParser::formatCents).orEmpty()) }

    val dateMillis = if (date.isBlank()) null else ReceiptParser.parseIsoDate(date)
    val totalCents = if (total.isBlank()) null else ReceiptParser.parseAmountToCents(total)
    val taxCents = if (tax.isBlank()) null else ReceiptParser.parseAmountToCents(tax)
    val dateBad = date.isNotBlank() && dateMillis == null
    val totalBad = total.isNotBlank() && totalCents == null
    val taxBad = tax.isNotBlank() && taxCents == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.receipt_details)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    stringResource(R.string.receipt_hint),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = merchant, onValueChange = { merchant = it.take(80) },
                    label = { Text(stringResource(R.string.receipt_merchant)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = date, onValueChange = { date = it.take(10) },
                        label = { Text(stringResource(R.string.receipt_date)) },
                        isError = dateBad, singleLine = true, modifier = Modifier.weight(2f),
                    )
                    OutlinedTextField(
                        value = currency, onValueChange = { currency = it.take(3).uppercase() },
                        label = { Text(stringResource(R.string.receipt_currency)) },
                        singleLine = true, modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = total, onValueChange = { total = it.take(14) },
                        label = { Text(stringResource(R.string.receipt_total)) },
                        isError = totalBad, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = tax, onValueChange = { tax = it.take(14) },
                        label = { Text(stringResource(R.string.receipt_tax)) },
                        isError = taxBad, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !dateBad && !totalBad && !taxBad,
                onClick = {
                    onSave(
                        ParsedReceipt(
                            merchant = merchant,
                            dateMillis = dateMillis,
                            totalCents = totalCents,
                            taxCents = taxCents,
                            currency = currency,
                        )
                    )
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
