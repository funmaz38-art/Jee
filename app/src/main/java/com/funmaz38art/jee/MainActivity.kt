package com.funmaz38art.jee

import android.app.Activity
import android.app.Dialog
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.appwidget.AppWidgetManager
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private const val PAPER_MARKS = 360.0
private const val SUBJECT_MARKS = 120.0
private const val DEFAULT_ACCURACY = 75
private const val PREFS_NAME = "jee_syllabus_marks_tracker_v3"

private const val CREAM = 0xFFF7F6F2.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()
private const val WARM = 0xFFF0EFE9.toInt()
private const val BORDER = 0xFFE6E3DC.toInt()
private const val MUTED = 0xFF6B6A65.toInt()
private const val INK = 0xFF18181B.toInt()
private const val RED = 0xFFFF1744.toInt()
private const val RED_TEXT = 0xFFFF5252.toInt()
private const val GREEN = 0xFF00E676.toInt()
private const val CHECK_GREEN = 0xFF00C853.toInt()
private const val CORAL = 0xFFE85D3F.toInt()
private const val DARK = 0xFF111214.toInt()

private data class SubjectStats(
    val weightPercent: Double,
    val marks: Double,
    val projected: Double,
    val done: Int,
    val total: Int
) {
    val remaining: Int get() = total - done
}

