package com.mhrahmankwoshik.passwd.termux

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.mhrahmankwoshik.passwd.util.TermuxUtils
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

/**
 * Runs bash scripts in Termux through its RUN_COMMAND service and waits for the result, which
 * Termux sends back through a PendingIntent to [TermuxResultReceiver]. No sockets, no network.
 */
class TermuxRunner(context: Context) {

    private val context = context.applicationContext

    /**
     * @param args positional parameters for [script] ($1, $2, …)
     * @param stdin written to the script's stdin; used for the master passphrase
     */
    suspend fun run(
        script: String,
        args: List<String> = emptyList(),
        stdin: String? = null,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS
    ): CommandResult {
        if (!TermuxUtils.isTermuxInstalled(context)) {
            return CommandResult.failure("Termux is not installed.")
        }
        if (!TermuxUtils.hasRunCommandPermission(context)) {
            return CommandResult.failure("$NO_PERMISSION_PREFIX Allow Passwd to run commands in Termux (Settings → Apps → Passwd → Permissions).")
        }

        val id = nextId.incrementAndGet()
        val deferred = CompletableDeferred<CommandResult>()
        TermuxResultReceiver.pending[id] = deferred
        try {
            val callback = Intent(context, TermuxResultReceiver::class.java)
                .putExtra(TermuxResultReceiver.EXTRA_EXECUTION_ID, id)
            val flags = PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val pendingIntent = PendingIntent.getBroadcast(context, id, callback, flags)

            val intent = Intent().apply {
                setClassName(TermuxUtils.PACKAGE_TERMUX, "com.termux.app.RunCommandService")
                action = "com.termux.RUN_COMMAND"
                putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
                // bash -c SCRIPT NAME ARGS...: NAME becomes $0, ARGS become $1...
                putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", script, "passwd") + args)
                putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home")
                putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
                putExtra("com.termux.RUN_COMMAND_COMMAND_LABEL", "Passwd")
                if (stdin != null) putExtra("com.termux.RUN_COMMAND_STDIN", stdin)
                putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", pendingIntent)
            }

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: SecurityException) {
                return CommandResult.failure("$NO_PERMISSION_PREFIX ${e.message}")
            } catch (e: Exception) {
                return CommandResult.failure("Could not reach Termux (${e.javaClass.simpleName}): ${e.message}")
            }

            return withTimeoutOrNull(timeoutMs) { deferred.await() }
                ?: CommandResult.failure("$TIMEOUT_PREFIX Termux did not answer within ${timeoutMs / 1000} s. Open Termux once, then try again.")
        } finally {
            TermuxResultReceiver.pending.remove(id)
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 20_000L
        const val NO_PERMISSION_PREFIX = "Permission needed:"
        const val TIMEOUT_PREFIX = "Timed out:"

        // Start from the clock so request codes from a previous process are never reused.
        private val nextId = AtomicInteger((System.currentTimeMillis() % 1_000_000).toInt())
    }
}
