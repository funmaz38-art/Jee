package com.funmaz38art.jee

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
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import java.util.Locale
import kotlin.math.max

private const val GREEN = 0xFF00E676.toInt()
private const val RED = 0xFFFF1744.toInt()

private data class WidgetSubjectStats(
    val weight: Double,
    val marks: Double,
    val projected: Double,
    val done: Int,
    val total: Int
)

class SyllabusWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        updateWidgets(context, manager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        updateWidgets(context, manager, intArrayOf(appWidgetId))
    }

    companion object {
        fun updateWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
            if (ids.isEmpty()) return
            val prefs = context.getSharedPreferences("jee_syllabus_marks_tracker_v3", Context.MODE_PRIVATE)
            val checked = prefs.getStringSet("done_ids", null)
                ?: setOf("p2", "p3", "c13", "m1", "m2", "m3", "m4")
            val chapters = ChapterData.chapters
            val total = chapters.values.sumOf { it.size }
            val subjects = ChapterData.subjects.keys.associateWith { key ->
                val list = chapters.getValue(key)
                val completed = list.filter { it.id in checked }
                val weight = completed.sumOf { it.weight }
                val marks = weight / 100.0 * 120.0
                val projected = completed.sumOf { chapter ->
                    val accuracy = prefs.getInt("accuracy_${chapter.id}", 75).coerceIn(20, 100)
                    chapter.weight / 100.0 * 120.0 * accuracy / 100.0
                }
                WidgetSubjectStats(weight, marks, projected, completed.size, list.size)
            }
            val done = subjects.values.sumOf { it.done }
            val doneWeight = subjects.values.sumOf { it.weight } / 3.0
            val coveredMarks = subjects.values.sumOf { it.marks }
            val projectedMarks = subjects.values.sumOf { it.projected }
            val pendingMarks = max(0.0, 360.0 - coveredMarks)
            val pendingChapters = total - done
            val pendingWeight = max(0.0, 100.0 - doneWeight)
            val averageAccuracy = if (coveredMarks > 0) projectedMarks / coveredMarks * 100.0 else 75.0

            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.syllabus_widget)
                views.setTextViewText(R.id.widget_done, "$done ch done")
                views.setTextViewText(R.id.widget_done_percent, "${doneWeight.oneDecimal()}%")
                views.setTextViewText(R.id.widget_pending, "$pendingChapters ch pending")
                views.setTextViewText(R.id.widget_pending_percent, "${pendingWeight.oneDecimal()}%")
                views.setImageViewBitmap(R.id.widget_ring_main, ringBitmap(doneWeight))

                setSubjectRing(views, R.id.widget_ring_phy, R.id.widget_phy_left, subjects.getValue("phy"))
                setSubjectRing(views, R.id.widget_ring_che, R.id.widget_che_left, subjects.getValue("che"))
                setSubjectRing(views, R.id.widget_ring_mat, R.id.widget_mat_left, subjects.getValue("mat"))
                setSubjectCard(views, "phy", subjects.getValue("phy"))
                setSubjectCard(views, "che", subjects.getValue("che"))
                setSubjectCard(views, "mat", subjects.getValue("mat"))

                views.setTextViewText(R.id.widget_combined_percent, "${doneWeight.oneDecimal()}% · $done/$total ch")
                views.setTextViewText(R.id.widget_marks, "${coveredMarks.oneDecimal()}/360")
                views.setTextViewText(R.id.widget_remaining, "$pendingChapters ch")
                views.setTextViewText(R.id.widget_projected, "${projectedMarks.oneDecimal()}/360")
                views.setTextViewText(R.id.widget_accuracy, "${averageAccuracy.oneDecimal()}%")
                views.setTextViewText(R.id.widget_marks_left, "${pendingMarks.oneDecimal()} m")

                val options = manager.getAppWidgetOptions(id)
                val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
                views.setViewVisibility(
                    R.id.widget_mini_rings,
                    if (width >= 300 && height >= 155) View.VISIBLE else View.GONE
                )
                views.setViewVisibility(
                    R.id.widget_subjects,
                    if (width >= 330 && height >= 245) View.VISIBLE else View.GONE
                )
                views.setViewVisibility(
                    R.id.widget_combined,
                    if (width >= 330 && height >= 300) View.VISIBLE else View.GONE
                )
                views.setViewVisibility(
                    R.id.widget_projection,
                    if (width >= 330 && height >= 355) View.VISIBLE else View.GONE
                )

                val launch = PendingIntent.getActivity(
                    context,
                    id,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, launch)
                manager.updateAppWidget(id, views)
            }
        }

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, SyllabusWidgetProvider::class.java))
            updateWidgets(context, manager, ids)
        }

        private fun setSubjectRing(views: RemoteViews, ringId: Int, textId: Int, stats: WidgetSubjectStats) {
            views.setImageViewBitmap(ringId, ringBitmap(stats.weight))
            views.setTextViewText(textId, "${max(0.0, 100.0 - stats.weight).toInt()}%")
        }

        private fun setSubjectCard(views: RemoteViews, key: String, stats: WidgetSubjectStats) {
            val percentId: Int
            val summaryId: Int
            when (key) {
                "phy" -> {
                    percentId = R.id.widget_phy_percent
                    summaryId = R.id.widget_phy_summary
                }
                "che" -> {
                    percentId = R.id.widget_che_percent
                    summaryId = R.id.widget_che_summary
                }
                else -> {
                    percentId = R.id.widget_mat_percent
                    summaryId = R.id.widget_mat_summary
                }
            }
            views.setTextViewText(percentId, "${stats.weight.oneDecimal()}%")
            views.setTextViewText(
                summaryId,
                "${stats.done}/${stats.total} ch · ${stats.marks.oneDecimal()}/120 m"
            )
        }

        private fun ringBitmap(value: Double): Bitmap {
            val size = 160
            val stroke = 20f
            val center = size / 2f
            val radius = center - stroke / 2f
            val bounds = RectF(center - radius, center - radius, center + radius, center + radius)
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = RED
                style = Paint.Style.STROKE
                strokeWidth = stroke
            }
            val progress = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = GREEN
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(bounds, -90f, 360f, false, track)
            val sweep = 360f * value.coerceIn(0.0, 100.0).toFloat() / 100f
            if (sweep > 0f) canvas.drawArc(bounds, -90f, sweep, false, progress)
            return bitmap
        }

        private fun Double.oneDecimal() = String.format(Locale.US, "%.1f", this)
    }
}
