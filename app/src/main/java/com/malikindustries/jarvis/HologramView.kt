
package com.malikindustries.jarvis

import android.content.Context
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.runtime.withFrameNanos
import io.github.sceneview.SceneView
import io.github.sceneview.rememberCameraManipulator
import io.github.sceneview.rememberModelInstance
import io.github.sceneview.math.Rotation

class HologramView(context: Context) : FrameLayout(context) {

    private val autoRotateState = mutableStateOf(true)
    private val pausedState = mutableStateOf(false)
    private val rotationYState = mutableFloatStateOf(0f)
    private val resetKey = mutableIntStateOf(0)

    private val composeView = ComposeView(context)

    init {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnDetachedFromWindow
        )

        addView(
            composeView,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            )
        )

        composeView.setContent {

            LaunchedEffect(
                autoRotateState.value,
                pausedState.value
            ) {
                while (
                    autoRotateState.value &&
                    !pausedState.value
                ) {
                    withFrameNanos {
                        rotationYState.floatValue =
                            (rotationYState.floatValue + 0.35f) % 360f
                    }
                }
            }

            key(resetKey.intValue) {

                SceneView(
                    modifier = Modifier.fillMaxSize(),
                    cameraManipulator = rememberCameraManipulator()
                ) {

                    val reactor = rememberModelInstance(
                        modelLoader,
                        "models/source_arc reactor assembled-compressed.glb"
                    )

                    reactor?.let {
                        ModelNode(
                            modelInstance = it,
                            scaleToUnits = 1.0f,
                            rotation = Rotation(
                                x = 0f,
                                y = rotationYState.floatValue,
                                z = 0f
                            )
                        )
                    }
                }
            }
        }
    }

    fun setAutoRotate(enabled: Boolean) {
        autoRotateState.value = enabled
        pausedState.value = false
    }

    fun pauseRotation() {
        pausedState.value = true
    }

    fun resumeRotation() {
        pausedState.value = false
        autoRotateState.value = true
    }

    fun resetView() {
        rotationYState.floatValue = 0f
        pausedState.value = false
        resetKey.intValue++
    }
}
