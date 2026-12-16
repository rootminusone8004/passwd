package com.mhrahmankwoshik.passwd.termux

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.ConcurrentHashMap

/**
 * Receives command results from Termux. Not exported: only the PendingIntent Passwd hands to
 * Termux can reach it, so other apps can't feed it fake output.
 */
class TermuxResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_EXECUTION_ID, -1)
        val deferred = pending.remove(id) ?: return

        // Termux puts the result in a "result" bundle; fall back to top-level extras just in case.
        val bundle = intent.getBundleExtra(EXTRA_RESULT_BUNDLE) ?: intent.extras
        val stdout = bundle?.getString("stdout").orEmpty()
        val stderr = bundle?.getString("stderr").orEmpty()
        val exitCode = bundle?.getInt("exitCode", -1) ?: -1
        // Termux's Errno: -1 (Activity.RESULT_OK) means the command ran.
        val err = bundle?.getInt("err", ERRNO_SUCCESS) ?: ERRNO_SUCCESS
        val errmsg = bundle?.getString("errmsg")

        val error = if (err != ERRNO_SUCCESS) errmsg?.takeIf { it.isNotBlank() } ?: "Termux error $err" else null
        deferred.complete(CommandResult(stdout, stderr, exitCode, error))
    }

    companion object {
        const val EXTRA_EXECUTION_ID = "com.mhrahmankwoshik.passwd.EXECUTION_ID"
        private const val EXTRA_RESULT_BUNDLE = "result"
        private const val ERRNO_SUCCESS = -1

        internal val pending = ConcurrentHashMap<Int, CompletableDeferred<CommandResult>>()
    }
}
