
package com.stepchat.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Color(0xFF080B14)
private val Panel = Color(0xFF111827)
private val Purple = Color(0xFF8B5CF6)
private val Cyan = Color(0xFF22D3EE)
private val Muted = Color(0xFF929AAF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            StepChatApp()
        }
    }
}

@Composable
fun StepChatApp() {
    var roomCode by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    MaterialTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Background)
        ) {
            Box(
                modifier = Modifier
                    .size(240.dp)
                    .offset(x = 190.dp, y = (-90).dp)
                    .background(
                        Brush.radialGradient(
                            listOf(Purple.copy(alpha = 0.22f), Color.Transparent)
                        ),
                        CircleShape
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 24.dp)
                    .padding(top = 34.dp, bottom = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(
                                Brush.linearGradient(listOf(Purple, Cyan)),
                                RoundedCornerShape(14.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("S", color = Color.White, fontSize = 25.sp,
                            fontWeight = FontWeight.Black)
                    }

                    Spacer(Modifier.width(11.dp))

                    Column {
                        Text("STEP CHAT", color = Color.White,
                            fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("YOUR PRIVATE VOICE SPACE",
                            color = Muted, fontSize = 9.sp, letterSpacing = 1.3.sp)
                    }

                    Spacer(Modifier.weight(1f))

                    Surface(
                        color = Color(0xFF142B2A),
                        shape = CircleShape
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(6.dp)
                                    .background(Color(0xFF34D399), CircleShape)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("READY", color = Color(0xFF6EE7B7),
                                fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(Modifier.height(55.dp))

                Text(
                    "TALK WITHOUT\nLIMITS.",
                    color = Color.White,
                    fontSize = 39.sp,
                    lineHeight = 43.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    letterSpacing = (-1.5).sp
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    "Your people. Your room. Your conversation.",
                    color = Muted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(30.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF292052), Color(0xFF102B3A), Panel)
                            ),
                            RoundedCornerShape(25.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(65.dp)
                                .background(
                                    Brush.linearGradient(listOf(Purple, Cyan)),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("〰", color = Color.White, fontSize = 34.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("VOICE CONNECTED",
                            color = Color.White, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Text("A space for your squad",
                            color = Color(0xFFB6BED0), fontSize = 11.sp)
                    }
                }

                Spacer(Modifier.height(30.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("JOIN YOUR SQUAD",
                        color = Color.White, fontSize = 14.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(Modifier.weight(1f))
                    Text("PRIVATE ROOM", color = Purple,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(Modifier.height(15.dp))

                OutlinedTextField(
                    value = roomCode,
                    onValueChange = { roomCode = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Room code", color = Muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(15.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Purple,
                        unfocusedBorderColor = Color(0xFF293247),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Cyan
                    )
                )

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Room password", color = Muted) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(15.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Purple,
                        unfocusedBorderColor = Color(0xFF293247),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Cyan
                    )
                )

                Spacer(Modifier.height(20.dp))

                Button(
                    onClick = { },
                    modifier = Modifier.fillMaxWidth().height(55.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Purple
                    )
                ) {
                    Text("＋   CREATE NEW ROOM",
                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp)
                }

                Spacer(Modifier.height(11.dp))

                OutlinedButton(
                    onClick = { },
                    modifier = Modifier.fillMaxWidth().height(55.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Cyan
                    ),
                    border = ButtonDefaults.outlinedButtonBorder.copy(
                        brush = Brush.linearGradient(listOf(Purple, Cyan))
                    )
                ) {
                    Text("JOIN ROOM",
                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp)
                }

                Spacer(Modifier.height(27.dp))

                Text(
                    "NO ACCOUNT  •  NO SIGN UP  •  JUST YOUR FRIENDS",
                    color = Color(0xFF68738A),
                    fontSize = 9.sp,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
