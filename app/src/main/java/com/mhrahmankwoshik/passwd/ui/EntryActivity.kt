package com.mhrahmankwoshik.passwd.ui

import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mhrahmankwoshik.passwd.R
import com.mhrahmankwoshik.passwd.databinding.ActivityEntryBinding
import com.mhrahmankwoshik.passwd.databinding.ItemFieldBinding
import com.mhrahmankwoshik.passwd.icons.EntryIcons
import com.mhrahmankwoshik.passwd.pass.OtpAuth
import com.mhrahmankwoshik.passwd.pass.PassClient
import com.mhrahmankwoshik.passwd.pass.PassEntryParser
import com.mhrahmankwoshik.passwd.pass.PassField
import com.mhrahmankwoshik.passwd.pass.PassResult
import com.mhrahmankwoshik.passwd.pass.StoreListing
import com.mhrahmankwoshik.passwd.security.Session
import com.mhrahmankwoshik.passwd.termux.PassError
import com.mhrahmankwoshik.passwd.util.ClipboardHelper
import com.mhrahmankwoshik.passwd.util.TermuxUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One decrypted entry: every field is a card; tap it to copy. */
class EntryActivity : SecureActivity() {

    private lateinit var binding: ActivityEntryBinding
    private lateinit var entry: String
    private val adapter = FieldsAdapter { field, value -> copy(field, value) }
    private val icons by lazy { EntryIcons.get(this) }
    private val iconPicker = IconPicker(this) { binding.icon.bind(entry, icons) }
    /** The entry's `url:` field once decrypted, to offer that site's icon. */
    private var site: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEntryBinding.inflate(layoutInflater)
        setContentView(binding.root)
        entry = intent.getStringExtra(EXTRA_ENTRY) ?: run { finish(); return }

        binding.tvTitle.text = StoreListing.name(entry)
        binding.tvPath.text = entry
        binding.icon.bind(entry, icons)
        binding.icon.root.apply {
            contentDescription = getString(R.string.icon_change)
            foreground = getDrawable(TypedValue().also {
                theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, it, true)
            }.resourceId)
            setOnClickListener { iconPicker.show(entry, site) }
        }
        lifecycleScope.launch { icons.load(); binding.icon.bind(entry, icons) }
        binding.btnBack.setOnClickListener { finish() }
        binding.btnLock.setOnClickListener { lockNow() }
        binding.rvFields.layoutManager = LinearLayoutManager(this)
        binding.rvFields.adapter = adapter

        // Refresh one-time codes every second while visible.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    adapter.tickOtp()
                    delay(1000 - System.currentTimeMillis() % 1000)
                }
            }
        }

        if (Session.isUnlocked) decrypt()
    }

    override fun onDestroy() {
        adapter.clear()
        super.onDestroy()
    }

    private fun decrypt() {
        val passphrase = Session.passphrase() ?: return
        binding.loadingBox.visibility = View.VISIBLE
        binding.stateBox.visibility = View.GONE
        lifecycleScope.launch {
            val result = PassClient(this@EntryActivity).show(entry, passphrase)
            binding.loadingBox.visibility = View.GONE
            when (result) {
                is PassResult.Success -> {
                    val fields = PassEntryParser.parse(result.value)
                    site = fields.firstOrNull { it.kind == PassField.Kind.URL }?.value
                    if (fields.isEmpty()) showState(getString(R.string.entry_empty), null, null)
                    adapter.submit(fields)
                }
                is PassResult.Failure -> showError(result.error)
            }
        }
    }

    private fun showError(error: PassError) = when (error.kind) {
        PassError.Kind.BAD_PASSPHRASE -> showState(
            "${error.message} If you changed it in Termux, save the new one here.",
            getString(R.string.entry_update_passphrase)
        ) {
            startActivity(Intent(this, SetupActivity::class.java).putExtra(SetupActivity.EXTRA_FROM_SETTINGS, true))
        }
        PassError.Kind.NO_PERMISSION -> showState(error.message, "Grant permission") { TermuxUtils.openAppPermissionSettings(this) }
        PassError.Kind.TERMUX_BLOCKED, PassError.Kind.TIMEOUT -> showState(error.message, "Open Termux") { TermuxUtils.openOrInstallTermux(this) }
        else -> showState(error.message, getString(R.string.retry)) { decrypt() }
    }

    private fun showState(message: String, action: String?, onAction: (() -> Unit)?) {
        binding.stateBox.visibility = View.VISIBLE
        binding.tvState.text = message
        binding.btnStateAction.visibility = if (action == null) View.GONE else View.VISIBLE
        binding.btnStateAction.text = action
        binding.btnStateAction.setOnClickListener { onAction?.invoke() }
    }

    private fun copy(field: PassField, value: String) {
        binding.root.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        val sensitive = field.isMasked || field.kind == PassField.Kind.OTP
        ClipboardHelper.copy(this, field.label.replaceFirstChar { it.uppercase() }, value, sensitive)
    }

    companion object {
        const val EXTRA_ENTRY = "entry"
    }
}

