package com.mhrahmankwoshik.passwd

import com.mhrahmankwoshik.passwd.autofill.AutofillMatcher
import com.mhrahmankwoshik.passwd.pass.PassEntryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutofillMatcherTest {

    private val entries = listOf(
        "Web/github.com/alice", "Web/github.com/work", "gitlab.com", "Email/gmail",
        "Social/twitter.com", "login.example.com", "notgithub.com", "mail"
    )

    @Test
    fun `matches sites by entry name`() {
        assertEquals(listOf("Web/github.com/alice", "Web/github.com/work"), AutofillMatcher.matches(entries, "github.com", "com.android.chrome"))
        assertEquals(listOf("Web/github.com/alice", "Web/github.com/work"), AutofillMatcher.matches(entries, "gist.github.com", "com.android.chrome"))
        assertEquals(listOf("login.example.com"), AutofillMatcher.matches(entries, "https://www.Example.com/", "com.android.chrome"))
        assertTrue(AutofillMatcher.matches(entries, "evil.com", "com.android.chrome").isEmpty())
    }

    @Test
    fun `matches apps by package name`() {
        assertEquals(listOf("Social/twitter.com"), AutofillMatcher.matches(entries, null, "com.twitter.android"))
        assertEquals(listOf("login.example.com"), AutofillMatcher.matches(entries, null, "com.example.android.app"))
        assertTrue(AutofillMatcher.matches(entries, null, "org.unrelated.reader").isEmpty())
    }

    @Test
    fun `only known browsers are trusted with a web domain`() {
        assertTrue(AutofillMatcher.isTrustedBrowser("com.android.chrome"))
        assertTrue(AutofillMatcher.isTrustedBrowser("com.brave.browser"))
        assertFalse(AutofillMatcher.isTrustedBrowser("com.evil.phisher"))
    }

    @Test
    fun `username from fields or entry name`() {
        assertEquals("bob", AutofillMatcher.usernameFor("Web/github.com/alice", PassEntryParser.parse("pw\nlogin: bob")))
        assertEquals("alice", AutofillMatcher.usernameFor("Web/github.com/alice", PassEntryParser.parse("pw")))
        assertEquals("a@b.c", AutofillMatcher.usernameFor("Email/a@b.c", PassEntryParser.parse("pw")))
        assertNull(AutofillMatcher.usernameFor("gitlab.com", PassEntryParser.parse("pw")))
        assertEquals("pw", AutofillMatcher.passwordFor(PassEntryParser.parse("pw\nuser: x")))
    }
}
