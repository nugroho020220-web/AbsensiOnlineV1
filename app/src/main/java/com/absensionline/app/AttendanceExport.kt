package com.absensionline.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

data class AttendanceExportRow(
    val date: String,
    val employeeName: String,
    val employeeCode: String,
    val shift: String,
    val checkIn: String,
    val checkOut: String,
    val lateMinutes: Long,
    val earlyCheckout: Boolean,
    val status: String,
    val duration: String
)

data class AttendanceExportSummary(
    val scheduled: Int,
    val present: Int,
    val absent: Int,
    val late: Int,
    val early: Int,
    val totalLateMinutes: Long,
    val totalWorkDuration: String
)

private fun csvEscape(value: String): String {
    return "\"" + value.replace("\"", "\"\"") + "\""
}

fun createAttendanceCsv(
    period: String,
    summary: AttendanceExportSummary,
    rows: List<AttendanceExportRow>
): ByteArray {
    val output = StringBuilder()

    output.append('\uFEFF')
    output.append("LAPORAN ABSENSI ONLINE\n")
    output.append("Periode,${csvEscape(period)}\n")
    output.append("\n")
    output.append("RINGKASAN\n")
    output.append("Jumlah Jadwal,${summary.scheduled}\n")
    output.append("Hadir,${summary.present}\n")
    output.append("Belum Absen,${summary.absent}\n")
    output.append("Terlambat,${summary.late}\n")
    output.append("Pulang Awal,${summary.early}\n")
    output.append("Total Menit Terlambat,${summary.totalLateMinutes}\n")
    output.append("Total Durasi Kerja,${csvEscape(summary.totalWorkDuration)}\n")
    output.append("\n")

    output.append(
        listOf(
            "Tanggal",
            "Nama Karyawan",
            "Kode Karyawan",
            "Shift",
            "Jam Masuk",
            "Jam Pulang",
            "Terlambat (Menit)",
            "Pulang Awal",
            "Status",
            "Durasi Kerja"
        ).joinToString(",") { csvEscape(it) }
    )

    output.append("\n")

    rows.forEach { row ->
        val values = listOf(
            row.date,
            row.employeeName,
            row.employeeCode,
            row.shift,
            row.checkIn,
            row.checkOut,
            row.lateMinutes.toString(),
            if (row.earlyCheckout) "Ya" else "Tidak",
            row.status,
            row.duration
        )

        output.append(
            values.joinToString(",") { csvEscape(it) }
        )
        output.append("\n")
    }

    return output.toString().toByteArray(StandardCharsets.UTF_8)
}

fun createAttendancePdf(
    period: String,
    summary: AttendanceExportSummary,
    rows: List<AttendanceExportRow>
): ByteArray {
    val document = PdfDocument()

    val pageWidth = 595
    val pageHeight = 842
    val left = 36f
    val right = 559f

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 19f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 12f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    val normalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 9f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }

    val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 8f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }

    var pageNumber = 0
    var page: PdfDocument.Page? = null
    var canvas: Canvas? = null
    var y = 0f

    fun startPage() {
        pageNumber++

        val info = PdfDocument.PageInfo.Builder(
            pageWidth,
            pageHeight,
            pageNumber
        ).create()

        page = document.startPage(info)
        canvas = page!!.canvas
        y = 42f

        val currentCanvas = canvas!!

        if (pageNumber == 1) {
            currentCanvas.drawText(
                "LAPORAN ABSENSI ONLINE",
                left,
                y,
                titlePaint
            )
            y += 27f

            currentCanvas.drawText(
                "Periode: $period",
                left,
                y,
                normalPaint
            )
            y += 25f

            currentCanvas.drawText(
                "RINGKASAN ABSENSI",
                left,
                y,
                headingPaint
            )
            y += 19f

            val summaryLines = listOf(
                "Jumlah jadwal: ${summary.scheduled}",
                "Hadir: ${summary.present}",
                "Belum absen: ${summary.absent}",
                "Terlambat: ${summary.late}",
                "Pulang awal: ${summary.early}",
                "Total menit keterlambatan: ${summary.totalLateMinutes}",
                "Total durasi kerja: ${summary.totalWorkDuration}"
            )

            summaryLines.forEach {
                currentCanvas.drawText(it, left, y, normalPaint)
                y += 14f
            }

            y += 12f
        }

        currentCanvas.drawText(
            "RINCIAN ABSENSI",
            left,
            y,
            headingPaint
        )
        y += 18f

        currentCanvas.drawLine(
            left,
            y,
            right,
            y,
            normalPaint
        )
        y += 15f
    }

    fun finishPage() {
        val currentCanvas = canvas ?: return
        val currentPage = page ?: return

        currentCanvas.drawText(
            "Halaman $pageNumber",
            right - 55f,
            820f,
            smallPaint
        )

        document.finishPage(currentPage)

        page = null
        canvas = null
    }

    try {
        startPage()

        if (rows.isEmpty()) {
            canvas!!.drawText(
                "Tidak ada data absensi pada periode ini.",
                left,
                y,
                normalPaint
            )
        } else {
            rows.forEachIndexed { index, row ->
                if (y > 755f) {
                    finishPage()
                    startPage()
                }

                val currentCanvas = canvas!!

                currentCanvas.drawText(
                    "${index + 1}. ${row.employeeName} (${row.employeeCode})",
                    left,
                    y,
                    headingPaint
                )
                y += 15f

                val lines = listOf(
                    "Tanggal: ${row.date} | ${row.shift}",
                    "Masuk: ${row.checkIn}",
                    "Pulang: ${row.checkOut}",
                    "Terlambat: ${row.lateMinutes} menit | Pulang awal: ${if (row.earlyCheckout) "Ya" else "Tidak"}",
                    "Status: ${row.status}",
                    "Durasi kerja: ${row.duration}"
                )

                lines.forEach { line ->
                    currentCanvas.drawText(
                        line,
                        left + 8f,
                        y,
                        smallPaint
                    )
                    y += 13f
                }

                y += 8f
            }
        }

        finishPage()

        val output = ByteArrayOutputStream()
        document.writeTo(output)

        return output.toByteArray()
    } finally {
        document.close()
    }
}
