package com.mhrahmankwoshik.passwd.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.autofill.Dataset
import android.view.View
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.mhrahmankwoshik.passwd.R
import com.mhrahmankwoshik.passwd.autofill.AutofillForm
import com.mhrahmankwoshik.passwd.autofill.AutofillMatcher
import com.mhrahmankwoshik.passwd.autofill.AutofillSupport
import com.mhrahmankwoshik.passwd.autofill.FieldKind
import com.mhrahmankwoshik.passwd.autofill.FillOption
import com.mhrahmankwoshik.passwd.autofill.FillPlan
import com.mhrahmankwoshik.passwd.autofill.RememberedLogins
import com.mhrahmankwoshik.passwd.databinding.ActivityAutofillBinding
import com.mhrahmankwoshik.passwd.databinding.ItemBoxMappingBinding
import com.mhrahmankwoshik.passwd.icons.EntryIcons
import com.mhrahmankwoshik.passwd.pass.PassClient
import com.mhrahmankwoshik.passwd.pass.PassEntryParser
import com.mhrahmankwoshik.passwd.pass.PassField
import com.mhrahmankwoshik.passwd.pass.PassResult
import com.mhrahmankwoshik.passwd.pass.StoreListing
import com.mhrahmankwoshik.passwd.security.BiometricGate
import com.mhrahmankwoshik.passwd.security.Session
import com.mhrahmankwoshik.passwd.security.Unlocker
import kotlinx.coroutines.launch

/**
 * Opened by a Passwd autofill suggestion:
 * 1. unlock with fingerprint / screen lock if needed,
 * 2. take the entry the suggestion named, or let the user pick one,
 * 3. decrypt it in Termux,
 * 4. fill what was remembered for this site/app, or, the first time, ask which field goes into
 *    which box (pre-filled with a guess) and remember the answer.
 */
@RequiresApi(Build.VERSION_CODES.O)
class AutofillActivity : SecureActivity() {

    override val requiresUnlock = false

