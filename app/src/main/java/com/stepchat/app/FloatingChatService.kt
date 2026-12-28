package com.stepchat.app

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class FloatingChatService : Service() {

    private lateinit var windowManager: WindowManager

    private var bubbleView: TextView? = null
    private var chatView: LinearLayout? = null

    private var bubbleParams: WindowManager.LayoutParams? = null
    private var chatParams: WindowManager.LayoutParams? = null

    private var chatOpen = false

    private val messages = mutableListOf<String>()

    private val glass = Color.argb(220, 25, 30, 48)
    private val white = Color.WHITE
    private val cyan = Color.rgb(100, 220, 255)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showBubble()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        return START_NOT_STICKY
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun background(
        color: Int,
        radius: Int,
        strokeColor: Int = Color.TRANSPARENT
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()

            if (strokeColor != Color.TRANSPARENT) {
                setStroke(dp(1), strokeColor)
            }
        }
    }

    private fun makeText(
        value: String,
        size: Float,
        color: Int = white,
        bold: Boolean = false
    ): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) {
                typeface = Typeface.DEFAULT_BOLD
            }
            gravity = Gravity.CENTER_VERTICAL
        }
    }

    private fun showBubble() {
        if (bubbleView != null) return

        val bubble = TextView(this).apply {
            text = "S"
            textSize = 27f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = background(
                Color.argb(220, 35, 45, 75),
                100,
                Color.argb(180, 150, 210, 255)
            )
            elevation = dp(12).toFloat()
        }

        val params = WindowManager.LayoutParams(
            dp(60),
            dp(60),
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(220)
        }

        bubbleView = bubble
        bubbleParams = params

        bubble.setOnTouchListener { _, event ->
            val p = bubbleParams ?: return@setOnTouchListener false

            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    startX = p.x
                    startY = p.y
                    dragged = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchStartX).toInt()
                    val dy = (event.rawY - touchStartY).toInt()

                    if (kotlin.math.abs(dx) > dp(5) ||
                        kotlin.math.abs(dy) > dp(5)
                    ) {
                        dragged = true
                    }

                    if (dragged) {
                        p.x = startX + dx
                        p.y = startY + dy

                        try {
                            windowManager.updateViewLayout(bubble, p)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        toggleChat()
                    }
                    true
                }

                else -> true
            }
        }

        try {
            windowManager.addView(bubble, params)
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Could not show floating bubble",
                Toast.LENGTH_SHORT
            ).show()
            stopSelf()
        }
    }

    private var touchStartX = 0f
    private var touchStartY = 0f
    private var startX = 0
    private var startY = 0
    private var dragged = false

    private fun overlayType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun toggleChat() {
        if (chatOpen) {
            hideChat()
        } else {
            showChat()
        }
    }

    private fun showChat() {
        if (chatView != null) {
            chatOpen = true
            chatView?.visibility = View.VISIBLE
            return
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = background(
                glass,
                28,
                Color.argb(180, 130, 190, 255)
            )
            setPadding(dp(16), dp(14), dp(16), dp(12))
            elevation = dp(18).toFloat()
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        titleArea.addView(
            makeText("STEP CHAT", 17f, white, true)
        )

        titleArea.addView(
            makeText("YOUR ROOM • TEXT CHAT", 9f, cyan)
        )

        header.addView(
            titleArea,
            LinearLayout.LayoutParams(0, dp(42), 1f)
        )

        val close = makeText("×", 30f, white, true).apply {
            gravity = Gravity.CENTER
            setOnClickListener { hideChat() }
        }

        header.addView(
            close,
            LinearLayout.LayoutParams(dp(38), dp(42))
        )

        panel.addView(header)

        // Divider
        val divider = View(this).apply {
            setBackgroundColor(Color.argb(70, 255, 255, 255))
        }

        panel.addView(
            divider,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1)
            ).apply {
                topMargin = dp(10)
                bottomMargin = dp(10)
            }
        )

        // Messages
        val messageList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(messageList)
        }

        panel.addView(
            scroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        if (messages.isEmpty()) {
            messageList.addView(
                makeText(
                    "Welcome to STEP CHAT.\nYour messages will appear here.",
                    12f,
                    Color.LTGRAY
                ).apply {
                    setPadding(dp(5), dp(15), dp(5), dp(15))
                }
            )
        } else {
            messages.forEach {
                addMessageView(messageList, it)
            }
        }

        // Input row
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val input = EditText(this).apply {
            hint = "Write a message..."
            setHintTextColor(Color.LTGRAY)
            setTextColor(white)
            textSize = 13f
            setSingleLine(true)
            background = background(
                Color.argb(100, 255, 255, 255),
                18
            )
            setPadding(dp(12), 0, dp(12), 0)
        }

        inputRow.addView(
            input,
            LinearLayout.LayoutParams(0, dp(46), 1f)
        )

        val send = TextView(this).apply {
            text = "➤"
            textSize = 21f
            setTextColor(white)
            gravity = Gravity.CENTER
            background = background(
                Color.rgb(90, 105, 220),
                18
            )
        }

        inputRow.addView(
            send,
            LinearLayout.LayoutParams(dp(48), dp(46)).apply {
                marginStart = dp(8)
            }
        )

        send.setOnClickListener {
            val value = input.text.toString().trim()

            if (value.isNotEmpty()) {
                messages.add("YOU: $value")
                addMessageView(messageList, "YOU: $value")
                input.text.clear()
                scroll.post {
                    scroll.fullScroll(View.FOCUS_DOWN)
                }
            }
        }

        panel.addView(
            inputRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply {
                topMargin = dp(12)
            }
        )

        val params = WindowManager.LayoutParams(
            dp(320),
            dp(410),
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(90)
            softInputMode =
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        chatView = panel
        chatParams = params

        try {
            windowManager.addView(panel, params)
            chatOpen = true
        } catch (_: Exception) {
            chatView = null
            Toast.makeText(
                this,
                "Could not open chat",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun addMessageView(
        container: LinearLayout,
        value: String
    ) {
        val item = TextView(this).apply {
            text = value
            textSize = 12f
            setTextColor(white)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = background(
                Color.argb(100, 150, 170, 220),
                15
            )
        }

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(8)
        }

        container.addView(item, params)
    }

    private fun hideChat() {
        chatView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }

        chatView = null
        chatParams = null
        chatOpen = false
    }

    override fun onDestroy() {
        hideChat()

        bubbleView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }

        bubbleView = null
        bubbleParams = null

        super.onDestroy()
    }
}
