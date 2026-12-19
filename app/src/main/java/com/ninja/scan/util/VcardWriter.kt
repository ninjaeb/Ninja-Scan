package com.ninja.scan.util

/**
 * Builds a vCard 3.0 (.vcf) file from business-card fields. vCard is the
 * format phone Contacts, Google Contacts, Outlook, HubSpot, Salesforce and
 * most other CRMs accept for import, so one export covers all of them.
 *
 * Pure JVM, unit-testable. Output uses CRLF line endings and folds lines
 * longer than 75 octets, as RFC 2425/2426 require.
 */
object VcardWriter {

    /** The fields of one contact; kept separate from the Room entity so this stays pure JVM. */
    data class Contact(
        val name: String,
        val company: String = "",
        val jobTitle: String = "",
        val phone: String = "",
        val email: String = "",
        val website: String = "",
        val address: String = "",
        val notes: String = "",
        val tags: List<String> = emptyList(),
    )

    private const val CRLF = "\r\n"
    private const val MAX_LINE_OCTETS = 75

    /** Cards with no usable name, company, email or phone are skipped. */
    fun build(contacts: List<Contact>): String = buildString {
        for (contact in contacts) {
            val display = displayName(contact) ?: continue
            addLine("BEGIN:VCARD")
            addLine("VERSION:3.0")
            addLine("FN:${escape(display)}")
            addLine("N:${structuredName(contact, display)}")
            if (contact.company.isNotBlank()) addLine("ORG:${escape(contact.company.trim())}")
            if (contact.jobTitle.isNotBlank()) addLine("TITLE:${escape(contact.jobTitle.trim())}")
            if (contact.phone.isNotBlank()) addLine("TEL;TYPE=WORK,VOICE:${escape(contact.phone.trim())}")
            if (contact.email.isNotBlank()) addLine("EMAIL;TYPE=INTERNET,WORK:${escape(contact.email.trim())}")
            if (contact.website.isNotBlank()) addLine("URL:${escape(contact.website.trim())}")
            if (contact.address.isNotBlank()) {
                // ADR is structured: PO box;extended;street;city;region;postcode;country.
                // The card's address is free text, so it goes in the street slot.
                addLine("ADR;TYPE=WORK:;;${escape(contact.address.trim())};;;;")
            }
            if (contact.notes.isNotBlank()) addLine("NOTE:${escape(contact.notes.trim())}")
            val tags = contact.tags.map { it.trim() }.filter { it.isNotEmpty() }
            if (tags.isNotEmpty()) addLine("CATEGORIES:${tags.joinToString(",") { escape(it) }}")
            addLine("END:VCARD")
        }
    }

    private fun StringBuilder.addLine(line: String) {
        append(fold(line)).append(CRLF)
    }

    private fun displayName(contact: Contact): String? =
        listOf(contact.name, contact.company, contact.email, contact.phone)
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }

    /**
     * "Family;Given;;;" — a two-or-more word Latin name is split on its last
     * space; anything else (single word, or a name written without spaces
     * such as Chinese) goes whole into the family slot. FN always carries the
     * exact text, which importers prefer for display.
     */
    private fun structuredName(contact: Contact, display: String): String {
        val name = contact.name.trim()
        if (name.isEmpty()) return "${escape(display)};;;;"
        val lastSpace = name.lastIndexOf(' ')
        if (lastSpace <= 0) return "${escape(name)};;;;"
        val given = name.substring(0, lastSpace).trim()
        val family = name.substring(lastSpace + 1).trim()
        return "${escape(family)};${escape(given)};;;"
    }

    /** Escapes backslash, comma, semicolon and line breaks per RFC 2426 text values. */
    internal fun escape(value: String): String = buildString {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                ',' -> append("\\,")
                ';' -> append("\\;")
                '\n' -> append("\\n")
                '\r' -> Unit
                else -> append(ch)
            }
        }
    }

    /**
     * Folds a logical line so no physical line exceeds [MAX_LINE_OCTETS]
     * UTF-8 octets; continuation lines start with one space. Never splits
     * inside a multi-byte character.
     */
    internal fun fold(line: String): String {
        if (line.toByteArray(Charsets.UTF_8).size <= MAX_LINE_OCTETS) return line
        val out = StringBuilder()
        var octets = 0
        var limit = MAX_LINE_OCTETS
        var i = 0
        while (i < line.length) {
            val cp = line.codePointAt(i)
            val chars = Character.charCount(cp)
            val size = String(Character.toChars(cp)).toByteArray(Charsets.UTF_8).size
            if (octets + size > limit) {
                out.append(CRLF).append(' ')
                octets = 1 // the leading space counts toward the next line's limit
                limit = MAX_LINE_OCTETS
            }
            out.appendCodePoint(cp)
            octets += size
            i += chars
        }
        return out.toString()
    }
}
