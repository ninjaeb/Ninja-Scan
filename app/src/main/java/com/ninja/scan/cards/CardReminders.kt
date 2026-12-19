package com.ninja.scan.cards

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.ninja.scan.R
import com.ninja.scan.data.BusinessCard
import com.ninja.scan.data.ScanDatabase
import com.ninja.scan.ui.theme.LocalePrefs
import com.ninja.scan.util.FollowUpDates
import java.util.concurrent.TimeUnit

/**
 * "Follow up with this person" reminders for business cards. One WorkManager
 * job per card, replaced whenever the date changes and cancelled when the date
 * is cleared or the card is deleted. WorkManager survives reboots.
 */
object CardReminders {

    private const val CHANNEL_ID = "card_follow_up"
    private const val KEY_CARD_ID = "card_id"

    private fun workName(cardId: Long) = "card_follow_up_$cardId"

    /** Arms (or re-arms) the reminder for [card], or cancels it when none is set. */
    fun sync(context: Context, card: BusinessCard) {
        val at = card.followUpAt
        if (card.id == 0L) return
        if (at == null) {
            cancel(context, card.id)
            return
        }
        val request = OneTimeWorkRequestBuilder<CardReminderWorker>()
            .setInitialDelay(FollowUpDates.delayMillis(at, System.currentTimeMillis()), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_CARD_ID to card.id))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(workName(card.id), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context, cardId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(cardId))
    }

    /** True when a notification can actually be shown (always true before Android 13). */
    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    internal fun cardIdOf(worker: CardReminderWorker): Long =
        worker.inputData.getLong(KEY_CARD_ID, 0L)

    internal fun notify(context: Context, card: BusinessCard) {
        if (!canNotify(context)) return
        val localized = LocalePrefs.wrap(context)
        val manager = NotificationManagerCompat.from(localized)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    localized.getString(R.string.follow_up_channel),
                    NotificationManager.IMPORTANCE_DEFAULT,
                )
            )
        }
        val who = card.name.ifBlank { card.company }.ifBlank { card.email }.ifBlank { card.phone }
        val detail = listOf(card.company.takeIf { card.name.isNotBlank() }, card.metAt.takeIf { it.isNotBlank() }
            ?.let { localized.getString(R.string.follow_up_met_at, it) })
            .filterNotNull().filter { it.isNotBlank() }.joinToString(" · ")
        val open = PendingIntent.getActivity(
            localized, card.id.toInt(), CardsActivity.intent(localized),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(localized, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(localized.getString(R.string.follow_up_notification_title, who))
            .apply { if (detail.isNotEmpty()) setContentText(detail) }
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(card.id.toInt(), notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check above and now: nothing to show.
        }
    }
}

class CardReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = CardReminders.cardIdOf(this)
        val card = ScanDatabase.get(applicationContext).cardDao().getById(id) ?: return Result.success()
        // The date was cleared or moved later after this job was queued.
        val due = card.followUpAt ?: return Result.success()
        if (due > System.currentTimeMillis() + 60_000L) return Result.success()
        CardReminders.notify(applicationContext, card)
        return Result.success()
    }
}
