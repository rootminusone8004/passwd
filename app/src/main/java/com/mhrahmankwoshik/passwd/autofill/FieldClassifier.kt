package com.mhrahmankwoshik.passwd.autofill

/** What Passwd needs to know about one view on screen to decide whether to fill it. */
data class FieldInfo(
    val autofillHints: List<String> = emptyList(),
    val htmlTag: String? = null,
    val htmlAttributes: Map<String, String> = emptyMap(),
    val idEntry: String? = null,
    val hint: String? = null,
    val inputType: Int = 0,
    val isTextField: Boolean = true
)

enum class FieldKind { USERNAME, PASSWORD, OTP }

/**
 * Decides whether a field takes a username, a password or a one-time code, from (strongest first) the autofill
 * hints, the HTML `<input>` attributes a browser reports, the input type, and finally the view's
 * id or hint text.
 */
object FieldClassifier {

    // android.text.InputType values, inlined so this stays a plain JVM class.
    private const val TYPE_MASK_CLASS = 0x0000000f
    private const val TYPE_MASK_VARIATION = 0x00000ff0
    private const val TYPE_CLASS_TEXT = 0x00000001
    private const val TYPE_CLASS_NUMBER = 0x00000002
    private const val VARIATION_PASSWORD = 0x00000080
    private const val VARIATION_VISIBLE_PASSWORD = 0x00000090
    private const val VARIATION_WEB_PASSWORD = 0x000000e0
    private const val VARIATION_EMAIL = 0x00000020
    private const val VARIATION_WEB_EMAIL = 0x000000d0
    private const val NUMBER_VARIATION_PASSWORD = 0x00000010

    private val USERNAME_WORDS = listOf("user", "login", "email", "e-mail", "mail", "account", "identifier", "userid", "uname", "phone")
    private val PASSWORD_WORDS = listOf("password", "passwd", "pwd", "passcode", "pass")
    private val OTP_WORDS = listOf("otp", "2fa", "totp", "mfa", "one-time", "onetime", "one_time", "verification", "authenticator", "two-factor", "twofactor")
    private val NOT_LOGIN_WORDS = listOf("search", "captcha", "code", "confirm", "repeat", "new", "zip", "card")
    private val OTP_HINTS = setOf("one-time-code", "smsotpcode", "2faappotpcode", "emailotpcode")
    private val SKIPPED_INPUT_TYPES = setOf("hidden", "submit", "button", "checkbox", "radio", "image", "reset", "file", "search")

    fun classify(field: FieldInfo): FieldKind? {
        if (!field.isTextField) return null

        // 1. Autofill hints (apps) and the HTML autocomplete attribute (sites).
        val hints = field.autofillHints.map { it.lowercase() } +
            listOfNotNull(field.htmlAttributes["autocomplete"]?.lowercase()).flatMap { it.split(' ') }
        if (hints.any { it == "new-password" }) return null
        if (hints.any { it in OTP_HINTS }) return FieldKind.OTP
        if (hints.any { it == "password" || it == "current-password" }) return FieldKind.PASSWORD
        if (hints.any { it == "username" || it == "emailaddress" || it == "email" }) return FieldKind.USERNAME

        // 2. HTML <input type="…">.
        if (field.htmlTag.equals("input", ignoreCase = true)) {
            val type = field.htmlAttributes["type"]?.lowercase() ?: "text"
            if (type in SKIPPED_INPUT_TYPES) return null
            if (type == "password") return FieldKind.PASSWORD
            if (type == "email") return FieldKind.USERNAME
            val names = listOfNotNull(field.htmlAttributes["name"], field.htmlAttributes["id"], field.htmlAttributes["placeholder"], field.htmlAttributes["aria-label"])
            byWords(names)?.let { return it }
        }

        // 3. The keyboard's input type.
        val inputClass = field.inputType and TYPE_MASK_CLASS
        val variation = field.inputType and TYPE_MASK_VARIATION
        if (inputClass == TYPE_CLASS_TEXT) {
            if (variation == VARIATION_PASSWORD || variation == VARIATION_WEB_PASSWORD || variation == VARIATION_VISIBLE_PASSWORD) return FieldKind.PASSWORD
            if (variation == VARIATION_EMAIL || variation == VARIATION_WEB_EMAIL) return FieldKind.USERNAME
        }
        if (inputClass == TYPE_CLASS_NUMBER && variation == NUMBER_VARIATION_PASSWORD) return FieldKind.PASSWORD

        // 4. Resource id or hint text, e.g. "@+id/username" or "Enter your password".
        return byWords(listOfNotNull(field.idEntry, field.hint))
    }

    private fun byWords(texts: List<String>): FieldKind? {
        val text = texts.joinToString(" ").lowercase()
        if (text.isBlank()) return null
        if (OTP_WORDS.any { text.contains(it) }) return FieldKind.OTP
        if (NOT_LOGIN_WORDS.any { text.contains(it) }) return null
        return when {
            PASSWORD_WORDS.any { text.contains(it) } -> FieldKind.PASSWORD
            USERNAME_WORDS.any { text.contains(it) } -> FieldKind.USERNAME
            else -> null
        }
    }
}

/**
 * A name for a box that stays the same the next time the page or app shows it, so Passwd can
 * remember what goes in it. Generated ids (React's ":r1:", "input-48213") change on every load and
 * are skipped in favour of the next clue.
 */
object BoxSignature {

    private val GENERATED_ID = Regex("""^:.*:$|\d{4,}|[0-9a-f]{8}-[0-9a-f]{4}""", RegexOption.IGNORE_CASE)

    /** @param position the box's place among the text boxes on screen, the last resort. */
    fun of(field: FieldInfo, position: Int): String {
        val html = field.htmlAttributes
        html["id"]?.takeIf { it.isNotBlank() && !GENERATED_ID.containsMatchIn(it) }?.let { return "html#$it" }
        html["name"]?.takeIf { it.isNotBlank() && !GENERATED_ID.containsMatchIn(it) }?.let { return "html@$it" }
        field.idEntry?.takeIf { it.isNotBlank() }?.let { return "res:$it" }
        if (field.autofillHints.isNotEmpty()) return "hint:" + field.autofillHints.map { it.lowercase() }.sorted().joinToString(",")
        html["autocomplete"]?.takeIf { it.isNotBlank() }?.let { return "auto:${it.lowercase()}" }
        val type = html["type"]?.lowercase() ?: "t${field.inputType}"
        return "pos:$position:$type"
    }

    /** A short human description of the box for the "what goes where" screen. */
    fun describe(field: FieldInfo, position: Int): String {
        val html = field.htmlAttributes
        val text = listOfNotNull(
            html["aria-label"], html["placeholder"], field.hint, html["name"], html["id"], field.idEntry, html["autocomplete"]
        ).map { it.trim() }.firstOrNull { it.isNotEmpty() && !GENERATED_ID.containsMatchIn(it) }
            ?.replace(Regex("[_\\-]+"), " ")
            ?.replace(Regex("([a-z])([A-Z])"), "$1 $2")
            ?.trim()
        val type = html["type"]?.lowercase()
        return when {
            text != null && type == "password" && !text.contains("pass", true) -> "$text (password box)"
            text != null -> text.replaceFirstChar { it.uppercase() }
            type == "password" -> "Password box"
            type == "email" -> "Email box"
            else -> "Text box ${position + 1}"
        }
    }
}
