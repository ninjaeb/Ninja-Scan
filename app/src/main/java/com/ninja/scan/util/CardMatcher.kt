package com.ninja.scan.util

import com.ninja.scan.data.BusinessCard

/**
 * Finds a saved card that is probably the same person as a new one, so
 * scanning someone twice (or scanning their vCard QR after their paper card)
 * doesn't leave two entries. Pure JVM, unit-testable.
 *
 * A match needs a *strong* signal: the same email, the same phone number, or
 * the same name at the same company. A name alone is not enough: two people
 * called "David Tan" at different firms are different contacts.
 */
object CardMatcher {

    /** Fewest digits that count as a phone number worth comparing. */
    private const val MIN_PHONE_DIGITS = 7

    /** Compared from the end, so "+60 12-345 6789" matches "012-345 6789". */
    private const val PHONE_TAIL_DIGITS = 9

    fun findDuplicate(candidate: BusinessCard, existing: List<BusinessCard>): BusinessCard? =
        existing.firstOrNull { it.id != candidate.id && isSamePerson(candidate, it) }

    fun isSamePerson(a: BusinessCard, b: BusinessCard): Boolean {
        val emailA = normalizeEmail(a.email)
        if (emailA.isNotEmpty() && emailA == normalizeEmail(b.email)) return true

        val phoneA = phoneKey(a.phone)
        if (phoneA != null && phoneA == phoneKey(b.phone)) return true

        val nameA = normalizeText(a.name)
        val companyA = normalizeText(a.company)
        return nameA.isNotEmpty() && companyA.isNotEmpty() &&
            nameA == normalizeText(b.name) && companyA == normalizeText(b.company)
    }

    /**
     * Fills [existing] from [incoming]: any field the new scan has replaces
     * the old one, and a field the scan left blank keeps what was saved.
     * The photo, id and creation date stay with the saved card unless it had
     * no photo.
     */
    fun merge(existing: BusinessCard, incoming: BusinessCard): BusinessCard {
        fun pick(new: String, old: String) = new.trim().ifEmpty { old }
        return existing.copy(
            name = pick(incoming.name, existing.name),
            company = pick(incoming.company, existing.company),
            jobTitle = pick(incoming.jobTitle, existing.jobTitle),
            phone = pick(incoming.phone, existing.phone),
            email = pick(incoming.email, existing.email),
            website = pick(incoming.website, existing.website),
            address = pick(incoming.address, existing.address),
            notes = pick(incoming.notes, existing.notes),
            metAt = pick(incoming.metAt, existing.metAt),
            followUpAt = incoming.followUpAt ?: existing.followUpAt,
            thumbnailPath = existing.thumbnailPath ?: incoming.thumbnailPath,
        )
    }

    private fun normalizeEmail(value: String) = value.trim().lowercase()

    private fun normalizeText(value: String) =
        value.trim().lowercase().replace(Regex("\\s+"), " ")

    /** The last digits of a phone number, or null when there are too few to trust. */
    private fun phoneKey(value: String): String? {
        val digits = value.filter { it.isDigit() }
        if (digits.length < MIN_PHONE_DIGITS) return null
        return digits.takeLast(PHONE_TAIL_DIGITS)
    }
}
