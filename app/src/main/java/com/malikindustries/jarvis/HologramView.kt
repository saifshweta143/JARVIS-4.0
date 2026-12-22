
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

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val metalPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var rotationX = 0f
    private var rotationY = 0f
    private var zoom = 1f
    private var autoRotate = true
    private var paused = false

    private var lastX = 0f
    private var lastY = 0f

    private val cyan = Color.rgb(0, 238, 255)
    private val blue = Color.rgb(0, 115, 255)
    private val darkMetal = Color.rgb(12, 28, 40)
    private val silver = Color.rgb(125, 170, 190)

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                zoom = (zoom * detector.scaleFactor).coerceIn(0.55f, 2.5f)
                invalidate()
                return true
            }
        }
    )

    init {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        glowPaint.style = Paint.Style.STROKE
        metalPaint.style = Paint.Style.FILL
        linePaint.style = Paint.Style.STROKE
        corePaint.style = Paint.Style.FILL
        textPaint.color = cyan
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = 11f
        textPaint.letterSpacing = 0.18f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val cx = width / 2f
        val cy = height / 2f
        val size = min(width, height) * 0.23f * zoom

        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(1f, 0.82f)
        canvas.rotate(rotationY)

        drawOuterHousing(canvas, size)
        drawMechanicalLayers(canvas, size)
        drawEnergyCore(canvas, size)
        drawEnergyBlades(canvas, size)

        canvas.restore()

        drawLabels(canvas, cx, cy, size)

        if (autoRotate && !paused) {
            rotationY += 0.35f
            postInvalidateDelayed(16)
        }
    }
    private fun drawOuterHousing(canvas: Canvas, s: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        p.color = Color.rgb(5, 15, 25)
        p.style = Paint.Style.FILL
        canvas.drawCircle(0f, 0f, s * 2.05f, p)

        p.color = silver
        p.style = Paint.Style.STROKE
        p.strokeWidth = s * 0.13f
        canvas.drawCircle(0f, 0f, s * 1.95f, p)

        p.color = darkMetal
        p.strokeWidth = s * 0.09f
        canvas.drawCircle(0f, 0f, s * 1.78f, p)

        p.color = cyan
        p.strokeWidth = s * 0.025f
        p.setShadowLayer(18f, 0f, 0f, cyan)
        canvas.drawCircle(0f, 0f, s * 1.84f, p)
        p.clearShadowLayer()

        for (i in 0 until 24) {
            val a = Math.toRadians(i * 15.0)
            val r1 = s * 1.83f
            val r2 = s * 2.02f

            val x1 = cos(a).toFloat() * r1
            val y1 = sin(a).toFloat() * r1
            val x2 = cos(a).toFloat() * r2
            val y2 = sin(a).toFloat() * r2

            p.color = if (i % 3 == 0) cyan else silver
            p.strokeWidth = if (i % 3 == 0) 4f else 2f
            canvas.drawLine(x1, y1, x2, y2, p)
        }

        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val x = cos(a).toFloat() * s * 1.95f
            val y = sin(a).toFloat() * s * 1.95f

            p.color = Color.rgb(190, 220, 235)
            p.style = Paint.Style.FILL
            canvas.drawCircle(x, y, s * 0.065f, p)

            p.color = blue
            canvas.drawCircle(x, y, s * 0.027f, p)
        }
    }

    private fun drawMechanicalLayers(canvas: Canvas, s: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.STROKE

        val radii = floatArrayOf(1.58f, 1.43f, 1.28f, 1.12f)

        radii.forEachIndexed { index, radius ->
            p.color = if (index % 2 == 0) cyan else silver
            p.strokeWidth = if (index == 0) s * 0.065f else s * 0.035f
            p.setShadowLayer(8f, 0f, 0f, blue)

            canvas.drawCircle(0f, 0f, s * radius, p)
            p.clearShadowLayer()
        }

        for (i in 0 until 12) {
            val angle = Math.toRadians(i * 30.0)
            val r1 = s * 1.12f
            val r2 = s * 1.55f

            p.color = if (i % 2 == 0) cyan else silver
            p.strokeWidth = s * 0.035f

            canvas.drawLine(
                cos(angle).toFloat() * r1,
                sin(angle).toFloat() * r1,
                cos(angle).toFloat() * r2,
                sin(angle).toFloat() * r2,
                p
            )
        }

        drawHexagon(canvas, s * 1.05f, darkMetal, cyan, s * 0.045f)
        drawHexagon(canvas, s * 0.82f, Color.rgb(5, 35, 55), blue, s * 0.04f)
    }

    private fun drawHexagon(
        canvas: Canvas,
        radius: Float,
        fill: Int,
        border: Int,
        stroke: Float
    ) {
        val path = Path()

        for (i in 0..5) {
            val angle = Math.toRadians((i * 60 - 30).toDouble())
            val x = cos(angle).toFloat() * radius
            val y = sin(angle).toFloat() * radius

            if (i == 0) path.moveTo(x, y)
            else path.lineTo(x, y)
        }

        path.close()

        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = fill
        p.style = Paint.Style.FILL
        canvas.drawPath(path, p)

        p.color = border
        p.style = Paint.Style.STROKE
        p.strokeWidth = stroke
        p.setShadowLayer(12f, 0f, 0f, border)
        canvas.drawPath(path, p)
        p.clearShadowLayer()
    }
    private fun drawEnergyCore(canvas: Canvas, s: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        p.color = Color.rgb(0, 30, 55)
        p.setShadowLayer(35f, 0f, 0f, cyan)
        canvas.drawCircle(0f, 0f, s * 0.72f, p)
        p.clearShadowLayer()

        p.color = blue
        p.style = Paint.Style.STROKE
        p.strokeWidth = s * 0.08f
        canvas.drawCircle(0f, 0f, s * 0.62f, p)

        p.color = cyan
        p.strokeWidth = s * 0.035f
        canvas.drawCircle(0f, 0f, s * 0.49f, p)

        p.color = Color.rgb(0, 110, 160)
        p.style = Paint.Style.FILL
        canvas.drawCircle(0f, 0f, s * 0.38f, p)

        p.color = Color.rgb(125, 250, 255)
        p.setShadowLayer(30f, 0f, 0f, cyan)
        canvas.drawCircle(0f, 0f, s * 0.23f, p)
        p.clearShadowLayer()

        p.color = Color.WHITE
        canvas.drawCircle(0f, 0f, s * 0.09f, p)
    }

    private fun drawEnergyBlades(canvas: Canvas, s: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND

        for (i in 0 until 6) {
            val angle = Math.toRadians(i * 60.0 + rotationY * 2)
            val r1 = s * 0.78f
            val r2 = s * 1.02f

            p.color = cyan
            p.strokeWidth = s * 0.085f
            p.setShadowLayer(15f, 0f, 0f, blue)

            canvas.drawLine(
                cos(angle).toFloat() * r1,
                sin(angle).toFloat() * r1,
                cos(angle).toFloat() * r2,
                sin(angle).toFloat() * r2,
                p
            )
            p.clearShadowLayer()
        }
    }

    private fun drawLabels(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        s: Float
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = cyan
        p.textAlign = Paint.Align.CENTER
        p.textSize = 12f
        p.letterSpacing = 0.15f

        canvas.drawText(
            "MALIK INDUSTRIES",
            cx,
            (cy - s * 2.15f).coerceAtLeast(16f),
            p
        )

        p.textSize = 9f
        p.color = Color.rgb(100, 190, 210)

        canvas.drawText(
            "ARC REACTOR SYSTEM",
            cx,
            (cy + s * 2.15f).coerceAtMost(height - 8f),
            p
        )
    }

    fun setAutoRotate(enabled: Boolean) {
        autoRotate = enabled
        paused = false
        invalidate()
    }

    fun pauseRotation() {
        paused = true
        invalidate()
    }

    fun resumeRotation() {
        paused = false
        autoRotate = true
        invalidate()
    }

    fun resetView() {
        rotationX = 0f
        rotationY = 0f
        zoom = 1f
        paused = false
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!scaleDetector.isInProgress && event.pointerCount == 1) {
                    rotationY += (event.x - lastX) * 0.7f
                    rotationX += (event.y - lastY) * 0.7f
                    lastX = event.x
                    lastY = event.y
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                performClick()
                return true
            }
        }

        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}


