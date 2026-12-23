package com.sudantha1.nexus.ui

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.text.TextUtils
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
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
import com.sudantha1.nexus.model.DownloadCategory
import com.sudantha1.nexus.model.DownloadRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DownloadsOverlayController(
    private val context: Context,
    private val hostContainer: FrameLayout,
    private val dataManager: AppDataManager,
    private val onClosed: () -> Unit
) {
    private var rootView: LinearLayout? = null
    private var selectedCategory: DownloadCategory = DownloadCategory.ALL
    private var searchQuery: String = ""
    private var isEditMode: Boolean = false

    private lateinit var chipsContainer: LinearLayout
    private lateinit var listContainer: LinearLayout
    private lateinit var tvEmpty: TextView
    private lateinit var btnEdit: TextView

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).toInt()

    val isVisible: Boolean
        get() = rootView?.isVisible == true

    fun open() {
        selectedCategory = DownloadCategory.ALL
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
        close()
        return true
    }

    fun close() {
        hostContainer.removeAllViews()
        hostContainer.isVisible = false
        rootView = null
        onClosed()
    }

    fun enqueueDownload(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long
    ) {
        val guessedName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            .ifBlank { "download_${System.currentTimeMillis()}" }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

        val dmId = runCatching {
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(guessedName)
                setDescription(Uri.parse(url).host ?: "Nexus Download")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, guessedName)
                val cookies = CookieManager.getInstance().getCookie(url)
                if (!cookies.isNullOrBlank()) addRequestHeader("Cookie", cookies)
                if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                if (!mimeType.isNullOrBlank()) setMimeType(mimeType)
            }
            dm.enqueue(request)
        }.getOrDefault(-1L)

        dataManager.addDownload(
            DownloadRecord(
                fileName = guessedName,
                url = url,
                mimeType = mimeType ?: "*/*",
                sizeBytes = contentLength.coerceAtLeast(0L),
                downloadManagerId = dmId
            )
        )

        Toast.makeText(
            context,
            if (dmId != -1L) "Downloading $guessedName" else "Failed to start download",
            Toast.LENGTH_SHORT
        ).show()

        if (isVisible) refresh()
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
            text = "Downloads"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setPadding(dp(10), 0, 0, 0)
        }
        topBar.addView(btnBack, LinearLayout.LayoutParams(dp(40), dp(40)))
        topBar.addView(tvTitle)
        root.addView(topBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)))

        // Search Bar
        val etSearch = EditText(context).apply {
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
        ).apply { setMargins(dp(14), dp(10), dp(14), dp(8)) })

        // Category Filter Chips
        val chipScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        chipsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(14), dp(2), dp(14), dp(8))
        }
        chipScroll.addView(chipsContainer)
        root.addView(chipScroll)

        // List Area
        val frame = FrameLayout(context)
        val scroll = ScrollView(context).apply { overScrollMode = View.OVER_SCROLL_NEVER }
        listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(16))
        }
        scroll.addView(listContainer)
        frame.addView(scroll)

        tvEmpty = TextView(context).apply {
            text = "No downloads yet"
            textSize = 15f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            visibility = View.GONE
        }
        frame.addView(tvEmpty, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER
        ))
        root.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Bottom Bar: New  <--->  Edit
        val bottomBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_glass_bar)
            setPadding(dp(18), 0, dp(18), 0)
        }
        val btnNew = TextView(context).apply {
            text = "New"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setPadding(dp(6), dp(12), dp(16), dp(12))
            setOnClickListener { showNewDownloadDialog() }
        }
        btnEdit = TextView(context).apply {
            text = "Edit"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setPadding(dp(16), dp(12), dp(6), dp(12))
            setOnClickListener {
                isEditMode = !isEditMode
                refresh()
            }
        }
        bottomBar.addView(btnNew)
        bottomBar.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        bottomBar.addView(btnEdit)
        root.addView(bottomBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))

        return root
    }

    private fun refresh() {
        btnEdit.text = if (isEditMode) "Done" else "Edit"

        // Chips
        chipsContainer.removeAllViews()
        DownloadCategory.entries.forEach { cat ->
            val selected = cat == selectedCategory
            val chip = TextView(context).apply {
                text = cat.label
                textSize = 12.5f
                setTextColor(
                    ContextCompat.getColor(
                        context,
                        if (selected) R.color.text_primary else R.color.text_secondary
                    )
                )
                setBackgroundResource(
                    if (selected) R.drawable.bg_tab_item_active else R.drawable.bg_glass_pill
                )
                setPadding(dp(14), dp(6), dp(14), dp(6))
                setOnClickListener {
                    selectedCategory = cat
                    refresh()
                }
            }
            chipsContainer.addView(chip, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) })
        }

        // Items
        listContainer.removeAllViews()
        val items = dataManager.loadDownloads().filter { d ->
            val catMatch = selectedCategory == DownloadCategory.ALL ||
                DownloadCategory.fromFileName(d.fileName) == selectedCategory
            val queryMatch = searchQuery.isEmpty() ||
                d.fileName.contains(searchQuery, ignoreCase = true) ||
                d.url.contains(searchQuery, ignoreCase = true)
            catMatch && queryMatch
        }
        tvEmpty.isVisible = items.isEmpty()

        val dayFormat = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        var lastDate = ""

        items.forEach { d ->
            val day = dayFormat.format(Date(d.timestamp))
            if (day != lastDate) {
                lastDate = day
                val header = TextView(context).apply {
                    text = day
                    textSize = 12f
                    setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                    setPadding(dp(6), dp(10), dp(6), dp(6))
                }
                listContainer.addView(header)
            }
            listContainer.addView(makeDownloadRow(d))
        }
    }

    private fun makeDownloadRow(d: DownloadRecord): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_tab_item)
            setPadding(dp(12), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setOnClickListener { showDownloadActionsDialog(d) }
        }

        val icon = TextView(context).apply {
            text = "⬇"
            textSize = 15f
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_favicon_box)
        }
        row.addView(icon, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(12) })

        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val tvName = TextView(context).apply {
            text = d.fileName
            textSize = 14f
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val sizeText = if (d.sizeBytes > 0L) {
            Formatter.formatShortFileSize(context, d.sizeBytes)
        } else {
            runCatching { Uri.parse(d.url).host?.removePrefix("www.") }.getOrNull() ?: "Downloaded"
        }
        val tvMeta = TextView(context).apply {
            text = sizeText
            textSize = 11.5f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
        }
        col.addView(tvName)
        col.addView(tvMeta)
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (isEditMode) {
            val btnDel = ImageButton(context).apply {
                setImageResource(R.drawable.ic_trash)
                setBackgroundColor(0)
                contentDescription = "Delete"
                setOnClickListener {
                    dataManager.deleteDownload(d.id)
                    refresh()
                }
            }
            row.addView(btnDel, LinearLayout.LayoutParams(dp(34), dp(34)))
        }
        return row
    }

    private fun showDownloadActionsDialog(d: DownloadRecord) {
        val actions = arrayOf(
            "Open with",
            "Rename",
            "Re-download",
            "Copy download link",
            "Share",
            "Delete"
        )
        AlertDialog.Builder(context)
            .setTitle(d.fileName)
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> openDownloadedFile(d)
                    1 -> showRenameDialog(d)
                    2 -> enqueueDownload(d.url, null, null, d.mimeType, d.sizeBytes)
                    3 -> {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Download URL", d.url))
                        Toast.makeText(context, "Download link copied", Toast.LENGTH_SHORT).show()
                    }
                    4 -> {
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, d.url)
                        }
                        runCatching { context.startActivity(Intent.createChooser(share, "Share")) }
                    }
                    5 -> {
                        if (d.downloadManagerId != -1L) {
                            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                            runCatching { dm.remove(d.downloadManagerId) }
                        }
                        dataManager.deleteDownload(d.id)
                        refresh()
                    }
                }
            }
            .show()
    }

    private fun openDownloadedFile(d: DownloadRecord) {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val fileUri = if (d.downloadManagerId != -1L) {
            runCatching { dm.getUriForDownloadedFile(d.downloadManagerId) }.getOrNull()
        } else null

        if (fileUri != null) {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(fileUri, d.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val opened = runCatching {
                context.startActivity(Intent.createChooser(intent, "Open with"))
                true
            }.getOrDefault(false)
            if (opened) return
        }
        runCatching {
            context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
        }.onFailure {
            Toast.makeText(context, "Open in Downloads folder", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showRenameDialog(d: DownloadRecord) {
        val input = EditText(context).apply {
            setText(d.fileName)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        AlertDialog.Builder(context)
            .setTitle("Rename")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    dataManager.renameDownload(d.id, name)
                    refresh()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showNewDownloadDialog() {
        val input = EditText(context).apply {
            hint = "https://example.com/file.zip"
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        AlertDialog.Builder(context)
            .setTitle("New download")
            .setView(input)
            .setPositiveButton("Download") { _, _ ->
                val url = input.text.toString().trim()
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    enqueueDownload(url, null, null, null, 0L)
                } else {
                    Toast.makeText(context, "Enter a valid https:// URL", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
