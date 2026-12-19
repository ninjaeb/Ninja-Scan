package com.ninja.scan.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactQrParserTest {

    @Test fun parsesAVcard() {
        val card = ContactQrParser.parse(
            "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:David Tan\r\nN:Tan;David;;;\r\nORG:Acme Sdn Bhd;Sales\r\n" +
                "TITLE:Sales Manager\r\nTEL;TYPE=WORK,VOICE:+60 12-345 6789\r\nEMAIL;TYPE=INTERNET:david@acme.com\r\n" +
                "URL:https://acme.com\r\nADR;TYPE=WORK:;;1 Jalan Ampang;Kuala Lumpur;;50450;Malaysia\r\nEND:VCARD"
        )!!
        assertEquals("David Tan", card.name)
        assertEquals("Acme Sdn Bhd", card.company)
        assertEquals("Sales Manager", card.jobTitle)
        assertEquals("+60 12-345 6789", card.phone)
        assertEquals("david@acme.com", card.email)
        assertEquals("https://acme.com", card.website)
        assertEquals("1 Jalan Ampang, Kuala Lumpur, 50450, Malaysia", card.address)
    }

    @Test fun vcardFallsBackToStructuredNameAndHandlesGroupsAndFolding() {
        val card = ContactQrParser.parse(
            "BEGIN:VCARD\nitem1.EMAIL:a@b.com\nN:Lim;Mei Ling;;;\nNOTE:Met\\, then\n  chatted\nEND:VCARD"
        )!!
        assertEquals("Mei Ling Lim", card.name)
        assertEquals("a@b.com", card.email)
        assertEquals("Met, then chatted", card.notes)
    }

    @Test fun parsesAMecard() {
        val card = ContactQrParser.parse(
            "MECARD:N:Tan,David;ORG:Acme;TEL:0123456789;EMAIL:david@acme.com;URL:acme.com;ADR:1 Jalan Ampang,KL;;"
        )!!
        assertEquals("David Tan", card.name)
        assertEquals("Acme", card.company)
        assertEquals("0123456789", card.phone)
        assertEquals("david@acme.com", card.email)
        assertEquals("1 Jalan Ampang, KL", card.address)
    }

    @Test fun chineseNamesSurvive() {
        val card = ContactQrParser.parse("BEGIN:VCARD\nFN:陈大文\nORG:宏达有限公司\nEND:VCARD")!!
        assertEquals("陈大文", card.name)
        assertEquals("宏达有限公司", card.company)
    }

    @Test fun nonContactTextAndEmptyCardsAreRejected() {
        assertNull(ContactQrParser.parse("https://example.com"))
        assertNull(ContactQrParser.parse("BEGIN:VCARD\nVERSION:3.0\nEND:VCARD"))
        assertNull(ContactQrParser.parse("MECARD:NOTE:hello;;"))
    }

    @Test fun qrContentClassifiesContactsBeforeText() {
        val content = QrContent.classify("BEGIN:VCARD\nFN:A B\nEND:VCARD")
        assertTrue(content is QrContent.Contact)
        assertEquals("A B", (content as QrContent.Contact).card.name)
        assertTrue(QrContent.classify("BEGIN:VCARD\nEND:VCARD") is QrContent.Text)
    }
}
