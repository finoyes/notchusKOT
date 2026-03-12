package com.notchus.kot.pomodoro

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.notchus.kot.NotchusApp
import com.notchus.kot.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PomodoroOverlayManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var containerView: FrameLayout? = null
    private var animator: ValueAnimator? = null
    private var isPaused = false
    private var totalDurationMs = 0L
    private var remainingMs = 0L
    var currentTaskId: String? = null
        private set
    var onPomodoroComplete: ((String?) -> Unit)? = null

    // Cached notch dimensions for animation
    private var notchCenterX = 0
    private var notchWidth = 0
    private var maxExtension = 0
    private var minExtension = 0
    private var pillHeight = 0

    fun start(minutes: Int, taskId: String? = null) {
        stop()

        currentTaskId = taskId
        totalDurationMs = minutes * 60 * 1000L
        remainingMs = totalDurationMs
        isPaused = false

        val cutoutRect = getCutoutRect()
        val screenWidth = context.resources.displayMetrics.widthPixels

        if (cutoutRect != null) {
            notchCenterX = cutoutRect.centerX()
            notchWidth = cutoutRect.width()
            pillHeight = cutoutRect.height() + dpToPx(8)
        } else {
            notchCenterX = screenWidth / 2
            notchWidth = dpToPx(40)
            pillHeight = dpToPx(28)
        }

        maxExtension = dpToPx(60)
        minExtension = dpToPx(6)

        val startWidth = notchWidth + maxExtension * 2
        val startX = notchCenterX - startWidth / 2
        val barY = if (cutoutRect != null) cutoutRect.top else dpToPx(4)

        val container = FrameLayout(context)
        val bg = android.graphics.drawable.GradientDrawable().apply {
            setColor(COLOR_GREEN)
            cornerRadius = pillHeight / 2f
        }
        container.background = bg

        val params = WindowManager.LayoutParams(
            startWidth,
            pillHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX
            y = barY
        }

        container.setOnClickListener {
            if (isPaused) resume() else pause()
        }

        try {
            windowManager.addView(container, params)
            containerView = container
            startAnimation()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add pomodoro overlay", e)
        }
    }

    private fun startAnimation() {
        animator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = remainingMs
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                val fraction = anim.animatedValue as Float
                containerView?.let { container ->
                    val currentExt = (minExtension + (maxExtension - minExtension) * fraction).toInt()
                    val currentWidth = notchWidth + currentExt * 2
                    val currentX = notchCenterX - currentWidth / 2

                    val lp = container.layoutParams as WindowManager.LayoutParams
                    lp.width = currentWidth
                    lp.x = currentX

                    (container.background as? android.graphics.drawable.GradientDrawable)
                        ?.setColor(interpolateColor(fraction))

                    try {
                        windowManager.updateViewLayout(container, lp)
                    } catch (_: Exception) {}
                }
                remainingMs = (totalDurationMs * fraction).toLong()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (!isPaused) {
                        onTimerComplete()
                    }
                }
            })
            start()
        }
    }

    fun pause() {
        isPaused = true
        animator?.pause()
        containerView?.alpha = 0.5f
    }

    fun resume() {
        isPaused = false
        animator?.resume()
        containerView?.alpha = 1.0f
    }

    fun stop() {
        animator?.cancel()
        animator = null
        containerView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {}
        }
        containerView = null
        isPaused = false
        currentTaskId = null
    }

    fun isRunning(): Boolean = animator?.isRunning == true

    private fun getCutoutRect(): android.graphics.Rect? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val windowInsets = windowManager.currentWindowMetrics.windowInsets
            val cutout = windowInsets.displayCutout
            cutout?.boundingRects?.firstOrNull()
        } else {
            null
        }
    }

    private fun dpToPx(dp: Int): Int =
        (dp * context.resources.displayMetrics.density).toInt()

    private fun onTimerComplete() {
        val taskId = currentTaskId
        stop()
        onPomodoroComplete?.invoke(taskId)
        try {
            val notification = NotificationCompat.Builder(context, NotchusApp.CHANNEL_POMODORO)
                .setSmallIcon(R.drawable.ic_notch)
                .setContentTitle("Pomodoro Complete!")
                .setContentText("Time for a break. Great work!")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "No notification permission", e)
        }
    }

    private fun interpolateColor(fraction: Float): Int {
        return when {
            fraction > 0.5f -> {
                // Green to Yellow
                val t = (fraction - 0.5f) / 0.5f
                lerpColor(COLOR_YELLOW, COLOR_GREEN, t)
            }
            else -> {
                // Yellow to Red
                val t = fraction / 0.5f
                lerpColor(COLOR_RED, COLOR_YELLOW, t)
            }
        }
    }

    private fun lerpColor(start: Int, end: Int, fraction: Float): Int {
        val r = (Color.red(start) + (Color.red(end) - Color.red(start)) * fraction).toInt()
        val g = (Color.green(start) + (Color.green(end) - Color.green(start)) * fraction).toInt()
        val b = (Color.blue(start) + (Color.blue(end) - Color.blue(start)) * fraction).toInt()
        return Color.rgb(r, g, b)
    }

    companion object {
        private const val TAG = "PomodoroOverlay"
        private const val NOTIFICATION_ID = 2001
        private val COLOR_GREEN = Color.parseColor("#4CAF50")
        private val COLOR_YELLOW = Color.parseColor("#FFC107")
        private val COLOR_RED = Color.parseColor("#F44336")
    }
}
