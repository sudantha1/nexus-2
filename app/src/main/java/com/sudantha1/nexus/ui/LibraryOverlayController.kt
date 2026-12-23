package com.sudantha1.nexus.ui

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.sudantha1.nexus.R
import com.sudantha1.nexus.data.AppDataManager
import com.sudantha1.nexus.model.BookmarkFolder
import com.sudantha1.nexus.model.BookmarkItem
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class LibraryOverlayController(
    private val context: Context,
    private val hostContainer: FrameLayout,
    private val dataManager: AppDataManager,
    private val onOpenUrl: (String) -> Unit,
    private val onClosed: () -> Unit
) {
    private var rootView: LinearLayout? = null
    private var currentTab: Int = 0 // 0 = Bookmarks, 1 = History, 2 = Saved pages
    private var currentFolderId: String = BookmarkItem.ROOT_FOLDER_ID
    private var searchQuery: String = ""
    private var isEditMode: Boolean = false

    private lateinit var tabBookmarks: TextView
    private lateinit var tabHistory: TextView
    private lateinit var tabSaved: TextView
    private lateinit var etSearch: EditText
    private lateinit var listContainer: LinearLayout
    private lateinit var tvEmptyState: TextView
    private lateinit var btnBottomLeft: TextView
    private lateinit var btnBottomRight: TextView

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).toInt()

    val isVisible: Boolean
        get() = rootView?.isVisible == true

    fun open(initialTab: Int) {
        currentTab = initialTab.coerceIn(0, 2)
        currentFolderId = BookmarkItem.ROOT_FOLDER_ID
        searchQuery = ""
        isEditMode = false

        val view = buildView()
        hostContainer.removeAllViews()
        hostContainer.addView(view)
        hostContainer.isVisible = true
        rootView = view
        refresh()
    }

    fun handleBack(): Boolean {
        if (!isVisible) return false
        if (isEditMode) {
            isEditMode = false
            refresh()
            return true
        }
        if (currentTab == 0 && currentFolderId != BookmarkItem.ROOT_FOLDER_ID) {
            currentFolderId = BookmarkItem.ROOT_FOLDER_ID
            refresh()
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

    fun showAddBookmarkDialog(defaultTitle: String, defaultUrl: String, onSaved: () -> Unit = {}) {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_dialog_card)
            setPadding(dp(20), dp(20), dp(20), dp(16))
        }

        val tvTitle = TextView(context).apply {
            text = "Add bookmark"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setPadding(0, 0, 0, dp(14))
        }
        card.addView(tvTitle)

        val etTitle = EditText(context).apply {
            hint = "Title"
            setText(defaultTitle)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setBackgroundResource(R.drawable.bg_glass_pill)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            isSingleLine = true
            textSize = 14f
        }
        card.addView(etTitle, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        val etUrl = EditText(context).apply {
            hint = "https://"
            setText(defaultUrl.ifBlank { "https://" })
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setBackgroundResource(R.drawable.bg_glass_pill)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            isSingleLine = true
            textSize = 14f
        }
        card.addView(etUrl, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        var selectedFolderId = BookmarkItem.ROOT_FOLDER_ID
        val tvFolderRow = TextView(context).apply {
            text = "Root folder"
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setBackgroundResource(R.drawable.bg_glass_pill)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            textSize = 14f
            isClickable = true
            isFocusable = true
        }
        tvFolderRow.setOnClickListener {
            showSelectFolderDialog { folderId, folderName ->
                selectedFolderId = folderId
                tvFolderRow.text = folderName
            }
        }
        card.addView(tvFolderRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        val cbHome = CheckBox(context).apply {
            text = "Add to homepage"
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            textSize = 13f
        }
        card.addView(cbHome)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(14), 0, 0)
        }
        val btnCancel = TextView(context).apply {
            text = "Cancel"
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(16), dp(10), dp(16), dp(10))
        }
        val btnOk = TextView(context).apply {
            text = "OK"
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            textSize = 14f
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
            val rawUrl = etUrl.text.toString().trim()
            if (rawUrl.isEmpty() || rawUrl == "https://") {
                Toast.makeText(context, "Enter a valid URL", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val finalUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                rawUrl
            } else {
                "https://$rawUrl"
            }
            val title = etTitle.text.toString().trim().ifBlank {
                runCatching { Uri.parse(finalUrl).host?.removePrefix("www.") }.getOrNull() ?: finalUrl
            }
            dataManager.addBookmark(
                BookmarkItem(
                    title = title,
                    url = finalUrl,
                    folderId = selectedFolderId,
                    addToHomepage = cbHome.isChecked
                )
            )
            dialog.dismiss()
            Toast.makeText(context, "Bookmark added", Toast.LENGTH_SHORT).show()
            onSaved()
            if (isVisible) refresh()
        }
        dialog.show()
    }

    private fun showSelectFolderDialog(onPicked: (folderId: String, folderName: String) -> Unit) {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_dialog_card)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        val tvTitle = TextView(context).apply {
            text = "Select folder"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
        }
        val btnNewFolder = ImageButton(context).apply {
            setImageResource(R.drawable.ic_add)
            setBackgroundColor(0)
            contentDescription = "New folder"
        }
        header.addView(tvTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(btnNewFolder, LinearLayout.LayoutParams(dp(36), dp(36)))
        card.addView(header)

        val inlineNewRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(0, 0, 0, dp(10))
        }
        val etNewFolder = EditText(context).apply {
            hint = "New folder name"
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setBackgroundResource(R.drawable.bg_glass_pill)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            isSingleLine = true
            textSize = 14f
        }
        val btnCreateOk = TextView(context).apply {
            text = "OK"
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(14), dp(8), dp(8), dp(8))
        }
        inlineNewRow.addView(etNewFolder, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        inlineNewRow.addView(btnCreateOk)
        card.addView(inlineNewRow)

        val folderList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        card.addView(folderList)

        val dialog = AlertDialog.Builder(context).setView(card).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        fun populateFolders() {
            folderList.removeAllViews()
            val all = listOf(BookmarkFolder(BookmarkItem.ROOT_FOLDER_ID, "Root folder")) +
                dataManager.loadFolders()
            all.forEach { folder ->
                val row = TextView(context).apply {
                    text = "📁  ${folder.name}"
                    textSize = 14f
                    setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                    setBackgroundResource(R.drawable.bg_tab_item)
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    setOnClickListener {
                        dialog.dismiss()
                        onPicked(folder.id, folder.name)
                    }
                }
                folderList.addView(row, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) })
            }
        }

        btnNewFolder.setOnClickListener {
            inlineNewRow.isVisible = !inlineNewRow.isVisible
            if (inlineNewRow.isVisible) etNewFolder.requestFocus()
        }
        btnCreateOk.setOnClickListener {
            val name = etNewFolder.text.toString().trim()
            if (name.isNotEmpty()) {
                val created = dataManager.addFolder(name)
                dialog.dismiss()
                onPicked(created.id, created.name)
            }
        }

        populateFolders()
        dialog.show()
    }

    private fun buildView(): LinearLayout {
        val root = LinearLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(context, R.color.bg_base))
            isClickable = true
            isFocusable = true
        }

        // Top Bar: Back + Bookmarks / History / Saved pages
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_glass_bar)
            setPadding(dp(6), dp(8), dp(10), dp(8))
        }
        val btnBack = ImageButton(context).apply {
            setImageResource(R.drawable.ic_back)
            setBackgroundColor(0)
            contentDescription = "Back"
            setOnClickListener { handleBack() }
        }
        topBar.addView(btnBack, LinearLayout.LayoutParams(dp(40), dp(40)))

        fun makeTabLabel(label: String, idx: Int): TextView = TextView(context).apply {
            text = label
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setOnClickListener {
                currentTab = idx
                currentFolderId = BookmarkItem.ROOT_FOLDER_ID
                isEditMode = false
                refresh()
            }
        }

        tabBookmarks = makeTabLabel("Bookmarks", 0)
        tabHistory = makeTabLabel("History", 1)
        tabSaved = makeTabLabel("Saved pages", 2)

        topBar.addView(tabBookmarks, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topBar.addView(tabHistory, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f))
        topBar.addView(tabSaved, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f))
        root.addView(topBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(56)
        ))

        // Search Box
        etSearch = EditText(context).apply {
            hint = "Search"
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setBackgroundResource(R.drawable.bg_glass_pill)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            isSingleLine = true
            textSize = 14f
            doAfterTextChanged {
                searchQuery = it?.toString().orEmpty().trim()
                refresh()
            }
        }
        root.addView(etSearch, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(42)
        ).apply {
            setMargins(dp(14), dp(10), dp(14), dp(8))
        })

        // Scrollable Content Area
        val contentFrame = FrameLayout(context)
        val scrollView = ScrollView(context).apply { overScrollMode = View.OVER_SCROLL_NEVER }
        listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(16))
        }
        scrollView.addView(listContainer)
        contentFrame.addView(scrollView)

        tvEmptyState = TextView(context).apply {
            text = "¯\\_(ツ)_/¯"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            visibility = View.GONE
        }
        contentFrame.addView(tvEmptyState, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER
        ))
        root.addView(contentFrame, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        // Bottom Action Bar (More / Clear  <--->  Edit / Done)
        val bottomBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_glass_bar)
            setPadding(dp(18), 0, dp(18), 0)
        }
        btnBottomLeft = TextView(context).apply {
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(6), dp(12), dp(16), dp(12))
            setOnClickListener { handleBottomLeftAction() }
        }
        btnBottomRight = TextView(context).apply {
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(16), dp(12), dp(6), dp(12))
            setOnClickListener {
                isEditMode = !isEditMode
                refresh()
            }
        }
        bottomBar.addView(btnBottomLeft)
        bottomBar.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        bottomBar.addView(btnBottomRight)
        root.addView(bottomBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52)
        ))

        return root
    }

    private fun handleBottomLeftAction() {
        when (currentTab) {
            0 -> {
                AlertDialog.Builder(context)
                    .setItems(arrayOf("Add bookmark", "New folder")) { _, which ->
                        if (which == 0) {
                            showAddBookmarkDialog("", "https://")
                        } else {
                            showNewFolderInputDialog()
                        }
                    }.show()
            }
            1 -> showClearHistoryDialog()
            2 -> {
                val pages = dataManager.loadSavedPages()
                if (pages.isEmpty()) return
                pages.forEach { runCatching { File(it.filePath).delete() } }
                dataManager.saveSavedPages(emptyList())
                refresh()
                Toast.makeText(context, "Saved pages cleared", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showNewFolderInputDialog() {
        val input = EditText(context).apply {
            hint = "Folder name"
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        AlertDialog.Builder(context)
            .setTitle("New folder")
            .setView(input)
            .setPositiveButton("Create") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    dataManager.addFolder(name)
                    refresh()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showClearHistoryDialog() {
        val all = dataManager.loadHistory()
        if (all.isEmpty()) {
            Toast.makeText(context, "History is already empty", Toast.LENGTH_SHORT).show()
            return
        }
        val now = System.currentTimeMillis()
        val startOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val sevenDaysAgo = now - 7L * 24L * 60L * 60L * 1000L

        val countAll = all.size
        val count7d = all.count { it.timestamp >= sevenDaysAgo }
        val countToday = all.count { it.timestamp >= startOfToday }

        val labels = arrayOf(
            "All time ($countAll)",
            "Last 7 days ($count7d)",
            "Today ($countToday)"
        )
        AlertDialog.Builder(context)
            .setTitle("Clear history")
            .setItems(labels) { _, which ->
                val (label, cutoff) = when (which) {
                    0 -> labels[0] to 0L
                    1 -> labels[1] to sevenDaysAgo
                    else -> labels[2] to startOfToday
                }
                AlertDialog.Builder(context)
                    .setTitle(label)
                    .setMessage("This will clear browsing history for $label.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear") { _, _ ->
                        dataManager.clearHistorySince(cutoff)
                        refresh()
                        Toast.makeText(context, "History cleared", Toast.LENGTH_SHORT).show()
                    }
                    .show()
            }
            .show()
    }

    private fun refresh() {
        val activeColor = ContextCompat.getColor(context, R.color.text_primary)
        val inactiveColor = ContextCompat.getColor(context, R.color.text_secondary)

        tabBookmarks.setTextColor(if (currentTab == 0) activeColor else inactiveColor)
        tabBookmarks.setTypeface(null, if (currentTab == 0) Typeface.BOLD else Typeface.NORMAL)
        tabHistory.setTextColor(if (currentTab == 1) activeColor else inactiveColor)
        tabHistory.setTypeface(null, if (currentTab == 1) Typeface.BOLD else Typeface.NORMAL)
        tabSaved.setTextColor(if (currentTab == 2) activeColor else inactiveColor)
        tabSaved.setTypeface(null, if (currentTab == 2) Typeface.BOLD else Typeface.NORMAL)

        btnBottomLeft.text = when (currentTab) {
            0 -> "More"
            else -> "Clear"
        }
        btnBottomLeft.setTextColor(
            if (currentTab == 0) activeColor else 0xFFE57373.toInt()
        )
        btnBottomRight.text = if (isEditMode) "Done" else "Edit"
        btnBottomRight.setTextColor(activeColor)

        listContainer.removeAllViews()
        when (currentTab) {
            0 -> renderBookmarks()
            1 -> renderHistory()
            2 -> renderSavedPages()
        }
    }

    private fun renderBookmarks() {
        val folders = dataManager.loadFolders()
        val bookmarks = dataManager.loadBookmarks()

        if (currentFolderId != BookmarkItem.ROOT_FOLDER_ID) {
            val folderName = folders.firstOrNull { it.id == currentFolderId }?.name ?: "Folder"
            etSearch.hint = "Search $folderName"
            val backRow = makeRow(
                iconText = "↩",
                title = ".. ($folderName)",
                subtitle = "Back to Root folder",
                showDelete = false,
                onClick = {
                    currentFolderId = BookmarkItem.ROOT_FOLDER_ID
                    refresh()
                },
                onDelete = {}
            )
            listContainer.addView(backRow)
        } else {
            etSearch.hint = "Search bookmarks"
        }

        var count = 0
        if (currentFolderId == BookmarkItem.ROOT_FOLDER_ID && searchQuery.isEmpty()) {
            folders.forEach { folder ->
                val insideCount = bookmarks.count { it.folderId == folder.id }
                listContainer.addView(
                    makeRow(
                        iconText = "📁",
                        title = folder.name,
                        subtitle = "$insideCount item(s)",
                        showDelete = isEditMode,
                        onClick = {
                            currentFolderId = folder.id
                            refresh()
                        },
                        onDelete = {
                            dataManager.deleteFolder(folder.id)
                            refresh()
                        }
                    )
                )
                count++
            }
        }

        val filtered = bookmarks.filter { b ->
            val folderMatch = if (searchQuery.isNotEmpty()) true else b.folderId == currentFolderId
            val queryMatch = searchQuery.isEmpty() ||
                b.title.contains(searchQuery, ignoreCase = true) ||
                b.url.contains(searchQuery, ignoreCase = true)
            folderMatch && queryMatch
        }

        filtered.forEach { b ->
            listContainer.addView(
                makeRow(
                    iconText = "★",
                    title = b.title,
                    subtitle = b.url,
                    showDelete = isEditMode,
                    onClick = {
                        close()
                        onOpenUrl(b.url)
                    },
                    onDelete = {
                        dataManager.deleteBookmark(b.id)
                        refresh()
                    }
                )
            )
            count++
        }

        tvEmptyState.isVisible = count == 0
    }

    private fun renderHistory() {
        etSearch.hint = "Search"
        val items = dataManager.loadHistory().filter { h ->
            searchQuery.isEmpty() ||
                h.title.contains(searchQuery, ignoreCase = true) ||
                h.url.contains(searchQuery, ignoreCase = true)
        }
        tvEmptyState.isVisible = items.isEmpty()

        val dayFormat = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        val todayKey = dayFormat.format(Date())
        var lastHeader = ""

        items.forEach { h ->
            val key = dayFormat.format(Date(h.timestamp))
            val header = if (key == todayKey) "Today" else key
            if (header != lastHeader) {
                lastHeader = header
                listContainer.addView(makeDateHeader(header))
            }
            listContainer.addView(
                makeRow(
                    iconText = "🌐",
                    title = h.title,
                    subtitle = h.url.removePrefix("https://").removePrefix("http://"),
                    showDelete = isEditMode,
                    onClick = {
                        close()
                        onOpenUrl(h.url)
                    },
                    onDelete = {
                        dataManager.deleteHistoryItem(h.id)
                        refresh()
                    }
                )
            )
        }
    }

    private fun renderSavedPages() {
        etSearch.hint = "Search saved pages"
        val items = dataManager.loadSavedPages().filter { p ->
            searchQuery.isEmpty() ||
                p.title.contains(searchQuery, ignoreCase = true) ||
                p.url.contains(searchQuery, ignoreCase = true)
        }
        tvEmptyState.isVisible = items.isEmpty()

        items.forEach { p ->
            listContainer.addView(
                makeRow(
                    iconText = "📄",
                    title = p.title,
                    subtitle = p.url,
                    showDelete = isEditMode,
                    onClick = {
                        val file = File(p.filePath)
                        close()
                        if (file.exists()) {
                            onOpenUrl("file://${file.absolutePath}")
                        } else {
                            onOpenUrl(p.url)
                        }
                    },
                    onDelete = {
                        runCatching { File(p.filePath).delete() }
                        dataManager.deleteSavedPage(p.id)
                        refresh()
                    }
                )
            )
        }
    }

    private fun makeDateHeader(text: String): TextView {
        return TextView(context).apply {
            this.text = text
            textSize = 12f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(dp(6), dp(10), dp(6), dp(6))
        }
    }

    private fun makeRow(
        iconText: String,
        title: String,
        subtitle: String,
        showDelete: Boolean,
        onClick: () -> Unit,
        onDelete: () -> Unit
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_tab_item)
            setPadding(dp(12), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setOnClickListener { onClick() }
        }

        val iconTv = TextView(context).apply {
            text = iconText
            textSize = 15f
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_favicon_box)
        }
        row.addView(iconTv, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(12) })

        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val tvT = TextView(context).apply {
            text = title.ifBlank { subtitle }
            textSize = 14f
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val tvS = TextView(context).apply {
            text = subtitle
            textSize = 11.5f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        col.addView(tvT)
        col.addView(tvS)
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (showDelete) {
            val btnDel = ImageButton(context).apply {
                setImageResource(R.drawable.ic_trash)
                setBackgroundColor(0)
                contentDescription = "Delete"
                setOnClickListener { onDelete() }
            }
            row.addView(btnDel, LinearLayout.LayoutParams(dp(34), dp(34)))
        }
        return row
    }
}
