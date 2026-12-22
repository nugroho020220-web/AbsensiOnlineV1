
package com.absensionline.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.LocalTime
import java.time.Instant
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val SUPABASE_URL =
    "https://wgnseadxgtbctfmytypb.supabase.co"

private const val SUPABASE_KEY =
    "sb_publishable_1wprR3MoLQdKjYm0fE4U0Q_QC8z08gZ"

private val httpClient = HttpClient(Android)

private val TIMOR_LESTE_ZONE = ZoneId.of("Asia/Dili")

private val TIMOR_LESTE_FORMATTER =
    DateTimeFormatter.ofPattern(
        "dd-MM-yyyy HH:mm:ss",
        Locale("id", "ID")
    )

private val DATE_FORMATTER =
    DateTimeFormatter.ofPattern("yyyy-MM-dd")

private fun formatTimorLesteTime(timestamp: String?): String {
    if (timestamp.isNullOrBlank()) return "Belum absen"

    return try {
        Instant.parse(timestamp)
            .atZone(TIMOR_LESTE_ZONE)
            .format(TIMOR_LESTE_FORMATTER)
    } catch (e: Exception) {
        timestamp
    }
}

private fun getLocalTime(timestamp: String?): LocalTime? {
    if (timestamp.isNullOrBlank()) return null

    return try {
        Instant.parse(timestamp)
            .atZone(TIMOR_LESTE_ZONE)
            .toLocalTime()
    } catch (e: Exception) {
        null
    }
}

private fun shiftName(type: String?): String {
    return when (type) {
        "shift_1" -> "Shift 1"
        "shift_2" -> "Shift 2"
        else -> "Belum ditentukan"
    }
}

private fun shiftStart(type: String): LocalTime {
    return if (type == "shift_2") {
        LocalTime.of(16, 0)
    } else {
        LocalTime.of(8, 0)
    }
}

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
    val name: String,
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val radius_meters: Int = 300,
    val is_active: Boolean? = true
)

@Serializable
data class OfficeInsert(
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val radius_meters: Int,
    val is_active: Boolean = true
)

@Serializable
data class AttendanceData(
    val id: String,
    val employee_id: String,
    val office_id: String,
    val work_date: String,
    val check_in: String? = null,
    val check_out: String? = null,
    val check_in_lat: Double? = null,
    val check_in_lng: Double? = null,
    val check_out_lat: Double? = null,
    val check_out_lng: Double? = null,
    val check_in_method: String? = null,
    val check_out_method: String? = null,
    val qr_verified: Boolean? = false,
    val selfie_path: String? = null
)

@Serializable
data class AttendanceInsert(
    val employee_id: String,
    val office_id: String,
    val work_date: String,
    val check_in: String,
    val check_in_lat: Double,
    val check_in_lng: Double,
    val check_in_method: String = "gps"
)

@Serializable
data class AttendanceCheckoutUpdate(
    val check_out: String,
    val check_out_lat: Double,
    val check_out_lng: Double,
    val check_out_method: String = "gps"
)

@Serializable
data class ShiftScheduleData(
    val id: String,
    val employee_id: String,
    val work_date: String,
    val shift_type: String
)

@Serializable
data class ShiftScheduleInsert(
    val employee_id: String,
    val work_date: String,
    val shift_type: String
)

