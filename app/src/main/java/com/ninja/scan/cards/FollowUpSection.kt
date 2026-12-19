package com.ninja.scan.cards

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ninja.scan.R
import com.ninja.scan.util.FollowUpDates
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * "Remind me to follow up" controls for the card editor: a few quick choices,
 * a date picker, and a note when notifications are blocked. The reminder is
 * only stored on the card here; it is armed when the card is saved.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FollowUpSection(
    followUpAt: Long?,
    onChange: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    var notificationsBlocked by remember { mutableStateOf(!CardReminders.canNotify(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notificationsBlocked = !granted }

    fun choose(millis: Long) {
        onChange(millis)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !CardReminders.canNotify(context)) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Notifications,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                "  " + stringResource(R.string.follow_up_label),
                style = MaterialTheme.typography.titleSmall,
            )
        }
        val now = System.currentTimeMillis()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(
                onClick = { choose(FollowUpDates.inDays(1, now)) },
                label = { Text(stringResource(R.string.follow_up_tomorrow)) },
            )
            AssistChip(
                onClick = { choose(FollowUpDates.inDays(3, now)) },
                label = { Text(stringResource(R.string.follow_up_3_days)) },
            )
            AssistChip(
                onClick = { choose(FollowUpDates.inDays(7, now)) },
                label = { Text(stringResource(R.string.follow_up_1_week)) },
            )
            AssistChip(
                onClick = { picking = true },
                label = { Text(stringResource(R.string.follow_up_pick_date)) },
            )
        }
        if (followUpAt == null) {
            Text(
                stringResource(R.string.follow_up_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(
                        R.string.follow_up_on,
                        FollowUpDates.toLocalDate(followUpAt)
                            .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = { onChange(null) }) { Text(stringResource(R.string.follow_up_clear)) }
            }
        }
        if (followUpAt != null && notificationsBlocked) {
            Text(
                stringResource(R.string.follow_up_notifications_off),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }

    if (picking) {
        val todayUtc = FollowUpDates.toPickerUtcMillis(System.currentTimeMillis())
        val state = rememberDatePickerState(
            initialSelectedDateMillis = followUpAt?.let(FollowUpDates::toPickerUtcMillis) ?: todayUtc,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= todayUtc
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    picking = false
                    state.selectedDateMillis?.let { choose(FollowUpDates.fromPickerUtcMillis(it)) }
                }) { Text(stringResource(R.string.done)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) }
            },
        ) { DatePicker(state = state) }
    }
}
