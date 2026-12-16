package com.mhrahmankwoshik.passwd.pass

/** One tappable line of a decrypted `pass` entry. */
data class PassField(
    val label: String,
    val value: String,
    val kind: Kind
) {
    enum class Kind {
        /** The first line of the entry: `pass`'s convention for the password. */
        PASSWORD,
        USERNAME,
        URL,
        /** A `key: value` line whose key names something secret (PIN, CVV, recovery code, …). */
        SECRET,
        /** An `otpauth://totp/…` line: shown as a live one-time code. */
        OTP,
        TEXT,
        /** Every line that isn't `key: value`, joined together. */
        NOTES
    }

    /** Hidden behind dots until the user taps the eye icon. */
    val isMasked: Boolean get() = kind == Kind.PASSWORD || kind == Kind.SECRET
}

/**
 * Splits a decrypted entry into fields, following the layout most `pass` users (and browserpass,
 * passff, Password Store for Android) agree on:
 *
 * ```
 * correct horse battery staple        <- password
 * username: alice                     <- key: value fields
 * url: https://example.com
 * otpauth://totp/Example:alice?secret=JBSWY3DPEHPK3PXP
 * Anything else is kept as notes.
 * ```
 */
object PassEntryParser {

    // A short key, then a colon. "https://x" is not a field: its value would start with "//".
    private val FIELD = Regex("""^\s*([\p{L}\p{N} _\-.]{1,40}?)\s*:\s?(.*)$""")

    private val USERNAME_KEYS = setOf("user", "username", "login", "email", "e-mail", "mail", "account", "user name", "userid", "user id")
    private val URL_KEYS = setOf("url", "website", "site", "link", "web", "address", "domain")
    private val SECRET_HINTS = listOf("pin", "cvv", "cvc", "secret", "token", "key", "answer", "recovery", "backup", "passphrase", "password", "pass", "puk", "security code")

    fun parse(content: String): List<PassField> {
        val lines = content.replace("\r\n", "\n").split('\n')
        val fields = mutableListOf<PassField>()
        val notes = mutableListOf<String>()

        lines.forEachIndexed { index, rawLine ->
            val line = rawLine.trimEnd()
            if (index == 0) {
                when {
                    line.isEmpty() -> Unit
                    isOtpUri(line) -> fields += PassField("One-time code", line.trim(), PassField.Kind.OTP)
                    else -> fields += PassField("Password", line, PassField.Kind.PASSWORD)
                }
                return@forEachIndexed
            }
            if (line.isBlank()) {
                if (notes.isNotEmpty()) notes += ""
                return@forEachIndexed
            }
            if (isOtpUri(line)) {
                fields += PassField("One-time code", line.trim(), PassField.Kind.OTP)
                return@forEachIndexed
            }
            val match = FIELD.matchEntire(line)
            val value = match?.groupValues?.get(2)?.trim()
            if (match != null && value != null && !value.startsWith("//")) {
                val key = match.groupValues[1].trim()
                if (isOtpUri(value)) {
                    fields += PassField(key.ifEmpty { "One-time code" }, value, PassField.Kind.OTP)
                } else if (value.isNotEmpty()) {
                    fields += PassField(key, value, kindForKey(key))
                }
            } else {
                notes += line
            }
        }

        val noteText = notes.joinToString("\n").trim()
        if (noteText.isNotEmpty()) fields += PassField("Notes", noteText, PassField.Kind.NOTES)
        return fields
    }

    fun kindForKey(key: String): PassField.Kind {
        val k = key.trim().lowercase()
        return when {
            k in USERNAME_KEYS -> PassField.Kind.USERNAME
            k in URL_KEYS -> PassField.Kind.URL
            SECRET_HINTS.any { hint -> k == hint || k.split(' ', '_', '-', '.').contains(hint) } -> PassField.Kind.SECRET
            else -> PassField.Kind.TEXT
        }
    }

    private fun isOtpUri(text: String) = text.trim().startsWith("otpauth://", ignoreCase = true)
}

/** Turns the output of `find . -name '*.gpg'` in the store into sorted entry names. */
object StoreListing {
    fun parse(stdout: String): List<String> =
        stdout.lineSequence()
            .map { it.trim() }
            .filter { it.endsWith(".gpg") }
            .map { it.removePrefix("./").removeSuffix(".gpg") }
            .filter { it.isNotEmpty() && !it.startsWith(".git/") }
            .distinct()
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it })
            .toList()

    /** Entries matching every whitespace-separated word of [query], anywhere in their path. */
    fun filter(entries: List<String>, query: String): List<String> {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return entries
        return entries.filter { entry ->
            val e = entry.lowercase()
            words.all { e.contains(it) }
        }
    }

    fun name(entry: String): String = entry.substringAfterLast('/')
    fun folder(entry: String): String = if ('/' in entry) entry.substringBeforeLast('/') else ""
}
