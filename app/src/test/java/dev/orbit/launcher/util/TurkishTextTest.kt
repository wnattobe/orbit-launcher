package dev.orbit.launcher.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TurkishTextTest {

    @Test
    fun `plain ascii query finds a latin app name`() {
        assertTrue(TurkishText.matches("Instagram", "insta"))
        assertTrue(TurkishText.matches("Chrome Beta", "chrome"))
        assertTrue(TurkishText.matches("WhatsApp", "APP"))
    }

    @Test
    fun `dotless query still finds a capital I label`() {
        assertTrue(TurkishText.matches("Instagram", "ınsta"))
        assertTrue(TurkishText.matches("Işık", "ışık"))
        assertTrue(TurkishText.matches("Işık", "isik"))
    }

    @Test
    fun `dotted capital i matches both spellings`() {
        assertTrue(TurkishText.matches("İstanbul Kart", "istanbul"))
        assertTrue(TurkishText.matches("İstanbul Kart", "İstanbul"))
    }

    @Test
    fun `diacritics may be omitted while typing`() {
        assertTrue(TurkishText.matches("Şişli", "sisli"))
        assertTrue(TurkishText.matches("Şişli", "şiş"))
        assertTrue(TurkishText.matches("Çağrı", "cagri"))
        assertTrue(TurkishText.matches("Ödeme", "odeme"))
    }

    @Test
    fun `blank query matches everything`() {
        assertTrue(TurkishText.matches("Instagram", ""))
        assertTrue(TurkishText.matches("Instagram", "   "))
    }

    @Test
    fun `unrelated query does not match`() {
        assertFalse(TurkishText.matches("Instagram", "reddit"))
    }

    @Test
    fun `grouping letter uses turkish casing`() {
        assertEquals("İ", TurkishText.groupingLetter("instagram"))
        assertEquals("I", TurkishText.groupingLetter("ışık"))
        assertEquals("#", TurkishText.groupingLetter("1.1.1.1"))
    }
}
