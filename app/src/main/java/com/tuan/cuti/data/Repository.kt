package com.tuan.cuti.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

/**
 * Aturan bisnis sistem cuti.
 *
 * Prinsip keamanan data:
 * - Identitas pengaju = "Created By" item SharePoint (diisi server), BUKAN isian dari aplikasi.
 * - Keputusan hanya sah jika dibuat oleh atasan yang terdaftar di daftar CutiKaryawan
 *   (yang hanya bisa diubah admin/HR), dan pembuatnya bukan si pengaju sendiri.
 * - Jika pengajuan diubah SETELAH diputuskan, keputusan otomatis tidak berlaku.
 */
class Repository(private val sp: SharePoint) {

    suspend fun load(): AppData = coroutineScope {
        val meD = async { sp.me() }
        val empD = async { sp.items(Lists.EMPLOYEES) }
        val holD = async { sp.items(Lists.HOLIDAYS) }
        val planD = async { sp.items(Lists.PLANS) }
        val leaveD = async { sp.items(Lists.LEAVE) }
        val compInD = async { sp.items(Lists.COMP_INPUT) }
        val compReqD = async { sp.items(Lists.COMP_REQUEST) }
        val decD = async { sp.items(Lists.DECISIONS) }

        val meJson = meD.await()
        val me = Me(
            name = meJson.optString("displayName"),
            emails = listOf(meJson.optString("mail"), meJson.optString("userPrincipalName"))
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() && it != "null" }
                .toCollection(LinkedHashSet()),
        )

        val employees = empD.await().mapNotNull { it.toEmployee() }.associateBy { it.email }
        val holidays = holD.await().mapNotNull { it.toHoliday() }.sortedBy { it.date }
        val decisions = decD.await().map { it.toDecision() }
            .groupBy { it.refList to it.refId }

        val raw = leaveD.await().mapNotNull { it.toSubmission(Kind.LEAVE) } +
            compInD.await().mapNotNull { it.toSubmission(Kind.COMP_INPUT) } +
            compReqD.await().mapNotNull { it.toSubmission(Kind.COMP_REQUEST) }
        val all = raw.map { resolveStatus(it, employees, decisions[it.kind.list to it.id].orEmpty()) }

        val myEmployee = me.emails.firstNotNullOfOrNull { employees[it] }
        val mine = all.filter { me.isMe(it.requesterEmail) }.sortedByDescending { it.created }
        val isApprover = employees.values.any { me.isMe(it.approver) }
        val subordinates = all.filter {
            !me.isMe(it.requesterEmail) && me.isMe(employees[it.requesterEmail]?.approver)
        }

        val plans = planD.await()
            .filter { me.isMe(it.createdByEmail) }
            .mapNotNull { it.toPlan() }
            .sortedBy { it.start }

