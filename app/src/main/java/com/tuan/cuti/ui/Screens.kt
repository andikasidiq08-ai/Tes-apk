@file:OptIn(ExperimentalMaterial3Api::class)

package com.tuan.cuti.ui

import android.app.Activity
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tuan.cuti.AppConfig
import com.tuan.cuti.AppViewModel
import com.tuan.cuti.BuildConfig
import com.tuan.cuti.Screen
import com.tuan.cuti.data.AppData
import com.tuan.cuti.data.Kind
import com.tuan.cuti.data.LeaveTypes
import com.tuan.cuti.data.Plan
import com.tuan.cuti.data.Status
import com.tuan.cuti.data.Submission
import com.tuan.cuti.data.SubmissionForm
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

// ================================================================== BERANDA

@Composable
fun HomeScreen(vm: AppViewModel, data: AppData) {
    val b = data.balance
    val today = LocalDate.now()
    ScreenColumn {
        Text("Halo, ${data.me.name}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        if (data.employee == null) {
            WarningCard("Akun Anda (${data.me.email}) belum terdaftar di daftar karyawan. Hubungi HR agar Anda bisa mengajukan cuti.")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Sisa cuti tahunan ${b.year}", "${fmtNum(b.annualAvailable)} hari", Modifier.weight(1f))
            StatCard("Saldo waktu kompensasi", "${fmtNum(b.compAvailable)} jam", Modifier.weight(1f))
        }
        SectionCard("Rincian saldo") {
            KeyValue("Kuota cuti tahunan", "${fmtNum(b.annualQuota)} hari")
            KeyValue("Terpakai (disetujui)", "${fmtNum(b.annualUsed)} hari")
            KeyValue("Sedang diajukan", "${fmtNum(b.annualPending)} hari")
            HorizontalDivider()
            KeyValue("Lembur disetujui", "${fmtNum(b.compEarned)} jam")
            KeyValue("Kompensasi terpakai", "${fmtNum(b.compUsed)} jam")
            KeyValue("Kompensasi diajukan", "${fmtNum(b.compPending)} jam")
        }
        if (data.isApprover && data.toApprove.isNotEmpty()) {
            SectionCard("Perlu persetujuan Anda") {
                Text("${data.toApprove.size} pengajuan menunggu.")
                Button(onClick = { vm.screen = Screen.APPROVAL }) { Text("Buka Approval") }
            }
        }
        val upcoming = data.mine.filter {
            it.kind != Kind.COMP_INPUT && it.status in setOf(Status.APPROVED, Status.PENDING) && !it.end.isBefore(today)
        }.sortedBy { it.start }
        SectionCard("Cuti mendatang") {
            if (upcoming.isEmpty()) Text("Belum ada.")
            upcoming.take(5).forEach {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${if (it.kind == Kind.LEAVE) it.leaveType else "Kompensasi"} · ${fmtRange(it.start, it.end)}",
                        Modifier.weight(1f),
                    )
                    StatusBadge(it.status)
                }
            }
        }
        val nextHoliday = data.holidays.firstOrNull { !it.date.isBefore(today) }
        if (nextHoliday != null) {
            SectionCard("Hari libur berikutnya") { Text("${nextHoliday.name} — ${fmt(nextHoliday.date)}") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { vm.screen = Screen.REQUEST_LEAVE }, Modifier.weight(1f)) { Text("Ajukan Cuti") }
            OutlinedButton(onClick = { vm.screen = Screen.INPUT_COMP }, Modifier.weight(1f)) { Text("Input Lembur") }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    SectionCard(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.outline)
        Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun WarningCard(text: String) {
    SectionCard { Text("⚠ $text", color = MaterialTheme.colorScheme.error) }
}

// ================================================================== LEAVE PLAN

@Composable
fun PlanScreen(vm: AppViewModel, data: AppData) {
    var start by remember { mutableStateOf<LocalDate?>(null) }
    var end by remember { mutableStateOf<LocalDate?>(null) }
    var type by rememberSaveable { mutableStateOf(LeaveTypes.ANNUAL) }
    var note by rememberSaveable { mutableStateOf("") }
    var toDelete by remember { mutableStateOf<Plan?>(null) }

    ScreenColumn {
        Text(
            "Catat rencana cuti Anda sepanjang tahun. Rencana belum mengurangi saldo; ajukan saat sudah pasti.",
            style = MaterialTheme.typography.bodyMedium,
        )
        SectionCard("Tambah rencana") {
            ChoiceChips(LeaveTypes.all, type) { type = it }
            DateField("Mulai", start, { start = it; if (end == null || end!!.isBefore(it)) end = it }, Modifier.fillMaxWidth())
            DateField("Selesai", end, { end = it }, Modifier.fillMaxWidth())
            if (start != null && end != null) Text("≈ ${vm.workDays(start!!, end!!)} hari kerja")
            OutlinedTextField(note, { note = it.take(500) }, label = { Text("Catatan (opsional)") }, modifier = Modifier.fillMaxWidth())
            Button(
                enabled = start != null && end != null && !vm.busy,
                onClick = { vm.addPlan(start!!, end!!, type, note) { start = null; end = null; note = "" } },
            ) { Text("Simpan rencana") }
        }
        Text("Rencana saya", style = MaterialTheme.typography.titleMedium)
        if (data.plans.isEmpty()) Text("Belum ada rencana.")
        data.plans.forEach { p ->
            SectionCard {
                Text("${p.type} · ${fmtRange(p.start, p.end)}", fontWeight = FontWeight.SemiBold)
                Text("${vm.workDays(p.start, p.end)} hari kerja")
                if (p.note.isNotBlank()) Text(p.note, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.planToRequest(p) }) { Text("Ajukan sekarang") }
                    TextButton(onClick = { toDelete = p }) { Text("Hapus") }
                }
            }
        }
    }
    toDelete?.let { p ->
        ConfirmDialog("Hapus rencana?", "${p.type} ${fmtRange(p.start, p.end)}", "Hapus", { vm.deletePlan(p) }, { toDelete = null })
    }
}

