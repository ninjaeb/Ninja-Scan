package com.ninja.scan.util

/**
 * The one-tap scans that launcher shortcuts and the home-screen widget start.
 * Each is delivered to MainActivity as an intent action. Pure JVM so the
 * mapping is unit-testable.
 */
enum class QuickAction(val action: String) {
    ScanDocument("com.ninja.scan.action.SCAN_DOCUMENT"),
    ScanCard("com.ninja.scan.action.SCAN_CARD"),
    ScanQr("com.ninja.scan.action.SCAN_QR");

    companion object {
        /** The quick action an intent action string asks for, or null for an ordinary launch. */
        fun fromAction(action: String?): QuickAction? = entries.firstOrNull { it.action == action }
    }
}
