package com.mhrahmankwoshik.passwd.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.mhrahmankwoshik.passwd.autofill.AutofillMatcher
import com.mhrahmankwoshik.passwd.termux.PassError
import com.mhrahmankwoshik.passwd.termux.TermuxRunner
import com.mhrahmankwoshik.passwd.termux.TermuxScripts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Gets a site's icon through `curl` in Termux, since Passwd itself has no network access. */
class FaviconFetcher(context: Context) {

    private val runner = TermuxRunner(context)

    sealed class Result {
        data class Success(val bitmap: Bitmap) : Result()
        data class Failure(val message: String) : Result()
    }

    suspend fun fetch(site: String): Result {
        val host = hostOf(site) ?: return Result.Failure("\"$site\" isn't a website address.")
        val result = runner.run(TermuxScripts.FAVICON, listOf(host), timeoutMs = TIMEOUT_MS)
        if (!result.isSuccess) {
            val message = when {
                result.error != null -> PassError.from(result).message
                result.exitCode == TermuxScripts.EXIT_CURL_MISSING || result.exitCode == TermuxScripts.EXIT_NO_ICON -> result.stderr.trim()
                else -> "Couldn't download the icon from $host (curl exited with ${result.exitCode})."
            }
            return Result.Failure(message.ifEmpty { "Couldn't download the icon from $host." })
        }
        val bitmap = withContext(Dispatchers.Default) {
            try {
                val bytes = Base64.decode(result.stdout.trim(), Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (e: IllegalArgumentException) {
                null
            }
        }
        return if (bitmap == null) Result.Failure("$host sent an icon Android can't read.") else Result.Success(bitmap)
    }

    companion object {
        private const val TIMEOUT_MS = 60_000L
        private val HOST = Regex("^[a-z0-9]([a-z0-9-]{0,62}\\.)+[a-z]{2,63}$")

        // "https://www.github.com/login" → "github.com". Wildcard patterns work too: a `*` before
        // or after the host, as in "*.google.com" or "google.com/" followed by `*`, gives
        // "google.com". Null for anything that isn't a host.
        fun hostOf(text: String): String? {
            val authority = text.trim().substringAfter("://")
                .split('/', '?', '#').first()
                .substringAfterLast('@')
                .replace("*", "")
                .trimStart('.')
            val host = AutofillMatcher.normalizeDomain(authority)
            return host.takeIf { HOST.matches(it) && ".." !in it }
        }
    }
}