class MainActivity : Activity() {
    private val preferences by lazy { getSharedPreferences(PREFS_NAME, MODE_PRIVATE) }
    private val checked = mutableSetOf<String>()
    private val accuracy = mutableMapOf<String, Int>()
    private val dashboardText = mutableMapOf<String, TextView>()
    private val rings = mutableMapOf<String, ProgressRing>()
    private var dashboardRoot: LinearLayout? = null
    private var activeSubject = "phy"
    private var classFilter = "11"
    private var branchFilter = "all"
    private var checklistDialog: Dialog? = null
    private var checklistItems: LinearLayout? = null
    private var filteredCount: TextView? = null
    private var subjectTitle: TextView? = null
    private var searchInput: EditText? = null
    private var classButtons = mutableMapOf<String, TextView>()
    private var branchButtons = mutableMapOf<String, TextView>()
    private var branchFiltersRow: LinearLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = CREAM
        window.navigationBarColor = CREAM
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        loadState()
        buildDashboard()
        renderDashboard()
        updateWidget()
    }

    private fun loadState() {
        val saved = preferences.getStringSet("done_ids", null)
        if (saved == null) {
            checked.addAll(listOf("p2", "p3", "c13", "m1", "m2", "m3", "m4"))
        } else {
            checked.addAll(saved)
        }
        ChapterData.chapters.values.flatten().forEach { chapter ->
            val stored = preferences.getInt("accuracy_${chapter.id}", DEFAULT_ACCURACY)
            accuracy[chapter.id] = stored.coerceIn(20, 100)
        }
    }

    private fun persistState() {
        val editor = preferences.edit().putStringSet("done_ids", checked.toSet())
        accuracy.forEach { (id, value) ->
            editor.putInt("accuracy_$id", value)
        }
        editor.apply()
        renderDashboard()
        updateWidget()
    }

    private fun accuracyFor(id: String): Int = accuracy[id] ?: DEFAULT_ACCURACY

    private fun evaluate(key: String): SubjectStats {
        var weight = 0.0
        var projected = 0.0
        var count = 0
        val chapters = ChapterData.chapters.getValue(key)
        chapters.forEach { chapter ->
            if (chapter.id in checked) {
                weight += chapter.weight
                val chapterMarks = chapter.weight / 100.0 * SUBJECT_MARKS
                projected += chapterMarks * accuracyFor(chapter.id) / 100.0
                count++
            }
        }
        return SubjectStats(weight, weight / 100.0 * SUBJECT_MARKS, projected, count, chapters.size)
    }

    private fun allStats() = ChapterData.subjects.keys.associateWith(::evaluate)

    private fun buildDashboard() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(CREAM)
            clipToPadding = false
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        dashboardRoot = body
        scroll.addView(body, ViewGroup.LayoutParams(-1, -2))
        scroll.setOnApplyWindowInsetsListener { view, insets ->
            view.setPadding(
                dp(16),
                dp(12) + insets.systemWindowInsetTop,
                dp(16),
                dp(24) + insets.systemWindowInsetBottom
            )
            insets
        }

        val ringCard = card(body, 16, WHITE, 24)
        val darkPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(DARK, 22, 0xFF303136.toInt(), 1)
        }
        ringCard.addView(darkPanel, LinearLayout.LayoutParams(-1, -2))
        val topStats = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        darkPanel.addView(topStats)
        val mainRing = ProgressRing(this, 46f, 13f, true)
        rings["all"] = mainRing
        topStats.addView(mainRing, LinearLayout.LayoutParams(dp(128), dp(128)))
        val rightStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        topStats.addView(rightStack, LinearLayout.LayoutParams(0, -2, 1f))
        addDarkStat(rightStack, "DONE", "circ_done_pct", "circ_done_meta", GREEN)
        addDarkStat(rightStack, "PENDING", "circ_pending_pct_small", "circ_pending_meta", RED_TEXT)
        dashboardText["circ_pending_pct"] = mainRing.centerText

        val miniRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        darkPanel.addView(miniRow, LinearLayout.LayoutParams(-1, dp(68)).apply {
            topMargin = dp(12)
        })
        listOf("phy" to "PHY LEFT", "che" to "CHE LEFT", "mat" to "MAT LEFT").forEach { (key, label) ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(5), dp(7), dp(5), dp(7))
                background = rounded(0xFF191A1D.toInt(), 17, 0xFF303136.toInt(), 1)
            }
            if (key == "che") {
                item.isClickable = true
                item.isFocusable = true
                item.contentDescription = "Open Syllabus Checklist"
                item.setOnClickListener { openChecklist("che") }
            }
            val ring = ProgressRing(this, 16f, 5f, false)
            rings[key] = ring
            item.addView(ring, LinearLayout.LayoutParams(dp(40), dp(40)))
            val labelStack = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(4), 0, 0, 0)
            }
            labelStack.addView(text(label, 9, 0xFFB8B8BC.toInt(), true, mono = true))
            val percent = text("0%", 11, RED_TEXT, true, mono = true)
            dashboardText["ring_${key}_txt"] = percent
            labelStack.addView(percent)
            item.addView(labelStack)
            miniRow.addView(item, LinearLayout.LayoutParams(0, -1, 1f).apply {
                marginEnd = if (key == "mat") 0 else dp(6)
            })
        }

        val subjectCards = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        body.addView(subjectCards, spacedParams(top = 12))
        listOf("phy" to "Physics", "che" to "Chemistry", "mat" to "Mathematics").forEach { (key, name) ->
            val subjectCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(11), dp(12), dp(8), dp(12))
                background = rounded(WHITE, 22, BORDER, 1)
            }
            subjectCards.addView(subjectCard, LinearLayout.LayoutParams(0, dp(126), 1f).apply {
                marginEnd = if (key == "mat") 0 else dp(7)
            })
            subjectCard.addView(text(name, 12, INK, true))
            dashboardText["kpi_${key}_mkpct"] = text("0.0%", 19, INK, true, mono = true).also {
                subjectCard.addView(it)
            }
            dashboardText["kpi_${key}_ch"] = text("0/0 ch", 10, 0xFFC84327.toInt(), true, mono = true).also {
                subjectCard.addView(it)
            }
            dashboardText["kpi_${key}_marks"] = text("0.0/120 m", 9, MUTED, false, mono = true).also {
                subjectCard.addView(it)
            }
            dashboardText["kpi_${key}_left"] = text("0 ch left", 9, MUTED, false, mono = true).also {
                subjectCard.addView(it)
            }
        }

        val combined = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = rounded(WARM, 22, 0xFFDDDAD0.toInt(), 1)
        }
        body.addView(combined, spacedParams(top = 10))
        val combinedCol = summaryColumn(combined, "Combined", "kpi_comb_pct", "kpi_comb_ch", "0.0%", "0/86 ch done", 1f)
        val totalCol = summaryColumn(combined, "Total Marks", "kpi_comb_marks", "kpi_comb_marks_note", "0.0/360", "All 3 subjects", 1f)
        val remainingCol = summaryColumn(combined, "Remaining", "kpi_comb_left", "kpi_comb_mleft", "86 ch", "360.0 m left", 1f)
        combinedCol.setPadding(0, 0, dp(5), 0)
        totalCol.setPadding(dp(8), 0, dp(4), 0)
        remainingCol.setPadding(dp(8), 0, 0, 0)

        val projected = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = rounded(WHITE, 22, BORDER, 1)
        }
        body.addView(projected, spacedParams(top = 10))
        summaryColumn(projected, "Projected Marks", "proj_marks", "avg_accuracy", "0.0/360", "Avg acc: 75.0%", 1f)
        summaryColumn(projected, "Marks Covered", "covered_marks", "covered_pct", "0.0/360", "0.0% covered", 1f)
        summaryColumn(projected, "Pending", "pending_chapters", "pending_marks", "86/86 ch", "360.0 m left", 1f)

        setContentView(scroll)
    }

    private fun addDarkStat(parent: LinearLayout, title: String, pctKey: String, metaKey: String, color: Int) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(0xFF191A1D.toInt(), 12, 0xFF303136.toInt(), 1)
        }
        parent.addView(box, LinearLayout.LayoutParams(-1, -2).apply {
            if (parent.childCount > 0) topMargin = dp(8)
        })
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        box.addView(top)
        top.addView(text("● $title", 10, color, true, mono = true), LinearLayout.LayoutParams(0, -2, 1f))
        dashboardText[pctKey] = text("0.0%", 11, color, true, mono = true).also { top.addView(it) }
        dashboardText[metaKey] = text("0 ch", 10, 0xFFD4D4D8.toInt(), false, mono = true).also {
            box.addView(it)
        }
    }

    private fun summaryColumn(
        parent: LinearLayout,
        title: String,
        valueKey: String,
        subKey: String,
        initialValue: String,
        initialSub: String,
        weight: Float
    ): LinearLayout {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        parent.addView(column, LinearLayout.LayoutParams(0, -2, weight))
        column.addView(text(title, 10, MUTED, false))
        dashboardText[valueKey] = text(initialValue, 15, INK, true, mono = true).also {
            column.addView(it)
        }
        dashboardText[subKey] = text(initialSub, 9, MUTED, false, mono = true).also {
            column.addView(it)
        }
        return column
    }

    private fun renderDashboard() {
        if (dashboardRoot == null) return
        val stats = allStats()
        val doneWeight = stats.values.sumOf { it.weightPercent } / 3.0
        val coveredMarks = stats.values.sumOf { it.marks }
        val projectedMarks = stats.values.sumOf { it.projected }
        val doneChapters = stats.values.sumOf { it.done }
        val totalChapters = stats.values.sumOf { it.total }
        val pendingChapters = totalChapters - doneChapters
        val pendingWeight = max(0.0, 100.0 - doneWeight)
        val pendingMarks = max(0.0, PAPER_MARKS - coveredMarks)

        rings.getValue("all").setProgress(doneWeight, "${pendingWeight.oneDecimal()}%")
        dashboardText["circ_done_pct"]?.text = "${doneWeight.oneDecimal()}%"
        dashboardText["circ_done_meta"]?.text = "$doneChapters ch done"
        dashboardText["circ_pending_pct_small"]?.text = "${pendingWeight.oneDecimal()}%"
        dashboardText["circ_pending_meta"]?.text = "$pendingChapters ch pending"

        stats.forEach { (key, value) ->
            val leftPercent = max(0.0, 100.0 - value.weightPercent)
            rings[key]?.setProgress(value.weightPercent, "")
            dashboardText["ring_${key}_txt"]?.text = "${leftPercent.toInt()}%"
            dashboardText["kpi_${key}_mkpct"]?.text = "${value.weightPercent.oneDecimal()}%"
            dashboardText["kpi_${key}_ch"]?.text = "${value.done}/${value.total} ch"
            dashboardText["kpi_${key}_marks"]?.text = "${value.marks.oneDecimal()}/120 m"
            dashboardText["kpi_${key}_left"]?.text = "${value.remaining} ch left"
        }

        dashboardText["kpi_comb_pct"]?.text = "${doneWeight.oneDecimal()}%"
        dashboardText["kpi_comb_ch"]?.text = "$doneChapters/$totalChapters ch done"
        dashboardText["kpi_comb_marks"]?.text = "${coveredMarks.oneDecimal()}/360"
        dashboardText["kpi_comb_marks_note"]?.text = "All 3 subjects"
        dashboardText["kpi_comb_left"]?.text = "$pendingChapters ch"
        dashboardText["kpi_comb_mleft"]?.text = "${pendingMarks.oneDecimal()} m left"
        val effectiveAccuracy = if (coveredMarks > 0) projectedMarks / coveredMarks * 100.0 else DEFAULT_ACCURACY.toDouble()
        dashboardText["proj_marks"]?.text = "${projectedMarks.oneDecimal()}/360"
        dashboardText["avg_accuracy"]?.text = "Avg acc: ${effectiveAccuracy.oneDecimal()}%"
        dashboardText["covered_marks"]?.text = "${coveredMarks.oneDecimal()}/360"
        dashboardText["covered_pct"]?.text = "${doneWeight.oneDecimal()}% covered"
        dashboardText["pending_chapters"]?.text = "$pendingChapters/$totalChapters ch"
        dashboardText["pending_marks"]?.text = "${pendingMarks.oneDecimal()} m left"
    }

    private fun updateWidget() {
        val manager = AppWidgetManager.getInstance(this)
        val ids = manager.getAppWidgetIds(android.content.ComponentName(this, SyllabusWidgetProvider::class.java))
        SyllabusWidgetProvider.updateWidgets(this, manager, ids)
    }

    private fun openChecklist(subject: String) {
        activeSubject = subject
        classFilter = "11"
        branchFilter = "all"
        val dialog = Dialog(this)
        checklistDialog = dialog
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(WHITE, 26, BORDER, 1)
            clipToOutline = true
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(10))
        }
        container.addView(header, LinearLayout.LayoutParams(-1, -2))

        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(titleRow)
        titleRow.addView(text("Syllabus Checklist", 17, INK, true), LinearLayout.LayoutParams(0, -2, 1f))
        filteredCount = text("0 ch", 10, MUTED, true, mono = true).apply {
            setPadding(dp(9), dp(5), dp(9), dp(5))
            background = rounded(CREAM, 30, BORDER, 1)
        }
        titleRow.addView(filteredCount)
        val close = text("×", 24, INK, false).apply {
            gravity = Gravity.CENTER
            background = rounded(CREAM, 30, BORDER, 1)
            setOnClickListener { dialog.dismiss() }
        }
        titleRow.addView(close, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginStart = dp(8) })

        val switcher = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(4), dp(7), dp(4))
            background = rounded(CREAM, 30, BORDER, 1)
        }
        header.addView(switcher, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(10) })
        switcher.addView(pillButton("<") {
            val index = ChapterData.subjects.keys.indexOf(activeSubject)
            activeSubject = ChapterData.subjects.keys.elementAt((index + 2) % 3)
            updateSubjectHeader()
            renderChecklist()
        }, LinearLayout.LayoutParams(dp(34), dp(34)))
        subjectTitle = text("Physics", 13, INK, true).apply { gravity = Gravity.CENTER }
        switcher.addView(subjectTitle, LinearLayout.LayoutParams(0, -1, 1f))
        switcher.addView(pillButton(">") {
            val index = ChapterData.subjects.keys.indexOf(activeSubject)
            activeSubject = ChapterData.subjects.keys.elementAt((index + 1) % 3)
            updateSubjectHeader()
            renderChecklist()
        }, LinearLayout.LayoutParams(dp(34), dp(34)))

        val classRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        header.addView(classRow, LinearLayout.LayoutParams(-1, dp(36)).apply { topMargin = dp(9) })
        listOf("11" to "Class 11", "12" to "Class 12", "pending" to "Pending").forEach { (key, label) ->
            val button = filterButton(label) { classFilter = key; updateFilterStyles(); renderChecklist() }
            classButtons[key] = button
            classRow.addView(button, LinearLayout.LayoutParams(-2, -1).apply { marginEnd = dp(6) })
        }

        branchFiltersRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        header.addView(branchFiltersRow, LinearLayout.LayoutParams(-1, dp(31)).apply { topMargin = dp(4) })
        listOf("all" to "All Branches", "Physical" to "Physical", "Inorganic" to "Inorganic", "Organic" to "Organic")
            .forEach { (key, label) ->
                val button = filterButton(label, greenActive = true) {
                    branchFilter = key
                    updateFilterStyles()
                    renderChecklist()
                }
                branchButtons[key] = button
                branchFiltersRow?.addView(button, LinearLayout.LayoutParams(-2, -1).apply { marginEnd = dp(5) })
            }

        searchInput = EditText(this).apply {
            setSingleLine(true)
            textSize = 13f
            setTextColor(INK)
            setHintTextColor(0xFF8C8A84.toInt())
            hint = "Search chapter or branch..."
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(12), 0, dp(12), 0)
            background = rounded(CREAM, 16, BORDER, 1)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = renderChecklist()
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }
        header.addView(searchInput, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(8) })

        val listScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(dp(16), 0, dp(16), dp(14))
        }
        checklistItems = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listScroll.addView(checklistItems, ViewGroup.LayoutParams(-1, -2))
        container.addView(listScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        dialog.setContentView(container)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setDimAmount(0.5f)
            setLayout(resources.displayMetrics.widthPixels - dp(24), (resources.displayMetrics.heightPixels * 0.86f).toInt())
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        }
        dialog.setOnDismissListener { checklistDialog = null }
        updateSubjectHeader()
        updateFilterStyles()
        renderChecklist()
        dialog.show()
        dialog.window?.setLayout(resources.displayMetrics.widthPixels - dp(24), (resources.displayMetrics.heightPixels * 0.86f).toInt())
        dialog.window?.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
    }

    private fun updateSubjectHeader() {
        subjectTitle?.text = ChapterData.subjects[activeSubject]
        branchFiltersRow?.visibility = if (activeSubject == "che") View.VISIBLE else View.GONE
    }

    private fun updateFilterStyles() {
        classButtons.forEach { (key, view) -> styleFilter(view, key == classFilter, false) }
        branchButtons.forEach { (key, view) -> styleFilter(view, key == branchFilter, true) }
    }

    private fun renderChecklist() {
        val list = checklistItems ?: return
        list.removeAllViews()
        val query = searchInput?.text?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val filtered = ChapterData.chapters.getValue(activeSubject).filter { chapter ->
            (classFilter == "pending" && chapter.id !in checked ||
                classFilter == chapter.schoolClass) &&
                (activeSubject != "che" || branchFilter == "all" || chapter.branch == branchFilter) &&
                (query.isEmpty() || chapter.name.lowercase(Locale.ROOT).contains(query) ||
                    chapter.branch.lowercase(Locale.ROOT).contains(query))
        }
        filteredCount?.text = "${filtered.size} ch"
        if (filtered.isEmpty()) {
            list.addView(text("No chapters match your filter.", 13, MUTED, false).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(24), 0, dp(24))
            })
            return
        }
        filtered.forEachIndexed { index, chapter ->
            if (index > 0) {
                list.addView(View(this).apply { setBackgroundColor(0xFFF0EEE9.toInt()) },
                    LinearLayout.LayoutParams(-1, dp(1)))
            }
            list.addView(chapterRow(chapter))
        }
    }

    private fun chapterRow(chapter: Chapter): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        row.addView(content)
        val isDone = chapter.id in checked
        val checkbox = TextView(this).apply {
            text = if (isDone) "✓" else ""
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(WHITE)
            background = rounded(if (isDone) CHECK_GREEN else WHITE, 8, if (isDone) CHECK_GREEN else 0xFF9A9A9A.toInt(), 1)
        }
        content.addView(checkbox, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(10) })
        val labelColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(labelColumn, LinearLayout.LayoutParams(0, -2, 1f))
        val name = text(chapter.name, 13, if (isDone) MUTED else INK, true)
        if (isDone) name.paintFlags = name.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        labelColumn.addView(name)
        labelColumn.addView(text("Class ${chapter.schoolClass} · ${chapter.branch}", 10, MUTED, false, mono = true))
        val maxMarks = chapter.weight / 100.0 * SUBJECT_MARKS
        val weightage = text("${chapter.weight.oneDecimal()}% · ${maxMarks.oneDecimal()} m", 9, INK, true, mono = true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(7), dp(5), dp(7), dp(5))
            background = rounded(CREAM, 30, BORDER, 1)
        }
        content.addView(weightage)
        row.setOnClickListener {
            if (!checked.add(chapter.id)) checked.remove(chapter.id)
            persistState()
            renderChecklist()
        }

        val accuracyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), dp(5), dp(8), dp(5))
            background = rounded(CREAM, 12, BORDER, 1)
        }
        row.addView(accuracyRow, LinearLayout.LayoutParams(-1, dp(34)).apply {
            marginStart = dp(34)
            topMargin = dp(7)
        })
        val currentAccuracy = accuracyFor(chapter.id)
        val projected = maxMarks * currentAccuracy / 100.0
        accuracyRow.addView(text("Proj: ${projected.oneDecimal()} / ${maxMarks.oneDecimal()} m", 9, MUTED, false, mono = true),
            LinearLayout.LayoutParams(0, -2, 1f))
        accuracyRow.addView(text("Acc", 9, MUTED, false, mono = true))
        accuracyRow.addView(smallAction("-") {
            accuracy[chapter.id] = (accuracyFor(chapter.id) - 5).coerceAtLeast(20)
            persistState()
            renderChecklist()
        })
        accuracyRow.addView(text("$currentAccuracy%", 10, INK, true, mono = true).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(dp(38), -2))
        accuracyRow.addView(smallAction("+") {
            accuracy[chapter.id] = (accuracyFor(chapter.id) + 5).coerceAtMost(100)
            persistState()
            renderChecklist()
        })
        accuracyRow.setOnClickListener { }
        return row
    }

    private fun filterButton(label: String, greenActive: Boolean = false, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(9), 0, dp(9), 0)
            setOnClickListener { action() }
            tag = greenActive
        }

    private fun styleFilter(view: TextView, active: Boolean, greenActive: Boolean) {
        val activeColor = if (greenActive) 0xFF10B981.toInt() else 0xFF18181B.toInt()
        view.setTextColor(if (active) WHITE else 0xFF3F3F46.toInt())
        view.background = rounded(if (active) activeColor else CREAM, 25, if (active) activeColor else BORDER, if (active) 0 else 1)
    }

    private fun pillButton(label: String, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(INK)
            background = rounded(WHITE, 30, BORDER, 1)
            setOnClickListener { action() }
        }

    private fun smallAction(label: String, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(INK)
            background = rounded(WHITE, 8, BORDER, 1)
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(dp(25), dp(25)).apply { marginStart = dp(5) }
        }

    private fun card(parent: LinearLayout, padding: Int, color: Int, radius: Int): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
            background = rounded(color, radius, BORDER, 1)
            parent.addView(this)
        }

    private fun spacedParams(top: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }

    private fun text(
        value: String,
        size: Int,
        color: Int,
        bold: Boolean,
        mono: Boolean = false
    ) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        typeface = if (mono) Typeface.MONOSPACE else Typeface.DEFAULT
        if (bold) setTypeface(typeface, Typeface.BOLD)
        includeFontPadding = true
    }

    private fun rounded(color: Int, radius: Int, stroke: Int, strokeWidth: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (strokeWidth > 0) setStroke(dp(strokeWidth), stroke)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun Double.oneDecimal() = String.format(Locale.US, "%.1f", this)

    private inner class ProgressRing(
        context: android.content.Context,
        private val radiusDp: Float,
        private val strokeDp: Float,
        private val main: Boolean
    ) : View(context) {
        val centerText = text("94.0%", 17, RED_TEXT, true, mono = true)
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.BUTT
            color = RED
        }
        private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = GREEN
        }
        private var progressPercent = 0f

        init {
            trackPaint.strokeWidth = dp(strokeDp.toInt()).toFloat()
            progressPaint.strokeWidth = dp(strokeDp.toInt()).toFloat()
        }

        fun setProgress(percent: Double, label: String) {
            progressPercent = percent.coerceIn(0.0, 100.0).toFloat()
            if (main) centerText.text = label
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val stroke = dp(strokeDp.toInt()).toFloat()
            val radius = min(width, height) / 2f - stroke / 2f
            val bounds = RectF(width / 2f - radius, height / 2f - radius, width / 2f + radius, height / 2f + radius)
            canvas.drawArc(bounds, -90f, 360f, false, trackPaint)
            canvas.drawArc(bounds, -90f, 360f * progressPercent / 100f, false, progressPaint)
            if (main) {
                centerText.measure(
                    MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST)
                )
                val x = (width - centerText.measuredWidth) / 2f
                val y = height / 2f - (centerText.measuredHeight / 2f) + dp(5)
                canvas.save()
                canvas.translate(x, y)
                centerText.draw(canvas)
                canvas.restore()
            }
        }
    }
}
