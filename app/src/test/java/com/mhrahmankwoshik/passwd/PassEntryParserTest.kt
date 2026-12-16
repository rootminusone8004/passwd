package com.mhrahmankwoshik.passwd

import com.mhrahmankwoshik.passwd.pass.PassEntryParser
import com.mhrahmankwoshik.passwd.pass.PassField.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PassEntryParserTest {

    @Test
    fun `first line is the password and key-value lines become fields`() {
        val fields = PassEntryParser.parse(
            "hunter2\nusername: alice\nURL: https://example.com/login\nPIN: 1234\nRecovery codes: a b c\n"
        )
        assertEquals(listOf("Password", "username", "URL", "PIN", "Recovery codes"), fields.map { it.label })
        assertEquals(listOf(Kind.PASSWORD, Kind.USERNAME, Kind.URL, Kind.SECRET, Kind.SECRET), fields.map { it.kind })
        assertEquals("hunter2", fields[0].value)
        assertEquals("https://example.com/login", fields[2].value)
    }

    @Test
    fun `password keeps leading spaces and colons`() {
        val fields = PassEntryParser.parse("  p:a ss  \n")
        assertEquals("  p:a ss", fields.single().value)
        assertEquals(Kind.PASSWORD, fields.single().kind)
    }

    @Test
    fun `bare urls and free text become notes`() {
        val fields = PassEntryParser.parse("pw\nhttps://example.com\nsome note\n\nmore")
        val notes = fields.last()
        assertEquals(Kind.NOTES, notes.kind)
        assertEquals("https://example.com\nsome note\n\nmore", notes.value)
    }

    @Test
    fun `otpauth lines become otp fields`() {
        val fields = PassEntryParser.parse("pw\notpauth://totp/Ex:alice?secret=JBSWY3DPEHPK3PXP\ntotp: otpauth://totp/x?secret=GEZDGNBV")
        assertEquals(listOf(Kind.PASSWORD, Kind.OTP, Kind.OTP), fields.map { it.kind })
        assertEquals("totp", fields[2].label)
    }

    @Test
    fun `otp-only entry and empty entry`() {
        assertEquals(Kind.OTP, PassEntryParser.parse("otpauth://totp/x?secret=GEZDGNBV").single().kind)
        assertTrue(PassEntryParser.parse("").isEmpty())
    }

    @Test
    fun `windows line endings`() {
        val fields = PassEntryParser.parse("pw\r\nlogin: bob\r\n")
        assertEquals(listOf("pw", "bob"), fields.map { it.value })
    }
}