        AppData(
            me = me,
            employee = myEmployee,
            employees = employees,
            holidays = holidays,
            mine = mine,
            toApprove = subordinates.filter { it.status == Status.PENDING }.sortedBy { it.created },
            processedByMe = all.filter { me.isMe(it.decision?.deciderEmail) }
                .sortedByDescending { it.decision?.created },
            teamApproved = (subordinates + mine).filter {
                it.status == Status.APPROVED && it.kind != Kind.COMP_INPUT
            },
            plans = plans,
            balance = balance(mine, myEmployee),
            isApprover = isApprover,
        )
    }

    private fun resolveStatus(
        s: Submission,
        employees: Map<String, Employee>,
        decisions: List<Decision>,
    ): Submission {
        if (s.cancelled) return s.copy(status = Status.CANCELLED, decision = decisions.firstOrNull())
        val approver = employees[s.requesterEmail]?.approver
        val valid = decisions
            .filter { approver != null && it.deciderEmail == approver && it.deciderEmail != s.requesterEmail }
            .minByOrNull { it.created }
        if (valid == null) {
            val note = if (decisions.isNotEmpty()) "Ada keputusan dari pihak yang tidak berwenang (diabaikan)." else ""
            return s.copy(status = Status.PENDING, note = note)
        }
        if (valid.refModified != s.lastModified) {
            return s.copy(
                status = Status.INVALID,
                decision = valid,
                note = "Pengajuan diubah setelah diputuskan, sehingga keputusan tidak berlaku.",
            )
        }
        return s.copy(status = if (valid.approved) Status.APPROVED else Status.REJECTED, decision = valid)
    }

    private fun balance(mine: List<Submission>, emp: Employee?): Balance {
        val year = LocalDate.now().year
        fun sum(kind: Kind, st: Status, annualOnly: Boolean = false) = mine.filter {
            it.kind == kind && it.status == st &&
                (!annualOnly || (it.leaveType == LeaveTypes.ANNUAL && it.start.year == year))
        }.sumOf { it.value }
        return Balance(
            year = year,
            annualQuota = emp?.quota ?: 0.0,
            annualUsed = sum(Kind.LEAVE, Status.APPROVED, annualOnly = true),
            annualPending = sum(Kind.LEAVE, Status.PENDING, annualOnly = true),
            compEarned = sum(Kind.COMP_INPUT, Status.APPROVED),
            compUsed = sum(Kind.COMP_REQUEST, Status.APPROVED),
            compPending = sum(Kind.COMP_REQUEST, Status.PENDING),
        )
    }

    // ------------------------------------------------------------------ validasi

    fun workDays(start: LocalDate, end: LocalDate, holidays: List<Holiday>): Int {
        if (end.isBefore(start)) return 0
        val off = holidays.map { it.date }.toSet()
        var d = start
        var n = 0
        while (!d.isAfter(end)) {
            if (d.dayOfWeek != DayOfWeek.SATURDAY && d.dayOfWeek != DayOfWeek.SUNDAY && d !in off) n++
            d = d.plusDays(1)
        }
        return n
    }

    /** Mengembalikan pesan kesalahan, atau null jika valid. */
    fun validate(data: AppData, f: SubmissionForm): String? {
        val emp = data.employee
            ?: return "Akun Anda belum terdaftar di daftar karyawan (CutiKaryawan). Hubungi HR."
        if (emp.approver.isBlank()) return "Atasan Anda belum diatur. Hubungi HR."
        if (data.me.isMe(emp.approver)) return "Atasan Anda tidak boleh diri sendiri. Hubungi HR."
        val start = f.start ?: return "Tanggal mulai wajib diisi."
        val end = f.end ?: start
        val today = LocalDate.now()
        if (end.isBefore(start)) return "Tanggal selesai tidak boleh sebelum tanggal mulai."
        if (ChronoUnit.DAYS.between(start, end) > 90) return "Rentang maksimal 90 hari."
        if (start.isAfter(today.plusYears(1))) return "Maksimal diajukan 1 tahun ke depan."
        val reason = clean(f.reason)
        if (reason.length < 5) return "Alasan/keterangan minimal 5 karakter."

        when (f.kind) {
            Kind.LEAVE -> {
                if (f.leaveType !in LeaveTypes.all) return "Jenis cuti tidak valid."
                if (start.isBefore(today.minusDays(30))) return "Tanggal mulai terlalu jauh di masa lalu."
                val days = workDays(start, end, data.holidays)
                if (days <= 0) return "Rentang tanggal tidak mengandung hari kerja."
                if (f.leaveType == LeaveTypes.ANNUAL) {
                    if (start.year != end.year) return "Cuti tahunan tidak boleh melewati pergantian tahun. Pisahkan menjadi dua pengajuan."
                    if (start.year == data.balance.year && days > data.balance.annualAvailable) {
                        return "Sisa cuti tahunan tidak cukup (sisa ${fmtNum(data.balance.annualAvailable)} hari, diminta $days hari)."
                    }
                }
                if (overlaps(data, start, end)) return "Tanggal bertabrakan dengan pengajuan Anda yang lain."
            }
            Kind.COMP_INPUT -> {
                val h = f.hours ?: return "Jumlah jam wajib diisi."
                if (start.isAfter(today)) return "Tanggal lembur tidak boleh di masa depan."
                if (start.isBefore(today.minusDays(60))) return "Lembur lebih dari 60 hari lalu tidak dapat diinput."
                if (h < 0.5 || h > 12 || (h * 2) % 1.0 != 0.0) return "Jam lembur 0,5–12 jam, kelipatan 0,5."
                val dup = data.mine.any {
                    it.kind == Kind.COMP_INPUT && it.start == start &&
                        it.status in setOf(Status.PENDING, Status.APPROVED)
                }
                if (dup) return "Lembur untuk tanggal ini sudah diinput."
            }
            Kind.COMP_REQUEST -> {
                val h = f.hours ?: return "Jumlah jam wajib diisi."
                if (start.isBefore(today)) return "Tanggal pemakaian tidak boleh di masa lalu."
                if (h < 0.5 || h > 8 || (h * 2) % 1.0 != 0.0) return "Jam kompensasi 0,5–8 jam, kelipatan 0,5."
                if (h > data.balance.compAvailable) {
                    return "Saldo waktu kompensasi tidak cukup (sisa ${fmtNum(data.balance.compAvailable)} jam)."
                }
                if (overlaps(data, start, start)) return "Tanggal bertabrakan dengan pengajuan Anda yang lain."
            }
        }
        return null
    }

    private fun overlaps(data: AppData, s: LocalDate, e: LocalDate) = data.mine.any {
        it.kind != Kind.COMP_INPUT &&
            it.status in setOf(Status.PENDING, Status.APPROVED) &&
            !(e.isBefore(it.start) || s.isAfter(it.end))
    }

    // ------------------------------------------------------------------ aksi

    suspend fun submit(data: AppData, f: SubmissionForm) {
        val emp = requireNotNull(data.employee)
        val start = requireNotNull(f.start)
        val end = if (f.kind == Kind.LEAVE) (f.end ?: start) else start
        val value = if (f.kind == Kind.LEAVE) workDays(start, end, data.holidays).toDouble() else requireNotNull(f.hours)
        val type = if (f.kind == Kind.LEAVE) f.leaveType else f.kind.label
        sp.create(
            f.kind.list,
            JSONObject()
                .put("Title", "${f.kind.label} - ${data.me.name} - $start".take(250))
                .put("LeaveType", type)
                .put("StartDate", start.toString())
                .put("EndDate", end.toString())
                .put("Value", value)
                .put("Reason", clean(f.reason))
                .put("ApproverEmail", emp.approver)
                .put("RequesterEmail", data.me.email)
                .put("Cancelled", false),
        )
    }

    suspend fun cancel(data: AppData, s: Submission) {
        require(data.me.isMe(s.requesterEmail)) { "Hanya pengaju yang dapat membatalkan." }
        val allowed = s.status == Status.PENDING ||
            (s.status == Status.APPROVED && s.kind != Kind.COMP_INPUT && s.start.isAfter(LocalDate.now()))
        require(allowed) { "Pengajuan ini tidak dapat dibatalkan." }
        sp.update(s.kind.list, s.id, JSONObject().put("Cancelled", true))
    }

    suspend fun decide(data: AppData, s: Submission, approve: Boolean, comment: String) {
        require(!data.me.isMe(s.requesterEmail)) { "Anda tidak dapat memproses pengajuan sendiri." }
        require(data.me.isMe(data.employees[s.requesterEmail]?.approver)) { "Anda bukan atasan pengaju ini." }
        require(s.status == Status.PENDING) { "Pengajuan sudah diproses." }
        val c = clean(comment)
        require(approve || c.length >= 5) { "Alasan penolakan minimal 5 karakter." }
        sp.create(
            Lists.DECISIONS,
            JSONObject()
                .put("Title", "${if (approve) "Disetujui" else "Ditolak"} - ${s.kind.label} #${s.id}".take(250))
                .put("RefList", s.kind.list)
                .put("RefId", s.id)
                .put("Decision", if (approve) "Approved" else "Rejected")
                .put("Comment", c)
                .put("RefModified", s.lastModified)
                .put("SnapStart", s.start.toString())
                .put("SnapEnd", s.end.toString())
                .put("SnapValue", s.value),
        )
    }

    suspend fun addPlan(start: LocalDate, end: LocalDate, type: String, note: String) {
        require(!end.isBefore(start)) { "Tanggal selesai tidak boleh sebelum tanggal mulai." }
        require(type in LeaveTypes.all) { "Jenis cuti tidak valid." }
        sp.create(
            Lists.PLANS,
            JSONObject()
                .put("Title", "Rencana $type $start")
                .put("StartDate", start.toString())
                .put("EndDate", end.toString())
                .put("LeaveType", type)
                .put("Note", clean(note)),
        )
    }

    suspend fun deletePlan(p: Plan) = sp.delete(Lists.PLANS, p.id)

    companion object {
        /** Buang karakter kontrol & batasi panjang isian bebas. */
        fun clean(s: String): String =
            s.filter { it == '\n' || !it.isISOControl() }.trim().take(500)

        fun fmtNum(d: Double): String =
            if (d % 1.0 == 0.0) d.toLong().toString() else String.format(java.util.Locale("id", "ID"), "%.1f", d)
    }
}

