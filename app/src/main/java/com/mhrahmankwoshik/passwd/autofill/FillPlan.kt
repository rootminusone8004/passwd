package com.mhrahmankwoshik.passwd.autofill

import com.mhrahmankwoshik.passwd.pass.OtpAuth
import com.mhrahmankwoshik.passwd.pass.PassField

/** One thing from a decrypted entry that can go into a box on screen. */
data class FillOption(
    /** Stable across decryptions of the same entry, so it can be remembered: "password", "field:login", … */
    val key: String,
    val label: String,
    val value: String,
    /** USERNAME for login fields, PASSWORD for secrets (password, PIN, …), OTP for codes, null for other text. */
    val kind: FieldKind?,
    val sensitive: Boolean
) {
    /** What the picker shows: never the secret itself. */
    val preview: String
        get() = when {
            kind == FieldKind.OTP -> "$label (current code)"
            sensitive -> "$label  ••••••"
            else -> "$label: ${if (value.length > 28) value.take(27) + "…" else value}"
        }
}

/**
 * Decides what goes into which box: either from a remembered mapping (box signature → option key)
 * or, the first time, from a guess based on what each box looks like.
 */
object FillPlan {

    const val KEY_PASSWORD = "password"
    const val KEY_PATH_USERNAME = "entry-name"

    /** Every fillable value of [entry]: password, `key: value` fields, current one-time codes. Notes are left out. */
    fun options(entry: String, fields: List<PassField>, nowSeconds: Long): List<FillOption> {
        val options = mutableListOf<FillOption>()
        val usedKeys = mutableSetOf<String>()
        fun uniqueKey(base: String): String {
            var key = base
            var n = 2
            while (!usedKeys.add(key)) key = "$base#${n++}"
            return key
        }

        for (field in fields) {
            when (field.kind) {
                PassField.Kind.NOTES -> Unit
                PassField.Kind.PASSWORD ->
                    options += FillOption(uniqueKey(KEY_PASSWORD), "Password", field.value, FieldKind.PASSWORD, true)
                PassField.Kind.OTP -> {
                    val otp = OtpAuth.parse(field.value) ?: continue
                    val code = otp.codeAt(nowSeconds).first
                    options += FillOption(uniqueKey("field:${field.label.lowercase()}"), field.label, code, FieldKind.OTP, true)
                }
                else -> {
                    val kind = when {
                        field.kind == PassField.Kind.USERNAME -> FieldKind.USERNAME
                        field.isMasked -> FieldKind.PASSWORD
                        else -> null
                    }
                    options += FillOption(uniqueKey("field:${field.label.lowercase()}"), field.label, field.value, kind, field.isMasked)
                }
            }
        }

        if (fields.none { it.kind == PassField.Kind.USERNAME }) {
            AutofillMatcher.usernameFor(entry, emptyList())?.let { fromPath ->
                options += FillOption(uniqueKey(KEY_PATH_USERNAME), "Name in entry path", fromPath, FieldKind.USERNAME, false)
            }
        }
        return options
    }

    /** The first-time guess for each box: its likely kind → the best option of that kind (or nothing). */
    fun guess(boxKinds: List<FieldKind?>, options: List<FillOption>): List<String?> =
        boxKinds.map { kind ->
            when (kind) {
                FieldKind.PASSWORD -> options.firstOrNull { it.key == KEY_PASSWORD }?.key
                FieldKind.OTP -> options.firstOrNull { it.kind == FieldKind.OTP }?.key
                FieldKind.USERNAME -> options.firstOrNull { it.kind == FieldKind.USERNAME }?.key
                null -> null
            }
        }

    /**
     * Applies a remembered mapping (box signature → option key) to the boxes on screen.
     * Returns box index → value, for every box whose remembered option still exists in the entry.
     */
    fun resolve(signatures: List<String>, mapping: Map<String, String>, options: List<FillOption>): Map<Int, String> {
        val byKey = options.associateBy { it.key }
        val result = linkedMapOf<Int, String>()
        signatures.forEachIndexed { index, signature ->
            val key = mapping[signature] ?: return@forEachIndexed
            byKey[key]?.let { result[index] = it.value }
        }
        return result
    }
}
