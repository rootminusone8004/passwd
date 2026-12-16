package com.mhrahmankwoshik.passwd

import com.mhrahmankwoshik.passwd.autofill.BoxSignature
import com.mhrahmankwoshik.passwd.autofill.FieldInfo
import com.mhrahmankwoshik.passwd.autofill.FieldKind
import com.mhrahmankwoshik.passwd.autofill.FillPlan
import com.mhrahmankwoshik.passwd.pass.PassEntryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FillPlanTest {

    // RFC 6238 seed "12345678901234567890" in base32
    private val entry = "Web/bank.com/alice"
    private val content = "s3cret\nlogin: alice@example.com\nurl: https://bank.com\npin: 4321\n" +
        "otpauth://totp/Bank?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ&digits=8\nsome notes"

    private fun options(now: Long = 59) = FillPlan.options(entry, PassEntryParser.parse(content), now)

    @Test
    fun `options cover every fillable field but not notes`() {
        val opts = options()
        assertEquals(listOf("password", "field:login", "field:url", "field:pin", "field:one-time code"), opts.map { it.key })
        assertEquals("94287082", opts.single { it.kind == FieldKind.OTP }.value)
        assertTrue(opts.single { it.key == "field:pin" }.sensitive)
        // previews never show secrets
        assertFalse(opts.any { it.sensitive && it.preview.contains(it.value) })
        assertEquals("login: alice@example.com", opts.single { it.key == "field:login" }.preview)
    }

    @Test
    fun `username from entry path when there is no username line`() {
        val opts = FillPlan.options("Web/github.com/bob", PassEntryParser.parse("pw"), 0)
        assertEquals(listOf("password", FillPlan.KEY_PATH_USERNAME), opts.map { it.key })
        assertEquals("bob", opts.last().value)
    }

    @Test
    fun `duplicate labels get distinct keys`() {
        val opts = FillPlan.options("x", PassEntryParser.parse("pw\nemail: a\nemail: b"), 0)
        assertEquals(listOf("password", "field:email", "field:email#2"), opts.map { it.key })
    }

    @Test
    fun `first-time guess per box kind`() {
        val guess = FillPlan.guess(listOf(FieldKind.USERNAME, FieldKind.PASSWORD, FieldKind.OTP, null), options())
        assertEquals(listOf("field:login", "password", "field:one-time code", null), guess)
    }

    @Test
    fun `remembered mapping fills exactly the remembered boxes`() {
        val signatures = listOf("html#email", "html#pass", "html#pin", "html#search")
        val mapping = mapOf("html#email" to "field:login", "html#pin" to "field:pin", "html#gone" to "password")
        val values = FillPlan.resolve(signatures, mapping, options())
        assertEquals(mapOf(0 to "alice@example.com", 2 to "4321"), values)
    }

    @Test
    fun `remembered field that no longer exists is skipped`() {
        val values = FillPlan.resolve(listOf("html#x"), mapOf("html#x" to "field:deleted"), options())
        assertTrue(values.isEmpty())
    }

    @Test
    fun `box signatures prefer stable ids`() {
        fun html(vararg a: Pair<String, String>) = FieldInfo(htmlTag = "input", htmlAttributes = a.toMap())
        assertEquals("html#login", BoxSignature.of(html("id" to "login", "name" to "user"), 0))
        assertEquals("html@user", BoxSignature.of(html("id" to ":r3:", "name" to "user"), 0))
        assertEquals("html@pw", BoxSignature.of(html("id" to "input-48213", "name" to "pw"), 1))
        assertEquals("res:com.app:id/username", BoxSignature.of(FieldInfo(idEntry = "com.app:id/username"), 0))
        assertEquals("pos:2:password", BoxSignature.of(html("type" to "password"), 2))
    }

    @Test
    fun `box descriptions are readable`() {
        assertEquals("Email or phone", BoxSignature.describe(FieldInfo(htmlTag = "input", htmlAttributes = mapOf("aria-label" to "Email or phone")), 0))
        assertEquals("Login email", BoxSignature.describe(FieldInfo(htmlTag = "input", htmlAttributes = mapOf("name" to "login_email")), 0))
        assertEquals("Password box", BoxSignature.describe(FieldInfo(htmlTag = "input", htmlAttributes = mapOf("type" to "password")), 1))
        assertEquals("Text box 3", BoxSignature.describe(FieldInfo(), 2))
    }
}
