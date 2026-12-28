package com.stepchat.app

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

class FloatingChatService : Service() {

    private lateinit var windowManager: WindowManager
    private var bubbleView: FrameLayout? = null
    private var unreadCount = 0
private var unreadBadge: TextView? = null
    private var chatView: LinearLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var chatOpen = false

    private var roomCode = ""
    private var socket: WebSocket? = null
    private var joined = false
    private var messageRef = 0
    private val joinRef = "1"
    private val clientId = UUID.randomUUID().toString().take(8)

    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val heartbeatExecutor = Executors.newSingleThreadScheduledExecutor()
    private var heartbeatTask: ScheduledFuture<*>? = null

    private val messages = mutableListOf<String>()
    private var messageList: LinearLayout? = null
    private var messageScroll: ScrollView? = null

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
        val newRoomCode = intent?.getStringExtra("room_code").orEmpty()

        if (newRoomCode.isNotBlank() && newRoomCode != roomCode) {
            roomCode = newRoomCode
            connectToRoom()
        }

        return START_NOT_STICKY
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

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
            if (bold) typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
        }
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun showBubble() {
    if (bubbleView != null) return

    val bubble = FrameLayout(this).apply {
        background = background(
            Color.argb(220, 35, 45, 75),
            100,
            Color.argb(180, 150, 210, 255)
        )
        elevation = dp(12).toFloat()
    }

    val letter = TextView(this).apply {
        text = "S"
        textSize = 27f
        setTextColor(white)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
    }

    bubble.addView(
        letter,
        FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
    )

    val badge = TextView(this).apply {
        text = ""
        textSize = 10f
        setTextColor(white)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        background = background(Color.RED, 50)
        visibility = View.GONE
    }

    bubble.addView(
        badge,
        FrameLayout.LayoutParams(dp(20), dp(20)).apply {
            gravity = Gravity.TOP or Gravity.END
        }
    )

    unreadBadge = badge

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
                ) dragged = true

                if (dragged) {
                    p.x = startX + dx
                    p.y = startY + dy
                    try {
                        windowManager.updateViewLayout(bubble, p)
                    } catch (_: Exception) {}
                }
                true
            }

            MotionEvent.ACTION_UP -> {
                if (!dragged) toggleChat()
                true
            }

            else -> true
        }
    }

    try {
        windowManager.addView(bubble, params)
    } catch (_: Exception) {
        Toast.makeText(
            this,
            "Could not show floating bubble",
            Toast.LENGTH_SHORT
        ).show()
        stopSelf()
    }
    }
    private fun updateUnreadBadge() {
    val badge = unreadBadge ?: return

    if (unreadCount > 0) {
        badge.text = if (unreadCount > 99) "99+" else unreadCount.toString()
        badge.visibility = View.VISIBLE
    } else {
        badge.visibility = View.GONE
    }
}

