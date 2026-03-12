package com.notchus.kot.input

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.notchus.kot.overlay.OverlayService

class ShortcutAccessibilityService : AccessibilityService() {

    private var volumeUpPressed = false
    private var volumeDownPressed = false
    private var lastKeyTime = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not used - we only need key events
    }

    override fun onInterrupt() {
        // Required override
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val now = System.currentTimeMillis()

        // Reset if too much time has passed between keys
        if (now - lastKeyTime > SIMULTANEOUS_THRESHOLD_MS) {
            volumeUpPressed = false
            volumeDownPressed = false
        }

        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    volumeUpPressed = true
                    lastKeyTime = now
                } else if (event.action == KeyEvent.ACTION_UP) {
                    volumeUpPressed = false
                }
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    volumeDownPressed = true
                    lastKeyTime = now
                } else if (event.action == KeyEvent.ACTION_UP) {
                    volumeDownPressed = false
                }
            }
        }

        // Both volume buttons pressed simultaneously
        if (volumeUpPressed && volumeDownPressed) {
            volumeUpPressed = false
            volumeDownPressed = false
            togglePanel()
            return true // Consume the event
        }

        return false // Let system handle normally
    }

    private fun togglePanel() {
        Log.d(TAG, "Volume shortcut detected, toggling panel")
        val intent = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_TOGGLE_PANEL
        }
        startForegroundService(intent)
    }

    companion object {
        private const val TAG = "ShortcutAccessibility"
        private const val SIMULTANEOUS_THRESHOLD_MS = 300L
    }
}
