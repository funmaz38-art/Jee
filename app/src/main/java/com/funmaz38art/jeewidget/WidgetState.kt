package com.funmaz38art.jeewidget

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class SavedWidgetState(
    var widgetMode: Boolean = false,
    var activeSubject: String = "che",
    var classFilter: String = "11",
    var branchFilter: String = "all",
    val done: MutableSet<String> = mutableSetOf("p2", "p3", "c13", "m1", "m2", "m3", "m4"),
    val chapterAcc: MutableMap<String, Int> = mutableMapOf(),
    val customChapters: MutableMap<String, MutableList<Chapter>> = mutableMapOf(
        "phy" to mutableListOf(),
        "che" to mutableListOf(),
        "mat" to mutableListOf()
    )
)

object WidgetState {
    const val PREFS_NAME = "jee_solid_4x2_widget_v1"
    const val DEFAULT_ACCURACY = 75

    const val ACTION_OPEN = "com.funmaz38art.jeewidget.OPEN_CHECKLIST"
    const val ACTION_CLOSE = "com.funmaz38art.jeewidget.CLOSE_CHECKLIST"
    const val ACTION_SUBJECT = "com.funmaz38art.jeewidget.SUBJECT"
    const val ACTION_CLASS = "com.funmaz38art.jeewidget.CLASS_FILTER"
    const val ACTION_BRANCH = "com.funmaz38art.jeewidget.BRANCH_FILTER"
    const val ACTION_ROW = "com.funmaz38art.jeewidget.ROW_ACTION"
    const val ACTION_REFRESH = "com.funmaz38art.jeewidget.RESTORE_STATE"

    const val EXTRA_DIRECTION = "direction"
    const val EXTRA_FILTER = "filter"
    const val EXTRA_BRANCH = "branch"
    const val EXTRA_ACTION = "row_action"
    const val EXTRA_CHAPTER = "chapter_id"
    const val EXTRA_DELTA = "delta"
    const val EXTRA_SUBJECT = "subject"
    const val EXTRA_WIDGET_ID = "widget_id"

    val subjectKeys = listOf("phy", "che", "mat")

    fun preferences(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): SavedWidgetState = load(preferences(context))

    fun ensureInitialized(context: Context): SavedWidgetState {
        val prefs = preferences(context)
        val state = load(prefs)
        if (!prefs.contains("widgetMode") ||
            !prefs.contains("activeSubject") ||
            !prefs.contains("classFilter") ||
            !prefs.contains("branchFilter") ||
            !prefs.contains("done")
        ) {
            save(prefs, state)
        }
        return state
    }

    fun load(prefs: SharedPreferences): SavedWidgetState {
        val state = SavedWidgetState(
            widgetMode = prefs.getBoolean("widgetMode", false),
            activeSubject = prefs.getString("activeSubject", "che") ?: "che",
            classFilter = prefs.getString("classFilter", "11") ?: "11",
            branchFilter = prefs.getString("branchFilter", "all") ?: "all",
            done = (prefs.getStringSet("done", null)
                ?: setOf("p2", "p3", "c13", "m1", "m2", "m3", "m4")).toMutableSet()
        )
        if (state.activeSubject !in subjectKeys) state.activeSubject = "che"
        if (state.classFilter !in setOf("11", "12", "pending")) state.classFilter = "11"
        if (state.branchFilter !in setOf("all", "Physical", "Inorganic", "Organic")) state.branchFilter = "all"
        ChapterData.chapters.values.flatten().forEach { chapter ->
            state.chapterAcc[chapter.id] = prefs.getInt("chapterAcc_${chapter.id}", DEFAULT_ACCURACY).coerceIn(20, 100)
        }
        prefs.all.keys.filter { it.startsWith("chapterAcc_custom_") }.forEach { key ->
            state.chapterAcc[key.removePrefix("chapterAcc_")] = prefs.getInt(key, DEFAULT_ACCURACY).coerceIn(20, 100)
        }
        readCustomChapters(prefs.getString("customChapters", null), state)
        state.customChapters.values.flatten().forEach { chapter ->
            state.chapterAcc[chapter.id] = prefs.getInt("chapterAcc_${chapter.id}", DEFAULT_ACCURACY).coerceIn(20, 100)
        }
        return state
    }

