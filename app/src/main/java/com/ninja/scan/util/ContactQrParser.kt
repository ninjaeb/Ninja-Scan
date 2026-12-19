package com.ninja.scan.util

import com.ninja.scan.data.BusinessCard

/**
 * Reads a contact out of the two QR formats people actually print on cards:
 * a vCard (`BEGIN:VCARD ... END:VCARD`) and the compact NTT DoCoMo
 * `MECARD:N:...;TEL:...;;` form. Pure JVM, unit-testable.
 *
 * Returns null when the text isn't one of those or holds nothing usable
 * (no name, company, email or phone), so the caller can treat it as plain text.
 */
object ContactQrParser {

    fun parse(raw: String): BusinessCard? {
        val text = raw.trim()
        return when {
            text.startsWith("BEGIN:VCARD", ignoreCase = true) -> parseVcard(text)
            text.startsWith("MECARD:", ignoreCase = true) -> parseMecard(text)
            else -> null
        }?.takeIf { it.name.isNotBlank() || it.company.isNotBlank() || it.email.isNotBlank() || it.phone.isNotBlank() }
    }

    private fun parseVcard(text: String): BusinessCard {
        // Unfold continuation lines (a line starting with a space or tab continues the previous).
        val lines = text.replace("\r\n", "\n").replace('\r', '\n')
            .split('\n')
            .fold(mutableListOf<String>()) { acc, line ->
                if ((line.startsWith(" ") || line.startsWith("\t")) && acc.isNotEmpty()) {
                    acc[acc.lastIndex] = acc.last() + line.substring(1)
                } else {
                    acc.add(line)
                }
                acc
            }

        var fn = ""
        var structured = ""
        var org = ""
        var title = ""
        var phone = ""
        var email = ""
        var url = ""
        var address = ""
        var note = ""
        for (line in lines) {
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val key = line.substring(0, colon).substringBefore(';').uppercase().substringAfterLast('.')
            val value = line.substring(colon + 1)
            when (key) {
                "FN" -> if (fn.isEmpty()) fn = unescape(value)
                "N" -> if (structured.isEmpty()) structured = structuredToName(value)
                "ORG" -> if (org.isEmpty()) org = splitEscaped(value, ';').firstOrNull().orEmpty()
                "TITLE" -> if (title.isEmpty()) title = unescape(value)
                "TEL" -> if (phone.isEmpty()) phone = unescape(value)
                "EMAIL" -> if (email.isEmpty()) email = unescape(value)
                "URL" -> if (url.isEmpty()) url = unescape(value)
                "ADR" -> if (address.isEmpty()) {
                    address = splitEscaped(value, ';').filter { it.isNotBlank() }.joinToString(", ")
                }
                "NOTE" -> if (note.isEmpty()) note = unescape(value)
            }
        }
        return BusinessCard(
            name = fn.ifEmpty { structured }.trim(),
            company = org.trim(),
            jobTitle = title.trim(),
            phone = phone.trim(),
            email = email.trim(),
            website = url.trim(),
            address = address.trim(),
            notes = note.trim(),
        )
    }

    /** "Tan;David;;;" is family;given, shown as "David Tan". */
    private fun structuredToName(value: String): String {
        val parts = splitEscaped(value, ';')
        val family = parts.getOrNull(0).orEmpty().trim()
        val given = parts.getOrNull(1).orEmpty().trim()
        return listOf(given, family).filter { it.isNotEmpty() }.joinToString(" ")
    }

    private fun parseMecard(text: String): BusinessCard {
        val fields = mutableMapOf<String, String>()
        for (part in splitEscaped(text.substring("MECARD:".length), ';')) {
            val colon = part.indexOf(':')
            if (colon > 0) {
                fields.putIfAbsent(part.substring(0, colon).uppercase(), part.substring(colon + 1))
            }
        }
        // MECARD writes the name as "Family,Given".
        val name = fields["N"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .let { parts -> if (parts.size == 2) "${parts[1]} ${parts[0]}" else parts.joinToString(" ") }
        return BusinessCard(
            name = name,
            company = fields["ORG"].orEmpty().trim(),
            jobTitle = fields["TITLE"].orEmpty().trim(),
            phone = fields["TEL"].orEmpty().trim(),
            email = fields["EMAIL"].orEmpty().trim(),
            website = fields["URL"].orEmpty().trim(),
            address = fields["ADR"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", "),
            notes = fields["NOTE"].orEmpty().trim(),
        )
    }

    /** Splits on [separator] but not on a backslash-escaped one; leaves other escapes decoded. */
    private fun splitEscaped(value: String, separator: Char): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                val next = value[i + 1]
                current.append(if (next == 'n' || next == 'N') '\n' else next)
                i += 2
                continue
            }
            if (ch == separator) {
                out.add(current.toString())
                current.clear()
            } else {
                current.append(ch)
            }
            i++
        }
        out.add(current.toString())
        return out
    }

    private fun unescape(value: String): String = splitEscaped(value, '\u0000').joinToString("")
}