// ================================================================== REQUEST LEAVE

@Composable
fun RequestLeaveScreen(vm: AppViewModel, data: AppData) {
    var type by rememberSaveable { mutableStateOf(LeaveTypes.ANNUAL) }
    var start by remember { mutableStateOf<LocalDate?>(null) }
    var end by remember { mutableStateOf<LocalDate?>(null) }
    var reason by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }

    LaunchedEffect(vm.prefill) {
        vm.prefill?.let {
            type = it.type; start = it.start; end = it.end; reason = it.note
            vm.prefill = null
        }
    }
    val form = SubmissionForm(Kind.LEAVE, type, start, end, null, reason)
    val days = if (start != null && end != null) vm.workDays(start!!, end!!) else 0

    ScreenColumn {
        ApproverInfo(data)
        SectionCard("Form pengajuan cuti") {
            ChoiceChips(LeaveTypes.all, type) { type = it }
            if (type == LeaveTypes.ANNUAL) {
                Text("Sisa cuti tahunan: ${fmtNum(data.balance.annualAvailable)} hari", color = MaterialTheme.colorScheme.primary)
            }
            DateField("Mulai", start, { start = it; if (end == null || end!!.isBefore(it)) end = it }, Modifier.fillMaxWidth())
            DateField("Selesai", end, { end = it }, Modifier.fillMaxWidth())
            if (start != null) Text("Jumlah hari kerja: $days (Sabtu, Minggu & hari libur tidak dihitung)")
            OutlinedTextField(reason, { reason = it.take(500) }, label = { Text("Alasan") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            val err = if (start != null) vm.validate(form) else null
            if (err != null) Text(err, color = MaterialTheme.colorScheme.error)
            Button(enabled = start != null && err == null && !vm.busy, onClick = { confirm = true }) { Text("Kirim pengajuan") }
        }
        PendingList(vm, data, Kind.LEAVE)
    }
    if (confirm) {
        ConfirmDialog(
            "Kirim pengajuan cuti?",
            "Cuti $type, ${fmtRange(start!!, end ?: start!!)} ($days hari kerja).",
            "Kirim",
            { vm.submit(form) { start = null; end = null; reason = "" } },
            { confirm = false },
        )
    }
}

@Composable
private fun ApproverInfo(data: AppData) {
    val emp = data.employee
    SectionCard {
        if (emp == null) {
            Text("⚠ Akun Anda belum terdaftar sebagai karyawan. Hubungi HR.", color = MaterialTheme.colorScheme.error)
        } else {
            KeyValue("Atasan penyetuju", data.nameOf(emp.approver))
        }
    }
}

@Composable
private fun PendingList(vm: AppViewModel, data: AppData, kind: Kind) {
    var toCancel by remember { mutableStateOf<Submission?>(null) }
    val list = data.mine.filter { it.kind == kind && it.status in setOf(Status.PENDING, Status.APPROVED) }
        .filter { !it.end.isBefore(LocalDate.now()) || it.status == Status.PENDING }
    Text("Pengajuan aktif", style = MaterialTheme.typography.titleMedium)
    if (list.isEmpty()) Text("Tidak ada.")
    list.forEach { s ->
        SubmissionCard(s, actions = {
            val canCancel = s.status == Status.PENDING ||
                (s.status == Status.APPROVED && kind != Kind.COMP_INPUT && s.start.isAfter(LocalDate.now()))
            if (canCancel) TextButton(onClick = { toCancel = s }) { Text("Batalkan") }
        })
    }
    toCancel?.let { s ->
        ConfirmDialog("Batalkan pengajuan?", "${s.kind.label} ${fmtRange(s.start, s.end)}", "Batalkan", { vm.cancel(s) }, { toCancel = null })
    }
}

// ================================================================== COMPENSATION

@Composable
fun RequestCompScreen(vm: AppViewModel, data: AppData) =
    CompForm(vm, data, Kind.COMP_REQUEST)

@Composable
fun InputCompScreen(vm: AppViewModel, data: AppData) =
    CompForm(vm, data, Kind.COMP_INPUT)

@Composable
private fun CompForm(vm: AppViewModel, data: AppData, kind: Kind) {
    var date by remember(kind) { mutableStateOf<LocalDate?>(null) }
    var hoursText by rememberSaveable(kind) { mutableStateOf("") }
    var reason by rememberSaveable(kind) { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val hours = hoursText.replace(',', '.').toDoubleOrNull()
    val form = SubmissionForm(kind, "", date, date, hours, reason)
    val isInput = kind == Kind.COMP_INPUT

    ScreenColumn {
        Text(
            if (isInput) "Catat jam lembur yang sudah Anda kerjakan. Setelah disetujui atasan, jam ini menjadi saldo waktu kompensasi."
            else "Gunakan saldo waktu kompensasi untuk izin/libur pengganti.",
            style = MaterialTheme.typography.bodyMedium,
        )
        ApproverInfo(data)
        SectionCard(if (isInput) "Input jam lembur" else "Pengajuan waktu kompensasi") {
            Text("Saldo kompensasi: ${fmtNum(data.balance.compAvailable)} jam", color = MaterialTheme.colorScheme.primary)
            DateField(if (isInput) "Tanggal lembur" else "Tanggal pemakaian", date, { date = it }, Modifier.fillMaxWidth())
            OutlinedTextField(
                hoursText,
                { v -> hoursText = v.filter { it.isDigit() || it == ',' || it == '.' }.take(4) },
                label = { Text("Jumlah jam (kelipatan 0,5)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                reason,
                { reason = it.take(500) },
                label = { Text(if (isInput) "Pekerjaan yang dilakukan" else "Alasan") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            val err = if (date != null) vm.validate(form) else null
            if (err != null) Text(err, color = MaterialTheme.colorScheme.error)
            Button(enabled = date != null && err == null && !vm.busy, onClick = { confirm = true }) { Text("Kirim") }
        }
        PendingList(vm, data, kind)
    }
    if (confirm) {
        ConfirmDialog(
            "Kirim ${kind.label.lowercase()}?",
            "${fmt(date!!)} · ${fmtNum(hours ?: 0.0)} jam",
            "Kirim",
            { vm.submit(form) { date = null; hoursText = ""; reason = "" } },
            { confirm = false },
        )
    }
}

// ================================================================== APPROVAL

@Composable
fun ApprovalScreen(vm: AppViewModel, data: AppData) {
    ScreenColumn {
        if (!data.isApprover) {
            Text("Anda tidak terdaftar sebagai atasan penyetuju.")
            return@ScreenColumn
        }
        Text("${data.toApprove.size} pengajuan menunggu keputusan Anda", style = MaterialTheme.typography.titleMedium)
        if (data.toApprove.isEmpty()) Text("Semua pengajuan sudah diproses. 👍")
        data.toApprove.forEach { s -> ApprovalCard(vm, data, s) }
    }
}

@Composable
private fun ApprovalCard(vm: AppViewModel, data: AppData, s: Submission) {
    var comment by remember(s.id) { mutableStateOf("") }
    var pending by remember(s.id) { mutableStateOf<Boolean?>(null) }
    SubmissionCard(s, showRequester = true, requesterName = data.nameOf(s.requesterEmail), actions = {
        OutlinedTextField(
            comment,
            { comment = it.take(500) },
            label = { Text("Catatan (wajib bila ditolak)") },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pending = true }, enabled = !vm.busy) { Text("Setujui") }
            Button(
                onClick = { pending = false },
                enabled = !vm.busy && comment.trim().length >= 5,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text("Tolak") }
        }
    })
    pending?.let { approve ->
        ConfirmDialog(
            if (approve) "Setujui pengajuan?" else "Tolak pengajuan?",
            "${data.nameOf(s.requesterEmail)} · ${s.kind.label} ${fmtRange(s.start, s.end)} (${fmtNum(s.value)} ${s.kind.unit})",
            if (approve) "Setujui" else "Tolak",
            { vm.decide(s, approve, comment) },
            { pending = null },
        )
    }
}

// ================================================================== HISTORY

@Composable
fun HistoryScreen(vm: AppViewModel, data: AppData) {
    val tabs = buildList {
        add("Pengajuan saya")
        if (data.isApprover) add("Yang saya proses")
    }
    var tab by rememberSaveable { mutableStateOf(tabs.first()) }
    var filter by rememberSaveable { mutableStateOf("Semua") }
    val kinds = mapOf("Semua" to null, "Cuti" to Kind.LEAVE, "Lembur" to Kind.COMP_INPUT, "Kompensasi" to Kind.COMP_REQUEST)

    ScreenColumn {
        if (tabs.size > 1) ChoiceChips(tabs, tab) { tab = it }
        ChoiceChips(kinds.keys.toList(), filter) { filter = it }
        val source = if (tab == "Pengajuan saya") data.mine else data.processedByMe
        val list = source.filter { kinds[filter] == null || it.kind == kinds[filter] }
        if (list.isEmpty()) Text("Belum ada riwayat.")
        list.forEach { s ->
            SubmissionCard(s, showRequester = tab != "Pengajuan saya", requesterName = data.nameOf(s.requesterEmail))
        }
    }
}

// ================================================================== KALENDER TIM

@Composable
fun CalendarScreen(data: AppData) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
    val holidays = data.holidays.associateBy { it.date }
    fun onDay(d: LocalDate) = data.teamApproved.filter { !d.isBefore(it.start) && !d.isAfter(it.end) }

    ScreenColumn {
        Text(
            if (data.isApprover) "Cuti yang disetujui untuk Anda dan tim Anda." else "Cuti Anda yang sudah disetujui.",
            style = MaterialTheme.typography.bodyMedium,
        )
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Filled.ChevronLeft, "Bulan sebelumnya") }
                Text(
                    month.format(DateTimeFormatter.ofPattern("MMMM yyyy", ID)),
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Filled.ChevronRight, "Bulan berikutnya") }
            }
            Row {
                DayOfWeek.entries.forEach {
                    Text(
                        it.getDisplayName(TextStyle.SHORT, ID),
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            val first = month.atDay(1)
            val offset = first.dayOfWeek.value - 1
            val cells = offset + month.lengthOfMonth()
            val rows = (cells + 6) / 7
            for (r in 0 until rows) {
                Row {
                    for (c in 0 until 7) {
                        val idx = r * 7 + c - offset
                        Box(Modifier.weight(1f).aspectRatio(1.2f).padding(2.dp)) {
                            if (idx in 0 until month.lengthOfMonth()) {
                                val d = month.atDay(idx + 1)
                                val count = onDay(d).size
                                val isHoliday = d in holidays || d.dayOfWeek.value >= 6
                                val isSel = d == selected
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .border(
                                            if (isSel) 2.dp else 0.dp,
                                            if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            MaterialTheme.shapes.small,
                                        )
                                        .clickable { selected = d }
                                        .padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        "${d.dayOfMonth}",
                                        color = if (isHoliday) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (d == LocalDate.now()) FontWeight.Bold else FontWeight.Normal,
                                    )
                                    if (count > 0) Text("● $count", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
        selected?.let { d ->
            SectionCard(fmt(d)) {
                holidays[d]?.let { Text("🎉 ${it.name}", color = MaterialTheme.colorScheme.error) }
                val list = onDay(d)
                if (list.isEmpty()) Text("Tidak ada yang cuti.")
                list.forEach {
                    Text("• ${data.nameOf(it.requesterEmail)} — ${if (it.kind == Kind.LEAVE) "Cuti ${it.leaveType}" else "Kompensasi ${fmtNum(it.value)} jam"}")
                }
            }
        }
    }
}

// ================================================================== HARI LIBUR

@Composable
fun HolidaysScreen(data: AppData) {
    var year by remember { mutableStateOf(LocalDate.now().year) }
    ScreenColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { year-- }) { Icon(Icons.Filled.ChevronLeft, "Tahun sebelumnya") }
            Text("$year", style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = { year++ }) { Icon(Icons.Filled.ChevronRight, "Tahun berikutnya") }
        }
        val list = data.holidays.filter { it.date.year == year }
        if (list.isEmpty()) Text("Belum ada data hari libur untuk tahun ini. HR dapat menambahkannya di daftar SharePoint \"CutiHariLibur\".")
        list.forEach { h ->
            SectionCard {
                Text(h.name, fontWeight = FontWeight.SemiBold)
                Text(fmt(h.date), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

// ================================================================== PENGATURAN

@Composable
fun SettingsScreen(vm: AppViewModel, data: AppData, activity: Activity) {
    var confirmOut by remember { mutableStateOf(false) }
    var showSetup by remember { mutableStateOf(false) }
    ScreenColumn {
        if (vm.isDemo) {
            SectionCard("Mode DEMO") {
                Text(
                    "Anda masuk sebagai ${vm.demoAccount?.role}. Semua data adalah contoh, hanya ada di tablet ini, " +
                        "dan kembali seperti semula saat aplikasi ditutup penuh. APK produksi tidak memiliki akun demo.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        SectionCard("Akun") {
            KeyValue("Nama", data.me.name)
            KeyValue("Email", data.me.email)
            KeyValue("Atasan", data.employee?.approver?.let(data::nameOf) ?: "-")
            KeyValue("Peran", if (data.isApprover) "Karyawan & Atasan" else "Karyawan")
            Button(onClick = { confirmOut = true }) { Text("Keluar dari akun") }
        }
        SectionCard("Keamanan aktif") {
            listOf(
                "Login Microsoft 365 (mendukung MFA & Conditional Access); tanpa service account/rahasia di aplikasi",
                "Kunci biometrik/PIN saat dibuka & setelah ${AppConfig.LOCK_TIMEOUT_MS / 1000} detik di latar belakang",
                "Tangkapan & rekam layar diblokir",
                "Hanya koneksi HTTPS ke Microsoft; sertifikat buatan pengguna ditolak",
                "Backup & transfer data aplikasi dinonaktifkan",
                "Keputusan hanya sah dari atasan terdaftar; pengajuan yang diubah setelah diputuskan otomatis tidak berlaku",
            ).forEach { Text("✓ $it", style = MaterialTheme.typography.bodyMedium) }
            OutlinedButton(onClick = { vm.lock() }) { Text("Kunci sekarang") }
        }
        SectionCard("Tentang") {
            KeyValue("Versi", BuildConfig.VERSION_NAME)
            KeyValue("Sumber data", if (vm.isDemo) "Data contoh (DEMO)" else "${AppConfig.spHost}${AppConfig.spSitePath}")
        }
        SectionCard("Admin") {
            TextButton(onClick = { showSetup = !showSetup }) { Text(if (showSetup) "Sembunyikan" else "Tampilkan alat admin") }
            if (showSetup) {
                Text(
                    "Membuat daftar SharePoint yang dibutuhkan (jika belum ada). Membutuhkan akun pemilik situs. " +
                        "Hak akses tiap daftar tetap harus diatur di SharePoint sesuai panduan.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = { vm.provision(activity) }, enabled = !vm.busy) { Text("Siapkan SharePoint") }
                vm.setupLog.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Kirim pertanyaan tentang kebijakan cuti ke HR.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.width(600.dp),
        )
    }
    if (confirmOut) {
        ConfirmDialog("Keluar?", "Anda perlu login ulang untuk memakai aplikasi.", "Keluar", { vm.signOut() }, { confirmOut = false })
    }
}
