package com.stepchat.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.random.Random

private val Background = Color(0xFF080B14)
private val Panel = Color(0xFF111827)
private val Purple = Color(0xFF8B5CF6)
private val Cyan = Color(0xFF22D3EE)
private val Muted = Color(0xFF929AAF)
private val Green = Color(0xFF34D399)

data class RoomPlayer(
    val id: String,
    val joinedAt: Long
)

class MainActivity : ComponentActivity() {

    private var pendingBubbleStart = false
private var pendingRoomCode = ""
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            StepChatApp(
                onRoomEntered = { roomCode ->
    startFloatingBubble(roomCode)
},
                onRoomLeft = {
                    stopFloatingBubble()
                }
            )
        }
    }

    private fun startFloatingBubble(roomCode: String) {
    pendingRoomCode = roomCode

    if (Settings.canDrawOverlays(this)) {
        pendingBubbleStart = false
        startService(
            Intent(this, FloatingChatService::class.java)
                .putExtra("room_code", roomCode)
        )
    } else {
        pendingBubbleStart = true

        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )

        startActivity(intent)
    }
    }

    override fun onResume() {
        super.onResume()

        if (pendingBubbleStart && Settings.canDrawOverlays(this)) {
            pendingBubbleStart = false

            startService(
    Intent(this, FloatingChatService::class.java)
        .putExtra("room_code", pendingRoomCode)
)
        }
    }

    private fun stopFloatingBubble() {
        pendingBubbleStart = false
pendingRoomCode = ""
        
        stopService(
            Intent(this, FloatingChatService::class.java)
        )
    }
}

private suspend fun callSupabase(
    functionName: String,
    roomCode: String,
    password: String
): Boolean = withContext(Dispatchers.IO) {

    val url = URL(
        "${BuildConfig.SUPABASE_URL}/rest/v1/rpc/$functionName"
    )

    val connection = url.openConnection() as HttpURLConnection

    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        connection.doOutput = true

        connection.setRequestProperty("apikey", BuildConfig.SUPABASE_KEY)
        connection.setRequestProperty(
            "Authorization",
            "Bearer ${BuildConfig.SUPABASE_KEY}"
        )
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("Accept", "application/json")

        val body = JSONObject().apply {
            put("p_room_code", roomCode)
            put("p_password", password)
        }.toString()

        connection.outputStream.use {
            it.write(body.toByteArray(Charsets.UTF_8))
        }

        val responseCode = connection.responseCode

        val stream = if (responseCode in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }

        val response = stream?.bufferedReader()?.use {
            it.readText()
        }.orEmpty()

        if (responseCode !in 200..299) {
            throw Exception("Server error ($responseCode): $response")
        }

        response.trim().equals("true", ignoreCase = true)

    } finally {
        connection.disconnect()
    }
}

