
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceReportScreen(
    initialDate: String? = null
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val isDailyReport = initialDate != null

    var selectedDate by remember {
        mutableStateOf(
            initialDate ?: LocalDate.now(TIMOR_LESTE_ZONE).toString()
        )
    }

    var selectedMonth by remember {
        mutableStateOf(YearMonth.now(TIMOR_LESTE_ZONE).toString())
    }

    var employees by remember {
        mutableStateOf<List<ProfileData>>(emptyList())
    }

    var attendanceRecords by remember {
        mutableStateOf<List<AttendanceData>>(emptyList())
    }

    var schedules by remember {
        mutableStateOf<List<ShiftScheduleData>>(emptyList())
    }

    var selectedEmployeeId by remember {
        mutableStateOf("all")
    }

    var employeeExpanded by remember {
        mutableStateOf(false)
    }

    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }

    var pendingCsv by remember {
        mutableStateOf<ByteArray?>(null)
    }

    var pendingPdf by remember {
        mutableStateOf<ByteArray?>(null)
    }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            try {
                val bytes = pendingCsv
                    ?: throw Exception("Data CSV tidak ditemukan.")

                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(bytes)
                } ?: throw Exception("Tidak dapat menyimpan file.")

                message = "Berhasil menyimpan laporan CSV."
            } catch (e: Exception) {
                message = "Gagal menyimpan CSV: ${e.message}"
            }
        }
        pendingCsv = null
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                val bytes = pendingPdf
                    ?: throw Exception("Data PDF tidak ditemukan.")

                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(bytes)
                } ?: throw Exception("Tidak dapat menyimpan file.")

                message = "Berhasil menyimpan laporan PDF."
            } catch (e: Exception) {
                message = "Gagal menyimpan PDF: ${e.message}"
            }
        }
        pendingPdf = null
    }

    suspend fun loadReport() {
        loading = true
        message = ""
        loaded = false

        try {
            val startDate: LocalDate
            val endDate: LocalDate

            if (isDailyReport) {
                val date = try {
                    LocalDate.parse(selectedDate.trim())
                } catch (_: Exception) {
                    throw Exception(
                        "Tanggal harus menggunakan format YYYY-MM-DD."
                    )
                }
                startDate = date
                endDate = date
            } else {
                val month = try {
                    YearMonth.parse(selectedMonth.trim())
                } catch (_: Exception) {
                    throw Exception(
                        "Bulan harus menggunakan format YYYY-MM."
                    )
                }

                startDate = month.atDay(1)
                endDate = month.atEndOfMonth()
            }

            employees = supabase
                .from("profiles")
                .select {
                    filter {
                        eq("role", "employee")
                    }
                }
                .decodeList<ProfileData>()
                .sortedBy { it.full_name }

            val allAttendance = supabase
                .from("attendance")
                .select()
                .decodeList<AttendanceData>()

            val allSchedules = supabase
                .from("shift_schedules")
                .select()
                .decodeList<ShiftScheduleData>()

            attendanceRecords = allAttendance.filter { record ->
                val date = try {
                    LocalDate.parse(record.work_date)
                } catch (_: Exception) {
                    null
                }

                date != null &&
                    !date.isBefore(startDate) &&
                    !date.isAfter(endDate)
            }

            schedules = allSchedules.filter { schedule ->
                val date = try {
                    LocalDate.parse(schedule.work_date)
                } catch (_: Exception) {
                    null
                }

                date != null &&
                    !date.isBefore(startDate) &&
                    !date.isAfter(endDate)
            }

            selectedEmployeeId = "all"
            loaded = true

        } catch (e: Exception) {
            message = "Gagal mengambil laporan: ${e.message}"
        }

        loading = false
    }

    LaunchedEffect(Unit) {
        loadReport()
    }

    val attendanceMap = attendanceRecords.associateBy {
        "${it.employee_id}_${it.work_date}"
    }

    val filteredEmployees = if (selectedEmployeeId == "all") {
        employees
    } else {
        employees.filter { it.id == selectedEmployeeId }
    }

    val filteredSchedules = schedules.filter { schedule ->
        employees.any { it.id == schedule.employee_id } &&
            (
                selectedEmployeeId == "all" ||
                    schedule.employee_id == selectedEmployeeId
            )
    }

    val scheduledCount = filteredSchedules.size

    val presentCount = filteredSchedules.count { schedule ->
        attendanceMap[
            "${schedule.employee_id}_${schedule.work_date}"
        ]?.check_in != null
    }

    val absentCount = filteredSchedules.count { schedule ->
        attendanceMap[
            "${schedule.employee_id}_${schedule.work_date}"
        ]?.check_in == null
    }

    val lateEntries = filteredSchedules.mapNotNull { schedule ->
        val attendance = attendanceMap[
            "${schedule.employee_id}_${schedule.work_date}"
        ] ?: return@mapNotNull null

        val minutes = lateMinutes(
            schedule.work_date,
            schedule.shift_type,
            attendance.check_in
        )

        if (minutes > 0) minutes else null
    }

    val lateCount = lateEntries.size
    val totalLateMinutes = lateEntries.sum()

    val earlyCount = filteredSchedules.count { schedule ->
        val attendance = attendanceMap[
            "${schedule.employee_id}_${schedule.work_date}"
        ]

        attendance != null &&
            isEarlyCheckout(
                schedule.work_date,
                schedule.shift_type,
                attendance.check_out
            )
    }

    val totalWorkMinutes = filteredSchedules.sumOf { schedule ->
        val attendance = attendanceMap[
            "${schedule.employee_id}_${schedule.work_date}"
        ]

        workDurationMinutes(
            attendance?.check_in,
            attendance?.check_out
        )
    }

    fun prepareExportRows(): List<AttendanceExportRow> {
        return filteredSchedules
            .sortedWith(
                compareBy(
                    { it.work_date },
                    { employees.firstOrNull { emp ->
                        emp.id == it.employee_id
                    }?.full_name ?: "" }
                )
            )
            .mapNotNull { schedule ->
                val employee = employees.firstOrNull {
                    it.id == schedule.employee_id
                } ?: return@mapNotNull null

                val attendance = attendanceMap[
                    "${employee.id}_${schedule.work_date}"
                ]

                val late = lateMinutes(
                    schedule.work_date,
                    schedule.shift_type,
                    attendance?.check_in
                )

                val early = isEarlyCheckout(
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

                val duration = workDurationMinutes(
                    attendance?.check_in,
                    attendance?.check_out
                )

                AttendanceExportRow(
                    date = schedule.work_date,
                    employeeName = employee.full_name,
                    employeeCode = employee.employee_code ?: "-",
                    shift = shiftName(schedule.shift_type),
                    checkIn = formatTimorLesteTime(
                        attendance?.check_in
                    ),
                    checkOut = formatTimorLesteTime(
                        attendance?.check_out
                    ),
                    lateMinutes = late,
                    earlyCheckout = early,
                    status = status,
                    duration = if (duration > 0) {
                        formatDuration(duration)
                    } else {
                        "-"
                    }
                )
            }
    }

    fun prepareExportSummary(): AttendanceExportSummary {
        return AttendanceExportSummary(
            scheduled = scheduledCount,
            present = presentCount,
            absent = absentCount,
            late = lateCount,
            early = earlyCount,
            totalLateMinutes = totalLateMinutes,
            totalWorkDuration = formatDuration(totalWorkMinutes)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            if (isDailyReport)
                "Laporan Absensi Harian"
            else
                "Laporan Absensi Bulanan",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (isDailyReport) {
            OutlinedTextField(
                value = selectedDate,
                onValueChange = { selectedDate = it },
                label = {
                    Text("Tanggal laporan (YYYY-MM-DD)")
                },
                supportingText = {
                    Text("Contoh: 2026-12-23")
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        } else {
            OutlinedTextField(
                value = selectedMonth,
                onValueChange = { selectedMonth = it },
                label = {
                    Text("Bulan laporan (YYYY-MM)")
                },
                supportingText = {
                    Text("Contoh: 2026-12")
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = {
                scope.launch {
                    loadReport()
                }
            },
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
            Text(
                message,
                color = if (message.startsWith("Berhasil")) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        }

        if (loaded) {
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                if (isDailyReport)
                    "Tanggal: $selectedDate"
                else
                    "Bulan: $selectedMonth",
                style = MaterialTheme.typography.titleMedium
            )

            Spacer(modifier = Modifier.height(10.dp))

            ExposedDropdownMenuBox(
                expanded = employeeExpanded,
                onExpandedChange = {
                    employeeExpanded = !employeeExpanded
                }
            ) {
                OutlinedTextField(
                    value = if (selectedEmployeeId == "all") {
                        "Semua karyawan"
                    } else {
                        employees.firstOrNull {
                            it.id == selectedEmployeeId
                        }?.full_name ?: "Pilih karyawan"
                    },
                    onValueChange = {},
                    readOnly = true,
                    label = {
                        Text("Filter karyawan")
                    },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(
                            employeeExpanded
                        )
                    },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )

                ExposedDropdownMenu(
                    expanded = employeeExpanded,
                    onDismissRequest = {
                        employeeExpanded = false
                    }
                ) {
                    DropdownMenuItem(
                        text = {
                            Text("Semua karyawan")
                        },
                        onClick = {
                            selectedEmployeeId = "all"
                            employeeExpanded = false
                        }
                    )

                    employees.forEach { employee ->
                        DropdownMenuItem(
                            text = {
                                Text(employee.full_name)
                            },
                            onClick = {
                                selectedEmployeeId = employee.id
                                employeeExpanded = false
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                "Ringkasan",
                style = MaterialTheme.typography.titleMedium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReportSummaryCard(
                    title = "Jadwal",
                    value = scheduledCount.toString(),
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReportSummaryCard(
                    title = "Terlambat",
                    value = lateCount.toString(),
                    modifier = Modifier.weight(1f)
                )

                ReportSummaryCard(
                    title = "Pulang awal",
                    value = earlyCount.toString(),
                    modifier = Modifier.weight(1f)
                )
            }

            ReportSummaryCard(
                title = "Total menit keterlambatan",
                value = "$totalLateMinutes menit",
                modifier = Modifier.fillMaxWidth()
            )

            ReportSummaryCard(
                title = "Total durasi kerja tercatat",
                value = formatDuration(totalWorkMinutes),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                "Ekspor Laporan",
                style = MaterialTheme.typography.titleMedium
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    try {
                        val period = if (isDailyReport) {
                            selectedDate
                        } else {
                            selectedMonth
                        }

                        pendingCsv = createAttendanceCsv(
                            period,
                            prepareExportSummary(),
                            prepareExportRows()
                        )

                        csvLauncher.launch(
                            "Laporan_Absensi_$period.csv"
                        )
                    } catch (e: Exception) {
                        message = "Gagal menyiapkan CSV: ${e.message}"
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("SIMPAN LAPORAN CSV")
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    try {
                        val period = if (isDailyReport) {
                            selectedDate
                        } else {
                            selectedMonth
                        }

                        pendingPdf = createAttendancePdf(
                            period,
                            prepareExportSummary(),
                            prepareExportRows()
                        )

                        pdfLauncher.launch(
                            "Laporan_Absensi_$period.pdf"
                        )
                    } catch (e: Exception) {
                        message = "Gagal menyiapkan PDF: ${e.message}"
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("SIMPAN LAPORAN PDF")
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                "Rincian Karyawan",
                style = MaterialTheme.typography.titleMedium
            )

            if (filteredEmployees.isEmpty()) {
                Text("Belum ada data karyawan.")
            } else {
                filteredEmployees.forEach { employee ->
                    val employeeSchedules = filteredSchedules
                        .filter {
                            it.employee_id == employee.id
                        }
                        .sortedBy { it.work_date }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Text(
                                employee.full_name,
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text(
                                "Kode: ${employee.employee_code ?: "-"}"
                            )

                            if (employeeSchedules.isEmpty()) {
                                Spacer(
                                    modifier = Modifier.height(6.dp)
                                )

                                Text(
                                    "Belum ada jadwal shift pada periode ini.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                employeeSchedules.forEach { schedule ->
                                    val attendance = attendanceMap[
                                        "${employee.id}_${schedule.work_date}"
                                    ]

                                    val late = lateMinutes(
                                        schedule.work_date,
                                        schedule.shift_type,
                                        attendance?.check_in
                                    )

                                    val early = isEarlyCheckout(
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

                                    Divider(
                                        modifier = Modifier.padding(
                                            vertical = 8.dp
                                        )
                                    )

                                    Text(
                                        "Tanggal: ${schedule.work_date}",
                                        style = MaterialTheme.typography.titleSmall
                                    )

                                    Text(
                                        "Shift: ${shiftName(schedule.shift_type)}"
                                    )

                                    Text(
                                        "Masuk: ${formatTimorLesteTime(attendance?.check_in)}",
                                        color = if (late > 0)
                                            MaterialTheme.colorScheme.error
                                        else
                                            MaterialTheme.colorScheme.onSurface
                                    )

                                    if (late > 0) {
                                        Text(
                                            "Terlambat $late menit",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }

                                    Text(
                                        "Pulang: ${formatTimorLesteTime(attendance?.check_out)}",
                                        color = if (early)
                                            MaterialTheme.colorScheme.error
                                        else
                                            MaterialTheme.colorScheme.onSurface
                                    )

                                    if (early) {
                                        Text(
                                            "Pulang sebelum jadwal selesai",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }

                                    Text(
                                        "Status: $status",
                                        color = if (late > 0 || early)
                                            MaterialTheme.colorScheme.error
                                        else if (attendance?.check_in != null)
                                            MaterialTheme.colorScheme.primary
                                        else
                                            MaterialTheme.colorScheme.onSurface
                                    )

                                    val duration = workDurationMinutes(
                                        attendance?.check_in,
                                        attendance?.check_out
                                    )

                                    if (duration > 0) {
                                        Text(
                                            "Durasi tercatat: ${formatDuration(duration)}"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (schedules.isEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    "Belum ada jadwal shift pada periode laporan ini. " +
                        "Karyawan tanpa jadwal tidak dihitung sebagai absen."
                )
            }
        }
    }
}
