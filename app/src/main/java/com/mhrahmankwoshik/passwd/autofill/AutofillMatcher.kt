package com.mhrahmankwoshik.passwd.autofill

import com.mhrahmankwoshik.passwd.pass.PassField

/**
 * Finds the entries for a site or app by their names, the `pass` convention
 * (`github.com`, `Web/github.com`, `Web/github.com/alice`), so nothing has to be decrypted to offer them.
 */
object AutofillMatcher {

    /**
     * Browsers whose reported web domain is trusted. Any other app could claim to be "github.com"
     * to phish your GitHub password, so for those Passwd matches by package name instead.
     */
    val BROWSERS = setOf(
        // Chromium-based
        "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
        "org.chromium.chrome", "com.google.android.apps.chrome",
        "com.brave.browser", "com.vivaldi.browser", "com.kiwibrowser.browser",
        "com.microsoft.emmx", "com.microsoft.emmx.beta", "com.microsoft.emmx.dev", "com.microsoft.emmx.canary",
        "com.opera.browser", "com.opera.browser.beta", "com.opera.mini.native",
        "com.sec.android.app.sbrowser", "com.sec.android.app.sbrowser.beta",
        "org.bromite.bromite", "org.cromite.cromite", "com.yandex.browser",
        "com.duckduckgo.mobile.android", "com.UCMobile.intl",
        // Gecko-based
        "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix", "org.mozilla.focus",
        "org.mozilla.fennec_fdroid", "io.github.forkmaintainers.iceraven", "org.torproject.torbrowser"
    )

    internal val GENERIC_PACKAGE_WORDS = setOf(
        "com", "org", "net", "io", "app", "apps", "android", "mobile", "client", "www", "co", "de", "uk",
        "me", "inc", "beta", "debug", "lite", "free", "pro", "release", "main", "official", "google"
    )

    fun isTrustedBrowser(packageName: String) = packageName in BROWSERS

    /** "https://www.GitHub.com:443/" → "github.com" */
    fun normalizeDomain(domain: String): String =
        domain.trim().lowercase()
            .substringAfter("://")
            .substringBefore('/')
            .substringBefore(':')
            .removePrefix("www.")
            .trimEnd('.')

    /**
     * Entries for [domain] (only pass it from a trusted browser) or, without one, for the app
     * [packageName]. Exact matches come first.
     */
    fun matches(entries: List<String>, domain: String?, packageName: String): List<String> {
        val scored = entries.mapNotNull { entry ->
            val score = if (domain != null) domainScore(entry, normalizeDomain(domain)) else packageScore(entry, packageName)
            if (score > 0) entry to score else null
        }
        return scored.sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.first })
            .map { it.first }
    }

    private fun domainScore(entry: String, domain: String): Int {
        if (domain.isEmpty()) return 0
        return entry.lowercase().split('/').maxOf { segment ->
            val seg = normalizeDomain(segment)
            when {
                !seg.contains('.') -> 0
                seg == domain -> 3
                domain.endsWith(".$seg") -> 2 // entry "github.com", site "gist.github.com"
                seg.endsWith(".$domain") -> 1 // entry "login.example.com", site "example.com"
                else -> 0
            }
        }
    }

    private fun packageScore(entry: String, packageName: String): Int {
        val pkg = packageName.lowercase()
        val pkgWords = pkg.split('.').filter { it.length >= 3 && it !in GENERIC_PACKAGE_WORDS }.toSet()
        return entry.lowercase().split('/').maxOf { segment ->
            when {
                segment == pkg -> 3
                segment.split('.', '-', '_', ' ').any { it.length >= 3 && it !in GENERIC_PACKAGE_WORDS && it in pkgWords } -> 1
                else -> 0
            }
        }
    }

    /**
     * The login to fill: a `username:`/`email:` field, or else the last part of an entry named
     * like `Web/github.com/alice` (another common `pass` convention).
     */
    fun usernameFor(entry: String, fields: List<PassField>): String? {
        fields.firstOrNull { it.kind == PassField.Kind.USERNAME }?.let { return it.value }
        val segments = entry.split('/')
        if (segments.size >= 2) {
            val last = segments.last()
            val parent = segments[segments.size - 2]
            if (last.contains('@') || (parent.contains('.') && !last.contains('.'))) return last
        }
        return null
    }

    fun passwordFor(fields: List<PassField>): String? =
        fields.firstOrNull { it.kind == PassField.Kind.PASSWORD }?.value
}
