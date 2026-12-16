package com.funmaz38art.jeewidget

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.Window
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.util.UUID

class AddChapterActivity : Activity() {
    private lateinit var chapterName: EditText
    private lateinit var chapterBranch: EditText
    private lateinit var chapterWeight: EditText
    private lateinit var chapterClass: Spinner
    private lateinit var subject: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        subject = intent.getStringExtra(WidgetState.EXTRA_SUBJECT)
            ?.takeIf { it in WidgetState.subjectKeys } ?: "che"
        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0.25f)

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFFFAF9F5.toInt())
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), 0xFFE6E3DC.toInt())
            }
        }
        panel.addView(TextView(this).apply {
            text = "Add ${ChapterData.subjects.getValue(subject)} Chapter"
            textSize = 17f
            setTextColor(0xFF18181B.toInt())
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })

        chapterName = field("Chapter name")
        panel.addView(chapterName, fieldParams(top = 12))

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        panel.addView(row, fieldParams(top = 8))
        chapterClass = Spinner(this)
        chapterClass.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("Class 11", "Class 12")
        )
        row.addView(chapterClass, LinearLayout.LayoutParams(0, dp(48), 1.0f))
        chapterBranch = field("Branch")
        row.addView(chapterBranch, LinearLayout.LayoutParams(0, dp(48), 1.2f).apply {
            marginStart = dp(6)
        })

        chapterWeight = field("Weightage %").apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL }
        panel.addView(chapterWeight, fieldParams(top = 8))

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        panel.addView(actions, fieldParams(top = 12))
        actions.addView(Button(this).apply {
            text = "Cancel"
            setOnClickListener { finish() }
        })
        actions.addView(Button(this).apply {
            text = "Save"
            setTextColor(0xFF12A883.toInt())
            setOnClickListener { saveChapter() }
        })

        setContentView(panel)
        window.setLayout(dp(320), WindowManager.LayoutParams.WRAP_CONTENT)
        window.setGravity(Gravity.CENTER)
    }

    private fun saveChapter() {
        val name = chapterName.text.toString().trim()
        val branchInput = chapterBranch.text.toString().trim()
        val weight = chapterWeight.text.toString().toDoubleOrNull()
        if (name.isBlank() || weight == null || weight !in 0.5..25.0) {
            Toast.makeText(this, "Enter a name and a weight from 0.5 to 25.", Toast.LENGTH_SHORT).show()
            return
        }
        val branch = branchInput.ifBlank { if (subject == "che") "Physical" else "Custom" }
        try {
            WidgetState.addCustomChapter(
                this,
                subject,
                Chapter(
                    id = "custom_${UUID.randomUUID()}",
                    name = name,
                    schoolClass = if (chapterClass.selectedItemPosition == 1) "12" else "11",
                    branch = branch,
                    weight = weight
                )
            )
            sendBroadcast(android.content.Intent(this, SyllabusWidgetProvider::class.java).setAction(WidgetState.ACTION_REFRESH))
            finish()
        } catch (error: IllegalStateException) {
            Toast.makeText(this, error.message ?: "Could not save chapter.", Toast.LENGTH_LONG).show()
        }
    }

    private fun field(hintText: String) = EditText(this).apply {
        hint = hintText
        textSize = 14f
        setSingleLine(true)
        setTextColor(0xFF18181B.toInt())
        setHintTextColor(0xFF6B6A65.toInt())
        setPadding(dp(12), 0, dp(12), 0)
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(0xFFF2F1EB.toInt())
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), 0xFFE6E3DC.toInt())
        }
    }

    private fun fieldParams(top: Int) = LinearLayout.LayoutParams(-1, dp(46)).apply {
        topMargin = dp(top)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}
