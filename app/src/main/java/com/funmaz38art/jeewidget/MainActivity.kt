package com.funmaz38art.jeewidget

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

class MainActivity : Activity() {
    private val createBackup = 1
    private val restoreBackup = 2

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFFEAE9E4.toInt()
        window.navigationBarColor = 0xFFEAE9E4.toInt()
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(32), dp(24), dp(24))
            setBackgroundColor(0xFFEAE9E4.toInt())
        }
        page.addView(TextView(this).apply {
            text = "JEE Syllabus 4x2 Widget"
            textSize = 22f
            setTextColor(0xFF18181B.toInt())
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        page.addView(TextView(this).apply {
            text = "Add the resizable 4×2 JEE Syllabus Widget to your Home Screen. Tap CHE LEFT inside the widget to open its checklist. Chapter checks, filters, and accuracy controls work directly on the widget."
            textSize = 15f
            setTextColor(0xFF6B6A65.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(24))
        })
        page.addView(Button(this).apply {
            text = "Back up widget data (JSON)"
            setOnClickListener {
                startActivityForResult(
                    Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "jee-syllabus-widget-backup.json"),
                    createBackup
                )
            }
        })
        page.addView(Button(this).apply {
            text = "Restore widget data (JSON)"
            setOnClickListener {
                startActivityForResult(
                    Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json"),
                    restoreBackup
                )
            }
        })
        setContentView(page)
    }

    @Deprecated("Deprecated in Android API; retained for a minimal dependency-free document picker.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        try {
            when (requestCode) {
                createBackup -> writeBackup(uri)
                restoreBackup -> readBackup(uri)
            }
        } catch (error: Exception) {
            Toast.makeText(this, error.message ?: "Could not read or write backup.", Toast.LENGTH_LONG).show()
        }
    }

    private fun writeBackup(uri: Uri) {
        contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
            it.write(WidgetState.export(this).toString(2))
        } ?: error("Could not create the backup file.")
        Toast.makeText(this, "Backup saved.", Toast.LENGTH_SHORT).show()
    }

    private fun readBackup(uri: Uri) {
        val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: error("Could not open the backup file.")
        val json = JSONObject(raw)
        WidgetState.restore(this, json)
        sendBroadcast(Intent(this, SyllabusWidgetProvider::class.java).setAction(WidgetState.ACTION_REFRESH))
        Toast.makeText(this, "Widget data restored.", Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}
