
package com.malikindustries.jarvis

import android.app.Activity
import android.os.Bundle
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import io.github.sceneview.SceneView

class ReactorTestActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val composeView = ComposeView(this)

        composeView.setContent {
            SceneView(
                modifier = Modifier.fillMaxSize()
            ) {
            }
        }

        setContentView(composeView)
    }
}
