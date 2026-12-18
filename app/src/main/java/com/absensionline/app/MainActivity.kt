
package com.absensionline.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val SUPABASE_URL =
    "https://wgnseadxgtbctfmytypb.supabase.co"

private const val SUPABASE_KEY =
    "sb_publishable_1wprR3MoLQdKjYm0fE4U0Q_QC8z08gZ"

private val httpClient = HttpClient(Android)

private val supabase = createSupabaseClient(
    supabaseUrl = SUPABASE_URL,
    supabaseKey = SUPABASE_KEY
) {
    install(Auth)
    install(Postgrest)
}

@Serializable
data class ProfileData(
    val id: String,
    val full_name: String = "",
    val employee_code: String? = null,
    val role: String = "employee",
    val office_id: String? = null
)

@Serializable
data class OfficeData(
    val id: String,
    val name: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                AbsensiApp()
            }
        }
    }
}

@Composable
fun AbsensiApp() {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var profile by remember { mutableStateOf<ProfileData?>(null) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        if (profile == null) {
            LoginScreen(
                email = email,
                password = password,
                loading = loading,
                message = message,
                onEmailChange = { email = it },
                onPasswordChange = { password = it },
                onLogin = {
                    scope.launch {
                        loading = true
                        message = ""
                        try {
                            supabase.auth.signInWith(Email) {
                                this.email = email.trim()
                                this.password = password
                            }

                            val userId =
                                supabase.auth.currentUserOrNull()?.id

                            if (userId == null) {
                                message =
                                    "Login berhasil, tetapi data pengguna tidak ditemukan."
                            } else {
                                val result = supabase
                                    .from("profiles")
                                    .select {
                                        filter {
                                            eq("id", userId)
                                        }
                                    }
                                    .decodeList<ProfileData>()

                                profile = result.firstOrNull()

                                if (profile == null) {
                                    message =
                                        "Profil pengguna tidak ditemukan."
                                }
                            }
                        } catch (e: Exception) {
                            message = "Login gagal: ${e.message}"
                        }
                        loading = false
                    }
                }
            )
        } else {
            DashboardScreen(
                profile = profile!!,
                onLogout = {
                    scope.launch {
                        try {
                            supabase.auth.signOut()
                        } catch (_: Exception) {
                        }
                        profile = null
                        password = ""
                    }
                }
            )
        }
    }
}

@Composable
fun LoginScreen(
    email: String,
    password: String,
    loading: Boolean,
    message: String,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onLogin: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Default.Fingerprint,
            contentDescription = null,
            modifier = Modifier.size(70.dp),
            tint = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            "ABSENSI ONLINE",
            style = MaterialTheme.typography.headlineMedium
        )
        Text("Silakan masuk ke akun Anda")

        Spacer(modifier = Modifier.height(30.dp))

        OutlinedTextField(
            value = email,
            onValueChange = onEmailChange,
            label = { Text("Email") },
            leadingIcon = {
                Icon(Icons.Default.Email, contentDescription = null)
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = password,
            onValueChange = onPasswordChange,
            label = { Text("Password") },
            leadingIcon = {
                Icon(Icons.Default.Lock, contentDescription = null)
            },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = onLogin,
            enabled = !loading &&
                email.isNotBlank() &&
                password.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text("MASUK")
            }
        }

        if (message.isNotBlank()) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(message, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
fun DashboardScreen(
    profile: ProfileData,
    onLogout: () -> Unit
) {
    var selectedMenu by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Absensi Online",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    if (profile.role == "admin")
                        "Dashboard Admin"
                    else
                        "Dashboard Karyawan"
                )
            }

            IconButton(onClick = onLogout) {
                Icon(Icons.Default.Logout, contentDescription = "Keluar")
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor =
                    MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Selamat datang")
                Text(
                    profile.full_name,
                    style = MaterialTheme.typography.titleLarge
                )
                Text("Role: ${profile.role}")
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        if (selectedMenu.isEmpty()) {
            if (profile.role == "admin") {
                Text(
                    "MENU ADMIN",
                    style = MaterialTheme.typography.titleMedium
                )

                DashboardMenu("Data Karyawan", Icons.Default.People) {
                    selectedMenu = "Data Karyawan"
                }
                DashboardMenu("Tambah Karyawan", Icons.Default.PersonAdd) {
                    selectedMenu = "Tambah Karyawan"
                }
                DashboardMenu("Lokasi Kantor", Icons.Default.LocationOn) {
                    selectedMenu = "Lokasi Kantor"
                }
                DashboardMenu("Absensi Hari Ini", Icons.Default.Today) {
                    selectedMenu = "Absensi Hari Ini"
                }
                DashboardMenu("Riwayat Absensi", Icons.Default.History) {
                    selectedMenu = "Riwayat Absensi"
                }
                DashboardMenu("Pengaturan", Icons.Default.Settings) {
                    selectedMenu = "Pengaturan"
                }
            } else {
                Text(
                    "MENU KARYAWAN",
                    style = MaterialTheme.typography.titleMedium
                )

                DashboardMenu("Absen Masuk", Icons.Default.Login) {
                    selectedMenu = "Absen Masuk"
                }
                DashboardMenu("Absen Pulang", Icons.Default.Logout) {
                    selectedMenu = "Absen Pulang"
                }
                DashboardMenu("Riwayat Absensi Saya", Icons.Default.History) {
                    selectedMenu = "Riwayat Absensi Saya"
                }
                DashboardMenu("Profil Saya", Icons.Default.Person) {
                    selectedMenu = "Profil Saya"
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { selectedMenu = "" }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Kembali")
                }
                Text(
                    selectedMenu,
                    style = MaterialTheme.typography.titleLarge
                )
            }

            when (selectedMenu) {
                "Tambah Karyawan" -> AddEmployeeScreen()
                "Data Karyawan" -> EmployeeListScreen()
                else -> Text(
                    "Menu $selectedMenu akan dilanjutkan pada tahap berikutnya."
                )
            }
        }
    }
}