    private lateinit var binding: ActivityAutofillBinding
    private lateinit var form: AutofillForm
    private lateinit var pass: PassClient
    private lateinit var memory: RememberedLogins
    private var allEntries: List<String> = emptyList()
    private var matchingEntries: List<String> = emptyList()
    private var busy = false
    private val icons by lazy { EntryIcons.get(this) }
    private val adapter by lazy { EntriesAdapter(icons) { entry -> decrypt(entry) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        form = AutofillForm.readFrom(intent) ?: run { finish(); return }
        pass = PassClient(this)
        memory = RememberedLogins(this)
        binding = ActivityAutofillBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvTarget.text = describeTarget()
        binding.btnClose.setOnClickListener { finish() }
        binding.rvEntries.layoutManager = LinearLayoutManager(this)
        binding.rvEntries.adapter = adapter
        lifecycleScope.launch { icons.load(); adapter.refreshIcons() }
        binding.etSearch.doAfterTextChanged { render() }

        if (savedInstanceState == null) {
            if (Session.isUnlocked) start() else binding.root.post { unlock() }
        }
    }

    private val targetName: String get() = RememberedLogins.describeTarget(form.targetKey)

    private fun unlock() {
        showState("Unlock Passwd to fill this login.", getString(R.string.lock_unlock)) { unlock() }
        Unlocker.unlock(
            activity = this,
            onUnlocked = { start() },
            onFailure = { failure ->
                when (failure) {
                    is BiometricGate.Failure.Cancelled -> Unit
                    is BiometricGate.Failure.KeyInvalidated ->
                        showState("${failure.message} Open Passwd to set it up again.", null, null)
                    else -> showState(failure.message, getString(R.string.retry)) { unlock() }
                }
            }
        )
    }

    // ---- 2. Which entry ----

    private fun start() {
        intent.getStringExtra(EXTRA_ENTRY)?.let { decrypt(it); return }
        val cached = Session.entries
        if (cached != null) {
            showEntries(cached)
            return
        }
        setLoading(true, "Listing passwords in Termux…")
        lifecycleScope.launch {
            when (val result = pass.list()) {
                is PassResult.Success -> {
                    Session.entries = result.value
                    setLoading(false)
                    showEntries(result.value)
                }
                is PassResult.Failure -> {
                    setLoading(false)
                    showState(result.error.message, getString(R.string.retry)) { start() }
                }
            }
        }
    }

    private fun showEntries(entries: List<String>) {
        allEntries = entries
        matchingEntries = AutofillMatcher.matches(entries, form.trustedDomain, form.packageName)
        // One obvious match: take it straight away.
        if (matchingEntries.size == 1) {
            decrypt(matchingEntries.first())
            return
        }
        binding.tilSearch.visibility = View.VISIBLE
        render()
    }

    private fun render() {
        val query = binding.etSearch.text?.toString().orEmpty()
        val shown = when {
            query.isNotBlank() -> StoreListing.filter(allEntries, query)
            matchingEntries.isNotEmpty() -> matchingEntries
            else -> allEntries
        }
        adapter.submitList(shown)
        binding.tvListLabel.visibility = View.VISIBLE
        binding.tvListLabel.text = when {
            query.isNotBlank() -> "${shown.size} found"
            matchingEntries.isNotEmpty() -> "Matches for $targetName"
            else -> "No entry is named after ${form.trustedDomain ?: "this app"}. Pick one:"
        }
        if (shown.isEmpty()) showState(getString(R.string.entries_no_match), null, null)
        else binding.stateBox.visibility = View.GONE
    }

    // ---- 3. Decrypt ----

    private fun decrypt(entry: String) {
        if (busy) return
        val passphrase = Session.passphrase() ?: return unlock()
        setLoading(true, "Decrypting ${StoreListing.name(entry)}…")
        lifecycleScope.launch {
            val result = pass.show(entry, passphrase)
            setLoading(false)
            when (result) {
                is PassResult.Success -> plan(entry, PassEntryParser.parse(result.value))
                is PassResult.Failure -> showState(result.error.message, getString(R.string.retry)) { decrypt(entry) }
            }
        }
    }

    // ---- 4. What goes where ----

    private fun plan(entry: String, fields: List<PassField>) {
        val options = FillPlan.options(entry, fields, nowSeconds())
        if (options.isEmpty()) {
            showState("${StoreListing.name(entry)} has nothing to fill.", null, null)
            return
        }
        // Remembered for this site/app: fill exactly that, no questions.
        val remembered = memory.find(form.targetKey, entry)
        if (remembered != null) {
            val values = FillPlan.resolve(form.signatures, remembered.mapping, options)
            if (values.isNotEmpty()) {
                memory.touch(form.targetKey, entry)
                finishWith(entry, values)
                return
            }
            // The page changed since: none of the remembered boxes is here. Ask again.
        }
        showMapping(entry, fields, options, remembered?.mapping.orEmpty())
    }

    private fun showMapping(entry: String, fields: List<PassField>, options: List<FillOption>, rememberedMapping: Map<String, String>) {
        binding.tilSearch.visibility = View.GONE
        binding.tvListLabel.visibility = View.GONE
        binding.rvEntries.visibility = View.GONE
        binding.stateBox.visibility = View.GONE
        binding.mappingPanel.visibility = View.VISIBLE
        binding.tvMappingTitle.text = "Fill ${StoreListing.name(entry)} on $targetName"
        binding.cbRemember.text = "Remember for $targetName"

        val guesses = FillPlan.guess(form.boxes.map { it.guess }, options)
        val items = listOf(getString(R.string.autofill_leave_empty)) + options.map { it.preview }
        val choices = IntArray(form.boxes.size) // 0 = leave empty, i = options[i - 1]
        binding.boxContainer.removeAllViews()

        form.boxes.forEachIndexed { index, box ->
            val row = ItemBoxMappingBinding.inflate(layoutInflater, binding.boxContainer, true)
            row.tvBox.text = box.description
            row.tvBoxHint.text = when (box.guess) {
                FieldKind.USERNAME -> "Looks like a username box"
                FieldKind.PASSWORD -> "Looks like a password box"
                FieldKind.OTP -> "Looks like a one-time code box"
                null -> "Other text box"
            }
            val preferredKey = rememberedMapping[box.signature] ?: guesses[index]
            choices[index] = options.indexOfFirst { it.key == preferredKey } + 1 // -1 + 1 = leave empty
            row.actvOption.setSimpleItems(items.toTypedArray())
            row.actvOption.setText(items[choices[index]], false)
            row.actvOption.setOnItemClickListener { _, _, position, _ -> choices[index] = position }
        }

        binding.btnFill.setOnClickListener {
            // Recompute so one-time codes are current, not from when the screen opened.
            val fresh = FillPlan.options(entry, fields, nowSeconds()).associateBy { it.key }
            val chosen = form.boxes.indices.mapNotNull { i ->
                val option = options.getOrNull(choices[i] - 1) ?: return@mapNotNull null
                fresh[option.key]?.let { i to it }
            }
            if (chosen.isEmpty()) {
                Toast.makeText(this, "Choose what goes into at least one box", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (binding.cbRemember.isChecked) {
                memory.remember(form.targetKey, entry, chosen.associate { (i, option) -> form.boxes[i].signature to option.key })
            }
            finishWith(entry, chosen.associate { (i, option) -> i to option.value })
        }
    }

    /** Hands the values (box index → text) to the browser/app and closes. */
    @Suppress("DEPRECATION") // Dataset.Builder(RemoteViews) keeps API 26-32 support
    private fun finishWith(entry: String, values: Map<Int, String>) {
        val builder = Dataset.Builder(AutofillSupport.presentation(this, StoreListing.name(entry), "Passwd"))
        values.forEach { (index, value) -> builder.setValue(form.boxes[index].id, AutofillValue.forText(value)) }
        setResult(Activity.RESULT_OK, Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, builder.build()))
        finish()
    }

    private fun nowSeconds() = System.currentTimeMillis() / 1000

    private fun describeTarget(): String {
        val appName = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(form.packageName, 0)).toString()
        } catch (e: Exception) {
            form.packageName
        }
        return form.trustedDomain?.let { "$it · $appName" } ?: appName
    }

    private fun setLoading(loading: Boolean, text: String = "") {
        busy = loading
        binding.loadingBox.visibility = if (loading) View.VISIBLE else View.GONE
        binding.tvLoading.text = text
        if (loading) binding.stateBox.visibility = View.GONE
        binding.rvEntries.alpha = if (loading) 0.3f else 1f
    }

    private fun showState(message: String, action: String?, onAction: (() -> Unit)?) {
        binding.stateBox.visibility = View.VISIBLE
        binding.tvState.text = message
        binding.btnStateAction.visibility = if (action == null) View.GONE else View.VISIBLE
        binding.btnStateAction.text = action
        binding.btnStateAction.setOnClickListener { onAction?.invoke() }
    }

    companion object {
        private const val EXTRA_ENTRY = "autofill_entry"

        fun intent(context: Context, form: AutofillForm, entry: String?): Intent =
            form.writeTo(Intent(context, AutofillActivity::class.java)).putExtra(EXTRA_ENTRY, entry)
    }
}
