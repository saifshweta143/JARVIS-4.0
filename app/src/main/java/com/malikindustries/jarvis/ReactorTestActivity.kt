
package com.malikindustries.jarvis

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.TextView
import android.widget.ScrollView
import android.util.Log

class ReactorTestActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val output = TextView(this).apply {
            text = "JARVIS REACTOR DIAGNOSTICS\n\nStarting..."
            textSize = 16f
            setTextColor(Color.CYAN)
            setPadding(25, 40, 25, 40)
            gravity = Gravity.TOP
            setBackgroundColor(Color.BLACK)
        }

        val scroll = ScrollView(this)
        scroll.addView(output)
        setContentView(scroll)

        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val report = Log.getStackTraceString(error)

            runOnUiThread {
                output.text = "REACTOR CRASH REPORT\n\n$report"
            }

            Log.e("JARVIS_REACTOR", report)
        }

        output.text = "JARVIS REACTOR DIAGNOSTICS\n\nActivity started successfully.\n"
    }
}
