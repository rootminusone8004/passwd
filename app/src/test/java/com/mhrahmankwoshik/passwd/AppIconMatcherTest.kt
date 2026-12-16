package com.mhrahmankwoshik.passwd

import com.mhrahmankwoshik.passwd.icons.AppIconMatcher
import com.mhrahmankwoshik.passwd.icons.AppIconMatcher.App
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppIconMatcherTest {

    private val apps = listOf(
        App("com.github.android", "GitHub"),
        App("com.twitter.android", "X"),
        App("com.google.android.gm", "Gmail"),
        App("com.google.android.youtube", "YouTube"),
        App("com.android.chrome", "Chrome"),
        App("com.example.bank", "Example Bank"),
        App("com.example.bank.business", "Example Business"),
        App("org.wikipedia", "Wikipedia")
    )

    @Test
    fun `matches a site to the app named after it`() {
        assertEquals("com.github.android", AppIconMatcher.match("Web/github.com/alice", apps))
        assertEquals("com.github.android", AppIconMatcher.match("gist.github.com", apps))
        assertEquals("com.twitter.android", AppIconMatcher.match("Social/twitter.com", apps))
        assertEquals("com.google.android.youtube", AppIconMatcher.match("youtube.com", apps))
        assertEquals("org.wikipedia", AppIconMatcher.match("en.wikipedia.org", apps))
    }

    @Test
    fun `matches a package name segment`() {
        assertEquals("com.google.android.gm", AppIconMatcher.match("Apps/com.google.android.gm", apps))
    }

    @Test
    fun `matches a plain entry name by app label`() {
        assertEquals("com.google.android.gm", AppIconMatcher.match("Email/gmail", apps))
    }

    @Test
    fun `prefers the vendor's main app`() {
        assertEquals("com.example.bank", AppIconMatcher.match("example.co.uk", apps))
    }

    @Test
    fun `ignores folders, usernames and generic words`() {
        assertNull(AppIconMatcher.match("GitHub/notes", apps))
        assertNull(AppIconMatcher.match("Web/mail.google.com", apps))
        assertNull(AppIconMatcher.match("Web/unknown.org/alice@github.com", apps))
        assertNull(AppIconMatcher.match("mail", apps))
    }

    @Test
    fun `remembered autofill app wins`() {
        assertEquals("com.android.chrome", AppIconMatcher.match("Web/github.com/alice", apps, listOf("com.missing.app", "com.android.chrome")))
    }

    @Test
    fun `site names`() {
        assertEquals("example", AppIconMatcher.siteName("https://accounts.example.co.uk/login"))
        assertEquals("github", AppIconMatcher.siteName("www.github.com"))
        assertNull(AppIconMatcher.siteName("localhost"))
    }
}

class FaviconHostTest {
    @Test
    fun `host from url fields`() {
        val host = com.mhrahmankwoshik.passwd.icons.FaviconFetcher.Companion::hostOf
        assertEquals("github.com", host("https://www.GitHub.com/login?x=1"))
        assertEquals("github.com", host("github.com"))
        assertEquals("accounts.example.co.uk", host("https://user@accounts.example.co.uk:8443/"))
        assertEquals("google.com", host("*google.com/*"))
        assertEquals("google.com", host("*.google.com/*"))
        assertEquals("google.com", host("https://*.google.com/*"))
        assertEquals("mail.google.com", host("*://mail.google.com/*"))
        assertEquals("google.com", host("google.com?hl=en"))
        assertNull(host("*"))
        assertNull(host("not a site"))
        assertNull(host("localhost"))
        assertNull(host("github.com; rm -rf ~"))
        assertNull(host("-x.com"))
    }
}
