
package com.malikindustries.jarvis

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.widget.TextView
import android.view.Gravity

class ReactorTestActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val screen = TextView(this).apply {
            text = "JARVIS REACTOR TEST\n\nActivity ONLINE"
            textSize = 24f
            setTextColor(Color.CYAN)
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
        }

        setContentView(screen)
    }
}
