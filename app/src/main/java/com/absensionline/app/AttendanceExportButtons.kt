
package com.absensionline.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AttendanceExportButtons(
    period: String,
    employees: List<ProfileData>,
    schedules: List<ShiftScheduleData>,
    attendanceRecords: List<AttendanceData>,
    selectedEmployeeId: String,
    scheduledCount: Int,
    presentCount: Int,
    absentCount: Int,
    lateCount: Int,
    earlyCount: Int,
    totalLateMinutes: Long,
    totalWorkDuration: String
) {
    val context = LocalContext.current

    var csvBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pdfBytes by remember { mutableStateOf<ByteArray?>(null) }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            csvBytes?.let { bytes ->
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(bytes)
                }
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri != null) {
            pdfBytes?.let { bytes ->
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(bytes)
                }
            }
        }
    }

    val zone = ZoneId.of("Asia/Dili")

    val formatter = DateTimeFormatter.ofPattern(
        "dd-MM-yyyy HH:mm:ss",
        Locale("id", "ID")
    )

    fun formatTime(value: String?): String {
        if (value.isNullOrBlank()) return "Belum absen"

        return try {
            Instant.parse(value)
                .atZone(zone)
                .format(formatter)
        } catch (_: Exception) {
            value
        }
    }

    fun calculateLate(
        date: String,
        shift: String,
        checkIn: String?
    ): Long {
        if (checkIn.isNullOrBlank()) return 0L

        return try {
            val start = if (shift == "shift_2") {
                LocalTime.of(16, 0)
            } else {
                LocalTime.of(8, 0)
            }

            val scheduled = LocalDate.parse(date)
                .atTime(start)
                .atZone(zone)
                .toInstant()

            val seconds = Duration.between(
                scheduled,
                Instant.parse(checkIn)
            ).seconds

            if (seconds >= 60) {
                maxOf(1L, seconds / 60)
            } else {
                0L
            }
        } catch (_: Exception) {
            0L
        }
    }

    fun calculateEarlyCheckout(
        date: String,
        shift: String,
        checkOut: String?
    ): Boolean {
        if (checkOut.isNullOrBlank()) return false

        return try {
            val workDate = LocalDate.parse(date)

            val end = if (shift == "shift_2") {
                workDate.plusDays(1).atTime(0, 0)
            } else {
                workDate.atTime(17, 0)
            }

            Instant.parse(checkOut).isBefore(
                end.atZone(zone).toInstant()
            )
        } catch (_: Exception) {
            false
        }
    }

    fun calculateDuration(
        checkIn: String?,
        checkOut: String?
    ): String {
        if (checkIn.isNullOrBlank() || checkOut.isNullOrBlank()) {
            return "0 jam 0 menit"
        }

        return try {
            val minutes = Duration.between(
                Instant.parse(checkIn),
                Instant.parse(checkOut)
            ).toMinutes().coerceAtLeast(0)

            "${minutes / 60} jam ${minutes % 60} menit"
        } catch (_: Exception) {
            "0 jam 0 menit"
        }
    }

    fun buildRows(): List<AttendanceExportRow> {
        val attendanceMap = attendanceRecords.associateBy {
            "${it.employee_id}_${it.work_date}"
        }

        val employeeMap = employees.associateBy {
            it.id
        }

        return schedules
            .filter { schedule ->
                selectedEmployeeId == "all" ||
                    schedule.employee_id == selectedEmployeeId
            }
            .mapNotNull { schedule ->
                val employee = employeeMap[schedule.employee_id]
                    ?: return@mapNotNull null

                val attendance = attendanceMap[
                    "${schedule.employee_id}_${schedule.work_date}"
                ]

                val late = calculateLate(
                    schedule.work_date,
                    schedule.shift_type,
                    attendance?.check_in
                )

                val early = calculateEarlyCheckout(
                    schedule.work_date,
                    schedule.shift_type,
                    attendance?.check_out
                )

                val status = when {
                    attendance?.check_in == null ->
                        "Belum absen"

                    late > 0 && early ->
                        "Terlambat dan pulang lebih awal"

                    late > 0 ->
                        "Terlambat $late menit"

                    early ->
                        "Pulang lebih awal"

                    attendance.check_out == null ->
                        "Sudah masuk, belum pulang"

                    else ->
                        "Tepat waktu"
                }

                AttendanceExportRow(
                    date = schedule.work_date,
                    employeeName = employee.full_name,
                    employeeCode = employee.employee_code ?: "-",
                    shift = if (schedule.shift_type == "shift_2") {
                        "Shift 2"
                    } else {
                        "Shift 1"
                    },
                    checkIn = formatTime(attendance?.check_in),
                    checkOut = formatTime(attendance?.check_out),
                    lateMinutes = late,
                    earlyCheckout = early,
                    status = status,
                    duration = calculateDuration(
                        attendance?.check_in,
                        attendance?.check_out
                    )
                )
            }
    }

    val summary = AttendanceExportSummary(
        scheduled = scheduledCount,
        present = presentCount,
        absent = absentCount,
        late = lateCount,
        early = earlyCount,
        totalLateMinutes = totalLateMinutes,
        totalWorkDuration = totalWorkDuration
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            modifier = Modifier.weight(1f),
            onClick = {
                csvBytes = createAttendanceCsv(
                    period,
                    summary,
                    buildRows()
                )

                csvLauncher.launch("Laporan_Absensi.csv")
            }
        ) {
            Text("Ekspor Excel/CSV")
        }

        Button(
            modifier = Modifier.weight(1f),
            onClick = {
                pdfBytes = createAttendancePdf(
                    period,
                    summary,
                    buildRows()
                )

                pdfLauncher.launch("Laporan_Absensi.pdf")
            }
        ) {
            Text("Ekspor PDF")
        }
    }
}
