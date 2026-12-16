package com.funmaz38art.jeewidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.SpannableString
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.RemoteViews
import java.util.Locale
import kotlin.math.max

private const val PENDING_RED = 0xFFE5383B.toInt()
private const val COMPLETED_GREEN = 0xFF12A883.toInt()

class SyllabusWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshWidgets(context, manager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action !in customActions) {
            super.onReceive(context, intent)
            return
        }
        val state = WidgetState.load(context)
        when (action) {
            WidgetState.ACTION_OPEN -> {
                state.widgetMode = true
                state.activeSubject = "che"
                state.branchFilter = "all"
            }
            WidgetState.ACTION_CLOSE -> state.widgetMode = false
            WidgetState.ACTION_SUBJECT -> {
                val current = WidgetState.subjectKeys.indexOf(state.activeSubject).coerceAtLeast(0)
                val direction = intent.getIntExtra(WidgetState.EXTRA_DIRECTION, 1)
                state.activeSubject = WidgetState.subjectKeys[(current + direction + 3) % 3]
                state.branchFilter = "all"
            }
            WidgetState.ACTION_CLASS ->
                state.classFilter = intent.getStringExtra(WidgetState.EXTRA_FILTER) ?: "11"
            WidgetState.ACTION_BRANCH ->
                state.branchFilter = intent.getStringExtra(WidgetState.EXTRA_BRANCH) ?: "all"
            WidgetState.ACTION_ROW -> applyRowAction(context, state, intent)
            WidgetState.ACTION_REFRESH -> Unit
        }
        WidgetState.save(context, state)
        refreshAll(context)
    }

    companion object {
        private val customActions = setOf(
            WidgetState.ACTION_OPEN,
            WidgetState.ACTION_CLOSE,
            WidgetState.ACTION_SUBJECT,
            WidgetState.ACTION_CLASS,
            WidgetState.ACTION_BRANCH,
            WidgetState.ACTION_ROW,
            WidgetState.ACTION_REFRESH
        )

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, SyllabusWidgetProvider::class.java))
            refreshWidgets(context, manager, ids)
        }

        private fun refreshWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
            if (ids.isEmpty()) return
            ids.forEach { id ->
                val state = WidgetState.ensureInitialized(context)
                val views = RemoteViews(context.packageName, R.layout.widget_layout)
                renderDashboard(context, views, state)
                renderChecklist(context, views, state, id)
                views.setViewVisibility(
                    R.id.dashboard_view,
                    if (state.widgetMode) View.GONE else View.VISIBLE
                )
                views.setViewVisibility(
                    R.id.checklist_view,
                    if (state.widgetMode) View.VISIBLE else View.GONE
                )
                manager.updateAppWidget(id, views)
                manager.notifyAppWidgetViewDataChanged(id, R.id.chapter_list)
            }
        }

        private fun renderDashboard(context: Context, views: RemoteViews, state: SavedWidgetState) {
            val stats = WidgetState.subjectKeys.associateWith { subject -> subjectStats(subject, state) }
            val values = stats.values
            val doneChapters = values.sumOf { it.done }
            val totalChapters = values.sumOf { it.total }
            val donePercent = values.sumOf { it.percentDone } / 3.0
            val pendingPercent = max(0.0, 100.0 - donePercent)

            views.setImageViewBitmap(R.id.main_ring, donutBitmap(donePercent, true))
            views.setTextViewText(R.id.main_pending_center, "${pendingPercent.oneDecimal()}%\nPENDING")
            views.setTextViewText(R.id.dashboard_done_percent, "${donePercent.oneDecimal()}%")
            views.setTextViewText(R.id.dashboard_done_count, "$doneChapters ch done")
            views.setTextViewText(R.id.dashboard_pending_percent, "${pendingPercent.oneDecimal()}%")
            views.setTextViewText(R.id.dashboard_pending_count, "${totalChapters - doneChapters} ch pending")

            setMiniRing(views, R.id.ring_phy, R.id.text_phy_left, stats.getValue("phy"))
            setMiniRing(views, R.id.ring_che, R.id.text_che_left, stats.getValue("che"))
            setMiniRing(views, R.id.ring_mat, R.id.text_mat_left, stats.getValue("mat"))

            val openIntent = broadcastIntent(state = WidgetState.ACTION_OPEN)
            views.setOnClickPendingIntent(R.id.tile_che_left, immutableBroadcast(context, openIntent, R.id.tile_che_left))
        }

        private fun renderChecklist(context: Context, views: RemoteViews, state: SavedWidgetState, widgetId: Int) {
            views.setTextViewText(
                R.id.active_subject,
                ChapterData.subjects.getValue(state.activeSubject)
            )
            val filtered = filteredChapters(state)
            views.setTextViewText(R.id.filtered_count, "${filtered.size} ch")
            views.setViewVisibility(
                R.id.chem_filters,
                if (state.activeSubject == "che") View.VISIBLE else View.GONE
            )
            styleFilter(views, R.id.filter_class_11, state.classFilter == "11", 0xFF18181B.toInt())
            styleFilter(views, R.id.filter_class_12, state.classFilter == "12", 0xFF18181B.toInt())
            styleFilter(views, R.id.filter_pending, state.classFilter == "pending", 0xFF18181B.toInt())
            styleFilter(views, R.id.filter_branch_all, state.branchFilter == "all", 0xFF12A883.toInt())
            styleFilter(views, R.id.filter_branch_physical, state.branchFilter == "Physical", 0xFF12A883.toInt())
            styleFilter(views, R.id.filter_branch_inorganic, state.branchFilter == "Inorganic", 0xFF12A883.toInt())
            styleFilter(views, R.id.filter_branch_organic, state.branchFilter == "Organic", 0xFF12A883.toInt())

            setBroadcast(views, context, R.id.subject_previous, WidgetState.ACTION_SUBJECT, WidgetState.EXTRA_DIRECTION, -1)
            setBroadcast(views, context, R.id.subject_next, WidgetState.ACTION_SUBJECT, WidgetState.EXTRA_DIRECTION, 1)
            setBroadcast(views, context, R.id.close_checklist, WidgetState.ACTION_CLOSE)
            setBroadcast(views, context, R.id.filter_class_11, WidgetState.ACTION_CLASS, WidgetState.EXTRA_FILTER, "11")
            setBroadcast(views, context, R.id.filter_class_12, WidgetState.ACTION_CLASS, WidgetState.EXTRA_FILTER, "12")
            setBroadcast(views, context, R.id.filter_pending, WidgetState.ACTION_CLASS, WidgetState.EXTRA_FILTER, "pending")
            setBroadcast(views, context, R.id.filter_branch_all, WidgetState.ACTION_BRANCH, WidgetState.EXTRA_BRANCH, "all")
            setBroadcast(views, context, R.id.filter_branch_physical, WidgetState.ACTION_BRANCH, WidgetState.EXTRA_BRANCH, "Physical")
            setBroadcast(views, context, R.id.filter_branch_inorganic, WidgetState.ACTION_BRANCH, WidgetState.EXTRA_BRANCH, "Inorganic")
            setBroadcast(views, context, R.id.filter_branch_organic, WidgetState.ACTION_BRANCH, WidgetState.EXTRA_BRANCH, "Organic")

            val addIntent = Intent(context, AddChapterActivity::class.java)
                .putExtra(WidgetState.EXTRA_SUBJECT, state.activeSubject)
            val addPending = PendingIntent.getActivity(
                context,
                widgetId + 8000,
                addIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.add_chapter, addPending)

            val serviceIntent = Intent(context, ChapterRemoteViewsService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .setData(android.net.Uri.parse("jee-widget://chapters/$widgetId"))
            views.setRemoteAdapter(R.id.chapter_list, serviceIntent)
            views.setEmptyView(R.id.chapter_list, R.id.chapter_list_empty)
            val templateIntent = Intent(context, SyllabusWidgetProvider::class.java)
                .setAction(WidgetState.ACTION_ROW)
                .putExtra(WidgetState.EXTRA_WIDGET_ID, widgetId)
                .setData(android.net.Uri.parse("jee-widget://row/$widgetId"))
            val template = PendingIntent.getBroadcast(
                context,
                widgetId + 9000,
                templateIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setPendingIntentTemplate(R.id.chapter_list, template)
        }

        private fun subjectStats(subject: String, state: SavedWidgetState): SubjectStats {
            val chapters = ChapterData.chapters.getValue(subject) + state.customChapters.getValue(subject)
            val totalWeight = chapters.sumOf { it.weight }
            val completed = chapters.filter { it.id in state.done }
            val doneWeight = completed.sumOf { it.weight }
            return SubjectStats(
                percentDone = if (totalWeight > 0) doneWeight / totalWeight * 100.0 else 0.0,
                done = completed.size,
                total = chapters.size
            )
        }

        private fun filteredChapters(state: SavedWidgetState): List<Chapter> =
            (ChapterData.chapters.getValue(state.activeSubject) + state.customChapters.getValue(state.activeSubject))
                .filter { chapter ->
                    (state.classFilter == "pending" && chapter.id !in state.done ||
                        state.classFilter == chapter.schoolClass) &&
                        (state.activeSubject != "che" || state.branchFilter == "all" ||
                            chapter.branch.equals(state.branchFilter, ignoreCase = true))
                }

        private fun setMiniRing(views: RemoteViews, ringId: Int, labelId: Int, stats: SubjectStats) {
            views.setImageViewBitmap(ringId, donutBitmap(stats.percentDone, false))
            views.setTextViewText(labelId, "${max(0.0, 100.0 - stats.percentDone).toInt()}%")
        }

        private fun donutBitmap(progress: Double, main: Boolean): Bitmap {
            val size = if (main) 384 else 192
            val stroke = if (main) 34f else 20f
            val center = size / 2f
            val radius = center - stroke / 2f
            val rect = RectF(center - radius, center - radius, center + radius, center + radius)
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = PENDING_RED
                style = Paint.Style.STROKE
                strokeWidth = stroke
            }
            val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COMPLETED_GREEN
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(rect, -90f, 360f, false, track)
            val sweep = 360f * progress.coerceIn(0.0, 100.0).toFloat() / 100f
            if (sweep > 0f) canvas.drawArc(rect, -90f, sweep, false, arc)
            return bitmap
        }

        private fun styleFilter(views: RemoteViews, id: Int, selected: Boolean, color: Int) {
            val background = when {
                !selected -> R.drawable.widget_tile
                color == 0xFF12A883.toInt() -> R.drawable.widget_filter_teal
                else -> R.drawable.widget_filter_dark
            }
            views.setInt(id, "setBackgroundResource", background)
            views.setTextColor(id, if (selected) 0xFFFFFFFF.toInt() else 0xFF6B6A65.toInt())
        }

        private fun setBroadcast(
            views: RemoteViews,
            context: Context,
            viewId: Int,
            action: String,
            extra: String? = null,
            value: String? = null
        ) {
            val intent = Intent(context, SyllabusWidgetProvider::class.java).setAction(action)
            if (extra != null && value != null) intent.putExtra(extra, value)
            views.setOnClickPendingIntent(viewId, immutableBroadcast(context, intent, viewId))
        }

        private fun setBroadcast(
            views: RemoteViews,
            context: Context,
            viewId: Int,
            action: String,
            extra: String,
            value: Int
        ) {
            val intent = Intent(context, SyllabusWidgetProvider::class.java)
                .setAction(action)
                .putExtra(extra, value)
            views.setOnClickPendingIntent(viewId, immutableBroadcast(context, intent, viewId))
        }

        private fun immutableBroadcast(context: Context, intent: Intent, requestCode: Int): PendingIntent {
            intent.data = android.net.Uri.parse("jee-widget://button/$requestCode")
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun broadcastIntent(state: String) =
            Intent().setClassName("com.funmaz38art.jeewidget", "com.funmaz38art.jeewidget.SyllabusWidgetProvider")
                .setAction(state)

        private fun applyRowAction(context: Context, state: SavedWidgetState, intent: Intent) {
            val id = intent.getStringExtra(WidgetState.EXTRA_CHAPTER) ?: return
            when (intent.getStringExtra(WidgetState.EXTRA_ACTION)) {
                "toggle" -> if (!state.done.add(id)) state.done.remove(id)
                "accuracy" -> {
                    val current = state.chapterAcc[id] ?: WidgetState.DEFAULT_ACCURACY
                    state.chapterAcc[id] = (current + intent.getIntExtra(WidgetState.EXTRA_DELTA, 0)).coerceIn(20, 100)
                }
                "delete" -> {
                    state.customChapters.values.forEach { list -> list.removeAll { it.id == id } }
                    state.done.remove(id)
                    state.chapterAcc.remove(id)
                    WidgetState.preferences(context).edit().remove("chapterAcc_$id").commit()
                }
            }
        }

        private fun Double.oneDecimal() = String.format(Locale.US, "%.1f", this)
    }
}

private data class SubjectStats(
    val percentDone: Double,
    val done: Int,
    val total: Int
)
