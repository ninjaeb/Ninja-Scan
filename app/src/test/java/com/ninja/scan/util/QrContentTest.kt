package com.ninja.scan.util

import com.ninja.scan.util.QrContent.Companion.classify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrContentTest {

    @Test
    fun `web links are recognised and bare www gets https`() {
        assertEquals(
            QrContent.Url("https://gotka.com/ninja-scan", "https://gotka.com/ninja-scan"),
            classify("https://gotka.com/ninja-scan"),
        )
        assertEquals(
            QrContent.Url("www.example.com", "https://www.example.com"),
            classify("  www.example.com "),
        )
    }

    @Test
    fun `wifi payload yields ssid password and security`() {
        val wifi = classify("WIFI:T:WPA;S:Cafe Net;P:secret123;H:false;;") as QrContent.Wifi
        assertEquals("Cafe Net", wifi.ssid)
        assertEquals("secret123", wifi.password)
        assertEquals("WPA", wifi.security)
    }

    @Test
    fun `wifi escapes in ssid and password are unescaped`() {
        val wifi = classify("WIFI:S:My\\;Net;P:p\\:ss\\\\word;T:WPA;;") as QrContent.Wifi
        assertEquals("My;Net", wifi.ssid)
        assertEquals("p:ss\\word", wifi.password)
    }

    @Test
    fun `open wifi has no password`() {
        val wifi = classify("WIFI:S:Guest;;") as QrContent.Wifi
        assertEquals("Guest", wifi.ssid)
        assertEquals("", wifi.password)
        assertEquals("nopass", wifi.security)
    }

    @Test
    fun `malformed wifi falls back to plain text`() {
        assertTrue(classify("WIFI:T:WPA;P:x;;") is QrContent.Text)
    }

    @Test
    fun `mailto and bare emails give the address only`() {
        assertEquals("a@b.my", (classify("mailto:a@b.my?subject=Hi") as QrContent.Email).address)
        assertEquals("a@b.my", (classify("a@b.my") as QrContent.Email).address)
    }

    @Test
    fun `tel links and phone numbers are recognised`() {
        assertEquals("+60123456789", (classify("tel:+60123456789") as QrContent.Phone).number)
        assertTrue(classify("+60 12-345 6789") is QrContent.Phone)
    }

    @Test
    fun `everything else is text`() {
        assertEquals(QrContent.Text("hello world"), classify("hello world"))
        assertTrue(classify("12345") is QrContent.Text) // too short to be a phone number
        assertTrue(classify("") is QrContent.Text)
    }
}
