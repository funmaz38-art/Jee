package com.funmaz38art.jee

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class SyllabusWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        updateWidgets(context, manager, appWidgetIds)
    }

    companion object {
        fun updateWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
            if (ids.isEmpty()) return
            val prefs = context.getSharedPreferences("jee_syllabus_marks_tracker_v3", Context.MODE_PRIVATE)
            val checked = prefs.getStringSet("done_ids", null)
                ?: setOf("p2", "p3", "c13", "m1", "m2", "m3", "m4")
            val total = ChapterData.chapters.values.sumOf { it.size }
            val done = checked.size.coerceAtMost(total)
            val doneWeight = ChapterData.chapters.values.flatten()
                .filter { it.id in checked }
                .sumOf { it.weight } / 3.0
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.syllabus_widget)
                views.setTextViewText(R.id.widget_done, "$done / $total chapters done")
                views.setTextViewText(R.id.widget_pending, "${total - done} chapters pending  ·  ${"%.1f".format(java.util.Locale.US, doneWeight)}% covered")
                views.setProgressBar(R.id.widget_progress, 100, doneWeight.toInt().coerceIn(0, 100), false)
                val launch = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_done, launch)
                manager.updateAppWidget(id, views)
            }
        }

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, SyllabusWidgetProvider::class.java))
            updateWidgets(context, manager, ids)
        }
    }
}
