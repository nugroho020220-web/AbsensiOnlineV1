
package com.absensionline.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email as EmailProvider
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.storage.Storage
import kotlinx.coroutines.launch
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val SUPABASE_URL =
    "https://wgnseadxgtbctfmytypb.supabase.co"

private const val SUPABASE_KEY =
    "sb_publishable_1wprR3MoLQdKjYm0fE4U0Q_QC8z08gZ"

object SupabaseConnection {
    val client = createSupabaseClient(
        supabaseUrl = SUPABASE_URL,
        supabaseKey = SUPABASE_KEY
    ) {
        install(Auth)
        install(Postgrest)
        install(Storage)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF1769AA),
                    secondary = Color(0xFF16A085)
                )
            ) {
                AbsensiOnlineApp()
            }
        }
    }
}

@Composable
fun AbsensiOnlineApp() {
    var loggedIn by remember { mutableStateOf(false) }
    var userName by remember { mutableStateOf("") }
    var userEmail by remember { mutableStateOf("") }
    var userRole by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    if (!loggedIn) {
        LoginScreen(
            isLoading = isLoading,
            errorMessage = errorMessage,
            onLogin = { email, password ->
                scope.launch {
                    isLoading = true
                    errorMessage = ""

                    try {
                        val client = SupabaseConnection.client

                        client.auth.signInWith(EmailProvider) {
                            this.email = email.trim()
                            this.password = password
                        }

                        val userId = client.auth.currentUserOrNull()?.id
                            ?: throw Exception("ID akun tidak ditemukan.")

                        val result = client
                            .from("profiles")
                            .select {
                                filter {
                                    eq("id", userId)
                                }
                            }

                        val profile = result.decodeList<ProfileData>()
                            .firstOrNull()
                            ?: throw Exception(
                                "Profil tidak ditemukan di tabel profiles."
                            )

                        if (profile.role.isBlank()) {
                            throw Exception("Role akun belum diatur.")
                        }

                        userName = profile.full_name
                        userRole = profile.role.lowercase()
                        userEmail = email.trim()
                        loggedIn = true

                    } catch (e: Exception) {
                        errorMessage = e.message
                            ?: "Login gagal. Periksa akun dan koneksi."

                        try {
                            SupabaseConnection.client.auth.signOut()
                        } catch (_: Exception) {
                        }
                    } finally {
                        isLoading = false
                    }
                }
            }
        )
    } else {
        when (userRole) {
            "admin" -> AdminDashboard(
                name = userName,
                email = userEmail,
                onLogout = {
                    scope.launch {
                        logoutUser {
                            loggedIn = false
                            userName = ""
                            userEmail = ""
                            userRole = ""
                        }
                    }
                }
            )

            "employee" -> EmployeeDashboard(
                name = userName,
                email = userEmail,
                onLogout = {
                    scope.launch {
                        logoutUser {
                            loggedIn = false
                            userName = ""
                            userEmail = ""
                            userRole = ""
                        }
                    }
                }
            )

            else -> UnknownRoleScreen(
                role = userRole,
                onLogout = {
                    scope.launch {
                        logoutUser {
                            loggedIn = false
                            userName = ""
                            userEmail = ""
                            userRole = ""
                        }
                    }
                }
            )
        }
    }
}

suspend fun logoutUser(onComplete: () -> Unit) {
    try {
        SupabaseConnection.client.auth.signOut()
    } finally {
        onComplete()
    }
}

@kotlinx.serialization.Serializable
data class ProfileData(
    val full_name: String = "",
    val role: String = ""
)

@Composable
fun LoginScreen(
    isLoading: Boolean,
    errorMessage: String,
    onLogin: (String, String) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "AbsensiOnlineZjero",
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text("Sistem Absensi Karyawan Online")

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                "LOGIN",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(20.dp))

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Email") },
                leadingIcon = {
                    Icon(Icons.Default.Email, contentDescription = null)
                },
                singleLine = true
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Password") },
                leadingIcon = {
                    Icon(Icons.Default.Lock, contentDescription = null)
                },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(20.dp))

            if (errorMessage.isNotBlank()) {
                Text(
                    errorMessage,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            Button(
                onClick = {
                    if (email.isNotBlank() && password.isNotBlank()) {
                        onLogin(email, password)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                enabled = !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("MASUK")
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                "Gunakan email dan password akun terdaftar.",
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun AdminDashboard(
    name: String,
    email: String,
    onLogout: () -> Unit
) {
    DashboardLayout(
        title = "Dashboard Admin",
        name = name,
        email = email,
        onLogout = onLogout
    ) {
        DashboardMenu("Data Karyawan")
        DashboardMenu("Tambah Karyawan")
        DashboardMenu("Lokasi Kantor")
        DashboardMenu("Absensi Hari Ini")
        DashboardMenu("Riwayat Absensi")
        DashboardMenu("Pengaturan")
    }
}

@Composable
fun EmployeeDashboard(
    name: String,
    email: String,
    onLogout: () -> Unit
) {
    DashboardLayout(
        title = "Dashboard Karyawan",
        name = name,
        email = email,
        onLogout = onLogout
    ) {
        DashboardMenu("Absen Masuk")
        DashboardMenu("Absen Pulang")
        DashboardMenu("Riwayat Absensi Saya")
        DashboardMenu("Profil Saya")
    }
}

@Composable
fun UnknownRoleScreen(
    role: String,
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Role akun belum dikenali.")
        Text("Role saat ini: $role")
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = onLogout) {
            Text("Keluar")
        }
    }
}

@Composable
fun DashboardLayout(
    title: String,
    name: String,
    email: String,
    onLogout: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Text(
            title,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            "Selamat datang, $name",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Text(email, fontSize = 13.sp)

        Spacer(modifier = Modifier.height(24.dp))

        content()

        Spacer(modifier = Modifier.height(24.dp))

        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Keluar")
        }
    }
}

@Composable
fun DashboardMenu(title: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 2.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
