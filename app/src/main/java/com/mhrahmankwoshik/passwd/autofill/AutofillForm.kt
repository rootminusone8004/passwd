package com.mhrahmankwoshik.passwd.autofill

import android.app.assist.AssistStructure
import android.content.Intent
import android.os.Build
import android.view.View
import android.view.autofill.AutofillId
import androidx.annotation.RequiresApi

/** The form on screen: who is asking, and every text box Passwd could fill. */
@RequiresApi(Build.VERSION_CODES.O)
data class AutofillForm(
    val packageName: String,
    val webDomain: String?,
    val boxes: List<Box>
) {
    data class Box(
        val id: AutofillId,
        /** Stable across visits: see [BoxSignature]. */
        val signature: String,
        val description: String,
        /** What the box looks like it wants; null for other text boxes. */
        val guess: FieldKind?
    )

    /** The site, but only when a known browser reports it (see [AutofillMatcher.BROWSERS]). */
    val trustedDomain: String?
        get() = webDomain?.takeIf { AutofillMatcher.isTrustedBrowser(packageName) }
            ?.let { AutofillMatcher.normalizeDomain(it) }
            ?.takeIf { it.isNotEmpty() }

    /** Key for remembered logins: "web:github.com" from a trusted browser, otherwise "app:<package>". */
    val targetKey: String get() = trustedDomain?.let { "web:$it" } ?: "app:$packageName"

    val signatures: List<String> get() = boxes.map { it.signature }

    /** True when some box looks like a login box (username, password or one-time code). */
    val hasLoginBoxes: Boolean get() = boxes.any { it.guess != null }

    fun writeTo(intent: Intent): Intent = intent
        .putExtra(EXTRA_PACKAGE, packageName)
        .putExtra(EXTRA_DOMAIN, webDomain)
        .putParcelableArrayListExtra(EXTRA_IDS, ArrayList(boxes.map { it.id }))
        .putExtra(EXTRA_SIGNATURES, boxes.map { it.signature }.toTypedArray())
        .putExtra(EXTRA_DESCRIPTIONS, boxes.map { it.description }.toTypedArray())
        .putExtra(EXTRA_GUESSES, boxes.map { it.guess?.ordinal ?: -1 }.toIntArray())

    companion object {
        private const val EXTRA_PACKAGE = "autofill_package"
        private const val EXTRA_DOMAIN = "autofill_domain"
        private const val EXTRA_IDS = "autofill_ids"
        private const val EXTRA_SIGNATURES = "autofill_signatures"
        private const val EXTRA_DESCRIPTIONS = "autofill_descriptions"
        private const val EXTRA_GUESSES = "autofill_guesses"
        private const val MAX_BOXES = 15

        @Suppress("DEPRECATION")
        fun readFrom(intent: Intent): AutofillForm? {
            val pkg = intent.getStringExtra(EXTRA_PACKAGE) ?: return null
            val ids = intent.getParcelableArrayListExtra<AutofillId>(EXTRA_IDS) ?: return null
            val signatures = intent.getStringArrayExtra(EXTRA_SIGNATURES) ?: return null
            val descriptions = intent.getStringArrayExtra(EXTRA_DESCRIPTIONS) ?: return null
            val guesses = intent.getIntArrayExtra(EXTRA_GUESSES) ?: return null
            if (setOf(ids.size, signatures.size, descriptions.size, guesses.size).size != 1) return null
            val boxes = ids.indices.map { i ->
                Box(ids[i], signatures[i], descriptions[i], FieldKind.entries.getOrNull(guesses[i]))
            }
            return AutofillForm(pkg, intent.getStringExtra(EXTRA_DOMAIN), boxes)
        }

        /** Null when the screen has no text box at all. */
        fun parse(structure: AssistStructure): AutofillForm? {
            val packageName = structure.activityComponent?.packageName ?: return null
            var webDomain: String? = null
            val boxes = mutableListOf<Box>()

            fun visit(node: AssistStructure.ViewNode) {
                if (webDomain == null) node.webDomain?.takeIf { it.isNotBlank() }?.let { webDomain = it }
                if (node.visibility != View.VISIBLE) return
                val id = node.autofillId
                if (id != null && node.autofillType == View.AUTOFILL_TYPE_TEXT && node.isEnabled && boxes.size < MAX_BOXES) {
                    val info = FieldInfo(
                        autofillHints = node.autofillHints?.toList().orEmpty(),
                        htmlTag = node.htmlInfo?.tag,
                        htmlAttributes = node.htmlInfo?.attributes
                            ?.associate { (it.first ?: "").lowercase() to (it.second ?: "") }
                            .orEmpty(),
                        idEntry = node.idEntry,
                        hint = node.hint,
                        inputType = node.inputType
                    )
                    val guess = FieldClassifier.classify(info)
                    if (guess != null || isPlainTextInput(info)) {
                        val position = boxes.size
                        boxes += Box(id, BoxSignature.of(info, position), BoxSignature.describe(info, position), guess)
                    }
                }
                for (i in 0 until node.childCount) visit(node.getChildAt(i))
            }

            for (i in 0 until structure.windowNodeCount) visit(structure.getWindowNodeAt(i).rootViewNode)
            if (boxes.isEmpty()) return null

            // "Email or phone" boxes often carry no hint at all: take the text box right before the password.
            if (boxes.none { it.guess == FieldKind.USERNAME }) {
                val firstPassword = boxes.indexOfFirst { it.guess == FieldKind.PASSWORD }
                if (firstPassword > 0) {
                    val candidate = boxes.subList(0, firstPassword).indexOfLast { it.guess == null }
                    if (candidate >= 0) boxes[candidate] = boxes[candidate].copy(guess = FieldKind.USERNAME)
                }
            }
            return AutofillForm(packageName, webDomain, boxes)
        }

        private fun isPlainTextInput(info: FieldInfo): Boolean {
            if (info.htmlTag != null) {
                val type = info.htmlAttributes["type"]?.lowercase() ?: "text"
                return info.htmlTag.equals("input", true) && type in setOf("text", "tel", "number", "")
            }
            return (info.inputType and 0x0f) in setOf(0x01, 0x02) // TYPE_CLASS_TEXT, TYPE_CLASS_NUMBER
        }
    }
}
