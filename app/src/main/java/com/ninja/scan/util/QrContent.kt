package com.ninja.scan.util

/**
 * What a scanned QR code / barcode contains, so the UI can offer the right
 * action (open the link, compose an email, dial the number, show the Wi-Fi
 * password) instead of just dumping raw text. Pure JVM, unit-testable.
 */
sealed interface QrContent {
    val raw: String

    data class Url(override val raw: String, val url: String) : QrContent
    data class Email(override val raw: String, val address: String) : QrContent
    data class Phone(override val raw: String, val number: String) : QrContent
    data class Wifi(
        override val raw: String,
        val ssid: String,
        val password: String,
        val security: String,
    ) : QrContent
    /** A contact (vCard or MECARD) that can be saved as a business card. */
    data class Contact(override val raw: String, val card: com.ninja.scan.data.BusinessCard) : QrContent
    data class Text(override val raw: String) : QrContent

    companion object {

        private val webUrl = Regex("^(https?://|www\\.)\\S+$", RegexOption.IGNORE_CASE)
        private val emailAddress = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
        private val phoneNumber = Regex("^\\+?[0-9][0-9 ()\\-]{5,}$")

        fun classify(value: String): QrContent {
            val raw = value.trim()
            if (raw.isEmpty()) return Text(value)
            val lower = raw.lowercase()

            if (lower.startsWith("wifi:")) parseWifi(raw)?.let { return it }
            if (lower.startsWith("begin:vcard") || lower.startsWith("mecard:")) {
                ContactQrParser.parse(raw)?.let { return Contact(raw, it) }
            }
            if (lower.startsWith("mailto:")) {
                val address = raw.substring("mailto:".length).substringBefore('?').trim()
                if (address.isNotEmpty()) return Email(raw, address)
            }
            if (lower.startsWith("tel:")) {
                val number = raw.substring("tel:".length).trim()
                if (number.isNotEmpty()) return Phone(raw, number)
            }
            if (webUrl.matches(raw)) {
                val url = if (lower.startsWith("www.")) "https://$raw" else raw
                return Url(raw, url)
            }
            if (emailAddress.matches(raw)) return Email(raw, raw)
            if (phoneNumber.matches(raw)) return Phone(raw, raw)
            return Text(raw)
        }

        /**
         * Parses the de-facto Wi-Fi QR format `WIFI:T:WPA;S:name;P:pass;H:false;;`.
         * Values may escape `\ ; , : "` with a backslash.
         */
        internal fun parseWifi(raw: String): Wifi? {
            val body = raw.substring("WIFI:".length)
            val fields = mutableMapOf<String, String>()
            val current = StringBuilder()
            val parts = mutableListOf<String>()
            var i = 0
            while (i < body.length) {
                val ch = body[i]
                if (ch == '\\' && i + 1 < body.length) {
                    current.append(body[i + 1])
                    i += 2
                    continue
                }
                if (ch == ';') {
                    parts.add(current.toString())
                    current.clear()
                } else {
                    current.append(ch)
                }
                i++
            }
            if (current.isNotEmpty()) parts.add(current.toString())
            for (part in parts) {
                val colon = part.indexOf(':')
                if (colon > 0) fields[part.substring(0, colon).uppercase()] = part.substring(colon + 1)
            }
            val ssid = fields["S"] ?: return null
            if (ssid.isEmpty()) return null
            return Wifi(
                raw = raw,
                ssid = ssid,
                password = fields["P"].orEmpty(),
                security = fields["T"].orEmpty().ifEmpty { "nopass" },
            )
        }
    }
}
