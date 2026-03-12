package com.notchus.kot.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.notchus.kot.R
import com.notchus.kot.data.NoteRepository
import com.notchus.kot.overlay.OverlayService
import com.notchus.kot.pomodoro.PomodoroOverlayManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject lateinit var noteRepository: NoteRepository
    @Inject lateinit var settingsManager: SettingsManager
    @Inject lateinit var pomodoroManager: PomodoroOverlayManager

    private lateinit var permissionCard: MaterialCardView
    private lateinit var serviceCard: MaterialCardView
    private lateinit var serviceSwitch: MaterialSwitch
    private lateinit var notesAdapter: NotesAdapter
    private lateinit var tvTodayCompleted: TextView
    private lateinit var tvWeekCompleted: TextView
    private lateinit var tvCompletionRate: TextView
    private lateinit var tvCategoryBreakdown: TextView

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        updatePermissionState()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startOverlayServiceIfReady()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initViews()
        updatePermissionState()
        observeNotes()
        loadInsights()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionState()
    }

    private fun initViews() {
        permissionCard = findViewById(R.id.card_overlay_permission)
        serviceCard = findViewById(R.id.card_service)
        serviceSwitch = findViewById(R.id.switch_service)

        // Grant overlay permission button
        findViewById<MaterialButton>(R.id.btn_grant_overlay).setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            overlayPermissionLauncher.launch(intent)
        }

        // Service toggle
        serviceSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                startOverlayServiceIfReady()
            } else {
                OverlayService.stop(this)
            }
        }

        // AI mode chips
        val chipGroupAi = findViewById<ChipGroup>(R.id.chip_group_ai_mode)
        chipGroupAi.setOnCheckedStateChangeListener { _, checkedIds ->
            val mode = when {
                checkedIds.contains(R.id.chip_ai_cloud) -> "cloud"
                checkedIds.contains(R.id.chip_ai_local) -> "local"
                else -> "auto"
            }
            settingsManager.setAiMode(mode)
        }

        // API key save
        val etApiKey = findViewById<TextInputEditText>(R.id.et_api_key)
        findViewById<MaterialButton>(R.id.btn_save_api_key).setOnClickListener {
            val key = etApiKey.text?.toString()?.trim() ?: ""
            if (key.isNotEmpty()) {
                settingsManager.setApiKey(key)
                Toast.makeText(this, "API key saved securely", Toast.LENGTH_SHORT).show()
                etApiKey.setText("")
            }
        }

        // Pomodoro
        findViewById<MaterialButton>(R.id.btn_pomodoro).setOnClickListener {
            if (Settings.canDrawOverlays(this)) {
                pomodoroManager.start(25)
                Toast.makeText(this, "Pomodoro started: 25 minutes", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Overlay permission required", Toast.LENGTH_SHORT).show()
            }
        }

        // Notes RecyclerView
        notesAdapter = NotesAdapter { id, completed ->
            lifecycleScope.launch {
                noteRepository.setCompleted(id, completed)
                loadInsights()
            }
        }
        val rv = findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.rv_notes)
        rv.layoutManager = LinearLayoutManager(this).apply {
            reverseLayout = true
            stackFromEnd = true
        }
        rv.adapter = notesAdapter

        // Insights views
        tvTodayCompleted = findViewById(R.id.tv_today_completed)
        tvWeekCompleted = findViewById(R.id.tv_week_completed)
        tvCompletionRate = findViewById(R.id.tv_completion_rate)
        tvCategoryBreakdown = findViewById(R.id.tv_category_breakdown)
    }

    private fun updatePermissionState() {
        val hasOverlay = Settings.canDrawOverlays(this)
        permissionCard.visibility = if (hasOverlay) View.GONE else View.VISIBLE
        serviceCard.visibility = if (hasOverlay) View.VISIBLE else View.GONE

        if (hasOverlay) {
            // Set checked without triggering the listener to avoid double-start
            serviceSwitch.setOnCheckedChangeListener(null)
            serviceSwitch.isChecked = true
            serviceSwitch.setOnCheckedChangeListener { _, isChecked ->
                if (isChecked) startOverlayServiceIfReady() else OverlayService.stop(this)
            }
            startOverlayServiceIfReady()
        }
    }

    private fun startOverlayServiceIfReady() {
        if (!Settings.canDrawOverlays(this)) return

        // Request notification permission on API 33+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }

        OverlayService.start(this)
    }

    private fun observeNotes() {
        lifecycleScope.launch {
            noteRepository.getAllNotes().collectLatest { notes ->
                notesAdapter.submitList(notes)
            }
        }
    }

    private fun loadInsights() {
        lifecycleScope.launch {
            val now = System.currentTimeMillis()

            val startOfDay = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val startOfWeek = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val todayCompleted = noteRepository.getCompletedCount(startOfDay)
            val weekCompleted = noteRepository.getCompletedCount(startOfWeek)
            val weekTotal = noteRepository.getTotalCount(startOfWeek)
            val rate = if (weekTotal > 0) (weekCompleted * 100 / weekTotal) else 0

            tvTodayCompleted.text = todayCompleted.toString()
            tvWeekCompleted.text = weekCompleted.toString()
            tvCompletionRate.text = "$rate%"

            val categories = noteRepository.getCategoryBreakdown(startOfWeek)
            tvCategoryBreakdown.text = if (categories.isNotEmpty()) {
                categories.joinToString("  •  ") { "${it.category}: ${it.count}" }
            } else {
                "No captures this week"
            }
        }
    }
}
