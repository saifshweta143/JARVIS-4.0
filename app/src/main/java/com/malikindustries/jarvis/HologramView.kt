
package com.malikindustries.jarvis

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.*

class HologramView @JvmOverloads constructor(
    context: Context,
    attrs: android.util.AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var rotationX = -0.25f
    private var rotationY = 0f
    private var zoom = 1f

    private var autoRotate = true
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false

    private val cyan = Color.rgb(0, 235, 255)
    private val blue = Color.rgb(0, 125, 255)
    private val white = Color.rgb(210, 250, 255)

    private val scaleDetector =
        ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(
                    detector: ScaleGestureDetector
                ): Boolean {
                    zoom = (zoom * detector.scaleFactor)
                        .coerceIn(0.45f, 3.5f)

                    invalidate()
                    return true
                }
            }
        )

    fun setAutoRotate(enabled: Boolean) {
        autoRotate = enabled
        invalidate()
    }

    fun pauseRotation() {
        autoRotate = false
        invalidate()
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

        val size = min(width, height) * 0.29f * zoom

        if (autoRotate) {
            rotationY += 0.008f

            if (rotationY > 2f * PI) {
                rotationY -= (2f * PI).toFloat()
            }

            postInvalidateOnAnimation()
        }

        drawOuterHUD(canvas, cx, cy, size)
        drawEnergyRings(canvas, cx, cy, size)
        drawReactorCore(canvas, cx, cy, size)
        drawEnergyParticles(canvas, cx, cy, size)
        drawLabels(canvas, cx, cy, size)
    }

    private fun drawOuterHUD(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float
    ) {
        paint.color = cyan
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f * density
        paint.alpha = 90

        val radius = size * 1.65f

        canvas.save()
        canvas.rotate(
            Math.toDegrees(rotationY.toDouble()).toFloat(),
            cx,
            cy
        )

        canvas.drawCircle(cx, cy, radius, paint)
        canvas.drawCircle(cx, cy, radius * 1.08f, paint)

        for (i in 0 until 72) {
            canvas.save()
            canvas.rotate(i * 5f, cx, cy)

            val inner = if (i % 6 == 0) {
                radius * 0.90f
            } else {
                radius * 0.96f
            }

            paint.alpha = if (i % 6 == 0) 220 else 85
            paint.strokeWidth =
                if (i % 6 == 0) 2f * density else 1f * density

            canvas.drawLine(
                cx,
                cy - inner,
                cx,
                cy - radius * 1.04f,
                paint
            )

            canvas.restore()
        }

        canvas.restore()

        paint.alpha = 120
        canvas.drawCircle(cx, cy, size * 1.78f, paint)
    }

    private fun drawEnergyRings(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float
    ) {
        val rotation = Math.toDegrees(
            rotationY.toDouble()
        ).toFloat()

        val ringSizes = floatArrayOf(
            1.40f,
            1.22f,
            1.05f,
            0.91f
        )

        for (i in ringSizes.indices) {
            canvas.save()

            canvas.rotate(
                rotation * if (i % 2 == 0) 1f else -1f,
                cx,
                cy
            )

            paint.style = Paint.Style.STROKE
            paint.color = if (i % 2 == 0) cyan else blue
            paint.strokeWidth = (2f - i * 0.25f) * density
            paint.alpha = 190

            val r = size * ringSizes[i]

            canvas.drawOval(
                cx - r,
                cy - r * 0.72f,
                cx + r,
                cy + r * 0.72f,
                paint
            )

            paint.alpha = 255
            paint.strokeWidth = 2f * density

            val rect = RectF(
                cx - r,
                cy - r * 0.72f,
                cx + r,
                cy + r * 0.72f
            )

            canvas.drawArc(
                rect,
                20f,
                65f,
                false,
                paint
            )

            canvas.drawArc(
                rect,
                200f,
                65f,
                false,
                paint
            )

            canvas.restore()
        }
    }

    private fun drawReactorCore(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float
    ) {
        val core = size * 0.48f

        paint.style = Paint.Style.FILL
        paint.color = blue
        paint.alpha = 35
        canvas.drawCircle(cx, cy, core * 1.35f, paint)

        paint.color = cyan
        paint.alpha = 55
        canvas.drawCircle(cx, cy, core * 1.12f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f * density
        paint.color = cyan
        paint.alpha = 255

        canvas.drawCircle(cx, cy, core, paint)

        paint.strokeWidth = 2f * density
        paint.color = white
        canvas.drawCircle(cx, cy, core * 0.78f, paint)

        paint.color = blue
        paint.strokeWidth = 3f * density
        canvas.drawCircle(cx, cy, core * 0.62f, paint)

        drawInnerReactor(canvas, cx, cy, core)
    }

    private fun drawInnerReactor(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        core: Float
    ) {
        canvas.save()

        canvas.rotate(
            Math.toDegrees(rotationY.toDouble()).toFloat() * -2f,
            cx,
            cy
        )

        paint.style = Paint.Style.STROKE
        paint.color = cyan
        paint.strokeWidth = 3f * density
        paint.alpha = 255

        val path = Path()

        for (i in 0 until 6) {
            val angle = Math.toRadians(
                (i * 60 - 30).toDouble()
            )

            val x = cx + cos(angle).toFloat() * core * 0.52f
            val y = cy + sin(angle).toFloat() * core * 0.52f

            if (i == 0) path.moveTo(x, y)
            else path.lineTo(x, y)
        }

        path.close()
        canvas.drawPath(path, paint)

        paint.style = Paint.Style.FILL
        paint.color = cyan
        paint.alpha = 85
        canvas.drawCircle(cx, cy, core * 0.36f, paint)

        paint.style = Paint.Style.STROKE
        paint.color = white
        paint.strokeWidth = 2f * density
        paint.alpha = 255
        canvas.drawCircle(cx, cy, core * 0.28f, paint)

        paint.style = Paint.Style.FILL
        paint.color = white
        canvas.drawCircle(cx, cy, core * 0.10f, paint)

        canvas.restore()
    }

    private fun drawEnergyParticles(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float
    ) {
        canvas.save()

        canvas.rotate(
            Math.toDegrees(rotationY.toDouble()).toFloat(),
            cx,
            cy
        )

        paint.style = Paint.Style.FILL
        paint.color = cyan
        paint.alpha = 220

        for (i in 0 until 12) {
            val angle = Math.toRadians((i * 30).toDouble())

            val x = cx + cos(angle).toFloat() * size * 1.55f
            val y = cy + sin(angle).toFloat() * size * 1.55f

            canvas.drawCircle(
                x,
                y,
                2.5f * density,
                paint
            )
        }

        canvas.restore()
    }

    private fun drawLabels(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float
    ) {
        paint.style = Paint.Style.FILL
        paint.color = cyan
        paint.alpha = 230
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 12f * density

        canvas.drawText(
            "MALIK INDUSTRIES",
            cx,
            cy - size * 1.85f,
            paint
        )

        paint.textSize = 10f * density
        paint.alpha = 200

        canvas.drawText(
            "ARC REACTOR SYSTEM",
            cx,
            cy + size * 1.95f,
            paint
        )

        paint.textSize = 9f * density
        paint.alpha = 150

        canvas.drawText(
            "360° HOLOGRAPHIC INTERFACE",
            cx,
            cy + size * 2.15f,
            paint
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

                    rotationX = (
                        rotationX + dy * 0.008f
                    ).coerceIn(-1.5f, 1.5f)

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
