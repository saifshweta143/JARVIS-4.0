package com.malikindustries.jarvis

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ScaleGestureDetector
import kotlin.math.*

class HologramView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.CYAN
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
    }

    private var rotationX = -0.25f
    private var rotationY = 0f
    private var zoom = 1f

    private var autoRotate = true
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false

    private val cyan = Color.rgb(0, 235, 255)

    private val scaleDetector =
        ScaleGestureDetector(context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    zoom = (zoom * detector.scaleFactor).coerceIn(0.45f, 3.5f)
                    invalidate()
                    return true
                }
            })

    fun setAutoRotate(enabled: Boolean) {
        autoRotate = enabled
        invalidate()
    }

    fun pauseRotation() {
        autoRotate = false
    }

    fun resumeRotation() {
        autoRotate = true
        invalidate()
    }

    fun resetView() {
        rotationX = -0.25f
        rotationY = 0f
        zoom = 1f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val cx = width / 2f
        val cy = height / 2f
        val size = min(width, height) * 0.30f * zoom

        if (autoRotate) {
            rotationY += 0.012f
            if (rotationY > 2 * PI) rotationY -= (2 * PI).toFloat()
            postInvalidateOnAnimation()
        }

        paint.color = cyan
        paint.strokeWidth = 1.2f
        paint.alpha = 110

        // Outer holographic rings
        for (i in 1..3) {
            val radius = size * (1f + i * 0.18f)
            canvas.save()
            canvas.rotate(
                Math.toDegrees(rotationY.toDouble()).toFloat(),
                cx, cy
            )
            canvas.drawOval(
                cx - radius, cy - radius * 0.38f,
                cx + radius, cy + radius * 0.38f,
                paint
            )
            canvas.restore()
        }

        // 3D wireframe sphere
        paint.alpha = 210
        paint.strokeWidth = 1.5f

        val rings = 12
        val segments = 36

        for (i in 1 until rings) {
            val latitude = -PI / 2 + PI * i / rings
            val path = Path()

            for (j in 0..segments) {
                val longitude = 2 * PI * j / segments

                val x = cos(latitude) * cos(longitude)
                val y = sin(latitude)
                val z = cos(latitude) * sin(longitude)

                val point = project(x, y, z, size, cx, cy)

                if (j == 0) path.moveTo(point.first, point.second)
                else path.lineTo(point.first, point.second)
            }
            canvas.drawPath(path, paint)
        }

        for (j in 0 until segments step 3) {
            val longitude = 2 * PI * j / segments
            val path = Path()

            for (i in 0..rings * 4) {
                val latitude = -PI / 2 + PI * i / (rings * 4)

                val x = cos(latitude) * cos(longitude)
                val y = sin(latitude)
                val z = cos(latitude) * sin(longitude)

                val point = project(x, y, z, size, cx, cy)

                if (i == 0) path.moveTo(point.first, point.second)
                else path.lineTo(point.first, point.second)
            }
            canvas.drawPath(path, paint)
        }

        // Central energy core
        paint.style = Paint.Style.FILL
        paint.alpha = 45
        canvas.drawCircle(cx, cy, size * 0.30f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.alpha = 255
        canvas.drawCircle(cx, cy, size * 0.30f, paint)
        canvas.drawCircle(cx, cy, size * 0.18f, paint)

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 11f * resources.displayMetrics.density
        paint.alpha = 230
        canvas.drawText("J.A.R.V.I.S. 3D", cx, cy + size * 1.65f, paint)

        paint.style = Paint.Style.STROKE
    }

    private fun project(
        x: Double,
        y: Double,
        z: Double,
        size: Float,
        cx: Float,
        cy: Float
    ): Pair<Float, Float> {

        val cosY = cos(rotationY.toDouble())
        val sinY = sin(rotationY.toDouble())
        val cosX = cos(rotationX.toDouble())
        val sinX = sin(rotationX.toDouble())

        val rx = x * cosY - z * sinY
        val rz = x * sinY + z * cosY
        val ry = y * cosX - rz * sinX
        val depth = y * sinX + rz * cosX

        val perspective = 3.5 / (3.5 + depth)

        return Pair(
            cx + (rx * size * perspective).toFloat(),
            cy - (ry * size * perspective).toFloat()
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                dragging = true
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                dragging = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (dragging && event.pointerCount == 1) {
                    val dx = event.x - lastX
                    val dy = event.y - lastY

                    rotationY += dx * 0.008f
                    rotationX = (rotationX + dy * 0.008f)
                        .coerceIn(-1.5f, 1.5f)

                    lastX = event.x
                    lastY = event.y
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                dragging = false
                return true
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
        }

        return true
    }
}
