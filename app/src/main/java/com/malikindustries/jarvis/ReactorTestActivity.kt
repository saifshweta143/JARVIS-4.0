
package com.malikindustries.jarvis

import android.app.Activity
import android.os.Bundle
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import io.github.sceneview.SceneView
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberModelInstance

class ReactorTestActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val composeView = ComposeView(this)

        composeView.setContent {
            val engine = rememberEngine()
            val modelLoader = rememberModelLoader(engine)

            SceneView(
                modifier = Modifier.fillMaxSize(),
                engine = engine,
                modelLoader = modelLoader
            ) {
                val reactor = rememberModelInstance(
                    modelLoader,
                    "models/source_arc reactor assembled-compressed.glb"
                )

                reactor?.let {
                    ModelNode(
                        modelInstance = it,
                        scaleToUnits = 1.0f
                    )
                }
            }
        }

        setContentView(composeView)
    }
}
