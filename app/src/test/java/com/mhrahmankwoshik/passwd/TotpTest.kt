package com.mhrahmankwoshik.passwd

import com.mhrahmankwoshik.passwd.pass.Base32
import com.mhrahmankwoshik.passwd.pass.OtpAuth
import com.mhrahmankwoshik.passwd.pass.Totp
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TotpTest {

    // RFC 6238 appendix B seeds
    private val sha1 = "12345678901234567890".toByteArray()
    private val sha256 = "12345678901234567890123456789012".toByteArray()
    private val sha512 = "1234567890123456789012345678901234567890123456789012345678901234".toByteArray()

    @Test
    fun `rfc 6238 test vectors`() {
        val cases = listOf(
            Triple(59L, "SHA1", "94287082"), Triple(59L, "SHA256", "46119246"), Triple(59L, "SHA512", "90693936"),
            Triple(1111111109L, "SHA1", "07081804"), Triple(1234567890L, "SHA256", "91819424"),
            Triple(20000000000L, "SHA512", "47863826")
        )
        for ((time, alg, expected) in cases) {
            val seed = when (alg) { "SHA1" -> sha1; "SHA256" -> sha256; else -> sha512 }
            assertEquals("$alg@$time", expected, Totp.hotp(seed, time / 30, 8, alg))
        }
    }

    @Test
    fun `rfc 4226 hotp vectors`() {
        val expected = listOf("755224", "287082", "359152", "969429", "338314")
        expected.forEachIndexed { counter, code -> assertEquals(code, Totp.hotp(sha1, counter.toLong(), 6)) }
    }

    @Test
    fun `base32 decoding`() {
        assertArrayEquals("Hello!".toByteArray(), Base32.decode("JBSWY3DPEE======"))
        assertArrayEquals("Hello!".toByteArray(), Base32.decode("jbsw y3dp ee"))
        assertNull(Base32.decode("not base32!"))
    }

    @Test
    fun `parses otpauth uri`() {
        val otp = OtpAuth.parse("otpauth://totp/ACME%20Co:john@example.com?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ&issuer=ACME%20Co&algorithm=SHA1&digits=8&period=30")!!
        assertEquals("ACME Co", otp.issuer)
        assertEquals("john@example.com", otp.account)
        assertEquals(8, otp.digits)
        assertArrayEquals(sha1, otp.secret)
        assertEquals("94287082" to 1, otp.codeAt(59))
    }

    @Test
    fun `rejects hotp and missing secret`() {
        assertNull(OtpAuth.parse("otpauth://hotp/x?secret=GEZDGNBV&counter=1"))
        assertNull(OtpAuth.parse("otpauth://totp/x?issuer=y"))
        assertNull(OtpAuth.parse("https://example.com"))
    }
}
