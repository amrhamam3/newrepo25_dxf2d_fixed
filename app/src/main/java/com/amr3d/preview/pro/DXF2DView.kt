package com.amr3d.preview.pro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * شاشة عرض DXF ثنائية الأبعاد حقيقية — بترسم بكانفاس 2D مباشرة
 * (مش بتحوّل الخطوط لمثلثات وتعرضها في محرك 3D زي ما كان بيحصل قبل كده).
 * بتدعم: تكبير بإصبعين (pinch zoom)، تحريك بإصبع واحد (pan)، وضبط تلقائي للعرض (fit to view).
 */
class DXF2DView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var model: DxfModel? = null

    // مصفوفة تحويل من إحداثيات DXF (وحدات الرسم) لإحداثيات الشاشة (بكسل)
    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f

    private val linePaint = Paint().apply {
        color = Color.parseColor("#00E5FF") // سماوي زي خطوط الأوتوكاد الكلاسيكية
        strokeWidth = 3f
        style = Paint.Style.STROKE
        isAntiAlias = true
    }

    private val bgPaint = Paint().apply { color = Color.parseColor("#0D0F12") }

    private val gridPaint = Paint().apply {
        color = Color.parseColor("#1A1F26")
        strokeWidth = 1.5f
        isAntiAlias = false
    }

    private val axisPaint = Paint().apply {
        color = Color.parseColor("#3A4048")
        strokeWidth = 2.5f
        isAntiAlias = true
    }

    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val focusX = detector.focusX
                val focusY = detector.focusY
                // حافظ على النقطة تحت الإصبعين ثابتة أثناء الزوم
                val worldX = (focusX - offsetX) / scale
                val worldY = (focusY - offsetY) / scale
                scale = (scale * detector.scaleFactor).coerceIn(0.001f, 5000f)
                offsetX = focusX - worldX * scale
                offsetY = focusY - worldY * scale
                invalidate()
                return true
            }
        })

    private val gestureDetector = GestureDetector(context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
                offsetX -= dx
                offsetY -= dy
                invalidate()
                return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                resetView()
                return true
            }
        })

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        return true
    }

    /** تحميل موديل DXF جديد — بيعمل ضبط تلقائي (fit to view) أول ما يتحمّل */
    fun setModel(m: DxfModel) {
        model = m
        post { resetView() } // ننتظر لحد ما الـ View ياخد أبعاده الحقيقية
    }

    fun clear() {
        model = null
        invalidate()
    }

    /** إعادة ضبط العرض عشان الرسمة كلها تظهر بالكامل في نص الشاشة */
    fun resetView() {
        val m = model ?: return
        if (width == 0 || height == 0) return

        val w = (m.maxX - m.minX).let { if (it <= 0f) 1f else it }
        val h = (m.maxY - m.minY).let { if (it <= 0f) 1f else it }

        val padding = 0.9f // هامش 10% حوالين الرسمة
        val scaleX = (width * padding) / w
        val scaleY = (height * padding) / h
        scale = minOf(scaleX, scaleY)

        val centerX = (m.minX + m.maxX) / 2f
        val centerY = (m.minY + m.maxY) / 2f

        // Y في DXF بتزيد لفوق، وفي الشاشة بتزيد لتحت — فبنعكسها
        offsetX = width / 2f - centerX * scale
        offsetY = height / 2f + centerY * scale

        invalidate()
    }

    private fun toScreenX(x: Float) = offsetX + x * scale
    private fun toScreenY(y: Float) = offsetY - y * scale // معكوسة

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        drawGrid(canvas)

        val m = model ?: return

        for (line in m.lines) {
            canvas.drawLine(
                toScreenX(line.x1), toScreenY(line.y1),
                toScreenX(line.x2), toScreenY(line.y2),
                linePaint
            )
        }

        for (circle in m.circles) {
            canvas.drawCircle(
                toScreenX(circle.cx), toScreenY(circle.cy),
                circle.r * scale, linePaint
            )
        }

        for (arc in m.arcs) {
            drawArc(canvas, arc)
        }
    }

    private fun drawArc(canvas: Canvas, arc: DxfArc) {
        val segments = 48
        var end = arc.endDeg
        if (end <= arc.startDeg) end += 360f
        val totalAngle = end - arc.startDeg
        var prevX = 0f; var prevY = 0f
        for (s in 0..segments) {
            val angle = Math.toRadians((arc.startDeg + s * totalAngle / segments).toDouble())
            val x = arc.cx + arc.r * cos(angle).toFloat()
            val y = arc.cy + arc.r * sin(angle).toFloat()
            if (s > 0) {
                canvas.drawLine(toScreenX(prevX), toScreenY(prevY), toScreenX(x), toScreenY(y), linePaint)
            }
            prevX = x; prevY = y
        }
    }

    /** شبكة خفيفة + محاور X/Y زي شاشة الرسم بالأوتوكاد */
    private fun drawGrid(canvas: Canvas) {
        if (scale <= 0f) return
        // اختيار مسافة شبكة معقولة حسب مستوى الزوم (خطوة تكبر/تصغر بمضاعفات 10)
        var step = 10f
        val minPixelStep = 40f
        while (step * scale < minPixelStep) step *= 10f
        while (step * scale > minPixelStep * 10f) step /= 10f

        val worldLeft = (0 - offsetX) / scale
        val worldRight = (width - offsetX) / scale
        val worldTop = (offsetY - 0) / scale
        val worldBottom = (offsetY - height) / scale

        var gx = (Math.floor((worldLeft / step).toDouble()) * step).toFloat()
        while (gx <= worldRight) {
            canvas.drawLine(toScreenX(gx), 0f, toScreenX(gx), height.toFloat(), gridPaint)
            gx += step
        }
        var gy = (Math.floor((worldBottom / step).toDouble()) * step).toFloat()
        while (gy <= worldTop) {
            canvas.drawLine(0f, toScreenY(gy), width.toFloat(), toScreenY(gy), gridPaint)
            gy += step
        }

        // المحاور (X=0 و Y=0)
        canvas.drawLine(toScreenX(0f), 0f, toScreenX(0f), height.toFloat(), axisPaint)
        canvas.drawLine(0f, toScreenY(0f), width.toFloat(), toScreenY(0f), axisPaint)
    }
}