// ---------------------------------------------------------------- parsing

private fun JSONObject.str(k: String): String =
    if (isNull(k)) "" else optString(k, "").trim()

private fun date(s: String): LocalDate? = try {
    LocalDate.parse(s.take(10))
} catch (_: DateTimeParseException) {
    null
}

private fun SpItem.toEmployee(): Employee? {
    val email = fields.str("EmployeeEmail").lowercase()
    if (email.isEmpty()) return null
    return Employee(
        email = email,
        name = fields.str("EmployeeName").ifEmpty { fields.str("Title") },
        approver = fields.str("ApproverEmail").lowercase(),
        quota = fields.optDouble("AnnualQuota", 12.0).takeUnless { it.isNaN() } ?: 12.0,
    )
}

private fun SpItem.toHoliday(): Holiday? =
    date(fields.str("HolidayDate"))?.let { Holiday(it, fields.str("Title")) }

private fun SpItem.toPlan(): Plan? {
    val s = date(fields.str("StartDate")) ?: return null
    return Plan(id, s, date(fields.str("EndDate")) ?: s, fields.str("LeaveType"), fields.str("Note"))
}

private fun SpItem.toDecision() = Decision(
    id = id,
    refList = fields.str("RefList"),
    refId = fields.str("RefId"),
    approved = fields.str("Decision") == "Approved",
    comment = fields.str("Comment"),
    deciderEmail = createdByEmail,
    deciderName = createdByName,
    created = created,
    refModified = fields.str("RefModified"),
)

private fun SpItem.toSubmission(kind: Kind): Submission? {
    val s = date(fields.str("StartDate")) ?: return null
    val v = fields.optDouble("Value", 0.0)
    return Submission(
        kind = kind,
        id = id,
        requesterEmail = createdByEmail,
        requesterName = createdByName,
        created = created,
        lastModified = lastModified,
        leaveType = fields.str("LeaveType"),
        start = s,
        end = date(fields.str("EndDate")) ?: s,
        value = if (v.isNaN()) 0.0 else v,
        reason = fields.str("Reason"),
        cancelled = fields.optBoolean("Cancelled", false),
    )
}
