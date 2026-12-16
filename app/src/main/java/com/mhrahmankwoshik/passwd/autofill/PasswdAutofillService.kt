package com.mhrahmankwoshik.passwd.autofill

import android.app.PendingIntent
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.view.autofill.AutofillId
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import com.mhrahmankwoshik.passwd.pass.StoreListing
import com.mhrahmankwoshik.passwd.security.Session
import com.mhrahmankwoshik.passwd.ui.AutofillActivity
import java.util.concurrent.atomic.AtomicInteger

/**
 * Offers `pass` logins in browsers and apps. Nothing secret is decided here: every suggestion
 * opens [AutofillActivity], which unlocks Passwd if needed, decrypts the entry in Termux and only
 * then hands the values to the system.
 *
 * Suggestions, in order:
 * 1. Logins remembered for this site/app ([RememberedLogins]): shown even while locked, and they
 *    fill exactly the remembered fields.
 * 2. While unlocked, entries named after the site/app.
 * 3. "Unlock Passwd" / "Search Passwd" to pick any entry.
 */
@RequiresApi(Build.VERSION_CODES.O)
class PasswdAutofillService : AutofillService() {

    override fun onFillRequest(request: FillRequest, cancellationSignal: CancellationSignal, callback: FillCallback) {
        val structure = request.fillContexts.lastOrNull()?.structure
        val form = structure?.let { AutofillForm.parse(it) }
        if (form == null || form.packageName == packageName) {
            callback.onSuccess(null)
            return
        }

        val target = RememberedLogins.describeTarget(form.targetKey)
        val signatures = form.signatures.toSet()
        // Only remembered logins that know at least one box on this screen.
        val remembered = RememberedLogins(this).forTarget(form.targetKey)
            .filter { login -> login.mapping.keys.any { it in signatures } }
            .take(MAX_REMEMBERED)

        // Don't pop up on search bars and the like: only on login-looking forms, or forms we were taught.
        if (!form.hasLoginBoxes && remembered.isEmpty()) {
            callback.onSuccess(null)
            return
        }

        val response = FillResponse.Builder()
        val offered = mutableSetOf<String>()

        remembered.forEach { login ->
            val ids = form.boxes.filter { it.signature in login.mapping }.map { it.id }
            val presentation = AutofillSupport.presentation(this, StoreListing.name(login.entry), "Remembered for $target")
            response.addDataset(dataset(form, ids, presentation, login.entry))
            offered += login.entry
        }

        val loginIds = form.boxes.filter { it.guess != null }.map { it.id }
        if (loginIds.isNotEmpty()) {
            // While Passwd is unlocked its entry list is in memory: offer the matches by name right away.
            if (Session.isUnlocked) {
                Session.entries?.let { entries ->
                    AutofillMatcher.matches(entries, form.trustedDomain, form.packageName)
                        .filterNot { it in offered }
                        .take(MAX_SUGGESTIONS)
                        .forEach { entry ->
                            val presentation = AutofillSupport.presentation(this, StoreListing.name(entry), StoreListing.folder(entry).ifEmpty { "Passwd" })
                            response.addDataset(dataset(form, loginIds, presentation, entry))
                        }
                }
            }
            val label = if (Session.isUnlocked) "Search Passwd" else "Unlock Passwd"
            response.addDataset(dataset(form, loginIds, AutofillSupport.presentation(this, label, "Fill a login for $target"), null))
        }
        callback.onSuccess(response.build())
    }

    // Passwd never writes to the password store, so it asks for no SaveInfo and is never sent this.
    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) = callback.onSuccess()

    /** A suggestion shown on [ids]; its values arrive after [AutofillActivity] has authenticated. */
    @Suppress("DEPRECATION") // Dataset.Builder(RemoteViews) keeps API 26-32 support
    private fun dataset(form: AutofillForm, ids: List<AutofillId>, presentation: RemoteViews, entry: String?): Dataset {
        val builder = Dataset.Builder(presentation)
        ids.forEach { builder.setValue(it, null) }
        val intent = AutofillActivity.intent(this, form, entry)
        val flags = PendingIntent.FLAG_CANCEL_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        val pending = PendingIntent.getActivity(this, requestCodes.incrementAndGet(), intent, flags)
        builder.setAuthentication(pending.intentSender)
        return builder.build()
    }

    companion object {
        private const val MAX_REMEMBERED = 3
        private const val MAX_SUGGESTIONS = 5
        private val requestCodes = AtomicInteger(0)
    }
}
