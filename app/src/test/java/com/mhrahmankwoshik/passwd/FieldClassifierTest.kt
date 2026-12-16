package com.mhrahmankwoshik.passwd

import com.mhrahmankwoshik.passwd.autofill.FieldClassifier
import com.mhrahmankwoshik.passwd.autofill.FieldInfo
import com.mhrahmankwoshik.passwd.autofill.FieldKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FieldClassifierTest {

    private fun html(vararg attrs: Pair<String, String>) = FieldInfo(htmlTag = "input", htmlAttributes = attrs.toMap())

    @Test
    fun `html inputs from a browser`() {
        assertEquals(FieldKind.PASSWORD, FieldClassifier.classify(html("type" to "password", "name" to "pw")))
        assertEquals(FieldKind.USERNAME, FieldClassifier.classify(html("type" to "email")))
        assertEquals(FieldKind.USERNAME, FieldClassifier.classify(html("type" to "text", "name" to "login")))
        assertEquals(FieldKind.USERNAME, FieldClassifier.classify(html("type" to "text", "autocomplete" to "username")))
        assertNull(FieldClassifier.classify(html("type" to "password", "autocomplete" to "new-password")))
        assertNull(FieldClassifier.classify(html("type" to "hidden", "name" to "user")))
        assertNull(FieldClassifier.classify(html("type" to "text", "name" to "q")))
        assertEquals(FieldKind.OTP, FieldClassifier.classify(html("type" to "text", "name" to "otp_code")))
        assertEquals(FieldKind.OTP, FieldClassifier.classify(html("type" to "text", "autocomplete" to "one-time-code")))
        assertNull(FieldClassifier.classify(html("type" to "text", "name" to "promo_code")))
    }

    @Test
    fun `native app fields`() {
        assertEquals(FieldKind.PASSWORD, FieldClassifier.classify(FieldInfo(autofillHints = listOf("password"))))
        assertEquals(FieldKind.USERNAME, FieldClassifier.classify(FieldInfo(autofillHints = listOf("emailAddress"))))
        // TYPE_CLASS_TEXT | TYPE_TEXT_VARIATION_PASSWORD
        assertEquals(FieldKind.PASSWORD, FieldClassifier.classify(FieldInfo(inputType = 0x81)))
        // TYPE_CLASS_TEXT | TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        assertEquals(FieldKind.USERNAME, FieldClassifier.classify(FieldInfo(inputType = 0x21)))
        assertEquals(FieldKind.USERNAME, FieldClassifier.classify(FieldInfo(idEntry = "edit_username", inputType = 0x01)))
        assertEquals(FieldKind.PASSWORD, FieldClassifier.classify(FieldInfo(hint = "Password", inputType = 0x01)))
        assertNull(FieldClassifier.classify(FieldInfo(idEntry = "search_box", inputType = 0x01)))
        assertNull(FieldClassifier.classify(FieldInfo(autofillHints = listOf("password"), isTextField = false)))
    }
}
