package com.notchus.kot.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

/**
 * A tiny semi-transparent pill-shaped view anchored near the notch.
 * Detects taps and swipe-down gestures to trigger panel expansion.
 */
@SuppressLint("ViewConstructor")
class NotchTriggerView(context: Context) : View(context) {

    var onExpand: (() -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(40, 255, 255, 255) // nearly transparent white
        style = Paint.Style.FILL
    }

    private val rect = RectF()

    private var touchDownX = 0f
    private var touchDownY = 0f
    private var touchDownTime = 0L

    companion object {
        private const val TAP_TIMEOUT_MS = 200L
        private const val TAP_SLOP_PX = 10f
        private const val SWIPE_THRESHOLD_PX = 50f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        val cornerRadius = height / 2f
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                touchDownX = event.rawX
                touchDownY = event.rawY
                touchDownTime = System.currentTimeMillis()
                // Visual feedback: brief alpha pulse
                animate().alpha(0.8f).setDuration(100).start()
                return true
            }

            MotionEvent.ACTION_UP -> {
                animate().alpha(1f).setDuration(100).start()

                val elapsed = System.currentTimeMillis() - touchDownTime
                val dx = abs(event.rawX - touchDownX)
                val dy = abs(event.rawY - touchDownY)

                // Tap detection
                if (elapsed < TAP_TIMEOUT_MS && dx < TAP_SLOP_PX && dy < TAP_SLOP_PX) {
                    onExpand?.invoke()
                    return true
                }
            }

            MotionEvent.ACTION_MOVE -> {
                val dy = event.rawY - touchDownY
                // Swipe down detection
                if (dy > SWIPE_THRESHOLD_PX) {
                    animate().alpha(1f).setDuration(100).start()
                    onExpand?.invoke()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }
}
