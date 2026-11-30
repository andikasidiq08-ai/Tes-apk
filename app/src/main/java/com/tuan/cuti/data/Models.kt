package com.tuan.cuti.data

import java.time.LocalDate

enum class Kind(val list: String, val label: String, val unit: String) {
    LEAVE(Lists.LEAVE, "Cuti", "hari"),
    COMP_INPUT(Lists.COMP_INPUT, "Input Lembur", "jam"),
    COMP_REQUEST(Lists.COMP_REQUEST, "Pakai Waktu Kompensasi", "jam"),
}

enum class Status(val label: String) {
    PENDING("Menunggu"),
    APPROVED("Disetujui"),
    REJECTED("Ditolak"),
    CANCELLED("Dibatalkan"),
    INVALID("Tidak valid"),
}

object LeaveTypes {
    const val ANNUAL = "Tahunan"
    val all = listOf(ANNUAL, "Sakit", "Melahirkan", "Alasan Penting", "Tanpa Gaji")
}

data class Me(val name: String, val emails: Set<String>) {
    val email: String get() = emails.firstOrNull().orEmpty()
    fun isMe(e: String?) = e != null && e.trim().lowercase() in emails
}

data class Employee(val email: String, val name: String, val approver: String, val quota: Double)

data class Holiday(val date: LocalDate, val name: String)

data class Plan(val id: String, val start: LocalDate, val end: LocalDate, val type: String, val note: String)

data class Decision(
    val id: String,
    val refList: String,
    val refId: String,
    val approved: Boolean,
    val comment: String,
    val deciderEmail: String,
    val deciderName: String,
    val created: String,
    val refModified: String,
)

data class Submission(
    val kind: Kind,
    val id: String,
    val requesterEmail: String,
    val requesterName: String,
    val created: String,
    val lastModified: String,
    val leaveType: String,
    val start: LocalDate,
    val end: LocalDate,
    val value: Double,
    val reason: String,
    val cancelled: Boolean,
    val status: Status = Status.PENDING,
    val decision: Decision? = null,
    val note: String = "",
)

data class Balance(
    val year: Int,
    val annualQuota: Double,
    val annualUsed: Double,
    val annualPending: Double,
    val compEarned: Double,
    val compUsed: Double,
    val compPending: Double,
) {
    val annualAvailable get() = annualQuota - annualUsed - annualPending
    val compAvailable get() = compEarned - compUsed - compPending
}

data class AppData(
    val me: Me,
    val employee: Employee?,
    val employees: Map<String, Employee>,
    val holidays: List<Holiday>,
    val mine: List<Submission>,
    val toApprove: List<Submission>,
    val processedByMe: List<Submission>,
    val teamApproved: List<Submission>,
    val plans: List<Plan>,
    val balance: Balance,
    val isApprover: Boolean,
) {
    fun nameOf(email: String): String = employees[email.lowercase()]?.name?.ifBlank { null } ?: email
}

data class SubmissionForm(
    val kind: Kind,
    val leaveType: String,
    val start: LocalDate?,
    val end: LocalDate?,
    val hours: Double?,
    val reason: String,
)