@Composable
fun DashboardMenu(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.weight(1f))
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEmployeeScreen() {
    val scope = rememberCoroutineScope()

    var fullName by remember { mutableStateOf("") }
    var employeeCode by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    var offices by remember {
        mutableStateOf<List<OfficeData>>(emptyList())
    }
    var selectedOffice by remember {
        mutableStateOf<OfficeData?>(null)
    }

    var expanded by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        try {
            offices = supabase
                .from("offices")
                .select {
                    filter {
                        eq("is_active", true)
                    }
                }
                .decodeList<OfficeData>()
        } catch (e: Exception) {
            message = "Gagal mengambil lokasi kantor: ${e.message}"
        }
    }

    Column {
        Text(
            "Tambah Karyawan Baru",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = fullName,
            onValueChange = { fullName = it },
            label = { Text("Nama lengkap") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = employeeCode,
            onValueChange = { employeeCode = it },
            label = { Text("Kode karyawan") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email karyawan") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password minimal 8 karakter") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = selectedOffice?.name ?: "Pilih lokasi kantor",
                onValueChange = {},
                readOnly = true,
                label = { Text("Lokasi kantor") },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded)
                },
                modifier = Modifier
                    .menuAnchor()
                    .fillMaxWidth()
            )

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                offices.forEach { office ->
                    DropdownMenuItem(
                        text = { Text(office.name) },
                        onClick = {
                            selectedOffice = office
                            expanded = false
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Button(
            onClick = {
                scope.launch {
                    loading = true
                    message = ""

                    try {
                        val accessToken =
                            supabase.auth.currentSessionOrNull()?.accessToken
                                ?: throw Exception(
                                    "Sesi login tidak ditemukan. Silakan login ulang."
                                )

                        val requestBody = buildJsonObject {
                            put("full_name", fullName.trim())
                            put("employee_code", employeeCode.trim())
                            put("email", email.trim())
                            put("password", password)
                            put("office_id", selectedOffice?.id ?: "")
                        }

                        val response = httpClient.post(
                            "$SUPABASE_URL/functions/v1/smart-responder"
                        ) {
                            header("Authorization", "Bearer $accessToken")
                            header("apikey", SUPABASE_KEY)
                            contentType(ContentType.Application.Json)
                            setBody(requestBody.toString())
                        }

                        val result = response.bodyAsText()

                        if (
                            response.status.value in 200..299 &&
                            result.contains("\"success\":true")
                        ) {
                            message = "Karyawan berhasil ditambahkan."
                            fullName = ""
                            employeeCode = ""
                            email = ""
                            password = ""
                            selectedOffice = null
                        } else {
                            message = "Gagal menambahkan karyawan: $result"
                        }
                    } catch (e: Exception) {
                        message = "Terjadi kesalahan: ${e.message}"
                    }

                    loading = false
                }
            },
            enabled = !loading &&
                fullName.isNotBlank() &&
                employeeCode.isNotBlank() &&
                email.isNotBlank() &&
                password.length >= 8,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Text("SIMPAN KARYAWAN")
            }
        }

        if (message.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(message)
        }
    }
}

@Composable
fun EmployeeListScreen() {
    var employees by remember {
        mutableStateOf<List<ProfileData>>(emptyList())
    }

    var loading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        try {
            employees = supabase
                .from("profiles")
                .select {
                    filter {
                        eq("role", "employee")
                    }
                }
                .decodeList<ProfileData>()

            loading = false
        } catch (e: Exception) {
            message = "Gagal mengambil data: ${e.message}"
            loading = false
        }
    }

    Column {
        Text(
            "Daftar Karyawan",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (loading) {
            CircularProgressIndicator()
        } else if (employees.isEmpty()) {
            Text("Belum ada data karyawan.")
        } else {
            employees.forEach { employee ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            employee.full_name,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "Kode: ${employee.employee_code ?: "-"}"
                        )
                        Text("Role: ${employee.role}")
                    }
                }
            }
        }

        if (message.isNotBlank()) {
            Text(message, color = MaterialTheme.colorScheme.error)
        }
    }
}
