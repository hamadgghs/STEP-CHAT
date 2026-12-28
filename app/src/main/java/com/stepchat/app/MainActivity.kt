
package com.stepchat.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.random.Random

private val Background = Color(0xFF080B14)
private val Panel = Color(0xFF111827)
private val Purple = Color(0xFF8B5CF6)
private val Cyan = Color(0xFF22D3EE)
private val Muted = Color(0xFF929AAF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StepChatApp() }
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

        connection.setRequestProperty(
            "apikey", BuildConfig.SUPABASE_KEY
        )
        connection.setRequestProperty(
            "Authorization", "Bearer ${BuildConfig.SUPABASE_KEY}"
        )
        connection.setRequestProperty(
            "Content-Type", "application/json"
        )
        connection.setRequestProperty(
            "Accept", "application/json"
        )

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

@Composable
fun StepChatApp() {
    var roomCode by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var createdCode by remember { mutableStateOf("") }
    var createdPassword by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    MaterialTheme {
        Box(
            Modifier.fillMaxSize().background(Background)
        ) {
            Column(
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(25.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(44.dp).background(
                            Brush.linearGradient(listOf(Purple, Cyan)),
                            RoundedCornerShape(14.dp)
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "S", color = Color.White,
                            fontSize = 25.sp,
                            fontWeight = FontWeight.Black
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    Column {
                        Text(
                            "STEP CHAT", color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "YOUR PRIVATE VOICE SPACE",
                            color = Muted, fontSize = 9.sp
                        )
                    }
                }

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
                    color = Muted, fontSize = 12.sp
                )

                Spacer(Modifier.height(35.dp))

                if (createdCode.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = Panel
                        ),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "YOUR ROOM IS READY",
                                color = Color(0xFF6EE7B7),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )

                            Spacer(Modifier.height(20.dp))

                            Text("ROOM CODE", color = Muted, fontSize = 11.sp)
                            Text(
                                createdCode, color = Cyan,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.ExtraBold
                            )

                            Spacer(Modifier.height(16.dp))

                            Text("ROOM PASSWORD", color = Muted, fontSize = 11.sp)
                            Text(
                                createdPassword, color = Color.White,
                                fontSize = 25.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(Modifier.height(18.dp))

                            Text(
                                "Share these details with your friends.",
                                color = Muted, fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )

                            Spacer(Modifier.height(20.dp))

                            Button(
                                onClick = {
                                    roomCode = createdCode
                                    password = createdPassword
                                    message = "Room details copied into the fields."
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Purple
                                )
                            ) {
                                Text("USE THESE DETAILS")
                            }

                            TextButton(
                                onClick = {
                                    createdCode = ""
                                    createdPassword = ""
                                    message = ""
                                }
                            ) {
                                Text("BACK", color = Cyan)
                            }
                        }
                    }
                } else {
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
                                        message = "Enter a 6-digit code and 4-digit password."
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

                                                message = if (joined) {
                                                    "Password correct! Room verified. Voice chat is not ready yet."
                                                } else {
                                                    "Room not found or password is incorrect."
                                                }
                                            } catch (e: Exception) {
                                                message = "Connection failed: ${e.message}"
                                            } finally {
                                                loading = false
                                            }
                                        }
                                    }
                                },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth().height(52.dp),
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
                                                createdCode = newCode
                                                createdPassword = newPassword
                                                message = ""
                                            } else {
                                                message = "Could not create room. Try again."
                                            }
                                        } catch (e: Exception) {
                                            message = "Connection failed: ${e.message}"
                                        } finally {
                                            loading = false
                                        }
                                    }
                                },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth().height(52.dp),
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
                    color = Muted, fontSize = 9.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
