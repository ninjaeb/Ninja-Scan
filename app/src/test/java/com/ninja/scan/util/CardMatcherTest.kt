package com.ninja.scan.util

import com.ninja.scan.data.BusinessCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CardMatcherTest {

    private fun card(
        id: Long = 0, name: String = "", company: String = "", phone: String = "", email: String = "",
    ) = BusinessCard(id = id, name = name, company = company, phone = phone, email = email)

    @Test fun sameEmailMatchesIgnoringCaseAndSpaces() {
        assertTrue(CardMatcher.isSamePerson(card(email = "Tan@Acme.com "), card(email = "tan@acme.com")))
    }

    @Test fun samePhoneMatchesAcrossFormatsAndCountryCodes() {
        assertTrue(CardMatcher.isSamePerson(card(phone = "+60 12-345 6789"), card(phone = "012 3456789")))
    }

    @Test fun shortNumbersAreNotTrusted() {
        assertFalse(CardMatcher.isSamePerson(card(phone = "123456"), card(phone = "123456")))
    }

    @Test fun nameAloneIsNotEnough() {
        assertFalse(CardMatcher.isSamePerson(card(name = "David Tan"), card(name = "David Tan")))
        assertFalse(
            CardMatcher.isSamePerson(
                card(name = "David Tan", company = "Acme"), card(name = "David Tan", company = "Globex"),
            )
        )
    }

    @Test fun nameAndCompanyMatch() {
        assertTrue(
            CardMatcher.isSamePerson(
                card(name = "David  Tan", company = "ACME Sdn Bhd"), card(name = "david tan", company = "Acme Sdn Bhd"),
            )
        )
    }

    @Test fun blankFieldsNeverMatch() {
        assertFalse(CardMatcher.isSamePerson(card(), card()))
        assertFalse(CardMatcher.isSamePerson(card(email = ""), card(email = "")))
    }

    @Test fun findDuplicateSkipsTheCardItself() {
        val saved = card(id = 5, email = "a@b.com")
        assertNull(CardMatcher.findDuplicate(saved, listOf(saved)))
        val other = card(id = 6, email = "a@b.com")
        assertSame(other, CardMatcher.findDuplicate(card(email = "a@b.com"), listOf(saved.copy(email = "x@y.com"), other)))
    }

    @Test fun mergeKeepsSavedValuesWhereTheScanIsBlank() {
        val saved = card(id = 9, name = "David Tan", company = "Acme", phone = "0123456789")
            .copy(notes = "Likes golf", thumbnailPath = "/old.jpg", createdAt = 100)
        val scan = card(name = "David Tan", email = "david@acme.com", phone = "0129999999")
            .copy(metAt = "MIECC expo", thumbnailPath = "/new.jpg", createdAt = 200)
        val merged = CardMatcher.merge(saved, scan)
        assertEquals(9L, merged.id)
        assertEquals("Acme", merged.company)
        assertEquals("david@acme.com", merged.email)
        assertEquals("0129999999", merged.phone)
        assertEquals("Likes golf", merged.notes)
        assertEquals("MIECC expo", merged.metAt)
        assertEquals("/old.jpg", merged.thumbnailPath)
        assertEquals(100L, merged.createdAt)
    }
}
