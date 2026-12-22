@Composable
fun AttendanceReportScreen(
    initialDate: String = LocalDate.now(TIMOR_LESTE_ZONE).toString()
) {
    val scope = rememberCoroutineScope()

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
        if (loading) return

        loading = true
        message = ""
        loaded = false

        try {
            val reportDate = try {
                LocalDate.parse(selectedDate.trim()).toString()
            } catch (_: Exception) {
                throw Exception("Format tanggal harus YYYY-MM-DD.")
            }

            val employeeResult = supabase
                .from("profiles")
                .select {
                    filter {
                        eq("role", "employee")
                    }
                }
                .decodeList<ProfileData>()
                .sortedBy { it.full_name }

            val attendanceResult = supabase
                .from("attendance")
                .select {
                    filter {
                        eq("work_date", reportDate)
                    }
                }
                .decodeList<AttendanceData>()

            val scheduleResult = supabase
                .from("shift_schedules")
                .select {
                    filter {
                        eq("work_date", reportDate)
                    }
                }
                .decodeList<ShiftScheduleData>()

            employees = employeeResult
            attendanceRecords = attendanceResult
            schedules = scheduleResult

            selectedDate = reportDate
            loaded = true

        } catch (e: Exception) {
            message = "Gagal mengambil laporan: ${e.message}"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        loadReport()
    }

    val attendanceMap = attendanceRecords.associateBy {
        it.employee_id
    }

    val scheduleMap = schedules.associateBy {
        it.employee_id
    }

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
            supportingText = {
                Text("Contoh: 2026-12-23")
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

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
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null
                )

                Spacer(modifier = Modifier.width(8.dp))

                Text("TAMPILKAN LAPORAN")
            }
        }

        if (message.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                message,
                color = MaterialTheme.colorScheme.error
            )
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
                        schedule == null ->
                            "Jadwal belum dibuat"

                        attendance?.check_in == null ->
                            "Belum absen"

                        checkInTime != null &&
                            checkInTime.isAfter(
                                shiftStart(schedule.shift_type)
                            ) ->
                            "Terlambat"

                        else ->
                            "Tepat waktu"
                    }

                    val lateMinutes = if (
                        schedule != null &&
                        checkInTime != null &&
                        checkInTime.isAfter(
                            shiftStart(schedule.shift_type)
                        )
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

                            Text(
                                "Shift: ${shiftName(schedule?.shift_type)}"
                            )

                            Text(
                                "Masuk: ${
                                    formatTimorLesteTime(attendance?.check_in)
                                }"
                            )

                            Text(
                                "Pulang: ${
                                    formatTimorLesteTime(attendance?.check_out)
                                }"
                            )

                            Text(
                                "Status: $status",
                                color = when (status) {
                                    "Terlambat" ->
                                        MaterialTheme.colorScheme.error

                                    "Tepat waktu" ->
                                        MaterialTheme.colorScheme.primary

                                    else ->
                                        MaterialTheme.colorScheme.onSurface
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