private var touchStartX = 0f

    private var touchStartX = 0f
    private var touchStartY = 0f
    private var startX = 0
    private var startY = 0
    private var dragged = false

    private fun connectToRoom() {
        joined = false
        heartbeatTask?.cancel(false)
        socket?.close(1000, "Changing room")
        socket = null

        val encodedKey = URLEncoder.encode(
            BuildConfig.SUPABASE_KEY,
            "UTF-8"
        )

        val wsUrl =
            BuildConfig.SUPABASE_URL.replace("https://", "wss://") +
            "/realtime/v1/websocket?apikey=$encodedKey&vsn=1.0.0"

        val request = Request.Builder().url(wsUrl).build()

        socket = client.newWebSocket(
            request,
            object : WebSocketListener() {

                override fun onOpen(
                    webSocket: WebSocket,
                    response: Response
                ) {
                    val config = JSONObject().apply {
                        put("private", false)
                        put(
                            "broadcast",
                            JSONObject()
                                .put("ack", true)
                                .put("self", false)
                        )
                        put(
                            "presence",
                            JSONObject().put("enabled", false)
                        )
                        put("postgres_changes", JSONArray())
                    }

                    sendSocketMessage(
                        "phx_join",
                        JSONObject().put("config", config),
                        "realtime:step-chat-room-$roomCode",
                        "1"
                    )

                    heartbeatTask = heartbeatExecutor.scheduleAtFixedRate({
                        val heartbeat = JSONObject().apply {
                            put("topic", "phoenix")
                            put("event", "heartbeat")
                            put("payload", JSONObject())
                            put("ref", nextRef())
                        }
                        socket?.send(heartbeat.toString())
                    }, 20, 20, TimeUnit.SECONDS)
                }

                override fun onMessage(
                    webSocket: WebSocket,
                    text: String
                ) {
                    try {
                        val json = JSONObject(text)
                        val event = json.optString("event")
                        val payload = json.optJSONObject("payload")
                            ?: JSONObject()

                        if (event == "phx_reply") {
                            val status = payload.optString("status")
                            val ref = json.optString("ref")

                            if (status == "ok" && ref == "1") {
                                joined = true
                                mainHandler.post {
                                    if (chatOpen) {
                                        Toast.makeText(
                                            this@FloatingChatService,
                                            "Chat connected",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }

                            if (status == "error") {
                                joined = false
                            }
                        }

                        if (event == "broadcast" &&
                            payload.optString("event") == "chat_message"
                        ) {
                            val data = payload.optJSONObject("payload")
                                ?: JSONObject()

                            val sender = data.optString("sender")
                            val message = data.optString("message")

                            if (message.isNotBlank() && sender != clientId) {
                                mainHandler.post {
    if (!chatOpen) {
        unreadCount++
        updateUnreadBadge()
    }

    addIncomingMessage("$sender: $message")
                                }
                                }
                            }
                        }
                    } catch (_: Exception) {}
                }

                override fun onFailure(
                    webSocket: WebSocket,
                    t: Throwable,
                    response: Response?
                ) {
                    joined = false
                    mainHandler.post {
                        Toast.makeText(
                            this@FloatingChatService,
                            "Chat connection failed",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }

                override fun onClosed(
                    webSocket: WebSocket,
                    code: Int,
                    reason: String
                ) {
                    joined = false
                }
            }
        )
    }
    private fun nextRef(): String {
        messageRef++
        return messageRef.toString()
    }

    private fun sendSocketMessage(
        event: String,
        payload: JSONObject,
        topic: String = "realtime:step-chat-room-$roomCode",
        ref: String = nextRef()
    ) {
        val json = JSONObject().apply {
            put("topic", topic)
            put("event", event)
            put("payload", payload)
            put("ref", ref)
            put("join_ref", joinRef)
        }
        socket?.send(json.toString())
    }

    private fun sendChatMessage(value: String) {
        if (!joined || roomCode.isBlank()) {
            Toast.makeText(
                this,
                "Chat is connecting. Try again.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val data = JSONObject().apply {
            put("sender", "PLAYER-$clientId")
            put("message", value)
        }

        val broadcast = JSONObject().apply {
    put("event", "chat_message")
    put("payload", data)
    put("type", "broadcast")
}

sendSocketMessage("broadcast", broadcast)
addIncomingMessage("YOU: $value")
    }

    private fun addIncomingMessage(value: String) {
        messages.add(value)

        messageList?.let {
            addMessageView(it, value)
        }

        messageScroll?.post {
            messageScroll?.fullScroll(View.FOCUS_DOWN)
        }
    }

    private fun toggleChat() {
        if (chatOpen) hideChat() else showChat()
    }

    private fun showChat() {
        unreadCount = 0
updateUnreadBadge()

        if (chatView != null) {
            chatOpen = true
            chatView?.visibility = View.VISIBLE
            return
        }

        val metrics = resources.displayMetrics
        val availableWidth =
            (metrics.widthPixels - dp(24)).coerceAtLeast(dp(220))
        val availableHeight =
            (metrics.heightPixels - dp(32)).coerceAtLeast(dp(180))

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

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        titleArea.addView(makeText("STEP CHAT", 17f, white, true))
        titleArea.addView(makeText("YOUR ROOM • TEXT CHAT", 9f, cyan))

        header.addView(
            titleArea,
            LinearLayout.LayoutParams(0, dp(42), 1f)
        )

        val close = makeText("×", 30f, white, true).apply {
            gravity = Gravity.CENTER
            setOnClickListener { hideChat() }
        }

        header.addView(close, LinearLayout.LayoutParams(dp(38), dp(42)))
        panel.addView(header)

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

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        messageList = list

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(list)
        }
        messageScroll = scroll

        panel.addView(
            scroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        if (messages.isEmpty()) {
            list.addView(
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
                addMessageView(list, it)
            }
        }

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
            isFocusable = true
            isFocusableInTouchMode = true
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
            background = background(Color.rgb(90, 105, 220), 18)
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
                sendChatMessage(value)
                input.text.clear()
            }
        }

        input.setOnEditorActionListener { _, _, _ ->
            val value = input.text.toString().trim()
            if (value.isNotEmpty()) {
                sendChatMessage(value)
                input.text.clear()
            }
            true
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
            minOf(dp(320), availableWidth),
            minOf(dp(410), availableHeight),
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            softInputMode =
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        chatView = panel

        try {
            windowManager.addView(panel, params)
            chatOpen = true
        } catch (_: Exception) {
            chatView = null
            messageList = null
            messageScroll = null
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

        container.addView(
            item,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        )
    }

    private fun hideChat() {
        chatView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {}
        }

        chatView = null
        messageList = null
        messageScroll = null
        chatOpen = false
    }

    override fun onDestroy() {
        joined = false
        heartbeatTask?.cancel(true)
        heartbeatExecutor.shutdownNow()
        socket?.close(1000, "Service stopped")
        socket = null

        hideChat()

        bubbleView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {}
        }

        bubbleView = null
        bubbleParams = null

        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()

        super.onDestroy()
    }
}
