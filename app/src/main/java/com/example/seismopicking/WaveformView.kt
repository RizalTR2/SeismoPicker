package com.example.seismopicking

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.max
import kotlin.math.min

data class PickMarker(val component: String, val phase: String, val index: Int, val label: String)

class WaveformView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var component: String = "?"
    var onSampleSelected: ((Int) -> Unit)? = null
    var onViewportChanged: ((Float, Float) -> Unit)? = null

    private var samples: List<Float> = emptyList()
    private var startX = 0f
    private var endX = 100f
    private var selectedIndex: Int? = null
    private var markers: List<PickMarker> = emptyList()
    private var lastTouchX = 0f
    private var downX = 0f
    private var downY = 0f
    private var moved = false
    private var suppressScaleCallback = false

    private val waveformPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1565C0.toInt()
        strokeWidth = 1.6f
        style = Paint.Style.STROKE
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE1E8EF.toInt()
        strokeWidth = 1f
    }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF627D98.toInt()
        textSize = 26f
    }
    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF455A64.toInt()
        strokeWidth = 2f
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(8f, 6f), 0f)
    }
    private val pPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFD32F2F.toInt()
        strokeWidth = 3f
    }
    private val sPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2E7D32.toInt()
        strokeWidth = 3f
    }

    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val oldSpan = endX - startX
                val newSpan = (oldSpan / detector.scaleFactor).coerceAtLeast(10f)
                val focusFraction = (detector.focusX / width.coerceAtLeast(1)).coerceIn(0f, 1f)
                val focusData = startX + oldSpan * focusFraction
                val newStart = focusData - newSpan * focusFraction
                setViewportInternal(newStart, newStart + newSpan, true)
                return true
            }
        })

    fun setSamples(values: List<Float>) {
        samples = values
        if (samples.isNotEmpty() && endX <= 100f) {
            endX = max(100f, samples.size.toFloat() - 1f)
        }
        invalidate()
    }

    fun setViewport(start: Float, end: Float) {
        setViewportInternal(start, end, false)
    }

    private fun setViewportInternal(start: Float, end: Float, notify: Boolean) {
        val maxIndex = max(1, samples.size - 1).toFloat()
        val span = (end - start).coerceIn(10f, max(10f, maxIndex))
        val safeStart = start.coerceIn(0f, max(0f, maxIndex - span))
        startX = safeStart
        endX = safeStart + span
        invalidate()
        if (notify) onViewportChanged?.invoke(startX, endX)
    }

    fun setSelected(index: Int?) {
        selectedIndex = index
        invalidate()
    }

    fun setPickMarkers(value: List<PickMarker>) {
        markers = value
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = 52f
        val right = width - 16f
        val top = 14f
        val bottom = height - 24f
        val plotW = right - left
        val plotH = bottom - top

        for (i in 0..4) {
            val y = top + plotH * i / 4f
            canvas.drawLine(left, y, right, y, gridPaint)
        }
        for (i in 0..5) {
            val x = left + plotW * i / 5f
            canvas.drawLine(x, top, x, bottom, gridPaint)
        }
        canvas.drawText(component, 8f, 30f, axisPaint)

        if (samples.isEmpty()) {
            canvas.drawText("Belum ada data - tekan Load $component", left + 8f, height / 2f, axisPaint)
            return
        }

        val from = startX.toInt().coerceIn(0, samples.lastIndex)
        val to = endX.toInt().plus(1).coerceIn(from + 1, samples.size)
        val visible = samples.subList(from, to)
        var minV = visible.minOrNull() ?: -1f
        var maxV = visible.maxOrNull() ?: 1f
        if (maxV == minV) { maxV += 1f; minV -= 1f }
        val padding = (maxV - minV) * 0.08f
        minV -= padding
        maxV += padding

        val path = Path()
        visible.forEachIndexed { offset, value ->
            val index = from + offset
            val x = left + ((index - startX) / (endX - startX).coerceAtLeast(1f)) * plotW
            val y = bottom - ((value - minV) / (maxV - minV)) * plotH
            if (offset == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, waveformPaint)

        markers.forEach { marker ->
            if (marker.index.toFloat() in startX..endX) {
                val x = left + ((marker.index - startX) / (endX - startX).coerceAtLeast(1f)) * plotW
                canvas.drawLine(x, top, x, bottom, if (marker.phase == "P") pPaint else sPaint)
                axisPaint.color = if (marker.phase == "P") 0xFFD32F2F.toInt() else 0xFF2E7D32.toInt()
                canvas.drawText("${marker.phase}-${marker.component}", x + 3f, top + 24f, axisPaint)
                axisPaint.color = 0xFF627D98.toInt()
            }
        }

        selectedIndex?.let { index ->
            if (index.toFloat() in startX..endX) {
                val x = left + ((index - startX) / (endX - startX).coerceAtLeast(1f)) * plotW
                canvas.drawLine(x, top, x, bottom, cursorPaint)
            }
        }
        canvas.drawText("Sample ${from + 1} - $to", left, height - 4f, axisPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastTouchX = event.x
                moved = false
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> return true
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount == 1 && !scaleDetector.isInProgress) {
                    val dx = event.x - lastTouchX
                    if (kotlin.math.abs(event.x - downX) > 8f) moved = true
                    if (moved && samples.isNotEmpty()) {
                        val plotW = (width - 68f).coerceAtLeast(1f)
                        val shift = -dx / plotW * (endX - startX)
                        val maxIndex = max(1, samples.size - 1).toFloat()
                        val span = endX - startX
                        val newStart = (startX + shift).coerceIn(0f, max(0f, maxIndex - span))
                        setViewportInternal(newStart, newStart + span, true)
                    }
                    lastTouchX = event.x
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved && !scaleDetector.isInProgress && samples.isNotEmpty()) {
                    val plotLeft = 52f
                    val plotWidth = (width - 68f).coerceAtLeast(1f)
                    val fraction = ((event.x - plotLeft) / plotWidth).coerceIn(0f, 1f)
                    val index = (startX + fraction * (endX - startX)).toInt()
                        .coerceIn(0, samples.lastIndex)
                    onSampleSelected?.invoke(index)
                }
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return true
    }
}
