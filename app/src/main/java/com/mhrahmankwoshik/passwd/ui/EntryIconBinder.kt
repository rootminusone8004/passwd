package com.mhrahmankwoshik.passwd.ui

import android.content.res.ColorStateList
import android.view.View
import com.mhrahmankwoshik.passwd.R
import com.mhrahmankwoshik.passwd.databinding.ViewEntryIconBinding
import com.mhrahmankwoshik.passwd.icons.AppIconMatcher
import com.mhrahmankwoshik.passwd.icons.EntryIcons
import com.mhrahmankwoshik.passwd.pass.StoreListing

/** Shows [entry]'s icon, or a letter in a color of its own when it has none. */
internal fun ViewEntryIconBinding.bind(entry: String, icons: EntryIcons) {
    val icon = icons.iconFor(entry)
    ivIcon.setImageDrawable(icon)
    ivIcon.visibility = if (icon == null) View.GONE else View.VISIBLE
    tvInitial.visibility = if (icon == null) View.VISIBLE else View.INVISIBLE
    if (icon != null) return
    // Letter and color from the site when the entry is named after one, so every
    // "github.com/…" login looks alike.
    val key = avatarKey(entry)
    tvInitial.text = key.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•"
    val colors = root.resources.getIntArray(R.array.avatar_colors)
    if (colors.isNotEmpty()) {
        tvInitial.backgroundTintList = ColorStateList.valueOf(colors[Math.floorMod(key.lowercase().hashCode(), colors.size)])
    }
}

private fun avatarKey(entry: String): String =
    entry.split('/').reversed()
        .filter { '.' in it && '@' !in it }
        .firstNotNullOfOrNull { AppIconMatcher.siteName(it) }
        ?: StoreListing.name(entry)
