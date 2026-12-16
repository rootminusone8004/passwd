package com.mhrahmankwoshik.passwd.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mhrahmankwoshik.passwd.R
import com.mhrahmankwoshik.passwd.databinding.DialogAppPickerBinding
import com.mhrahmankwoshik.passwd.databinding.ItemAppChoiceBinding
import com.mhrahmankwoshik.passwd.icons.AppIconMatcher
import com.mhrahmankwoshik.passwd.icons.EntryIcons
import com.mhrahmankwoshik.passwd.icons.FaviconFetcher
import com.mhrahmankwoshik.passwd.pass.StoreListing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lets the user change an entry's icon: an installed app's, an image from the phone, the site's own
 * icon (downloaded by Termux), the first letter, or back to automatic. Create it while the activity
 * is being created: it registers for the image picker's result.
 */
internal class IconPicker(private val activity: AppCompatActivity, private val onChanged: (String) -> Unit) {

    private val icons by lazy { EntryIcons.get(activity) }
    private var pendingEntry: String? = null

    private val pickImage = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val entry = pendingEntry ?: return@registerForActivityResult
        pendingEntry = null
        if (uri != null) saveImage(entry, uri)
    }

    /** @param site the entry's website, e.g. from its decrypted `url:` field, if known */
    fun show(entry: String, site: String? = null) {
        val host = (site?.let { FaviconFetcher.hostOf(it) }) ?: siteFromName(entry)
        val options = buildList {
            add((if (host != null) "Icon from $host" else "Icon from a website") to { askSite(entry, host) })
            add("Icon of an installed app" to { pickApp(entry) })
            add("Image from your phone" to { pendingEntry = entry; pickImage.launch(arrayOf("image/*")) })
            add("First letter" to { icons.useLetter(entry); onChanged(entry) })
            if (icons.choice(entry) != null) add("Automatic" to { icons.useAutomatic(entry); onChanged(entry) })
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle("Icon for ${StoreListing.name(entry)}")
            .setItems(options.map { it.first }.toTypedArray()) { _, which -> options[which].second() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun askSite(entry: String, host: String?) {
        val input = EditText(activity).apply {
            setText(host.orEmpty())
            hint = "example.com"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            isSingleLine = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            setTextColor(activity.getColor(R.color.textPrimary))
        }
        val box = FrameLayout(activity).apply {
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, 0, pad, 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle("Icon from a website")
            .setMessage(R.string.icon_website_hint)
            .setView(box)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton("Download") { _, _ -> download(entry, input.text.toString()) }
            .show()
    }

    private fun download(entry: String, site: String) {
        val host = FaviconFetcher.hostOf(site)
        if (host == null) {
            Toast.makeText(activity, "\"$site\" isn't a website address.", Toast.LENGTH_SHORT).show()
            return
        }
        val progress = MaterialAlertDialogBuilder(activity)
            .setMessage("Downloading the icon of $host in Termux…")
            .setCancelable(false)
            .show()
        activity.lifecycleScope.launch {
            val result = FaviconFetcher(activity).fetch(host)
            progress.dismiss()
            when (result) {
                is FaviconFetcher.Result.Success -> {
                    icons.useImage(entry, result.bitmap)
                    onChanged(entry)
                }
                is FaviconFetcher.Result.Failure -> MaterialAlertDialogBuilder(activity)
                    .setTitle("No icon")
                    .setMessage(result.message)
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            }
        }
    }

    private fun pickApp(entry: String) {
        val binding = DialogAppPickerBinding.inflate(activity.layoutInflater)
        val adapter = AppsAdapter(icons)
        binding.lvApps.adapter = adapter
        binding.etFilter.doAfterTextChanged { adapter.filter(it?.toString().orEmpty()) }
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle("Icon of an installed app")
            .setView(binding.root)
            .setNegativeButton(R.string.cancel, null)
            .show()
        binding.lvApps.setOnItemClickListener { _, _, position, _ ->
            icons.useApp(entry, adapter.getItem(position).packageName)
            onChanged(entry)
            dialog.dismiss()
        }
        activity.lifecycleScope.launch {
            if (icons.apps.isEmpty()) icons.load()
            adapter.filter(binding.etFilter.text?.toString().orEmpty())
        }
    }

    private fun saveImage(entry: String, uri: Uri) {
        activity.lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) { decode(uri) }
            if (bitmap == null) {
                Toast.makeText(activity, "Couldn't read that image.", Toast.LENGTH_SHORT).show()
                return@launch
            }
            icons.useImage(entry, bitmap)
            onChanged(entry)
        }
    }

    /** Decodes the picked image at about the size an icon needs, so a large photo can't run out of memory. */
    private fun decode(uri: Uri): Bitmap? = try {
        val resolver = activity.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 256) sample *= 2
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
    } catch (e: Exception) {
        null
    }

    private fun siteFromName(entry: String): String? =
        entry.split('/').reversed().firstNotNullOfOrNull { segment ->
            if ('.' in segment && '@' !in segment) FaviconFetcher.hostOf(segment) else null
        }

    private class AppsAdapter(private val icons: EntryIcons) : BaseAdapter() {
        private var shown: List<AppIconMatcher.App> = emptyList()

        fun filter(query: String) {
            val q = query.trim().lowercase()
            shown = if (q.isEmpty()) icons.apps
            else icons.apps.filter { q in it.label.lowercase() || q in it.packageName.lowercase() }
            notifyDataSetChanged()
        }

        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val b = convertView?.tag as? ItemAppChoiceBinding
                ?: ItemAppChoiceBinding.inflate(android.view.LayoutInflater.from(parent.context), parent, false).also { it.root.tag = it }
            val app = shown[position]
            b.tvApp.text = app.label
            b.ivApp.setImageDrawable(icons.appIcon(app.packageName))
            return b.root
        }
    }
}
