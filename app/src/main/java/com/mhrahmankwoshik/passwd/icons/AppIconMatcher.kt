package com.mhrahmankwoshik.passwd.icons

import com.mhrahmankwoshik.passwd.autofill.AutofillMatcher

/**
 * Picks the installed app whose icon stands for an entry, from the entry's name alone:
 * `com.twitter.android`, `Social/twitter.com`, `Web/github.com/alice` or plain `Email/gmail`.
 * Pure logic, so it can be tested without a device.
 */
object AppIconMatcher {

    data class App(val packageName: String, val label: String)

    /** Second-level labels that are never the site's name: "example.co.uk" → "example". */
    private val SECOND_LEVEL_SUFFIXES = setOf("co", "com", "org", "net", "gov", "edu", "ac", "or", "ne", "go")

    /**
     * The package for [entry], or null. An app the entry was already autofilled into
     * ([rememberedPackages], most recent first) wins; then a segment that is a package name; then
     * the site or word the entry is named after.
     */
    fun match(entry: String, apps: List<App>, rememberedPackages: List<String> = emptyList()): String? {
        val installed = apps.associateBy { it.packageName.lowercase() }
        rememberedPackages.firstOrNull { it.lowercase() in installed }?.let { return installed.getValue(it.lowercase()).packageName }

        val segments = entry.lowercase().split('/').filter { it.isNotBlank() }.reversed()
        segments.firstNotNullOfOrNull { installed[it]?.packageName }?.let { return it }

        // Sites anywhere in the path, deepest first ("Web/github.com/alice" → "github"). With no
        // site, the entry's own name ("Email/gmail" → "gmail"), never a folder or a username.
        val sites = segments.filter { '.' in it && '@' !in it }.mapNotNull { siteName(it) }
        val keys = sites.ifEmpty { listOfNotNull(segments.firstOrNull()?.takeIf { '@' !in it }) }.map { it.filter(Char::isLetterOrDigit) }
            .filter { it.length >= 3 && it !in AutofillMatcher.GENERIC_PACKAGE_WORDS }
        for (key in keys) bestApp(key, apps)?.let { return it }
        return null
    }

    /** "https://accounts.example.co.uk/login" → "example" */
    fun siteName(domain: String): String? {
        val labels = AutofillMatcher.normalizeDomain(domain).split('.').filter { it.isNotEmpty() }
        if (labels.size < 2) return null
        val second = labels[labels.size - 2]
        return if (labels.size >= 3 && labels.last().length == 2 && second in SECOND_LEVEL_SUFFIXES) labels[labels.size - 3] else second
    }

    private fun bestApp(key: String, apps: List<App>): String? {
        val byLabel = apps.filter { it.label.lowercase().filter(Char::isLetterOrDigit) == key }
        val byPackage = apps.filter { app -> app.packageName.lowercase().split('.').any { it == key } }
        val candidates = byLabel.ifEmpty { byPackage }
        // Several apps from one vendor: the one with the shortest package is usually the main one.
        return candidates.minWithOrNull(compareBy<App> { it.packageName.length }.thenBy { it.packageName })?.packageName
    }
}
