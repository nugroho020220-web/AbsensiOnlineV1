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
    "sb_publishable_1wprR3MoLQdKjYm0fE4U0Q_QC8z08g"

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
