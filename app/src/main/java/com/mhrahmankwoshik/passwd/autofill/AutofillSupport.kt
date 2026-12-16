package com.mhrahmankwoshik.passwd.autofill

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.autofill.AutofillManager
import android.widget.RemoteViews
import com.mhrahmankwoshik.passwd.R

/**
 * Autofill helpers that are safe to touch on Android 7, where [PasswdAutofillService]'s parent
 * class doesn't exist and merely loading the service class would crash.
 */
object AutofillSupport {

    val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    /** True when Passwd is the phone's autofill service. */
    fun isEnabled(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return context.getSystemService(AutofillManager::class.java)?.hasEnabledAutofillServices() == true
    }

    /** Opens Android's "choose autofill service" screen with Passwd preselected. */
    fun requestEnable(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).setData(Uri.parse("package:${context.packageName}"))
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    /** One row of the autofill dropdown. */
    fun presentation(context: Context, title: String, subtitle: String): RemoteViews =
        RemoteViews(context.packageName, R.layout.autofill_item).apply {
            setTextViewText(R.id.tvTitle, title)
            setTextViewText(R.id.tvSubtitle, subtitle)
        }
}