private class FieldsAdapter(
    private val onCopy: (PassField, String) -> Unit
) : RecyclerView.Adapter<FieldsAdapter.Holder>() {

    private class Row(val field: PassField, val otp: OtpAuth?, var revealed: Boolean = false)

    class Holder(val binding: ItemFieldBinding) : RecyclerView.ViewHolder(binding.root)

    private var rows: List<Row> = emptyList()

    fun submit(fields: List<PassField>) {
        rows = fields.map { field ->
            Row(field, if (field.kind == PassField.Kind.OTP) OtpAuth.parse(field.value) else null)
        }
        notifyDataSetChanged()
    }

    fun clear() {
        rows = emptyList()
    }

    fun tickOtp() {
        rows.forEachIndexed { index, row -> if (row.otp != null) notifyItemChanged(index, TICK) }
    }

    override fun getItemCount() = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemFieldBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains(TICK)) bindOtp(holder, rows[position]) else onBindViewHolder(holder, position)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = rows[position]
        val field = row.field
        val b = holder.binding
        b.tvLabel.text = field.label
        b.otpProgress.visibility = if (row.otp != null) View.VISIBLE else View.GONE

        when {
            row.otp != null -> {
                b.btnReveal.visibility = View.GONE
                b.tvValue.textSize = 26f
                b.tvValue.maxLines = 1
                bindOtp(holder, row)
            }
            field.kind == PassField.Kind.OTP -> {
                // An otpauth URI Passwd can't compute (e.g. HOTP): keep it hidden but copyable.
                bindMasked(holder, row, "otpauth URI")
            }
            field.isMasked -> bindMasked(holder, row, null)
            else -> {
                b.btnReveal.visibility = View.GONE
                b.tvValue.textSize = 16f
                b.tvValue.maxLines = if (field.kind == PassField.Kind.NOTES) Int.MAX_VALUE else 3
                b.tvValue.text = field.value
            }
        }

        val copy = View.OnClickListener { onCopy(field, currentValue(row)) }
        b.root.setOnClickListener(copy)
        b.btnCopy.setOnClickListener(copy)
    }

    private fun bindMasked(holder: Holder, row: Row, hint: String?) {
        val b = holder.binding
        b.btnReveal.visibility = View.VISIBLE
        b.btnReveal.setImageResource(if (row.revealed) R.drawable.ic_visibility_off else R.drawable.ic_visibility)
        b.tvValue.textSize = 16f
        b.tvValue.maxLines = Int.MAX_VALUE
        b.tvValue.text = if (row.revealed) row.field.value else hint?.let { "$MASK  ($it)" } ?: MASK
        b.btnReveal.setOnClickListener {
            row.revealed = !row.revealed
            @Suppress("DEPRECATION") val pos = holder.adapterPosition
            if (pos != RecyclerView.NO_POSITION) notifyItemChanged(pos)
        }
    }

    private fun bindOtp(holder: Holder, row: Row) {
        val otp = row.otp ?: return
        val (code, remaining) = otp.codeAt(System.currentTimeMillis() / 1000)
        holder.binding.tvValue.text = code.chunked(if (code.length == 8) 4 else 3).joinToString(" ")
        holder.binding.otpProgress.setProgressCompat(remaining * 1000 / otp.period, false)
        val who = listOfNotNull(otp.issuer, otp.account).joinToString(" · ").ifEmpty { null }
        holder.binding.tvLabel.text = listOfNotNull(row.field.label, who, "${remaining}s").joinToString(" · ")
    }

    private fun currentValue(row: Row): String =
        row.otp?.codeAt(System.currentTimeMillis() / 1000)?.first ?: row.field.value

    companion object {
        private const val MASK = "••••••••••"
        private val TICK = Any()
    }
}
