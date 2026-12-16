package com.mhrahmankwoshik.passwd.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.mhrahmankwoshik.passwd.R
import com.mhrahmankwoshik.passwd.databinding.ActivityEntriesBinding
import com.mhrahmankwoshik.passwd.icons.EntryIcons
import com.mhrahmankwoshik.passwd.pass.PassClient
import com.mhrahmankwoshik.passwd.pass.PassResult
import com.mhrahmankwoshik.passwd.pass.StoreListing
import com.mhrahmankwoshik.passwd.security.Session
import com.mhrahmankwoshik.passwd.termux.PassError
import com.mhrahmankwoshik.passwd.util.TermuxUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Every entry in the store, searchable. Listing needs no passphrase; opening an entry does. */
class EntriesActivity : SecureActivity() {

    private lateinit var binding: ActivityEntriesBinding
    private lateinit var pass: PassClient
    private val icons by lazy { EntryIcons.get(this) }
    private val iconPicker: IconPicker = IconPicker(this) { adapter.refreshIcons() }
    private val adapter: EntriesAdapter by lazy {
        EntriesAdapter(icons, onLongClick = { entry -> iconPicker.show(entry) }) { entry ->
            startActivity(Intent(this, EntryActivity::class.java).putExtra(EntryActivity.EXTRA_ENTRY, entry))
        }
    }
    private var loadJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEntriesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        pass = PassClient(this)

        binding.rvEntries.layoutManager = LinearLayoutManager(this)
        binding.rvEntries.adapter = adapter
        binding.etSearch.doAfterTextChanged { render() }
        binding.btnRefresh.setOnClickListener { load() }
        binding.btnLock.setOnClickListener { lockNow() }
        binding.btnSettings.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }

        if (!Session.isUnlocked) return // onResume sends us to the lock screen
        if (Session.entries == null) load() else render()
    }

    override fun onResume() {
        super.onResume()
        // Icons may have been changed on an entry's screen, or apps installed meanwhile.
        lifecycleScope.launch { icons.load(); adapter.refreshIcons() }
        // The store path may have changed in Settings, which drops the cached list.
        if (Session.isUnlocked && Session.entries == null && loadJob?.isActive != true) load()
    }

    private fun load() {
        loadJob?.cancel()
        binding.progress.visibility = View.VISIBLE
        binding.stateBox.visibility = View.GONE
        loadJob = lifecycleScope.launch {
            when (val result = pass.list()) {
                is PassResult.Success -> {
                    Session.entries = result.value
                    binding.progress.visibility = View.GONE
                    render()
                }
                is PassResult.Failure -> {
                    binding.progress.visibility = View.GONE
                    showError(result.error)
                }
            }
        }
    }

    private fun render() {
        val all = Session.entries ?: return
        val shown = StoreListing.filter(all, binding.etSearch.text?.toString().orEmpty())
        adapter.submitList(shown)
        binding.tvCount.text = if (shown.size == all.size) "${all.size} entries" else "${shown.size} of ${all.size}"
        when {
            all.isEmpty() -> showState(getString(R.string.entries_empty), null, null)
            shown.isEmpty() -> showState(getString(R.string.entries_no_match), null, null)
            else -> binding.stateBox.visibility = View.GONE
        }
    }

    private fun showError(error: PassError) {
        adapter.submitList(emptyList())
        binding.tvCount.text = ""
        when (error.kind) {
            PassError.Kind.NO_PERMISSION -> showState(error.message, "Grant permission") { TermuxUtils.openAppPermissionSettings(this) }
            PassError.Kind.TERMUX_BLOCKED, PassError.Kind.TIMEOUT, PassError.Kind.PASS_MISSING ->
                showState(error.message, "Open Termux") { TermuxUtils.openOrInstallTermux(this) }
            PassError.Kind.STORE_MISSING -> showState(error.message, getString(R.string.settings)) {
                startActivity(Intent(this, SettingsActivity::class.java))
            }
            else -> showState(error.message, getString(R.string.retry)) { load() }
        }
    }

    private fun showState(message: String, action: String?, onAction: (() -> Unit)?) {
        binding.stateBox.visibility = View.VISIBLE
        binding.tvState.text = message
        binding.btnStateAction.visibility = if (action == null) View.GONE else View.VISIBLE
        binding.btnStateAction.text = action
        binding.btnStateAction.setOnClickListener { onAction?.invoke() }
    }
}
