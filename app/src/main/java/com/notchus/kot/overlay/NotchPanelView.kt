package com.notchus.kot.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.notchus.kot.R
import com.notchus.kot.ai.ClassifiedNote
import com.notchus.kot.data.NoteEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-width dropdown panel with four sections:
 * TASKS | FOCUS | NOTES | UP NEXT
 */
@SuppressLint("ViewConstructor")
class NotchPanelView(context: Context) : FrameLayout(context) {

    var onDismiss: (() -> Unit)? = null
    var onSubmit: ((String) -> Unit)? = null
    var onMicToggle: ((Boolean) -> Unit)? = null
    var onTaskComplete: ((String, Boolean) -> Unit)? = null
    var onStartPomodoro: ((String, Int) -> Unit)? = null

    private val themedContext: Context = ContextThemeWrapper(context, R.style.Theme_NotchusKOT)
    private lateinit var editText: EditText
    private lateinit var micButton: ImageButton
    private lateinit var chipGroup: ChipGroup
    private lateinit var statusText: TextView
    private lateinit var taskListContainer: LinearLayout
    private var isMicRecording = false

    private lateinit var tabIndicators: Array<View>
    private lateinit var tabLabels: Array<TextView>
    private lateinit var sectionViews: Array<View>
    private var activeTab = 0

    init {
        background = GradientDrawable().apply {
            setColor(Color.argb(250, 13, 13, 13))
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, dpF(20), dpF(20), dpF(20), dpF(20))
        }
        elevation = 24f