@Serializable
data class ShiftScheduleUpdate(
    val shift_type: String,
    val updated_at: String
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
                                message = "Data pengguna tidak ditemukan."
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
                                    message = "Profil pengguna tidak ditemukan."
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
            Text(
                message,
                color = MaterialTheme.colorScheme.error
            )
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

        Card(modifier = Modifier.fillMaxWidth()) {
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

                DashboardMenu("Jadwal Shift", Icons.Default.Schedule) {
                    selectedMenu = "Jadwal Shift"
                }

                DashboardMenu("Laporan Absensi", Icons.Default.Assessment) {
                    selectedMenu = "Laporan Absensi"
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
                    Icon(
                        Icons.Default.ArrowBack,
                        contentDescription = "Kembali"
                    )
                }

                Text(
                    selectedMenu,
                    style = MaterialTheme.typography.titleLarge
                )
            }

            when (selectedMenu) {
                "Tambah Karyawan" -> AddEmployeeScreen()
                "Data Karyawan" -> EmployeeListScreen()
                "Lokasi Kantor" -> OfficeLocationScreen()
                "Jadwal Shift" -> ShiftScheduleScreen()
                "Laporan Absensi" -> AttendanceReportScreen()
                "Absensi Hari Ini" -> AttendanceReportScreen(
                    initialDate = LocalDate.now(TIMOR_LESTE_ZONE).toString()
                )
                "Riwayat Absensi" -> AttendanceReportScreen()

                "Absen Masuk" -> AttendanceScreen(
                    profile = profile,
                    isCheckIn = true
                )

                "Absen Pulang" -> AttendanceScreen(
                    profile = profile,
                    isCheckIn = false
                )

                "Riwayat Absensi Saya" -> EmployeeAttendanceHistory(
                    profile = profile
                )

                "Profil Saya" -> EmployeeProfileScreen(profile)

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

suspend fun getCurrentLocation(context: Context): Location =
    suspendCancellableCoroutine { continuation ->

        val manager =
            context.getSystemService(Context.LOCATION_SERVICE)
                as LocationManager

        try {
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER
            )

            val lastLocation = providers
                .filter { manager.isProviderEnabled(it) }
                .mapNotNull {
                    try {
                        manager.getLastKnownLocation(it)
                    } catch (_: Exception) {
                        null
                    }
                }
                .maxByOrNull { it.time }

            if (
                lastLocation != null &&
                System.currentTimeMillis() - lastLocation.time < 120000
            ) {
                continuation.resume(lastLocation)
                return@suspendCancellableCoroutine
            }

            val provider = providers.firstOrNull {
                manager.isProviderEnabled(it)
            } ?: throw Exception("GPS atau jaringan lokasi tidak aktif.")

            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (continuation.isActive) {
                        continuation.resume(location)
                    }

                    try {
                        manager.removeUpdates(this)
                    } catch (_: Exception) {
                    }
                }
            }

            continuation.invokeOnCancellation {
                try {
                    manager.removeUpdates(listener)
                } catch (_: Exception) {
                }
            }

            manager.requestSingleUpdate(
                provider,
                listener,
                Looper.getMainLooper()
            )
        } catch (e: Exception) {
            if (continuation.isActive) {
                continuation.resumeWithException(e)
            }
        }
    }

