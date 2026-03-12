package com.notchus.kot.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.notchus.kot.NotchusApp
import com.notchus.kot.R
import com.notchus.kot.ai.AiClassifier
import com.notchus.kot.data.NoteEntity
import com.notchus.kot.data.NoteRepository
import com.notchus.kot.input.VoskManager
import com.notchus.kot.pomodoro.PomodoroOverlayManager
import com.notchus.kot.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class OverlayService : Service() {

    @Inject lateinit var noteRepository: NoteRepository
    @Inject lateinit var aiClassifier: AiClassifier
    @Inject lateinit var voskManager: VoskManager
    @Inject lateinit var pomodoroManager: PomodoroOverlayManager

    private lateinit var windowManager: WindowManager
    private lateinit var triggerView: NotchTriggerView
    private lateinit var panelView: NotchPanelView

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var isPanelVisible = false

    companion object {
        private const val TAG = "OverlayService"
        private const val NOTIFICATION_ID = 1001
        const val ACTION_TOGGLE_PANEL = "com.notchus.kot.TOGGLE_PANEL"

        fun start(context: Context) {
            val intent = Intent(context, OverlayService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, buildNotification())
        }

        try {
            addTriggerView()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add trigger view", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TOGGLE_PANEL) {
            togglePanel()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        removeTriggerView()
        if (isPanelVisible) removePanelView()
        pomodoroManager.stop()
        serviceScope.cancel()
    }

    // ── Trigger View ────────────────────────────────────────────

    private fun addTriggerView() {
        triggerView = NotchTriggerView(this)
        triggerView.onExpand = { expandPanel() }

        val triggerWidth = dpToPx(100)
        val triggerHeight = dpToPx(20)

        val params = WindowManager.LayoutParams(
            triggerWidth,
            triggerHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val cutoutRect = getCutoutRect()
            if (cutoutRect != null) {
                x = cutoutRect.centerX() - triggerWidth / 2
                y = cutoutRect.centerY() - triggerHeight / 2
            } else {
                x = (resources.displayMetrics.widthPixels - triggerWidth) / 2
                y = getNotchOffset()
            }
        }

        windowManager.addView(triggerView, params)
    }

    private fun removeTriggerView() {
        try {
            windowManager.removeView(triggerView)
        } catch (_: Exception) { }
    }

    // ── Panel View ──────────────────────────────────────────────

    @SuppressLint("InflateParams")
    private fun expandPanel() {
        if (isPanelVisible) return
        isPanelVisible = true

        panelView = NotchPanelView(this)
        panelView.onDismiss = { collapsePanel() }
        panelView.onSubmit = { text -> handleSubmit(text) }
        panelView.onMicToggle = { isRecording -> handleMicToggle(isRecording) }
        panelView.onTaskComplete = { id, completed -> handleTaskComplete(id, completed) }
        panelView.onStartPomodoro = { id, minutes -> handleStartPomodoro(id, minutes) }

        // Load recent tasks into panel
        serviceScope.launch {
            try {
                val recent = noteRepository.getRecent(10)
                panelView.post { panelView.loadTasks(recent) }
            } catch (_: Exception) { }
        }

        val displayMetrics = resources.displayMetrics
        val panelHeight = dpToPx(340)

        val params = WindowManager.LayoutParams(
            displayMetrics.widthPixels,
            panelHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 0
        }

        windowManager.addView(panelView, params)

        // Animate expand
        val animator = ValueAnimator.ofInt(0, panelHeight)
        animator.duration = 250
        animator.interpolator = android.view.animation.DecelerateInterpolator()
        animator.addUpdateListener { anim ->
            val value = anim.animatedValue as Int
            val lp = panelView.layoutParams as WindowManager.LayoutParams
            lp.height = value
            try {
                windowManager.updateViewLayout(panelView, lp)
            } catch (_: Exception) { }
        }
        animator.start()

        // Auto-focus the EditText after animation settles
        panelView.postDelayed({
            panelView.focusInput()
        }, 300)
    }

    fun collapsePanel() {
        if (!isPanelVisible) return

        val panelHeight = panelView.layoutParams?.height ?: dpToPx(300)
        val animator = ValueAnimator.ofInt(panelHeight, 0)
        animator.duration = 200
        animator.interpolator = android.view.animation.AccelerateInterpolator()
        animator.addUpdateListener { anim ->
            val value = anim.animatedValue as Int
            try {
                val lp = panelView.layoutParams as WindowManager.LayoutParams
                lp.height = value
                windowManager.updateViewLayout(panelView, lp)
            } catch (_: Exception) { }
        }
        animator.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                removePanelView()
            }
        })
        animator.start()
    }

    private fun removePanelView() {
        try {
            windowManager.removeView(panelView)
        } catch (_: Exception) { }
        isPanelVisible = false
    }

    private fun togglePanel() {
        if (isPanelVisible) collapsePanel() else expandPanel()
    }

    // ── Input Handling ──────────────────────────────────────────

    private fun handleSubmit(text: String) {
        if (text.isBlank()) return

        serviceScope.launch {
            try {
                val classified = aiClassifier.classify(text)
                classified.forEach { note ->
                    noteRepository.insert(
                        NoteEntity(
                            text = note.task,
                            category = note.category,
                            priority = note.priority,
                            estimatedMinutes = note.estimatedMinutes,
                            scheduledTime = null
                        )
                    )
                }
                panelView.showCategories(classified)
                // Refresh task list
                val recent = noteRepository.getRecent(10)
                panelView.post { panelView.loadTasks(recent) }
            } catch (e: Exception) {
                noteRepository.insert(
                    NoteEntity(text = text, category = "Uncategorized")
                )
            }
        }
    }

    private fun handleTaskComplete(id: String, completed: Boolean) {
        serviceScope.launch {
            try {
                noteRepository.setCompleted(id, completed)
                val recent = noteRepository.getRecent(10)
                panelView.post { panelView.loadTasks(recent) }
            } catch (_: Exception) { }
        }
    }

    private fun handleStartPomodoro(taskId: String, minutes: Int) {
        pomodoroManager.start(minutes, taskId)
    }

    private fun handleMicToggle(isRecording: Boolean) {
        if (isRecording) {
            voskManager.onPartialResult = { partialResult ->
                panelView.post { panelView.updateInputText(partialResult) }
            }
            voskManager.onFinalResult = { finalResult ->
                panelView.post { panelView.updateInputText(finalResult) }
            }
            voskManager.startListening()
        } else {
            voskManager.stopListening()
        }
    }

    // ── Helpers ─────────────────────────────────────────────────

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NotchusApp.CHANNEL_OVERLAY)
            .setContentTitle("Notchus Active")
            .setContentText("Tap the notch area to capture a thought")
            .setSmallIcon(R.drawable.ic_notch)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun getNotchOffset(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val windowInsets = windowManager.currentWindowMetrics.windowInsets
            val cutout = windowInsets.displayCutout
            cutout?.safeInsetTop ?: dpToPx(24)
        } else {
            dpToPx(24)
        }
    }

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
        (dp * resources.displayMetrics.density).toInt()
}