        val mainContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            setPadding(dp(16), dp(36), dp(16), dp(10))
        }

        // ── Top Navigation Bar ──
        mainContainer.addView(buildNavBar())

        // ── Divider ──
        mainContainer.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
            ).apply { topMargin = dp(8); bottomMargin = dp(8) }
            setBackgroundColor(Color.argb(20, 255, 255, 255))
        })

        // ── Tab Strip ──
        mainContainer.addView(buildTabStrip())

        // ── Tab content area ──
        val contentArea = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ).apply { topMargin = dp(6) }
        }

        sectionViews = arrayOf(
            buildTasksSection(),
            buildFocusSection(),
            buildNotesSection(),
            buildUpNextSection()
        )
        sectionViews.forEachIndexed { i, v ->
            v.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            v.visibility = if (i == 0) View.VISIBLE else View.GONE
            contentArea.addView(v)
        }

        mainContainer.addView(contentArea)
        addView(mainContainer)
    }

    // ────────────────────────────────────────────
    // Tab Strip
    // ────────────────────────────────────────────

    private fun buildTabStrip(): LinearLayout {
        val labels = arrayOf("TASKS", "FOCUS", "NOTES", "UP NEXT")
        val colors = intArrayOf(COLOR_RED, COLOR_RED, COLOR_PURPLE, COLOR_BLUE)
        tabIndicators = Array(4) { View(context) }
        tabLabels = Array(4) { TextView(context) }

        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )

            labels.forEachIndexed { i, label ->
                val tabView = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setPadding(dp(4), dp(6), dp(4), 0)
                    setOnClickListener { selectTab(i) }
                }

                tabLabels[i].apply {
                    text = label
                    setTextColor(if (i == 0) Color.WHITE else Color.argb(100, 255, 255, 255))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTypeface(null, if (i == 0) Typeface.BOLD else Typeface.NORMAL)
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                }
                tabView.addView(tabLabels[i])

                tabIndicators[i].apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(2)
                    ).apply { topMargin = dp(4) }
                    background = GradientDrawable().apply {
                        setColor(colors[i])
                        cornerRadius = dpF(1)
                    }
                    alpha = if (i == 0) 1f else 0f
                }
                tabView.addView(tabIndicators[i])

                addView(tabView)
            }
        }
    }

    private fun selectTab(index: Int) {
        tabLabels[activeTab].setTextColor(Color.argb(100, 255, 255, 255))
        tabLabels[activeTab].setTypeface(null, Typeface.NORMAL)
        tabIndicators[activeTab].alpha = 0f
        sectionViews[activeTab].visibility = View.GONE

        activeTab = index

        tabLabels[activeTab].setTextColor(Color.WHITE)
        tabLabels[activeTab].setTypeface(null, Typeface.BOLD)
        tabIndicators[activeTab].alpha = 1f
        sectionViews[activeTab].visibility = View.VISIBLE
    }

    // ────────────────────────────────────────────
    // Navigation Bar
    // ────────────────────────────────────────────

    private fun buildNavBar(): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )

            // Home button (active pill)
            addView(TextView(context).apply {
                text = "\u2302  Home"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(null, Typeface.BOLD)
                background = GradientDrawable().apply {
                    setColor(Color.argb(60, 255, 255, 255))
                    cornerRadius = dpF(14)
                }
                setPadding(dp(14), dp(6), dp(14), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })

            // Insights button
            addView(TextView(context).apply {
                text = "\u2593\u2593  Insights"
                setTextColor(Color.argb(150, 255, 255, 255))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(14), dp(6), dp(14), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(6) }
            })

            // Spacer
            addView(View(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
            })

            // Star icon
            addView(ImageButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
                setImageResource(R.drawable.ic_star_outline)
                setBackgroundColor(Color.TRANSPARENT)
                setColorFilter(Color.argb(150, 255, 255, 255))
                setPadding(dp(4), dp(4), dp(4), dp(4))
                contentDescription = "Pin"
            })

            // Settings icon
            addView(ImageButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply {
                    marginStart = dp(4)
                }
                setImageResource(R.drawable.ic_settings_gear)
                setBackgroundColor(Color.TRANSPARENT)
                setColorFilter(Color.argb(150, 255, 255, 255))
                setPadding(dp(4), dp(4), dp(4), dp(4))
                contentDescription = "Settings"
            })
        }
    }

    // ────────────────────────────────────────────
    // TASKS Section
    // ────────────────────────────────────────────

    private fun buildTasksSection(): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            setPadding(dp(8), 0, dp(8), 0)

            // Section header
            addView(sectionHeader("TASKS", COLOR_RED))

            // Input container with coral border
            val inputContainer = FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
                background = GradientDrawable().apply {
                    setColor(Color.argb(20, 255, 255, 255))
                    cornerRadius = dpF(10)
                    setStroke(dp(1), Color.argb(80, 255, 107, 107))
                }
            }

            val inputRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
                setPadding(dp(4), dp(2), dp(4), dp(2))
            }

            // "+" add icon
            inputRow.addView(TextView(context).apply {
                text = "+"
                setTextColor(Color.argb(180, 255, 107, 107))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setPadding(dp(6), 0, dp(4), 0)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })

            // EditText
            editText = EditText(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f)
                hint = "Try: Call mom at 9pm..."
                setHintTextColor(Color.argb(50, 255, 255, 255))
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                background = null
                setPadding(dp(4), dp(4), dp(4), dp(4))
                maxLines = 1
                isSingleLine = true
                imeOptions = EditorInfo.IME_ACTION_DONE
                setOnEditorActionListener { _, actionId, _ ->
                    if (actionId == EditorInfo.IME_ACTION_DONE) {
                        val input = text.toString().trim()
                        if (input.isNotEmpty()) {
                            onSubmit?.invoke(input)
                            setText("")
                        }
                        true
                    } else false
                }
            }
            inputRow.addView(editText)

            // Mic button
            micButton = ImageButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
                setImageResource(R.drawable.ic_mic)
                setBackgroundColor(Color.TRANSPARENT)
                setColorFilter(Color.argb(120, 255, 255, 255))
                setPadding(dp(4), dp(4), dp(4), dp(4))
                contentDescription = "Voice input"
                setOnClickListener { toggleMic() }
            }
            inputRow.addView(micButton)

            inputContainer.addView(inputRow)
            addView(inputContainer)

            // Status / hint text
            statusText = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
                text = "Press \u21B5 to add your first task"
                setTextColor(Color.argb(80, 255, 255, 255))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                gravity = Gravity.CENTER
            }
            addView(statusText)

            // Chip group for AI classification
            chipGroup = ChipGroup(themedContext).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2) }
                chipSpacingHorizontal = dp(4)
                chipSpacingVertical = dp(2)
            }
            addView(chipGroup)

            // Scrollable task list
            taskListContainer = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            addView(ScrollView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                ).apply { topMargin = dp(4) }
                addView(taskListContainer)
            })
        }
    }

    // ────────────────────────────────────────────
    // FOCUS Section
    // ────────────────────────────────────────────

    private fun buildFocusSection(): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            setPadding(dp(8), 0, dp(8), 0)

            // Section header
            addView(sectionHeader("FOCUS", COLOR_RED))

            // Timer ring
            val ringSize = dp(90)
            val ringContainer = FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(ringSize, ringSize).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    topMargin = dp(12)
                }
            }

            // Ring circle
            ringContainer.addView(TimerRingView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            })

            // Timer text overlay
            val timerTextContainer = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            timerTextContainer.addView(TextView(context).apply {
                text = "25:00"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
            })

            timerTextContainer.addView(TextView(context).apply {
                text = "FOCUS"
                setTextColor(Color.argb(150, 255, 255, 255))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                setTypeface(null, Typeface.BOLD)
                letterSpacing = 0.15f
                gravity = Gravity.CENTER
            })

            ringContainer.addView(timerTextContainer)
            addView(ringContainer)

            // Control buttons: Stop | Play | Skip
            val controlsRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
            }

            // Stop
            controlsRow.addView(controlButton("\u25A0", dp(30),
                Color.argb(60, 255, 255, 255), Color.argb(200, 255, 255, 255)))

            // Play (coral, larger)
            controlsRow.addView(FrameLayout(context).apply {
                val size = dp(40)
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginStart = dp(8); marginEnd = dp(8)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(200, 255, 107, 107))
                }
                addView(TextView(context).apply {
                    text = "\u25B6"
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    gravity = Gravity.CENTER
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                })
                setOnClickListener { onStartPomodoro?.invoke("", 25) }
            })

            // Skip
            controlsRow.addView(controlButton("\u23E9", dp(30),
                Color.argb(60, 255, 255, 255), Color.argb(200, 255, 255, 255)))

            addView(controlsRow)

            // Session label
            addView(TextView(context).apply {
                text = "Session 1/4"
                setTextColor(Color.argb(100, 255, 255, 255))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            })
        }
    }

    // ────────────────────────────────────────────
    // NOTES Section
    // ────────────────────────────────────────────

    private fun buildNotesSection(): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            setPadding(dp(8), 0, dp(8), 0)

            // Header row with title + "+"
            val headerRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            headerRow.addView(sectionHeader("NOTES", COLOR_PURPLE).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            headerRow.addView(TextView(context).apply {
                text = "+"
                setTextColor(Color.argb(150, 255, 255, 255))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                gravity = Gravity.CENTER
                val size = dp(26)
                layoutParams = LinearLayout.LayoutParams(size, size)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(30, 255, 255, 255))
                }
            })
            addView(headerRow)

            // Spacer
            addView(View(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
            })

            // Notes icon
            addView(ImageView(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                setImageResource(R.drawable.ic_notes_doc)
                setColorFilter(Color.argb(100, 255, 255, 255))
            })

            // "No notes yet"
            addView(TextView(context).apply {
                text = "No notes yet"
                setTextColor(Color.argb(100, 255, 255, 255))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
            })

            // "Add your first note"
            addView(TextView(context).apply {
                text = "Add your first note"
                setTextColor(Color.argb(200, 255, 107, 107))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            })

            // Spacer
            addView(View(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
            })
        }
    }

    // ────────────────────────────────────────────
    // UP NEXT Section
    // ────────────────────────────────────────────

    private fun buildUpNextSection(): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            setPadding(dp(8), 0, dp(8), 0)

            // Header with "UP NEXT" and date
            val headerRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            headerRow.addView(sectionHeader("UP NEXT", COLOR_BLUE).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            headerRow.addView(TextView(context).apply {
                text = SimpleDateFormat("EEE d", Locale.getDefault()).format(Date())
                setTextColor(Color.argb(120, 255, 255, 255))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            })
            addView(headerRow)

            // Scrollable event list
            val eventContainer = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            val events = listOf(
                Triple("Growth Strategy Sy\u2026", "17.00 \u2013 18.15", COLOR_RED),
                Triple("User Feedback Revi\u2026", "19.00 \u2013 19.55", COLOR_MAGENTA),
                Triple("HT - Rapat Bisnis M\u2026", "21.00 \u2013 22.30", COLOR_GREEN),
                Triple("Dinner w/ John", "21.00 \u2013 22.00", COLOR_BLUE),
                Triple("Notchable x Produc\u2026", "", COLOR_PURPLE)
            )
            events.forEach { (title, time, color) ->
                eventContainer.addView(buildEventRow(title, time, color))
            }

            addView(ScrollView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                ).apply { topMargin = dp(8) }
                addView(eventContainer)
            })
        }
    }

    private fun buildEventRow(title: String, time: String, accentColor: Int): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
            setPadding(0, dp(4), dp(4), dp(4))

            // Colored left bar
            addView(View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(3), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                    marginEnd = dp(8)
                }
                background = GradientDrawable().apply {
                    setColor(accentColor)
                    cornerRadius = dpF(2)
                }
            })

            // Text column
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(context).apply {
                text = title
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(null, Typeface.BOLD)
                maxLines = 1
            })
            if (time.isNotEmpty()) {
                col.addView(TextView(context).apply {
                    text = time
                    setTextColor(Color.argb(100, 255, 255, 255))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(1) }
                })
            }
            addView(col)
        }
    }

    // ────────────────────────────────────────────
    // Shared helpers
    // ────────────────────────────────────────────

    private fun sectionHeader(title: String, accentColor: Int): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )

            // Accent bar
            addView(View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(3), dp(14)).apply { marginEnd = dp(6) }
                background = GradientDrawable().apply {
                    setColor(accentColor)
                    cornerRadius = dpF(2)
                }
            })

            // Title
            addView(TextView(context).apply {
                text = title
                setTextColor(Color.argb(150, 255, 255, 255))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTypeface(null, Typeface.BOLD)
                letterSpacing = 0.08f
            })
        }
    }

    private fun verticalDivider(): View {
        return View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(1), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                topMargin = dp(4); bottomMargin = dp(4)
            }
            setBackgroundColor(Color.argb(20, 255, 255, 255))
        }
    }

    private fun controlButton(symbol: String, size: Int, bgColor: Int, textColor: Int): FrameLayout {
        return FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(size, size)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(bgColor)
            }
            addView(TextView(context).apply {
                text = symbol
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            })
        }
    }

    // ── Timer ring custom view ──

    private class TimerRingView(context: Context) : View(context) {
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density * 3f
            color = Color.argb(60, 255, 255, 255)
        }
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val inset = ringPaint.strokeWidth / 2
            rect.set(inset, inset, width - inset, height - inset)
            canvas.drawOval(rect, ringPaint)
        }
    }

    // ────────────────────────────────────────────
    // Public API
    // ────────────────────────────────────────────

    fun focusInput() {
        editText.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)
    }

    fun updateInputText(text: String) {
        editText.setText(text)
        editText.setSelection(text.length)
    }

    fun showCategories(notes: List<ClassifiedNote>) {
        chipGroup.removeAllViews()
        statusText.text = "Classified ${notes.size} item(s)"

        notes.forEach { note ->
            val label = buildString {
                append(note.category)
                if (note.priority != "Medium") append(" \u2022 ${note.priority}")
                if (note.estimatedMinutes != null) append(" \u2022 ${note.estimatedMinutes}m")
                append(": ${note.task}")
            }
            val chip = Chip(themedContext).apply {
                text = label
                isClickable = false
                setTextColor(Color.WHITE)
                setChipBackgroundColorResource(R.color.chip_bg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            }
            chipGroup.addView(chip)
        }
    }

    fun loadTasks(tasks: List<NoteEntity>) {
        taskListContainer.removeAllViews()
        if (tasks.isEmpty()) return
        statusText.text = ""
        tasks.forEach { note -> taskListContainer.addView(buildTaskRow(note)) }
    }

    private fun buildTaskRow(note: NoteEntity): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(1); bottomMargin = dp(1) }
            setPadding(0, dp(2), 0, dp(2))

            // Priority dot
            addView(View(context).apply {
                val s = dp(5)
                layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = dp(4) }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(priorityColor(note.priority))
                }
            })

            // Checkbox
            addView(CheckBox(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
                isChecked = note.isCompleted
                buttonTintList = ColorStateList.valueOf(Color.argb(150, 255, 255, 255))
                scaleX = 0.8f; scaleY = 0.8f
                setOnCheckedChangeListener { _, checked ->
                    onTaskComplete?.invoke(note.id, checked)
                }
            })

            // Task text
            addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginStart = dp(2) }
                text = note.text
                setTextColor(
                    if (note.isCompleted) Color.argb(50, 255, 255, 255)
                    else Color.argb(200, 255, 255, 255)
                )
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                maxLines = 1
                if (note.isCompleted) {
                    paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                }
            })

            if (note.estimatedMinutes != null) {
                addView(TextView(context).apply {
                    text = "${note.estimatedMinutes}m"
                    setTextColor(Color.argb(120, 200, 200, 200))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                })
                if (!note.isCompleted) {
                    addView(TextView(context).apply {
                        text = "\u25B6"
                        setTextColor(Color.argb(180, 255, 107, 107))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                        setPadding(dp(4), 0, 0, 0)
                        setOnClickListener {
                            onStartPomodoro?.invoke(note.id, note.estimatedMinutes!!)
                        }
                    })
                }
            }
        }
    }

    // ────────────────────────────────────────────
    // Internal
    // ────────────────────────────────────────────

    private fun priorityColor(priority: String): Int = when (priority) {
        "High" -> Color.rgb(255, 69, 58)
        "Low" -> Color.rgb(48, 209, 88)
        else -> Color.rgb(255, 214, 10)
    }

    private fun toggleMic() {
        isMicRecording = !isMicRecording
        if (isMicRecording) {
            micButton.setColorFilter(Color.RED)
            statusText.text = "Listening..."
        } else {
            micButton.setColorFilter(Color.argb(120, 255, 255, 255))
            statusText.text = ""
        }
        onMicToggle?.invoke(isMicRecording)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            onDismiss?.invoke()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            if (event.y > height) {
                onDismiss?.invoke()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun dpF(value: Int): Float =
        value * resources.displayMetrics.density

    companion object {
        private val COLOR_RED = Color.parseColor("#FF6B6B")
        private val COLOR_GREEN = Color.parseColor("#4DD9AC")
        private val COLOR_BLUE = Color.parseColor("#5B8DEF")
        private val COLOR_PURPLE = Color.parseColor("#9D6BFF")
        private val COLOR_MAGENTA = Color.parseColor("#FF6BCB")
    }
}