    fun save(context: Context, state: SavedWidgetState) = save(preferences(context), state)

    fun save(prefs: SharedPreferences, state: SavedWidgetState) {
        val custom = JSONObject()
        subjectKeys.forEach { subject ->
            val array = JSONArray()
            state.customChapters[subject].orEmpty().forEach { chapter ->
                array.put(
                    JSONObject()
                        .put("id", chapter.id)
                        .put("name", chapter.name)
                        .put("cls", chapter.schoolClass)
                        .put("branch", chapter.branch)
                        .put("weight", chapter.weight)
                )
            }
            custom.put(subject, array)
        }
        val editor = prefs.edit()
            .putBoolean("widgetMode", state.widgetMode)
            .putString("activeSubject", state.activeSubject)
            .putString("classFilter", state.classFilter)
            .putString("branchFilter", state.branchFilter)
            .putStringSet("done", state.done.toSet())
            .putString("customChapters", custom.toString())
        state.chapterAcc.forEach { (id, value) ->
            editor.putInt("chapterAcc_$id", value.coerceIn(20, 100))
        }
        check(editor.commit()) { "Could not save widget state locally." }
    }

    fun addCustomChapter(context: Context, subject: String, chapter: Chapter) {
        val state = load(context)
        state.customChapters.getValue(subject).add(chapter)
        save(context, state)
    }

    fun restore(context: Context, json: JSONObject) {
        val prefs = preferences(context)
        val editor = prefs.edit().clear()
        val done = json.optJSONArray("done")
        if (done != null) {
            val ids = mutableSetOf<String>()
            for (i in 0 until done.length()) ids.add(done.getString(i))
            editor.putStringSet("done", ids)
        }
        editor.putBoolean("widgetMode", json.optBoolean("widgetMode", false))
        editor.putString("activeSubject", json.optString("activeSubject", "che"))
        editor.putString("classFilter", json.optString("classFilter", "11"))
        editor.putString("branchFilter", json.optString("branchFilter", "all"))
        val accuracy = json.optJSONObject("chapterAcc") ?: JSONObject()
        accuracy.keys().forEach { key -> editor.putInt("chapterAcc_$key", accuracy.optInt(key, DEFAULT_ACCURACY).coerceIn(20, 100)) }
        editor.putString("customChapters", (json.optJSONObject("customChapters") ?: JSONObject()).toString())
        check(editor.commit()) { "Could not restore widget data." }
    }

    fun export(context: Context): JSONObject {
        val state = load(context)
        val done = JSONArray()
        state.done.forEach(done::put)
        val accuracy = JSONObject()
        state.chapterAcc.forEach { (id, value) -> accuracy.put(id, value) }
        val custom = JSONObject()
        subjectKeys.forEach { subject ->
            val array = JSONArray()
            state.customChapters[subject].orEmpty().forEach { chapter ->
                array.put(
                    JSONObject()
                        .put("id", chapter.id)
                        .put("name", chapter.name)
                        .put("cls", chapter.schoolClass)
                        .put("branch", chapter.branch)
                        .put("weight", chapter.weight)
                )
            }
            custom.put(subject, array)
        }
        return JSONObject()
            .put("widgetMode", state.widgetMode)
            .put("activeSubject", state.activeSubject)
            .put("classFilter", state.classFilter)
            .put("branchFilter", state.branchFilter)
            .put("done", done)
            .put("chapterAcc", accuracy)
            .put("customChapters", custom)
    }

    private fun readCustomChapters(raw: String?, state: SavedWidgetState) {
        if (raw.isNullOrBlank()) return
        val root = JSONObject(raw)
        subjectKeys.forEach { subject ->
            val array = root.optJSONArray(subject) ?: return@forEach
            val target = state.customChapters.getValue(subject)
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                val id = item.optString("id")
                val name = item.optString("name")
                val schoolClass = item.optString("cls")
                if (id.isBlank() || name.isBlank() || schoolClass !in setOf("11", "12")) continue
                target.add(
                    Chapter(
                        id = id,
                        name = name,
                        schoolClass = schoolClass,
                        branch = item.optString("branch", "Custom"),
                        weight = item.optDouble("weight", 2.0).coerceIn(0.5, 25.0)
                    )
                )
            }
        }
    }
}
