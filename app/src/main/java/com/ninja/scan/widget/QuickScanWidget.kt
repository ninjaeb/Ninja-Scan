package com.ninja.scan.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.ninja.scan.MainActivity
import com.ninja.scan.R
import com.ninja.scan.util.QuickAction

/**
 * Home-screen widget with three buttons: scan a document, a business card or a
 * QR code. It shows no scan data (so nothing sensitive sits on the home
 * screen) and never refreshes; each button just opens the app straight into
 * the matching scanner.
 */
class QuickScanWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_scan)
            views.setOnClickPendingIntent(R.id.widget_scan_document, launch(context, QuickAction.ScanDocument))
            views.setOnClickPendingIntent(R.id.widget_scan_card, launch(context, QuickAction.ScanCard))
            views.setOnClickPendingIntent(R.id.widget_scan_qr, launch(context, QuickAction.ScanQr))
            manager.updateAppWidget(id, views)
        }
    }

    private fun launch(context: Context, quick: QuickAction): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = quick.action
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context, quick.ordinal, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