private class RoomPresence(
    private val onPlayersChanged: (List<RoomPlayer>) -> Unit,
    private val onStatusChanged: (String) -> Unit
) {
    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val heartbeatExecutor = Executors.newSingleThreadScheduledExecutor()

    private val clientId = UUID.randomUUID().toString()
    private val joinRef = "1"

    private var messageRef = 1
    private var socket: WebSocket? = null
    private var topic = ""
    private var tracked = false

    private val players = mutableMapOf<String, RoomPlayer>()

    private fun nextRef(): String {
        messageRef++
        return messageRef.toString()
    }

    private fun sendMessage(
        event: String,
        payload: JSONObject,
        messageTopic: String = topic,
        includeJoinRef: Boolean = true
    ) {
        val message = JSONObject().apply {
            if (includeJoinRef) put("join_ref", joinRef)
            put("ref", nextRef())
            put("topic", messageTopic)
            put("event", event)
            put("payload", payload)
        }

        socket?.send(message.toString())
    }

    fun connect(roomCode: String) {
        topic = "realtime:step-chat-room-$roomCode"
        tracked = false
        players.clear()

        mainHandler.post {
            onStatusChanged("Connecting to room...")
        }

        val encodedKey = URLEncoder.encode(
            BuildConfig.SUPABASE_KEY,
            "UTF-8"
        )

        val wsUrl =
            "${BuildConfig.SUPABASE_URL.replace("https://", "wss://")}" +
            "/realtime/v1/websocket?apikey=$encodedKey&vsn=1.0.0"

        val request = Request.Builder()
            .url(wsUrl)
            .build()

        socket = client.newWebSocket(request, object : WebSocketListener() {

            override fun onOpen(webSocket: WebSocket, response: Response) {
                mainHandler.post {
                    onStatusChanged("Connected. Joining room...")
                }

                val config = JSONObject().apply {
                    put("private", false)

                    put(
                        "broadcast",
                        JSONObject()
                            .put("ack", false)
                            .put("self", false)
                    )

                    put(
                        "presence",
                        JSONObject()
                            .put("enabled", true)
                            .put("key", clientId)
                    )

                    put("postgres_changes", JSONArray())
                }

                sendMessage(
                    "phx_join",
                    JSONObject().put("config", config)
                )

                heartbeatExecutor.scheduleAtFixedRate({
                    val heartbeat = JSONObject().apply {
                        put("topic", "phoenix")
                        put("event", "heartbeat")
                        put("payload", JSONObject())
                        put("ref", nextRef())
                    }

                    socket?.send(heartbeat.toString())

                }, 20, 20, TimeUnit.SECONDS)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val message = JSONObject(text)
                    val event = message.optString("event")
                    val payload = message.optJSONObject("payload")
                        ?: JSONObject()

                    when (event) {
                        "phx_reply" -> {
                            val status = payload.optString("status")

                            if (status == "ok" && !tracked) {
                                tracked = true

                                val metadata = JSONObject().apply {
                                    put("client_id", clientId)
                                    put("joined_at", System.currentTimeMillis())
                                }

                                val presencePayload = JSONObject().apply {
                                    put("type", "presence")
                                    put("event", "track")
                                    put("payload", metadata)
                                }

                                sendMessage("presence", presencePayload)

                                mainHandler.post {
                                    onStatusChanged("Room connected • Live players")
                                }

                            } else if (status == "error") {
                                val reason = payload
                                    .optJSONObject("response")
                                    ?.optString("reason")
                                    ?: "Could not join room"

                                mainHandler.post {
                                    onStatusChanged("Room error: $reason")
                                }
                            }
                        }

                        "presence_state" -> {
                            synchronized(players) {
                                players.clear()
                                addPresenceEntries(payload)
                            }

                            publishPlayers()
                        }

                        "presence_diff" -> {
                            synchronized(players) {
                                val leaves = payload.optJSONObject("leaves")
                                    ?: JSONObject()

                                val leaveKeys = leaves.keys()

                                while (leaveKeys.hasNext()) {
                                    players.remove(leaveKeys.next())
                                }

                                val joins = payload.optJSONObject("joins")
                                    ?: JSONObject()

                                addPresenceEntries(joins)
                            }

                            publishPlayers()
                        }

                        "phx_error", "phx_close" -> {
                            mainHandler.post {
                                onStatusChanged("Realtime connection interrupted")
                            }
                        }
                    }

                } catch (_: Exception) {
                    mainHandler.post {
                        onStatusChanged("Receiving room updates...")
                    }
                }
            }

            override fun onFailure(
                webSocket: WebSocket,
                t: Throwable,
                response: Response?
            ) {
                mainHandler.post {
                    onStatusChanged(
                        "Connection failed: ${t.message ?: "Network error"}"
                    )
                }
            }

            override fun onClosed(
                webSocket: WebSocket,
                code: Int,
                reason: String
            ) {
                mainHandler.post {
                    onStatusChanged("Disconnected from room")
                }
            }
        })
    }

    private fun addPresenceEntries(data: JSONObject) {
        val keys = data.keys()

        while (keys.hasNext()) {
            val key = keys.next()
            val entry = data.optJSONObject(key) ?: continue
            val metas = entry.optJSONArray("metas") ?: continue

            for (i in 0 until metas.length()) {
                val meta = metas.optJSONObject(i) ?: continue

                val id = meta.optString("client_id", key)
                val joinedAt = meta.optLong("joined_at", 0L)

                players[key] = RoomPlayer(
                    id = id,
                    joinedAt = joinedAt
                )
            }
        }
    }

    private fun publishPlayers() {
        val snapshot = synchronized(players) {
            players.values
                .distinctBy { it.id }
                .sortedBy { it.joinedAt }
        }

        mainHandler.post {
            onPlayersChanged(snapshot)
        }
    }

    fun disconnect() {
        heartbeatExecutor.shutdownNow()

        try {
            sendMessage("phx_leave", JSONObject())
        } catch (_: Exception) {
        }

        socket?.close(1000, "Leaving room")
        socket = null
        client.dispatcher.executorService.shutdown()
    }
}