@Composable
fun AttendanceScreen(
    profile: ProfileData,
    isCheckIn: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var distanceText by remember { mutableStateOf("") }

    suspend fun processAttendance() {
        loading = true
        message = ""
        distanceText = ""

        try {
            val employeeId =
                supabase.auth.currentUserOrNull()?.id
                    ?: throw Exception("Sesi login tidak ditemukan.")

            val officeId = profile.office_id
                ?: throw Exception("Akun belum memiliki lokasi kantor.")

            val today = LocalDate.now(TIMOR_LESTE_ZONE)
            val todayText = today.toString()
            val yesterdayText = today.minusDays(1).toString()

            var attendanceDate = todayText
            var currentAttendance: AttendanceData? = null
            var assignedShift: ShiftScheduleData? = null

            if (isCheckIn) {
                val schedules = supabase
                    .from("shift_schedules")
                    .select {
                        filter {
                            eq("employee_id", employeeId)
                            eq("work_date", todayText)
                        }
                    }
                    .decodeList<ShiftScheduleData>()

                assignedShift = schedules.firstOrNull()
                    ?: throw Exception(
                        "Admin belum menentukan jadwal shift untuk hari ini."
                    )

                val existing = supabase
                    .from("attendance")
                    .select {
                        filter {
                            eq("employee_id", employeeId)
                            eq("work_date", todayText)
                        }
                    }
                    .decodeList<AttendanceData>()

                currentAttendance = existing.firstOrNull()

                if (currentAttendance?.check_in != null) {
                    throw Exception("Anda sudah melakukan Absen Masuk hari ini.")
                }
            } else {
                val todayRecords = supabase
                    .from("attendance")
                    .select {
                        filter {
                            eq("employee_id", employeeId)
                            eq("work_date", todayText)
                        }
                    }
                    .decodeList<AttendanceData>()

                currentAttendance = todayRecords.firstOrNull()

                if (currentAttendance?.check_out != null) {
                    throw Exception("Anda sudah melakukan Absen Pulang hari ini.")
                }

                if (currentAttendance == null) {
                    val yesterdayRecords = supabase
                        .from("attendance")
                        .select {
                            filter {
                                eq("employee_id", employeeId)
                                eq("work_date", yesterdayText)
                            }
                        }
                        .decodeList<AttendanceData>()

                    val yesterdayAttendance = yesterdayRecords.firstOrNull()

                    if (
                        yesterdayAttendance?.check_in != null &&
                        yesterdayAttendance.check_out == null
                    ) {
                        val yesterdaySchedules = supabase
                            .from("shift_schedules")
                            .select {
                                filter {
                                    eq("employee_id", employeeId)
                                    eq("work_date", yesterdayText)
                                }
                            }
                            .decodeList<ShiftScheduleData>()

                        val yesterdayShift = yesterdaySchedules.firstOrNull()

                        if (yesterdayShift?.shift_type == "shift_2") {
                            currentAttendance = yesterdayAttendance
                            attendanceDate = yesterdayText
                            assignedShift = yesterdayShift
                        }
                    }
                }

                if (currentAttendance == null) {
                    throw Exception("Data Absen Masuk tidak ditemukan.")
                }

                if (currentAttendance?.check_out != null) {
                    throw Exception("Anda sudah melakukan Absen Pulang.")
                }
            }

            val offices = supabase
                .from("offices")
                .select {
                    filter {
                        eq("id", officeId)
                        eq("is_active", true)
                    }
                }
                .decodeList<OfficeData>()

            val office = offices.firstOrNull()
                ?: throw Exception("Lokasi kantor tidak ditemukan atau tidak aktif.")

            val officeLat = office.latitude
                ?: throw Exception("Latitude kantor belum diatur.")

            val officeLng = office.longitude
                ?: throw Exception("Longitude kantor belum diatur.")

            val location = getCurrentLocation(context)
            val results = FloatArray(1)

            Location.distanceBetween(
                location.latitude,
                location.longitude,
                officeLat,
                officeLng,
                results
            )

            val distance = results[0]
            val radius = office.radius_meters

            distanceText =
                "Jarak dari kantor: ${distance.toInt()} meter"

            if (distance > radius) {
                throw Exception(
                    "Anda berada di luar radius kantor. " +
                        "Jarak maksimal $radius meter."
                )
            }

            val timestamp = Instant.now().toString()

            if (isCheckIn) {
                supabase
                    .from("attendance")
                    .insert(
                        AttendanceInsert(
                            employee_id = employeeId,
                            office_id = office.id,
                            work_date = todayText,
                            check_in = timestamp,
                            check_in_lat = location.latitude,
                            check_in_lng = location.longitude
                        )
                    )

                message =
                    "ABSEN MASUK BERHASIL! ${shiftName(assignedShift?.shift_type)}"
            } else {
                val attendance = currentAttendance
                    ?: throw Exception("Data absensi tidak ditemukan.")

                supabase
                    .from("attendance")
                    .update(
                        AttendanceCheckoutUpdate(
                            check_out = timestamp,
                            check_out_lat = location.latitude,
                            check_out_lng = location.longitude
                        )
                    ) {
                        filter {
                            eq("id", attendance.id)
                        }
                    }

                message = "ABSEN PULANG BERHASIL!"
            }
        } catch (e: Exception) {
            message = "Absensi gagal: ${e.message}"
        }

        loading = false
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->

            val granted =
                permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

            if (granted) {
                scope.launch {
                    processAttendance()
                }
            } else {
                message = "Izin GPS diperlukan untuk melakukan absensi."
            }
        }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            if (isCheckIn) "ABSEN MASUK" else "ABSEN PULANG",
            style = MaterialTheme.typography.headlineSmall
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text("Nama: ${profile.full_name}")
        Text("Kode karyawan: ${profile.employee_code ?: "-"}")
        Text("Tanggal: ${LocalDate.now(TIMOR_LESTE_ZONE)}")

        Spacer(modifier = Modifier.height(12.dp))

        Text("Lokasi kantor mengikuti lokasi yang terhubung dengan akun Anda.")

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                val fineGranted =
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED

                val coarseGranted =
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED

                if (fineGranted || coarseGranted) {
                    scope.launch {
                        processAttendance()
                    }
                } else {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            },
            enabled = !loading,
            modifier = Modifier
                .fillMaxWidth()
                .height(55.dp)
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Icon(
                    Icons.Default.LocationOn,
                    contentDescription = null
                )

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    if (isCheckIn)
                        "AMBIL GPS & ABSEN MASUK"
                    else
                        "AMBIL GPS & ABSEN PULANG"
                )
            }
        }

        if (distanceText.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(distanceText)
        }

        if (message.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                message,
                color = if (message.contains("BERHASIL"))
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun EmployeeAttendanceHistory(profile: ProfileData) {
    var records by remember {
        mutableStateOf<List<AttendanceData>>(emptyList())
    }

    var loading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf("") }

    LaunchedEffect(profile.id) {
        try {
            records = supabase
                .from("attendance")
                .select {
                    filter {
                        eq("employee_id", profile.id)
                    }
                }
                .decodeList<AttendanceData>()
                .sortedByDescending { it.work_date }

        } catch (e: Exception) {
            message = "Gagal mengambil riwayat: ${e.message}"
        }

        loading = false
    }

    Column {
        Text(
            "Riwayat Absensi Saya",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (loading) {
            CircularProgressIndicator()
        } else if (records.isEmpty()) {
            Text("Belum ada riwayat absensi.")
        } else {
            records.forEach { record ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            record.work_date,
                            style = MaterialTheme.typography.titleMedium
                        )

                        Text(
                            "Masuk: ${formatTimorLesteTime(record.check_in)}"
                        )

                        Text(
                            "Pulang: ${formatTimorLesteTime(record.check_out)}"
                        )
                    }
                }
            }
        }

        if (message.isNotBlank()) {
            Text(message, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
fun EmployeeProfileScreen(profile: ProfileData) {
    Column {
        Text(
            "Profil Saya",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text("Nama: ${profile.full_name}")
        Text("Email ID: ${profile.id}")
        Text("Kode karyawan: ${profile.employee_code ?: "-"}")
        Text("Role: ${profile.role}")
        Text("ID kantor: ${profile.office_id ?: "-"}")
    }
}

@Composable
fun OfficeLocationScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var officeName by remember { mutableStateOf("") }
    var officeAddress by remember {
        mutableStateOf("Dili, Timor-Leste")
    }

    var latitude by remember {
        mutableStateOf<Double?>(-8.5758468)
    }

    var longitude by remember {
        mutableStateOf<Double?>(125.5809111)
    }

    var radius by remember { mutableStateOf("300") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    fun getGpsLocation() {
        try {
            val manager =
                context.getSystemService(Context.LOCATION_SERVICE)
                    as LocationManager

            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    latitude = location.latitude
                    longitude = location.longitude
                    message = "Lokasi GPS berhasil didapatkan."

                    try {
                        manager.removeUpdates(this)
                    } catch (_: Exception) {
                    }
                }
            }

            val last = manager.getLastKnownLocation(
                LocationManager.GPS_PROVIDER
            )

            if (last != null) {
                latitude = last.latitude
                longitude = last.longitude
                message = "Lokasi GPS berhasil didapatkan."
            } else {
                manager.requestSingleUpdate(
                    LocationManager.GPS_PROVIDER,
                    listener,
                    Looper.getMainLooper()
                )

                message = "Sedang mencari lokasi GPS."
            }
        } catch (e: Exception) {
            message = "Gagal mengambil GPS: ${e.message}"
        }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->

            if (
                permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            ) {
                getGpsLocation()
            } else {
                message = "Izin lokasi diperlukan."
            }
        }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            "Tambah Lokasi Kantor",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = officeName,
            onValueChange = { officeName = it },
            label = { Text("Nama kantor") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = officeAddress,
            onValueChange = { officeAddress = it },
            label = { Text("Alamat kantor") },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                val fine =
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED

                val coarse =
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED

                if (fine || coarse) {
                    getGpsLocation()
                } else {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("AMBIL GPS DARI HP")
        }

        Text("Latitude: ${latitude ?: "-"}")
        Text("Longitude: ${longitude ?: "-"}")

        OutlinedTextField(
            value = radius,
            onValueChange = { radius = it },
            label = { Text("Radius absensi (meter)") },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                scope.launch {
                    loading = true
                    message = ""

                    try {
                        val lat = latitude
                            ?: throw Exception("Latitude belum tersedia.")

                        val lon = longitude
                            ?: throw Exception("Longitude belum tersedia.")

                        val radiusValue = radius.toIntOrNull()
                            ?: throw Exception("Radius harus berupa angka.")

                        if (officeName.isBlank()) {
                            throw Exception("Nama kantor wajib diisi.")
                        }

                        if (officeAddress.isBlank()) {
                            throw Exception("Alamat kantor wajib diisi.")
                        }

                        if (radiusValue <= 0) {
                            throw Exception("Radius harus lebih dari 0.")
                        }

                        supabase
                            .from("offices")
                            .insert(
                                OfficeInsert(
                                    name = officeName.trim(),
                                    address = officeAddress.trim(),
                                    latitude = lat,
                                    longitude = lon,
                                    radius_meters = radiusValue
                                )
                            )

                        message = "Lokasi kantor berhasil disimpan."

                        officeName = ""
                        officeAddress = "Dili, Timor-Leste"
                        latitude = -8.5758468
                        longitude = 125.5809111
                        radius = "300"

                    } catch (e: Exception) {
                        message =
                            "Gagal menyimpan lokasi kantor: ${e.message}"
                    }

                    loading = false
                }
            },
            enabled = !loading,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Text("SIMPAN LOKASI KANTOR")
            }
        }

        if (message.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(message)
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
                        val office = selectedOffice
                            ?: throw Exception("Pilih lokasi kantor.")

                        val token =
                            supabase.auth.currentSessionOrNull()?.accessToken
                                ?: throw Exception("Silakan login ulang.")

                        val body = buildJsonObject {
                            put("full_name", fullName.trim())
                            put("employee_code", employeeCode.trim())
                            put("email", email.trim())
                            put("password", password)
                            put("office_id", office.id)
                        }

                        val response = httpClient.post(
                            "$SUPABASE_URL/functions/v1/smart-responder"
                        ) {
                            header("Authorization", "Bearer $token")
                            header("apikey", SUPABASE_KEY)
                            contentType(ContentType.Application.Json)
                            setBody(body.toString())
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
                password.length >= 8 &&
                selectedOffice != null,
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

        } catch (e: Exception) {
            message = "Gagal mengambil data: ${e.message}"
        }

        loading = false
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

                        Text("Kode: ${employee.employee_code ?: "-"}")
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShiftScheduleScreen() {
    val scope = rememberCoroutineScope()

    var employees by remember {
        mutableStateOf<List<ProfileData>>(emptyList())
    }

    var selectedEmployee by remember {
        mutableStateOf<ProfileData?>(null)
    }

    var employeeExpanded by remember { mutableStateOf(false) }
    var shiftExpanded by remember { mutableStateOf(false) }

    var startDate by remember {
        mutableStateOf(LocalDate.now(TIMOR_LESTE_ZONE).toString())
    }

    var endDate by remember {
        mutableStateOf(LocalDate.now(TIMOR_LESTE_ZONE).toString())
    }

    var selectedShift by remember { mutableStateOf("shift_1") }
    var loading by remember { mutableStateOf(false) }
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
                .sortedBy { it.full_name }
        } catch (e: Exception) {
            message = "Gagal mengambil karyawan: ${e.message}"
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            "Pengaturan Jadwal Shift",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text("Pilih karyawan dan tanggal jadwal.")

        Spacer(modifier = Modifier.height(12.dp))

        ExposedDropdownMenuBox(
            expanded = employeeExpanded,
            onExpandedChange = {
                employeeExpanded = !employeeExpanded
            }
        ) {
            OutlinedTextField(
                value = selectedEmployee?.full_name ?: "Pilih karyawan",
                onValueChange = {},
                readOnly = true,
                label = { Text("Karyawan") },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(employeeExpanded)
                },
                modifier = Modifier
                    .menuAnchor()
                    .fillMaxWidth()
            )

            ExposedDropdownMenu(
                expanded = employeeExpanded,
                onDismissRequest = { employeeExpanded = false }
            ) {
                employees.forEach { employee ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                "${employee.full_name} (${employee.employee_code ?: "-"})"
                            )
                        },
                        onClick = {
                            selectedEmployee = employee
                            employeeExpanded = false
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = startDate,
            onValueChange = { startDate = it },
            label = { Text("Tanggal mulai (YYYY-MM-DD)") },
            supportingText = { Text("Contoh: 2026-12-23") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        OutlinedTextField(
            value = endDate,
            onValueChange = { endDate = it },
            label = { Text("Tanggal akhir (YYYY-MM-DD)") },
            supportingText = {
                Text("Isi tanggal yang sama jika hanya satu hari.")
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(10.dp))

        ExposedDropdownMenuBox(
            expanded = shiftExpanded,
            onExpandedChange = {
                shiftExpanded = !shiftExpanded
            }
        ) {
            OutlinedTextField(
                value = if (selectedShift == "shift_1")
                    "Shift 1 (08:00 - 17:00)"
                else
                    "Shift 2 (16:00 - 24:00)",
                onValueChange = {},
                readOnly = true,
                label = { Text("Pilih shift") },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(shiftExpanded)
                },
                modifier = Modifier
                    .menuAnchor()
                    .fillMaxWidth()
            )

            ExposedDropdownMenu(
                expanded = shiftExpanded,
                onDismissRequest = { shiftExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Shift 1 (08:00 - 17:00)") },
                    onClick = {
                        selectedShift = "shift_1"
                        shiftExpanded = false
                    }
                )

                DropdownMenuItem(
                    text = { Text("Shift 2 (16:00 - 24:00)") },
                    onClick = {
                        selectedShift = "shift_2"
                        shiftExpanded = false
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Ketentuan Shift 1")
                Text("Masuk: 08:00")
                Text("Istirahat: 12:00 - 13:00")
                Text("Pulang: 17:00")

                Spacer(modifier = Modifier.height(10.dp))

                Text("Ketentuan Shift 2")
                Text("Masuk: 16:00")
                Text("Istirahat: 20:00 - 21:00")
                Text("Pulang: 24:00 (hari berikutnya)")
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Button(
            onClick = {
                scope.launch {
                    loading = true
                    message = ""

                    try {
                        val employee = selectedEmployee
                            ?: throw Exception("Pilih karyawan terlebih dahulu.")

                        val firstDate = try {
                            LocalDate.parse(startDate.trim())
                        } catch (_: Exception) {
                            throw Exception("Tanggal mulai harus YYYY-MM-DD.")
                        }

                        val lastDate = try {
                            LocalDate.parse(endDate.trim())
                        } catch (_: Exception) {
                            throw Exception("Tanggal akhir harus YYYY-MM-DD.")
                        }

                        if (lastDate.isBefore(firstDate)) {
                            throw Exception(
                                "Tanggal akhir tidak boleh sebelum tanggal mulai."
                            )
                        }

                        val totalDays =
                            Duration.between(
                                firstDate.atStartOfDay(),
                                lastDate.plusDays(1).atStartOfDay()
                            ).toDays()

                        if (totalDays > 31) {
                            throw Exception(
                                "Maksimal pengaturan sekaligus 31 hari."
                            )
                        }

                        var savedCount = 0

                        var date = firstDate

                        while (!date.isAfter(lastDate)) {
                            val dateText = date.toString()

                            val existing = supabase
                                .from("shift_schedules")
                                .select {
                                    filter {
                                        eq("employee_id", employee.id)
                                        eq("work_date", dateText)
                                    }
                                }
                                .decodeList<ShiftScheduleData>()

                            if (existing.isNotEmpty()) {
                                supabase
                                    .from("shift_schedules")
                                    .update(
                                        ShiftScheduleUpdate(
                                            shift_type = selectedShift,
                                            updated_at = Instant.now().toString()
                                        )
                                    ) {
                                        filter {
                                            eq("id", existing.first().id)
                                        }
                                    }
                            } else {
                                supabase
                                    .from("shift_schedules")
                                    .insert(
                                        ShiftScheduleInsert(
                                            employee_id = employee.id,
                                            work_date = dateText,
                                            shift_type = selectedShift
                                        )
                                    )
                            }

                            savedCount++
                            date = date.plusDays(1)
                        }

                        message =
                            "Berhasil menyimpan $savedCount jadwal untuk ${employee.full_name}."

                    } catch (e: Exception) {
                        message = "Gagal menyimpan jadwal: ${e.message}"
                    }

                    loading = false
                }
            },
            enabled = !loading && selectedEmployee != null,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Text("SIMPAN JADWAL SHIFT")
            }
        }

        if (message.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                message,
                color = if (message.startsWith("Berhasil"))
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun AttendanceReportScreen(
    initialDate: String = LocalDate.now(TIMOR_LESTE_ZONE).toString()
) {
    var selectedDate by remember { mutableStateOf(initialDate) }
    var employees by remember {
        mutableStateOf<List<ProfileData>>(emptyList())
    }

    var attendanceRecords by remember {
        mutableStateOf<List<AttendanceData>>(emptyList())
    }

    var schedules by remember {
        mutableStateOf<List<ShiftScheduleData>>(emptyList())
    }

    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }

    suspend fun loadReport() {
        loading = true
        message = ""
        loaded = false

        try {
            LocalDate.parse(selectedDate.trim())

            employees = supabase
                .from("profiles")
                .select {
                    filter {
                        eq("role", "employee")
                    }
                }
                .decodeList<ProfileData>()
                .sortedBy { it.full_name }

            attendanceRecords = supabase
                .from("attendance")
                .select {
                    filter {
                        eq("work_date", selectedDate.trim())
                    }
                }
                .decodeList<AttendanceData>()

            schedules = supabase
                .from("shift_schedules")
                .select {
                    filter {
                        eq("work_date", selectedDate.trim())
                    }
                }
                .decodeList<ShiftScheduleData>()

            loaded = true
        } catch (e: Exception) {
            message = "Gagal mengambil laporan: ${e.message}"
        }

        loading = false
    }

    LaunchedEffect(Unit) {
        loadReport()
    }

    val attendanceMap = attendanceRecords.associateBy { it.employee_id }
    val scheduleMap = schedules.associateBy { it.employee_id }

    val presentCount = employees.count {
        attendanceMap[it.id]?.check_in != null
    }

    val absentCount = employees.size - presentCount

    val lateCount = employees.count { employee ->
        val schedule = scheduleMap[employee.id]
        val attendance = attendanceMap[employee.id]
        val checkInTime = getLocalTime(attendance?.check_in)

        schedule != null &&
            checkInTime != null &&
            checkInTime.isAfter(shiftStart(schedule.shift_type))
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            "Laporan Absensi Karyawan",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = selectedDate,
            onValueChange = { selectedDate = it },
            label = { Text("Tanggal laporan (YYYY-MM-DD)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = { kotlinx.coroutines.MainScope().launch { loadReport() } },
            enabled = !loading,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(Icons.Default.Search, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("TAMPILKAN LAPORAN")
            }
        }

        if (message.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(message, color = MaterialTheme.colorScheme.error)
        }

        if (loaded) {
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                "Tanggal: $selectedDate",
                style = MaterialTheme.typography.titleMedium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReportSummaryCard(
                    title = "Karyawan",
                    value = employees.size.toString(),
                    modifier = Modifier.weight(1f)
                )

                ReportSummaryCard(
                    title = "Hadir",
                    value = presentCount.toString(),
                    modifier = Modifier.weight(1f)
                )

                ReportSummaryCard(
                    title = "Belum",
                    value = absentCount.toString(),
                    modifier = Modifier.weight(1f)
                )
            }

            ReportSummaryCard(
                title = "Terlambat",
                value = lateCount.toString(),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (employees.isEmpty()) {
                Text("Belum ada data karyawan.")
            } else {
                employees.forEach { employee ->
                    val attendance = attendanceMap[employee.id]
                    val schedule = scheduleMap[employee.id]
                    val checkInTime = getLocalTime(attendance?.check_in)

                    val status = when {
                        schedule == null -> "Jadwal belum dibuat"
                        attendance?.check_in == null -> "Belum absen"
                        checkInTime != null &&
                            checkInTime.isAfter(shiftStart(schedule.shift_type)) ->
                            "Terlambat"
                        else -> "Tepat waktu"
                    }

                    val lateMinutes = if (
                        schedule != null &&
                        checkInTime != null &&
                        checkInTime.isAfter(shiftStart(schedule.shift_type))
                    ) {
                        Duration.between(
                            shiftStart(schedule.shift_type),
                            checkInTime
                        ).toMinutes()
                    } else {
                        0L
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                employee.full_name,
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text("Kode: ${employee.employee_code ?: "-"}")

                            Text("Shift: ${shiftName(schedule?.shift_type)}")

                            Text("Masuk: ${formatTimorLesteTime(attendance?.check_in)}")

                            Text("Pulang: ${formatTimorLesteTime(attendance?.check_out)}")

                            Text(
                                "Status: $status",
                                color = when (status) {
                                    "Terlambat" -> MaterialTheme.colorScheme.error
                                    "Tepat waktu" -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )

                            if (lateMinutes > 0) {
                                Text("Terlambat $lateMinutes menit")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReportSummaryCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.padding(vertical = 3.dp)) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, style = MaterialTheme.typography.bodySmall)
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}
