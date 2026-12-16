package com.funmaz38art.jeewidget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.text.SpannableString
import android.text.style.StrikethroughSpan
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import java.util.Locale

class ChapterRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        ChapterFactory(this, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1))
}

private class ChapterFactory(
    private val context: android.content.Context,
    private val widgetId: Int
) : RemoteViewsService.RemoteViewsFactory {
    private var chapters: List<Chapter> = emptyList()
    private var state = WidgetState.load(context)

    override fun onCreate() = reload()

    override fun onDataSetChanged() = reload()

    override fun onDestroy() {
        chapters = emptyList()
    }

    override fun getCount() = chapters.size

    override fun getViewAt(position: Int): RemoteViews? {
        if (position !in chapters.indices) return null
        val chapter = chapters[position]
        val done = chapter.id in state.done
        val accuracy = state.chapterAcc[chapter.id] ?: WidgetState.DEFAULT_ACCURACY
        val row = RemoteViews(context.packageName, R.layout.chapter_widget_row)
        row.setTextViewText(R.id.chapter_check, if (done) "✓" else "")
        row.setTextColor(
            R.id.chapter_check,
            if (done) 0xFF12A883.toInt() else 0xFFFAF9F5.toInt()
        )
        val name = SpannableString(chapter.name)
        if (done) name.setSpan(StrikethroughSpan(), 0, name.length, 0)
        row.setTextViewText(R.id.chapter_name, name)
        row.setTextColor(R.id.chapter_name, if (done) 0xFF6B6A65.toInt() else 0xFF18181B.toInt())
        row.setTextViewText(
            R.id.chapter_details,
            "Class ${chapter.schoolClass} · ${chapter.branch} · ${chapter.weight.oneDecimal()}%"
        )
        row.setTextViewText(R.id.chapter_accuracy, "${accuracy}%")
        row.setViewVisibility(R.id.chapter_delete, if (chapter.id.startsWith("custom_")) android.view.View.VISIBLE else android.view.View.GONE)

        row.setOnClickFillInIntent(R.id.chapter_row, action("toggle", chapter.id))
        row.setOnClickFillInIntent(R.id.chapter_check, action("toggle", chapter.id))
        row.setOnClickFillInIntent(R.id.chapter_accuracy_down, action("accuracy", chapter.id, -5))
        row.setOnClickFillInIntent(R.id.chapter_accuracy_up, action("accuracy", chapter.id, 5))
        row.setOnClickFillInIntent(R.id.chapter_delete, action("delete", chapter.id))
        return row
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount() = 1
    override fun getItemId(position: Int) = chapters.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()
    override fun hasStableIds() = true

    private fun reload() {
        state = WidgetState.load(context)
        chapters = WidgetState.subjectKeys.let {
            val all = ChapterData.chapters.getValue(state.activeSubject) + state.customChapters.getValue(state.activeSubject)
            all.filter { chapter ->
                (state.classFilter == "pending" && chapter.id !in state.done ||
                    state.classFilter == chapter.schoolClass) &&
                    (state.activeSubject != "che" || state.branchFilter == "all" ||
                        chapter.branch.equals(state.branchFilter, ignoreCase = true))
            }
        }
    }

    private fun action(action: String, chapterId: String, delta: Int = 0): Intent =
        Intent()
            .putExtra(WidgetState.EXTRA_ACTION, action)
            .putExtra(WidgetState.EXTRA_CHAPTER, chapterId)
            .putExtra(WidgetState.EXTRA_DELTA, delta)
            .putExtra(WidgetState.EXTRA_WIDGET_ID, widgetId)

    private fun Double.oneDecimal() = String.format(Locale.US, "%.1f", this)
}
