package com.mhrahmankwoshik.passwd.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.widget.Toast

/** Copies fields, flags secrets as sensitive, and wipes them from the clipboard after a while. */
object ClipboardHelper {

    private const val CLIP_LABEL = "Passwd"
    // ClipDescription.EXTRA_IS_SENSITIVE (API 33); some keyboards honour it on older versions too.
    private const val EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
    private val handler = Handler(Looper.getMainLooper())
    private var clearTask: Runnable? = null

    fun copy(context: Context, what: String, value: String, sensitive: Boolean) {
        val app = context.applicationContext
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(CLIP_LABEL, value)
        if (sensitive) {
            // Keeps keyboards and Android 13+'s clipboard preview from showing the secret.
            clip.description.extras = PersistableBundle().apply {
                putBoolean(EXTRA_IS_SENSITIVE, true)
            }
        }
        clipboard.setPrimaryClip(clip)

        val seconds = Prefs(app).clipboardClearSeconds
        // Android 13+ shows its own "copied" confirmation.
        if (Build.VERSION.SDK_INT < 33) {
            val suffix = if (seconds > 0) ", clears in $seconds s" else ""
            Toast.makeText(app, "$what copied$suffix", Toast.LENGTH_SHORT).show()
        }
        scheduleClear(clipboard, seconds)
    }

    private fun scheduleClear(clipboard: ClipboardManager, seconds: Int) {
        clearTask?.let { handler.removeCallbacks(it) }
        if (seconds <= 0) return
        val task = Runnable {
            // In the background Android hides the clipboard (description is null), so clear unless we
            // can see that something else was copied since.
            val label = try { clipboard.primaryClipDescription?.label } catch (e: Exception) { null }
            if (label == null || label == CLIP_LABEL) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) clipboard.clearPrimaryClip()
                else clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
            clearTask = null
        }
        clearTask = task
        handler.postDelayed(task, seconds * 1000L)
    }
}
