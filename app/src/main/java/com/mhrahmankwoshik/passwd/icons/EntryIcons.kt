package com.mhrahmankwoshik.passwd.icons

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import com.mhrahmankwoshik.passwd.autofill.RememberedLogins
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Icons for entries, shared by every screen. An icon the user chose wins (an app's, an image from
 * the phone or one downloaded from the site); otherwise an installed app is matched by the entry's
 * name. With neither, [iconFor] is null and the list shows a letter.
 */
class EntryIcons private constructor(context: Context) {

    /** What the user picked for one entry. */
    sealed class Choice {
        data class App(val packageName: String) : Choice()
        /** A saved image: from the phone or the site. */
        object Image : Choice()
        object Letter : Choice()
    }

    private val appContext = context.applicationContext
    private val pm: PackageManager = appContext.packageManager
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val dir = File(appContext.noBackupFilesDir, "icons")

    /** Installed launcher apps, sorted by name, once [load] has run. */
    var apps: List<AppIconMatcher.App> = emptyList()
        private set
    private var remembered: Map<String, List<String>> = emptyMap()
    private var loaded = false
    private val matched = HashMap<String, String?>()
    private val appIcons = LruCache<String, Drawable>(64)
    private val images = LruCache<String, Drawable>(32)

    /** Reads the launcher apps and the apps entries were autofilled into; call again to refresh. */
    suspend fun load() {
        val (found, memory) = withContext(Dispatchers.IO) {
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val list = try {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcher, 0)
                    .map { it.activityInfo.applicationInfo }
                    .distinctBy { it.packageName }
                    .filter { it.packageName != appContext.packageName }
                    .map { AppIconMatcher.App(it.packageName, pm.getApplicationLabel(it).toString()) }
                    .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
            } catch (e: Exception) {
                emptyList()
            }
            val memory = RememberedLogins(appContext).all()
                .filter { it.target.startsWith("app:") }
                .sortedByDescending { it.usedAt }
                .groupBy({ it.entry }, { RememberedLogins.describeTarget(it.target) })
            list to memory
        }
        apps = found
        remembered = memory
        matched.clear()
        loaded = true
    }

    fun choice(entry: String): Choice? {
        val value = prefs.getString(entry, null) ?: return null
        return when {
            value.startsWith(APP) -> Choice.App(value.removePrefix(APP))
            value == IMAGE -> Choice.Image
            value == LETTER -> Choice.Letter
            else -> null
        }
    }

    fun iconFor(entry: String): Drawable? = when (val choice = choice(entry)) {
        is Choice.App -> appIcon(choice.packageName)
        Choice.Image -> image(entry)
        Choice.Letter -> null
        null -> if (!loaded) null else matched.getOrPut(entry) {
            AppIconMatcher.match(entry, apps, remembered[entry].orEmpty())
        }?.let { appIcon(it) }
    }

    fun appIcon(packageName: String): Drawable? {
        appIcons.get(packageName)?.let { return it }
        return try {
            pm.getApplicationIcon(packageName).also { appIcons.put(packageName, it) }
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }

    fun useApp(entry: String, packageName: String) = set(entry, APP + packageName)

    fun useLetter(entry: String) = set(entry, LETTER)

    /** Back to matching an installed app by name. */
    fun useAutomatic(entry: String) = set(entry, null)

    /** Saves [bitmap], scaled down, as [entry]'s icon. */
    suspend fun useImage(entry: String, bitmap: Bitmap) {
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            val scaled = scaleDown(bitmap, MAX_SIZE)
            val tmp = File(dir, fileName(entry) + ".tmp")
            tmp.outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
            tmp.renameTo(File(dir, fileName(entry)))
        }
        set(entry, IMAGE)
    }

    private fun set(entry: String, value: String?) {
        images.remove(entry)
        if (value != IMAGE) File(dir, fileName(entry)).delete()
        prefs.edit().apply { if (value == null) remove(entry) else putString(entry, value) }.apply()
    }

    private fun image(entry: String): Drawable? {
        images.get(entry)?.let { return it }
        val bitmap = BitmapFactory.decodeFile(File(dir, fileName(entry)).path) ?: return null
        return BitmapDrawable(appContext.resources, bitmap).also { images.put(entry, it) }
    }

    companion object {
        private const val PREFS = "passwd_entry_icons"
        private const val APP = "app:"
        private const val IMAGE = "image"
        private const val LETTER = "letter"
        private const val MAX_SIZE = 192

        @Volatile private var instance: EntryIcons? = null

        fun get(context: Context): EntryIcons =
            instance ?: synchronized(this) { instance ?: EntryIcons(context).also { instance = it } }

        /** Entry names may hold any character, so the file is named by a hash. */
        private fun fileName(entry: String): String =
            MessageDigest.getInstance("SHA-256").digest(entry.toByteArray())
                .joinToString("") { "%02x".format(it) } + ".png"

        fun scaleDown(bitmap: Bitmap, max: Int): Bitmap {
            val longest = maxOf(bitmap.width, bitmap.height)
            if (longest <= max) return bitmap
            val f = max.toFloat() / longest
            return Bitmap.createScaledBitmap(bitmap, (bitmap.width * f).toInt().coerceAtLeast(1), (bitmap.height * f).toInt().coerceAtLeast(1), true)
        }
    }
}
