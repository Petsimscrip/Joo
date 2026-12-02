package com.example.jitter

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.*
import kotlin.math.cos
import kotlin.math.sin

class JitterService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private lateinit var panel: LinearLayout
    private lateinit var panelParams: WindowManager.LayoutParams
    private lateinit var pointLabel: TextView
    private lateinit var toggleBtn: Button

    private var running = false
    private var cx = 300f
    private var cy = 800f
    private var hz = 25
    private var amp = 60
    private var mode = 0
    private var step = 0
    private var lastStroke: StrokeDescription? = null
    private var lastX = 0f
    private var lastY = 0f

    override fun onServiceConnected() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        buildPanel()
    }

    private fun buildPanel() {
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(200, 20, 20, 20))
            setPadding(20, 12, 20, 12)
        }
        val title = TextView(this).apply {
            text = "☰ Jitter (тяни за заголовок)"
            setTextColor(Color.WHITE)
        }
        pointLabel = TextView(this).apply {
            setTextColor(Color.LTGRAY)
            text = pointText()
        }
        val pickBtn = Button(this).apply {
            text = "Выбрать точку (джойстик)"
            setOnClickListener { pickPoint() }
        }
        val speedTxt = label("Скорость: $hz Гц")
        val speedBar = SeekBar(this).apply {
            max = 100
            progress = hz
            setOnSeekBarChangeListener(listener { v ->
                hz = maxOf(1, v)
                speedTxt.text = "Скорость: $hz Гц"
            })
        }
        val ampTxt = label("Размах: $amp px")
        val ampBar = SeekBar(this).apply {
            max = 300
            progress = amp
            setOnSeekBarChangeListener(listener { v ->
                amp = maxOf(2, v)
                ampTxt.text = "Размах: $amp px"
            })
        }
        val modeBtn = Button(this).apply {
            text = "Режим: горизонтально"
            setOnClickListener {
                mode = (mode + 1) % 3
                text = "Режим: " + listOf("горизонтально", "вертикально", "по кругу")[mode]
            }
        }
        toggleBtn = Button(this).apply {
            text = "ВКЛЮЧИТЬ"
            setOnClickListener { toggle() }
        }

        listOf(title, pointLabel, pickBtn, speedTxt, speedBar, ampTxt, ampBar, modeBtn, toggleBtn)
            .forEach { panel.addView(it) }

        panelParams = WindowManager.LayoutParams(
            650, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 20
            y = 100
        }

        var sx = 0f
        var sy = 0f
        var ox = 0
        var oy = 0
        title.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = e.rawX; sy = e.rawY
                    ox = panelParams.x; oy = panelParams.y
                }
                MotionEvent.ACTION_MOVE -> {
                    panelParams.x = ox + (e.rawX - sx).toInt()
                    panelParams.y = oy + (e.rawY - sy).toInt()
                    wm.updateViewLayout(panel, panelParams)
                }
            }
            true
        }
        wm.addView(panel, panelParams)
    }

    private fun label(t: String) = TextView(this).apply {
        text = t
        setTextColor(Color.WHITE)
    }

    private fun listener(onChange: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { onChange(p) }
        override fun onStartTrackingTouch(s: SeekBar?) {}
        override fun onStopTrackingTouch(s: SeekBar?) {}
    }

    private fun pointText() = "Точка: ${cx.toInt()}, ${cy.toInt()}"

    private fun pickPoint() {
        if (running) toggle()
        val catcher = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(90, 0, 0, 0))
            addView(TextView(context).apply {
                text = "Тапни там, где центр джойстика"
                setTextColor(Color.WHITE)
                textSize = 18f
                gravity = Gravity.CENTER
            })
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        catcher.setOnTouchListener { v, e ->
            if (e.action == MotionEvent.ACTION_DOWN) {
                cx = e.rawX
                cy = e.rawY
                pointLabel.text = pointText()
                wm.removeView(v)
            }
            true
        }
        wm.addView(catcher, lp)
    }

    private fun toggle() {
        running = !running
        toggleBtn.text = if (running) "ВЫКЛЮЧИТЬ" else "ВКЛЮЧИТЬ"
        if (running) {
            lastStroke = null
            step = 0
            lastX = cx
            lastY = cy
            nextStep()
        } else {
            releaseFinger()
        }
    }

    private fun target(i: Int): Pair<Float, Float> = when (mode) {
        0 -> (cx + if (i % 2 == 0) amp else -amp) to cy
        1 -> cx to (cy + if (i % 2 == 0) amp else -amp)
        else -> {
            val a = i * Math.PI / 2
            (cx + amp * cos(a)).toFloat() to (cy + amp * sin(a)).toFloat()
        }
    }

    private fun nextStep() {
        if (!running) return
        val (tx, ty) = target(step++)
        val path = Path().apply {
            moveTo(lastX, lastY)
            lineTo(tx, ty)
        }
        val dur = maxOf(1L, 1000L / (2 * hz))
        val prev = lastStroke
        val stroke = if (prev == null) StrokeDescription(path, 0, dur, true)
        else prev.continueStroke(path, 0, dur, true)
        lastX = tx
        lastY = ty
        val ok = dispatchGesture(
            GestureDescription.Builder().addStroke(stroke).build(),
            object : GestureResultCallback() {
                override fun onCompleted(g: GestureDescription?) {
                    lastStroke = stroke
                    nextStep()
                }
                override fun onCancelled(g: GestureDescription?) {
                    lastStroke = null
                    nextStep()
                }
            }, null
        )
        if (!ok) lastStroke = null
    }

    private fun releaseFinger() {
        val prev = lastStroke ?: return
        lastStroke = null
        val path = Path().apply {
            moveTo(lastX, lastY)
            lineTo(lastX + 1, lastY)
        }
        val end = prev.continueStroke(path, 0, 1, false)
        dispatchGesture(GestureDescription.Builder().addStroke(end).build(), null, null)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() { running = false }
    override fun onDestroy() {
        running = false
        if (::panel.isInitialized) runCatching { wm.removeView(panel) }
        super.onDestroy()
    }
}
