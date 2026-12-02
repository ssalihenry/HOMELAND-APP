package com.homeland.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun JoinWatchPartyDialog(onDismiss: () -> Unit, onJoin: (Movie) -> Unit) {
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        title = { Text("Join Watch Party", color = Color.White) },
        text = {
            Column {
                Text("Enter the 6-digit code shown on the host's screen.", color = Color.Gray, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) { code = it; error = null } },
                    placeholder = { Text("123456", color = Color.Gray) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF3B82F6),
                        unfocusedBorderColor = Color.DarkGray
                    )
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, color = Color.Red, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (code.length == 6) {
                        isLoading = true
                        error = null
                        FirebaseFirestore.getInstance().collection("watch_parties").document(code).get()
                            .addOnSuccessListener { doc ->
                                isLoading = false
                                if (doc.exists()) {
                                    val hostUrl = doc.getString("movieUrl") ?: ""
                                    val hostTitle = doc.getString("movieTitle") ?: "Watch Party"
                                    val hostYocId = doc.getString("yocId") ?: ""
                                    val hostSub = doc.getString("subtitleUrl") ?: ""
                                    if (hostUrl.isNotBlank()) {
                                        onJoin(Movie(
                                            title = hostTitle,
                                            videoUrl = hostUrl,
                                            yocId = hostYocId,
                                            subtitleUrl = hostSub,
                                            partyCode = code,
                                            isHost = false
                                        ))
                                    } else {
                                        error = "Host hasn't started playing yet. Wait a moment and try again."
                                    }
                                } else {
                                    error = "No party found with code $code"
                                }
                            }
                            .addOnFailureListener {
                                isLoading = false
                                error = "Network error: ${it.message}"
                            }
                    }
                },
                enabled = !isLoading && code.length == 6,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6)),
                shape = RoundedCornerShape(50)
            ) {
                if (isLoading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                else Text("Join", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Color.Gray) } },
        containerColor = Color(0xFF15171E)
    )
}
