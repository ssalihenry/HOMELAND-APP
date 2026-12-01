package com.homeland.app

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun DeviceManagerScreen(theme: ThemeConfig, onBack: () -> Unit) {
    val context = LocalContext.current
    val db = FirebaseFirestore.getInstance()
    val uid = FirebaseAuth.getInstance().currentUser?.uid
    val currentDeviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
    
    var devices by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }

    // Read the active devices from Firestore in real-time
    LaunchedEffect(uid) {
        if (uid != null) {
            db.collection("users").document(uid).addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
                    @Suppress("UNCHECKED_CAST")
                    devices = (doc.get("activeDevices") as? Map<String, Long>) ?: emptyMap()
                }
                isLoading = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(theme.background).padding(16.dp)) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 24.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, "Back", tint = Color.White)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Manage Devices", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }

        Text("If you reach your device limit, you can remove an old device below to free up a slot.", color = Color.Gray, fontSize = 14.sp, modifier = Modifier.padding(bottom = 16.dp))

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = theme.primary)
            }
        } else if (devices.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No devices found.", color = Color.Gray)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(devices.entries.toList()) { entry ->
                    val deviceId = entry.key
                    val lastSeenTime = entry.value
                    val isCurrentDevice = deviceId == currentDeviceId
                    
                    val dateString = SimpleDateFormat("MMM dd, yyyy - hh:mm a", Locale.getDefault()).format(Date(lastSeenTime))

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF15171E)),
                        shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isCurrentDevice) theme.primary else Color.White.copy(alpha = 0.1f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Devices, "Device", tint = if (isCurrentDevice) theme.primary else Color.Gray)
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isCurrentDevice) "This Device (Current)" else "Unknown Device",
                                    color = if (isCurrentDevice) theme.primary else Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                                Text("ID: ${deviceId.take(8)}...", color = Color.Gray, fontSize = 12.sp)
                                Text("Last active: $dateString", color = Color.DarkGray, fontSize = 11.sp)
                            }
                            
                            // Allow removing any device EXCEPT the current one
                            if (!isCurrentDevice) {
                                IconButton(onClick = {
                                    if (uid != null) {
                                        // Safely delete just this device ID from the map
                                        db.collection("users").document(uid)
                                            .update("activeDevices.$deviceId", FieldValue.delete())
                                            .addOnSuccessListener {
                                                android.widget.Toast.makeText(context, "Device removed!", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                    }
                                }) {
                                    Icon(Icons.Default.Delete, "Remove", tint = Color.Red)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
