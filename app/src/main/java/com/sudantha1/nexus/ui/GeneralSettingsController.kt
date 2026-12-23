package com.sudantha1.nexus.ui

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.materialswitch.MaterialSwitch
import com.sudantha1.nexus.R
import com.sudantha1.nexus.data.AppDataManager
import com.sudantha1.nexus.model.ClearDataSelection
import com.sudantha1.nexus.model.DownloadManagerMode
import com.sudantha1.nexus.model.OrientationMode
import com.sudantha1.nexus.model.SearchEngine
import com.sudantha1.nexus.model.UrlDisplayMode
import com.sudantha1.nexus.model.UserAgentPreset

class GeneralSettingsController(
    private val context: Context,
    private val hostContainer: FrameLayout,
    private val dataManager: AppDataManager,
    private val getCurrentSearchEngine: () -> SearchEngine,
    private val onSearchEngineChanged: (SearchEngine) -> Unit,
    private val onOpenAdBlocking: () -> Unit,
    private val onClearDataRequested: (ClearDataSelection) -> Unit,
    private val onSettingsApplied: () -> Unit,
    private val onClosed: () -> Unit
) {
    private var rootView: LinearLayout? = null
    private var currentSubScreen: SubScreen = SubScreen.GENERAL

    private enum class SubScreen {
        GENERAL,
        USER_AGENT,
        NIGHT_MODE,
        TOOLBARS,
        CUSTOMIZE_MENU,
        SEARCH_SETTINGS
    }

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).toInt()

    val isVisible: Boolean
        get() = rootView?.isVisible == true

    fun open() {
        currentSubScreen = SubScreen.GENERAL
        renderCurrentScreen()
    }

    fun openUserAgentDirect() {
        currentSubScreen = SubScreen.USER_AGENT
        renderCurrentScreen()
    }

    fun openCustomizeMenuDirect() {
        currentSubScreen = SubScreen.CUSTOMIZE_MENU
        renderCurrentScreen()
    }

    fun showClearDataDialog(
        title: String = "Clear data",
        initial: ClearDataSelection = ClearDataSelection(),
        onConfirm: (ClearDataSelection) -> Unit
    ) {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_dialog_card)
            setPadding(dp(20), dp(20), dp(20), dp(14))
        }
        val tvTitle = TextView(context).apply {
            text = title
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setPadding(0, 0, 0, dp(10))
        }
        card.addView(tvTitle)

        fun makeCheck(label: String, checked: Boolean): CheckBox = CheckBox(context).apply {
            text = label
            isChecked = checked
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            textSize = 14f
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }

        val cbCache = makeCheck("Cache", initial.cache)
        val cbForm = makeCheck("Form data", initial.formData)
        val cbHistory = makeCheck("History", initial.history)
        val cbWebStorage = makeCheck("Web storage", initial.webStorage)
        val cbCookies = makeCheck("Cookies (Login status)", initial.cookies)
        val cbAppCache = makeCheck("App cache", initial.appCache)

        listOf(cbCache, cbForm, cbHistory, cbWebStorage, cbCookies, cbAppCache).forEach {
            card.addView(it)
        }

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(12), 0, 0)
        }
        val btnCancel = TextView(context).apply {
            text = "Cancel"
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(16), dp(10), dp(16), dp(10))
        }
        val btnOk = TextView(context).apply {
            text = "OK"
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(16), dp(10), dp(16), dp(10))
        }
        btnRow.addView(btnCancel)
        btnRow.addView(btnOk)
        card.addView(btnRow)

        val dialog = AlertDialog.Builder(context).setView(card).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        btnCancel.setOnClickListener { dialog.dismiss() }
        btnOk.setOnClickListener {
            dialog.dismiss()
            onConfirm(
                ClearDataSelection(
                    cache = cbCache.isChecked,
                    formData = cbForm.isChecked,
                    history = cbHistory.isChecked,
                    webStorage = cbWebStorage.isChecked,
                    cookies = cbCookies.isChecked,
                    appCache = cbAppCache.isChecked
                )
            )
        }
        dialog.show()
    }

    fun showOrientationDialog() {
        val modes = OrientationMode.entries
        val current = dataManager.getOrientationMode()
        val labels = modes.map { it.label }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Orientation")
            .setSingleChoiceItems(labels, modes.indexOf(current)) { dialog, which ->
                dataManager.setOrientationMode(modes[which])
                onSettingsApplied()
                dialog.dismiss()
                if (isVisible) renderCurrentScreen()
            }
            .show()
    }

    fun handleBack(): Boolean {
        if (!isVisible) return false
        if (currentSubScreen != SubScreen.GENERAL) {
            currentSubScreen = SubScreen.GENERAL
            renderCurrentScreen()
            return true
        }
        close()
        return true
    }

    fun close() {
        hostContainer.removeAllViews()
        hostContainer.isVisible = false
        rootView = null
        onClosed()
    }

    private fun renderCurrentScreen() {
        val title = when (currentSubScreen) {
            SubScreen.GENERAL -> "General"
            SubScreen.USER_AGENT -> "User-agent"
            SubScreen.NIGHT_MODE -> "Night mode"
            SubScreen.TOOLBARS -> "Toolbars settings"
            SubScreen.CUSTOMIZE_MENU -> "Customize menu"
            SubScreen.SEARCH_SETTINGS -> "Search settings"
        }

        val root = LinearLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(context, R.color.bg_base))
            isClickable = true
            isFocusable = true
        }

        // Top Bar
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_glass_bar)
            setPadding(dp(8), 0, dp(12), 0)
        }
        val btnBack = ImageButton(context).apply {
            setImageResource(R.drawable.ic_back)
            setBackgroundColor(0)
            contentDescription = "Back"
            setOnClickListener { handleBack() }
        }
        val tvTitle = TextView(context).apply {
            text = title
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setPadding(dp(10), 0, 0, 0)
        }
        topBar.addView(btnBack, LinearLayout.LayoutParams(dp(40), dp(40)))
        topBar.addView(tvTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (currentSubScreen == SubScreen.USER_AGENT) {
            val btnAddUa = ImageButton(context).apply {
                setImageResource(R.drawable.ic_add)
                setBackgroundColor(0)
                contentDescription = "Custom UA"
                setOnClickListener { showCustomUaDialog() }
            }
            topBar.addView(btnAddUa, LinearLayout.LayoutParams(dp(40), dp(40)))
        } else if (currentSubScreen == SubScreen.CUSTOMIZE_MENU) {
            val btnReset = TextView(context).apply {
                text = "RESET"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                setPadding(dp(12), dp(8), dp(6), dp(8))
                setOnClickListener {
                    dataManager.setHiddenMenuIds(emptySet())
                    onSettingsApplied()
                    renderCurrentScreen()
                    Toast.makeText(context, "Menu reset to default", Toast.LENGTH_SHORT).show()
                }
            }
            topBar.addView(btnReset)
        }

        root.addView(topBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)))

        val scroll = ScrollView(context).apply { overScrollMode = View.OVER_SCROLL_NEVER }
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(24))
        }

        when (currentSubScreen) {
            SubScreen.GENERAL -> populateGeneral(body)
            SubScreen.USER_AGENT -> populateUserAgent(body)
            SubScreen.NIGHT_MODE -> populateNightMode(body)
            SubScreen.TOOLBARS -> populateToolbars(body)
            SubScreen.CUSTOMIZE_MENU -> populateCustomizeMenu(body)
            SubScreen.SEARCH_SETTINGS -> populateSearchSettings(body)
        }

        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        hostContainer.removeAllViews()
        hostContainer.addView(root)
        hostContainer.isVisible = true
        rootView = root
    }

    private fun populateGeneral(body: LinearLayout) {
        val uaLabel = if (dataManager.getCustomUserAgent().isNotBlank()) "Custom" else dataManager.getUserAgentPreset().label
        body.addView(makeSettingRow("User-agent", uaLabel) {
            currentSubScreen = SubScreen.USER_AGENT
            renderCurrentScreen()
        })

        body.addView(makeSettingRow("Clear data", "Cache, history, cookies & storage") {
            showClearDataDialog("Clear data", ClearDataSelection()) { sel ->
                onClearDataRequested(sel)
            }
        })

        body.addView(makeSettingRow("Ad blocking", "Custom blocklists, rules & redirects") {
            close()
            onOpenAdBlocking()
        })

        body.addView(makeSettingRow(
            "Night mode",
            if (dataManager.isForceDarkWebEnabled()) "Force dark enabled" else "Filter ${dataManager.getNightFilterAlpha()}%"
        ) {
            currentSubScreen = SubScreen.NIGHT_MODE
            renderCurrentScreen()
        })

        body.addView(makeSettingRow("Toolbars settings", "URL field: ${dataManager.getUrlDisplayMode().label}") {
            currentSubScreen = SubScreen.TOOLBARS
            renderCurrentScreen()
        })

        body.addView(makeSettingRow("Customize menu", "Show or hide menu options") {
            currentSubScreen = SubScreen.CUSTOMIZE_MENU
            renderCurrentScreen()
        })

        val homeSub = dataManager.getCustomHomepage().ifBlank { "Default" }
        body.addView(makeSettingRow("Homepage", homeSub) { showHomepageDialog() })

        body.addView(makeSettingRow("Search settings", getCurrentSearchEngine().displayName) {
            currentSubScreen = SubScreen.SEARCH_SETTINGS
            renderCurrentScreen()
        })

        body.addView(makeSettingRow("Orientation", dataManager.getOrientationMode().label) {
            showOrientationDialog()
        })

        body.addView(makeSettingRow("Download location", "/sdcard/Download") {
            Toast.makeText(context, "Saves to system Downloads folder", Toast.LENGTH_SHORT).show()
        })

        body.addView(makeSettingRow("Download manager", dataManager.getDownloadManagerMode().label) {
            showDownloadManagerDialog()
        })

        val exitSel = dataManager.getClearOnExitSelection()
        val exitCount = listOf(
            exitSel.cache, exitSel.formData, exitSel.history,
            exitSel.webStorage, exitSel.cookies, exitSel.appCache
        ).count { it }
        body.addView(makeSettingRow(
            "Clear data on exit",
            if (exitCount == 0) "Disabled" else "$exitCount item(s) selected"
        ) {
            showClearDataDialog("Clear data on exit", exitSel) { updated ->
                dataManager.setClearOnExitSelection(updated)
                renderCurrentScreen()
            }
        })

        body.addView(makeSwitchRow(
            "Restore tabs on startup",
            "Reopen previous normal tabs when launching Nexus",
            dataManager.isRestoreTabsEnabled()
        ) { checked ->
            dataManager.setRestoreTabsEnabled(checked)
        })

        body.addView(makeSwitchRow(
            "Show toast to undo closing tab",
            "The toast will not be shown if Incognito mode is on",
            dataManager.isUndoCloseToastEnabled()
        ) { checked ->
            dataManager.setUndoCloseToastEnabled(checked)
        })

        body.addView(makeSettingRow("Set as default browser", "Open Android default apps settings") {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            }.onFailure {
                Toast.makeText(context, "Open system Settings > Default apps", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun populateUserAgent(body: LinearLayout) {
        val activePreset = dataManager.getUserAgentPreset()
        val customUa = dataManager.getCustomUserAgent()

        UserAgentPreset.entries.forEach { preset ->
            val selected = customUa.isBlank() && preset == activePreset
            body.addView(makeRadioRow(preset.label, selected) {
                dataManager.setCustomUserAgent("")
                dataManager.setUserAgentPreset(preset)
                onSettingsApplied()
                renderCurrentScreen()
                Toast.makeText(context, "User-agent: ${preset.label}", Toast.LENGTH_SHORT).show()
            })
        }

        if (customUa.isNotBlank()) {
            body.addView(makeRadioRow("Custom: $customUa", true) { showCustomUaDialog() })
        }
    }

    private fun showCustomUaDialog() {
        val input = EditText(context).apply {
            hint = "Paste custom User-Agent string"
            setText(dataManager.getCustomUserAgent())
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        AlertDialog.Builder(context)
            .setTitle("Custom User-agent")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                dataManager.setCustomUserAgent(input.text.toString())
                onSettingsApplied()
                renderCurrentScreen()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun populateNightMode(body: LinearLayout) {
        body.addView(makeSettingRow(
            "Night filter for web contents",
            "Dimming: ${dataManager.getNightFilterAlpha()}%"
        ) { showNightFilterSliderDialog() })

        body.addView(makeSwitchRow(
            "Force dark operation for web contents",
            "When enabled, webpages will be forced to darken, which may cause some pages to behave abnormally.",
            dataManager.isForceDarkWebEnabled()
        ) { checked ->
            dataManager.setForceDarkWebEnabled(checked)
            onSettingsApplied()
        })
    }

    private fun showNightFilterSliderDialog() {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_dialog_card)
            setPadding(dp(20), dp(20), dp(20), dp(18))
        }
        val preview = TextView(context).apply {
            text = "Less is more."
            gravity = Gravity.CENTER
            textSize = 15f
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setBackgroundResource(R.drawable.bg_tab_item)
            setPadding(dp(16), dp(22), dp(16), dp(22))
        }
        card.addView(preview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(16) })

        val seekBar = SeekBar(context).apply {
            max = 75
            progress = dataManager.getNightFilterAlpha()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    preview.alpha = 1f - (value / 100f)
                    dataManager.setNightFilterAlpha(value)
                    onSettingsApplied()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    if (isVisible) renderCurrentScreen()
                }
            })
        }
        preview.alpha = 1f - (seekBar.progress / 100f)
        card.addView(seekBar)

        val dialog = AlertDialog.Builder(context).setView(card).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }

    private fun populateToolbars(body: LinearLayout) {
        val current = dataManager.getUrlDisplayMode()
        body.addView(makeSettingRow("URL field content", current.label) {
            val modes = UrlDisplayMode.entries
            val labels = modes.map { it.label }.toTypedArray()
            AlertDialog.Builder(context)
                .setTitle("URL field content")
                .setSingleChoiceItems(labels, modes.indexOf(current)) { d, which ->
                    dataManager.setUrlDisplayMode(modes[which])
                    onSettingsApplied()
                    d.dismiss()
                    renderCurrentScreen()
                }
                .show()
        })
    }

    private fun populateCustomizeMenu(body: LinearLayout) {
        val hidden = dataManager.getHiddenMenuIds().toMutableSet()
        val note = TextView(context).apply {
            text = "Toggle items to show or hide them in the bottom menu"
            textSize = 12f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(dp(4), dp(2), dp(4), dp(10))
        }
        body.addView(note)

        val customizable = MenuOptionId.entries.filterNot {
            it == MenuOptionId.POWER || it == MenuOptionId.COLLAPSE || it == MenuOptionId.SETTINGS
        }
        customizable.forEach { opt ->
            val label = opt.name.lowercase().replace('_', ' ')
                .replaceFirstChar { it.uppercaseChar() }
            body.addView(makeSwitchRow(label, null, opt.name !in hidden) { show ->
                if (show) hidden.remove(opt.name) else hidden.add(opt.name)
                dataManager.setHiddenMenuIds(hidden)
                onSettingsApplied()
            })
        }
    }

    private fun populateSearchSettings(body: LinearLayout) {
        val currentEngine = getCurrentSearchEngine()
        body.addView(makeSettingRow("Search engine", currentEngine.displayName) {
            val engines = SearchEngine.entries
            val labels = engines.map { it.displayName }.toTypedArray()
            AlertDialog.Builder(context)
                .setTitle("Search engine")
                .setSingleChoiceItems(labels, engines.indexOf(currentEngine)) { d, which ->
                    onSearchEngineChanged(engines[which])
                    d.dismiss()
                    renderCurrentScreen()
                }
                .show()
        })

        val activeFlags = dataManager.getSearchSuggestFlags()
        body.addView(makeSettingRow(
            "Search suggestions",
            activeFlags.joinToString("/").ifBlank { "Disabled" }
        ) {
            val allOptions = arrayOf(
                "Favorites", "Bookmarks", "Open tabs",
                "History", "Search engine", "Search history"
            )
            val checked = BooleanArray(allOptions.size) { allOptions[it] in activeFlags }
            AlertDialog.Builder(context)
                .setTitle("Search suggestions")
                .setMultiChoiceItems(allOptions, checked) { _, which, isChecked ->
                    checked[which] = isChecked
                }
                .setPositiveButton("OK") { _, _ ->
                    val next = mutableSetOf<String>()
                    allOptions.forEachIndexed { idx, s -> if (checked[idx]) next.add(s) }
                    dataManager.setSearchSuggestFlags(next)
                    renderCurrentScreen()
                }
                .setNegativeButton("Cancel", null)
                .show()
        })
    }

    private fun showHomepageDialog() {
        val custom = dataManager.getCustomHomepage()
        val choices = arrayOf("Default", "Custom URL")
        AlertDialog.Builder(context)
            .setTitle("Homepage")
            .setSingleChoiceItems(choices, if (custom.isBlank()) 0 else 1) { d, which ->
                d.dismiss()
                if (which == 0) {
                    dataManager.setCustomHomepage("")
                    renderCurrentScreen()
                } else {
                    val input = EditText(context).apply {
                        hint = "https://..."
                        setText(custom)
                        setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                        setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                        setPadding(dp(18), dp(14), dp(18), dp(14))
                    }
                    AlertDialog.Builder(context)
                        .setTitle("Custom homepage URL")
                        .setView(input)
                        .setPositiveButton("Save") { _, _ ->
                            dataManager.setCustomHomepage(input.text.toString())
                            renderCurrentScreen()
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            }
            .show()
    }

    private fun showDownloadManagerDialog() {
        val modes = DownloadManagerMode.entries
        val current = dataManager.getDownloadManagerMode()
        val labels = modes.map { it.label }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Download manager")
            .setSingleChoiceItems(labels, modes.indexOf(current)) { d, which ->
                dataManager.setDownloadManagerMode(modes[which])
                d.dismiss()
                renderCurrentScreen()
            }
            .show()
    }

    private fun makeSettingRow(title: String, subtitle: String?, onClick: () -> Unit): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_tab_item)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setOnClickListener { onClick() }

            addView(TextView(context).apply {
                text = title
                textSize = 14.5f
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            })
            if (!subtitle.isNullOrBlank()) {
                addView(TextView(context).apply {
                    text = subtitle
                    textSize = 12f
                    setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                    setPadding(0, dp(2), 0, 0)
                })
            }
        }
    }

    private fun makeSwitchRow(
        title: String,
        subtitle: String?,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_tab_item)
            setPadding(dp(14), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }

            val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(context).apply {
                text = title
                textSize = 14.5f
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            })
            if (!subtitle.isNullOrBlank()) {
                col.addView(TextView(context).apply {
                    text = subtitle
                    textSize = 11.5f
                    setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                    setPadding(0, dp(2), 0, 0)
                })
            }
            addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            val sw = MaterialSwitch(context).apply {
                isChecked = checked
                setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
            }
            addView(sw)
        }
    }

    private fun makeRadioRow(label: String, selected: Boolean, onClick: () -> Unit): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(if (selected) R.drawable.bg_tab_item_active else R.drawable.bg_tab_item)
            setPadding(dp(14), dp(13), dp(14), dp(13))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setOnClickListener { onClick() }

            addView(TextView(context).apply {
                text = label
                textSize = 14f
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            if (selected) {
                addView(TextView(context).apply {
                    text = "✓"
                    textSize = 15f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                })
            }
        }
    }
}