@Composable
fun StepChatApp(
    onRoomEntered: (String) -> Unit,
    onRoomLeft: () -> Unit
) {
    var roomCode by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    var activeRoomCode by remember { mutableStateOf("") }
    var activeRoomPassword by remember { mutableStateOf("") }

    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    var players by remember { mutableStateOf<List<RoomPlayer>>(emptyList()) }
    var connectionStatus by remember { mutableStateOf("Connecting...") }

    val scope = rememberCoroutineScope()

    val presence = remember(activeRoomCode) {
        if (activeRoomCode.isNotEmpty()) {
            RoomPresence(
                onPlayersChanged = { players = it },
                onStatusChanged = { connectionStatus = it }
            )
        } else null
    }

    DisposableEffect(presence) {
        if (presence != null) {
            presence.connect(activeRoomCode)
        }

        onDispose {
            presence?.disconnect()
            players = emptyList()
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Purple,
            secondary = Cyan,
            background = Background,
            surface = Panel
        )
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Background)
        ) {
            if (activeRoomCode.isNotEmpty()) {
                RoomScreen(
                    roomCode = activeRoomCode,
                    roomPassword = activeRoomPassword,
                    players = players,
                    connectionStatus = connectionStatus,
                    onLeave = {
                        onRoomLeft()
                        activeRoomCode = ""
                        activeRoomPassword = ""
                        players = emptyList()
                        connectionStatus = "Disconnected"
                    }
                )
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(25.dp))

                    AppLogo()

                    Spacer(Modifier.height(48.dp))

                    Text(
                        "TALK WITHOUT\nLIMITS.",
                        color = Color.White,
                        fontSize = 39.sp,
                        lineHeight = 44.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(10.dp))

                    Text(
                        "Your people. Your room. Your conversation.",
                        color = Muted,
                        fontSize = 12.sp
                    )

                    Spacer(Modifier.height(35.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = Panel
                        )
                    ) {
                        Column(Modifier.padding(20.dp)) {
                            Text(
                                "JOIN YOUR SQUAD",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )

                            Spacer(Modifier.height(18.dp))

                            OutlinedTextField(
                                value = roomCode,
                                onValueChange = {
                                    roomCode = it.filter(Char::isDigit).take(6)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Room code") },
                                singleLine = true
                            )

                            Spacer(Modifier.height(12.dp))

                            OutlinedTextField(
                                value = password,
                                onValueChange = {
                                    password = it.filter(Char::isDigit).take(4)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Room password") },
                                singleLine = true
                            )

                            Spacer(Modifier.height(20.dp))

                            Button(
                                onClick = {
                                    if (roomCode.length != 6 ||
                                        password.length != 4
                                    ) {
                                        message =
                                            "Enter a 6-digit code and 4-digit password."
                                    } else {
                                        loading = true
                                        message = "Checking room..."

                                        scope.launch {
                                            try {
                                                val joined = callSupabase(
                                                    "join_room",
                                                    roomCode,
                                                    password
                                                )

                                                if (joined) {
                                                    activeRoomCode = roomCode
                                                    activeRoomPassword = password
                                                    message = ""
                                                    onRoomEntered(roomCode)
                                                } else {
                                                    message =
                                                        "Room not found or password is incorrect."
                                                }

                                            } catch (e: Exception) {
                                                message =
                                                    "Connection failed: ${e.message}"
                                            } finally {
                                                loading = false
                                            }
                                        }
                                    }
                                },
                                enabled = !loading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Purple
                                ),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(
                                    if (loading) "PLEASE WAIT..." else "JOIN ROOM",
                                    fontWeight = FontWeight.Bold
                                )
                            }

Spacer(Modifier.height(12.dp))

                            OutlinedButton(
                                onClick = {
                                    loading = true
                                    message = "Creating your room..."

                                    val newCode = Random.nextInt(
                                        100000, 1000000
                                    ).toString()

                                    val newPassword = Random.nextInt(
                                        1000, 10000
                                    ).toString()

                                    scope.launch {
                                        try {
                                            val created = callSupabase(
                                                "create_room",
                                                newCode,
                                                newPassword
                                            )

                                            if (created) {
                                                activeRoomCode = newCode
                                                activeRoomPassword = newPassword
                                                message = ""
                                                onRoomEntered(newCode)
                                            } else {
                                                message =
                                                    "Could not create room. Try again."
                                            }

                                        } catch (e: Exception) {
                                            message =
                                                "Connection failed: ${e.message}"
                                        } finally {
                                            loading = false
                                        }
                                    }
                                },
                                enabled = !loading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(
                                    "＋  CREATE NEW ROOM",
                                    color = Cyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (message.isNotEmpty()) {
                        Spacer(Modifier.height(15.dp))

                        Text(
                            message,
                            color = Cyan,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(30.dp))

                    Text(
                        "NO ACCOUNT • NO SIGN UP • JUST YOUR FRIENDS",
                        color = Muted,
                        fontSize = 9.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun AppLogo() {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(48.dp)
                .background(
                    Brush.linearGradient(
                        listOf(Purple, Cyan)
                    ),
                    RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "S",
                color = Color.White,
                fontSize = 29.sp,
                fontWeight = FontWeight.Black
            )
        }

        Spacer(Modifier.width(12.dp))

        Column {
            Text(
                "STEP CHAT",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Text(
                "YOUR PRIVATE CHAT SPACE",
                color = Muted,
                fontSize = 9.sp
            )
        }
    }
}

@Composable
private fun RoomScreen(
    roomCode: String,
    roomPassword: String,
    players: List<RoomPlayer>,
    connectionStatus: String,
    onLeave: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(22.dp)
    ) {
        AppLogo()

        Spacer(Modifier.height(35.dp))

        Text(
            "YOUR ROOM",
            color = Cyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(8.dp))

        Text(
            "Squad is gathering.",
            color = Color.White,
            fontSize = 29.sp,
            fontWeight = FontWeight.ExtraBold
        )

        Spacer(Modifier.height(20.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = Panel
            )
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    "ROOM CODE",
                    color = Muted,
                    fontSize = 10.sp
                )

                Text(
                    roomCode,
                    color = Cyan,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    "ROOM PASSWORD",
                    color = Muted,
                    fontSize = 10.sp
                )

                Text(
                    roomPassword,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    "Share the code and password with your friends.",
                    color = Muted,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(Modifier.height(25.dp))

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "PLAYERS",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                "${players.size} / 8",
                color = Cyan,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(14.dp))

        if (players.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = Panel
                ),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(25.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(
                        color = Cyan,
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp
                    )

                    Spacer(Modifier.height(14.dp))

                    Text(
                        "Waiting for players...",
                        color = Muted,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            players.forEachIndexed { index, player ->
                PlayerCard(
                    number = index + 1,
                    isHost = index == 0
                )

                Spacer(Modifier.height(10.dp))
            }
        }

        Spacer(Modifier.height(20.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .background(
                        if (connectionStatus.startsWith("Room connected")) {
                            Green
                        } else {
                            Cyan
                        },
                        CircleShape
                    )
            )

            Spacer(Modifier.width(9.dp))

            Text(
                connectionStatus,
                color = Muted,
                fontSize = 11.sp
            )
        }

        Spacer(Modifier.height(30.dp))

Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFF172331)
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                "TEXT CHAT • FLOATING BUBBLE",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(17.dp),
                color = Cyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(20.dp))

        OutlinedButton(
            onClick = onLeave,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(
                "LEAVE ROOM",
                color = Color(0xFFFCA5A5),
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun PlayerCard(
    number: Int,
    isHost: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Panel
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(43.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(Purple, Cyan)
                        ),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    number.toString(),
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                )
            }

            Spacer(Modifier.width(13.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    "PLAYER $number",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )

                Text(
                    if (isHost) "ROOM CREATOR" else "IN THE ROOM",
                    color = Muted,
                    fontSize = 9.sp
                )
            }

            Text(
                "ONLINE",
                color = Green,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
