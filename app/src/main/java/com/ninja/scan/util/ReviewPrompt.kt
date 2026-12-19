package com.ninja.scan.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.edit
import com.google.android.play.core.review.ReviewManagerFactory

/**
 * Asks for a Google Play review at a good moment, using Play's In-App Review
 * API (the rating sheet appears over the app; the user never leaves it).
 *
 * Play enforces its own quota and decides whether the sheet really shows, and
 * never tells the app whether the user rated — so this only decides *when to
 * ask*, conservatively, and never reacts to the outcome. Never wire
 * [maybeRequest] to a button: because Play may silently show nothing, a button
 * would look broken. Use [openStoreListing] for an explicit "Rate" action.
 */
object ReviewPrompt {
    private const val PREFS = "review_prompt_prefs"
    private const val KEY_HAPPY_MOMENTS = "happy_moments"
    private const val KEY_FIRST_SEEN = "first_seen_ms"
    private const val KEY_LAST_PROMPT = "last_prompt_ms"

    /** Successful saves needed before the user is considered happy enough to ask. */
    const val MIN_HAPPY_MOMENTS = 3
    const val MIN_DAYS_SINCE_FIRST_USE = 3L
    const val MIN_DAYS_BETWEEN_PROMPTS = 90L

    private const val DAY_MS = 24L * 60 * 60 * 1000

    /**
     * Pure decision, kept free of Android types so it is unit-testable.
     * [firstSeenMs] / [lastPromptMs] are 0 when never recorded.
     */
    fun shouldPrompt(happyMoments: Int, firstSeenMs: Long, lastPromptMs: Long, nowMs: Long): Boolean {
        if (happyMoments < MIN_HAPPY_MOMENTS) return false
        if (firstSeenMs == 0L || nowMs - firstSeenMs < MIN_DAYS_SINCE_FIRST_USE * DAY_MS) return false
        if (lastPromptMs != 0L && nowMs - lastPromptMs < MIN_DAYS_BETWEEN_PROMPTS * DAY_MS) return false
        return true
    }

    /** Call after something the user will have liked, e.g. a document was scanned and saved. */
    fun recordHappyMoment(context: Context) {
        val prefs = prefs(context)
        prefs.edit {
            putInt(KEY_HAPPY_MOMENTS, prefs.getInt(KEY_HAPPY_MOMENTS, 0) + 1)
            if (prefs.getLong(KEY_FIRST_SEEN, 0L) == 0L) {
                putLong(KEY_FIRST_SEEN, System.currentTimeMillis())
            }
        }
    }

    /** Requests the in-app review sheet if the user qualifies. Safe to call often; failures are swallowed. */
    fun maybeRequest(activity: Activity) {
        val prefs = prefs(activity)
        val now = System.currentTimeMillis()
        if (!shouldPrompt(
                happyMoments = prefs.getInt(KEY_HAPPY_MOMENTS, 0),
                firstSeenMs = prefs.getLong(KEY_FIRST_SEEN, 0L),
                lastPromptMs = prefs.getLong(KEY_LAST_PROMPT, 0L),
                nowMs = now,
            )
        ) return

        val manager = ReviewManagerFactory.create(activity)
        manager.requestReviewFlow().addOnCompleteListener { request ->
            if (!request.isSuccessful || activity.isFinishing || activity.isDestroyed) return@addOnCompleteListener
            // Stamped when the flow is launched, not when it finishes: Play
            // gives no signal for whether the sheet was shown, and a flow that
            // never completes must not make us ask again on the next save.
            prefs.edit { putLong(KEY_LAST_PROMPT, now) }
            manager.launchReviewFlow(activity, request.result)
        }
    }

    /**
     * Opens Ninja Scan's Play Store page (Play Store app first, browser as a
     * fallback) — the explicit "Rate this app" path, which always does something.
     */
    fun openStoreListing(context: Context) {
        val id = context.packageName
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id"))
        try {
            context.startActivity(market)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id"))
            )
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
