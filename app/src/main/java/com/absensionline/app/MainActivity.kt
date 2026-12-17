package com.absensionline.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AbsensiOnlineApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AbsensiOnlineApp() {
    var selectedTab by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf("") }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFF1769AA),
            secondary = androidx.compose.ui.graphics.Color(0xFF16A085)
        )
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("ABSENSI ONLINE", fontWeight = FontWeight.Bold)
                            Text("Versi 1.0", fontSize = 11.sp)
                        }
                    },
                    actions = {
                        IconButton(onClick = { message = "Notifikasi belum tersedia pada tahap 1." }) {
                            Icon(Icons.Default.Notifications, contentDescription = "Notifikasi")
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Home, contentDescription = null) },
                        label = { Text("Beranda") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.History, contentDescription = null) },
                        label = { Text("Riwayat") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Person, contentDescription = null) },
                        label = { Text("Profil") }
                    )
                }
            }
        ) { padding ->
            when (selectedTab) {
                0 -> HomeScreen(
                    modifier = Modifier.padding(padding),
                    onAction = { message = it }
                )
                1 -> SimpleInfoScreen(
                    modifier = Modifier.padding(padding),
                    title = "Riwayat Absensi",
                    detail = "Riwayat absensi akan ditampilkan setelah database online dihubungkan."
                )
                else -> SimpleInfoScreen(
                    modifier = Modifier.padding(padding),
                    title = "Profil Karyawan",
                    detail = "Informasi akun karyawan akan tersedia setelah fitur login dibuat."
                )
            }
            if (message.isNotBlank()) {
                AlertDialog(
                    onDismissRequest = { message = "" },
                    confirmButton = {
                        TextButton(onClick = { message = "" }) { Text("Tutup") }
                    },
                    title = { Text("Informasi") },
                    text = { Text(message) }
                )
            }
        }
    }
}

@Composable
fun HomeScreen(modifier: Modifier = Modifier, onAction: (String) -> Unit) {
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Selamat datang!", fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text("Sistem kehadiran karyawan", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text("STATUS HARI INI", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text("Belum melakukan absensi", fontSize = 18.sp)
                    Text("Waktu dan status akan tercatat setelah sistem absensi diaktifkan.")
                }
            }
        }
        item {
            Text("Menu Absensi", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { onAction("Fitur absen masuk akan diaktifkan pada tahap GPS + QR + selfie.") },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Login, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Absen Masuk")
                }
                OutlinedButton(
                    onClick = { onAction("Fitur absen pulang akan diaktifkan pada tahap GPS + QR + selfie.") },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Logout, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Absen Pulang")
                }
            }
        }
        item {
            Text("Informasi Sistem", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            InfoRow(Icons.Default.LocationOn, "Lokasi kantor", "Direncanakan 2–5 lokasi")
            InfoRow(Icons.Default.QrCodeScanner, "Verifikasi QR", "Belum diaktifkan")
            InfoRow(Icons.Default.CameraAlt, "Foto selfie", "Belum diaktifkan")
            InfoRow(Icons.Default.CloudDone, "Database online", "Belum dihubungkan")
        }
        item {
            Text(
                "Catatan: Ini adalah fondasi antarmuka. Tombol absensi belum menyimpan data ke server.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun InfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, value: String) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(value) },
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
    )
    HorizontalDivider()
}

@Composable
fun SimpleInfoScreen(modifier: Modifier = Modifier, title: String, detail: String) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(detail)
        }
    }
}
