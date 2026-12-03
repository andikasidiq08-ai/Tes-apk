package com.tuan.cuti.demo

import com.tuan.cuti.data.DataSource
import com.tuan.cuti.data.DemoAccount
import com.tuan.cuti.data.DemoBackend
import com.tuan.cuti.data.Lists
import com.tuan.cuti.data.SpItem
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.security.MessageDigest
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Backend DEMO: semua data adalah contoh dan hanya ada di memori tablet.
 * Data kembali seperti semula setiap aplikasi ditutup penuh.
 */
internal object DemoBackendImpl : DemoBackend {
    private class User(val acc: DemoAccount, val hash: ByteArray)

    private fun sha(s: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())

    private val users = listOf(
        User(DemoAccount("superadmin", "Super Admin (HR)", "admin@demo.local", "Super Admin / HR"), sha("Admin#2026")),
        User(DemoAccount("atasan", "Rina Wulandari", "rina@demo.local", "Atasan"), sha("Atasan#2026")),
        User(DemoAccount("karyawan", "Budi Santoso", "budi@demo.local", "Karyawan"), sha("Karyawan#2026")),
    )

    override val accounts: List<DemoAccount> = users.map { it.acc }

    override fun login(username: String, password: String): DemoAccount? {
        val u = users.firstOrNull { it.acc.username == username.trim().lowercase() } ?: return null
        return if (MessageDigest.isEqual(u.hash, sha(password))) u.acc else null
    }

    override fun dataSource(account: DemoAccount): DataSource = DemoDataSource(account)
}

private class DemoDataSource(private val acc: DemoAccount) : DataSource {
    override suspend fun me(): JSONObject {
        delay(250)
        return JSONObject().put("displayName", acc.name).put("mail", acc.email).put("userPrincipalName", acc.email)
    }

    override suspend fun items(list: String): List<SpItem> = DemoStore.items(list)

    override suspend fun create(list: String, fields: JSONObject): SpItem {
        delay(300)
        return DemoStore.add(list, acc.email, acc.name, fields, Instant.now())
    }

    override suspend fun update(list: String, id: String, fields: JSONObject) {
        delay(300)
        DemoStore.update(list, id, fields)
    }

    override suspend fun delete(list: String, id: String) {
        delay(200)
        DemoStore.delete(list, id)
    }
}

private object DemoStore {
    private val data = mutableMapOf<String, MutableList<SpItem>>()
    private var nextId = 1

    @Synchronized
    fun items(list: String): List<SpItem> = data[list].orEmpty().map { it.copy(fields = JSONObject(it.fields.toString())) }

    @Synchronized
    fun add(list: String, email: String, name: String, fields: JSONObject, at: Instant): SpItem {
        val ts = at.toString()
        val item = SpItem((nextId++).toString(), email, name, ts, ts, JSONObject(fields.toString()))
        data.getOrPut(list) { mutableListOf() } += item
        return item
    }

    @Synchronized
    fun update(list: String, id: String, fields: JSONObject) {
        val l = data[list] ?: error("Data tidak ditemukan")
        val i = l.indexOfFirst { it.id == id }
        require(i >= 0) { "Data tidak ditemukan" }
        val merged = JSONObject(l[i].fields.toString())
        fields.keys().forEach { k -> merged.put(k, fields.get(k)) }
        l[i] = l[i].copy(fields = merged, lastModified = Instant.now().toString())
    }

    @Synchronized
    fun delete(list: String, id: String) {
        data[list]?.removeAll { it.id == id }
    }

    // ------------------------------------------------------------ data contoh

    private const val ADMIN = "admin@demo.local"
    private const val RINA = "rina@demo.local"
    private const val BUDI = "budi@demo.local"
    private const val SARI = "sari@demo.local"
    private val names = mapOf(ADMIN to "Super Admin (HR)", RINA to "Rina Wulandari", BUDI to "Budi Santoso", SARI to "Sari Dewi")

    init {
        seed()
    }

    private fun ago(days: Long): Instant = Instant.now().minus(days, ChronoUnit.DAYS)

    private fun weekday(d: LocalDate): LocalDate = when (d.dayOfWeek) {
        DayOfWeek.SATURDAY -> d.plusDays(2)
        DayOfWeek.SUNDAY -> d.plusDays(1)
        else -> d
    }

    private fun workDays(s: LocalDate, e: LocalDate): Int {
        var d = s
        var n = 0
        while (!d.isAfter(e)) {
            if (d.dayOfWeek.value < 6) n++
            d = d.plusDays(1)
        }
        return n
    }

    private fun seedAdd(list: String, by: String, fields: JSONObject, at: Instant) =
        add(list, by, names.getValue(by), fields, at)

    private fun sub(
        list: String,
        by: String,
        type: String,
        startOffset: Long,
        lengthDays: Long,
        hours: Double?,
        reason: String,
        approver: String,
        createdDaysAgo: Long,
    ): SpItem {
        val start = weekday(LocalDate.now().plusDays(startOffset))
        val end = start.plusDays(lengthDays)
        val value = hours ?: workDays(start, end).toDouble()
        return seedAdd(
            list,
            by,
            JSONObject()
                .put("Title", "$type - ${names[by]} - $start")
                .put("LeaveType", type)
                .put("StartDate", start.toString())
                .put("EndDate", end.toString())
                .put("Value", value)
                .put("Reason", reason)
                .put("ApproverEmail", approver)
                .put("RequesterEmail", by)
                .put("Cancelled", false),
            ago(createdDaysAgo),
        )
    }

    private fun decide(list: String, item: SpItem, by: String, approve: Boolean, comment: String, daysAgo: Long) {
        seedAdd(
            Lists.DECISIONS,
            by,
            JSONObject()
                .put("Title", "Keputusan #${item.id}")
                .put("RefList", list)
                .put("RefId", item.id)
                .put("Decision", if (approve) "Approved" else "Rejected")
                .put("Comment", comment)
                .put("RefModified", item.lastModified)
                .put("SnapStart", item.fields.optString("StartDate"))
                .put("SnapEnd", item.fields.optString("EndDate"))
                .put("SnapValue", item.fields.optDouble("Value")),
            ago(daysAgo),
        )
    }

    private fun seed() {
        // Karyawan & atasan
        listOf(
            arrayOf(ADMIN, RINA, "12"),
            arrayOf(RINA, ADMIN, "14"),
            arrayOf(BUDI, RINA, "12"),
            arrayOf(SARI, ADMIN, "12"),
        ).forEach { (email, approver, quota) ->
            seedAdd(
                Lists.EMPLOYEES,
                ADMIN,
                JSONObject()
                    .put("Title", names[email])
                    .put("EmployeeEmail", email)
                    .put("EmployeeName", names[email])
                    .put("ApproverEmail", approver)
                    .put("AnnualQuota", quota.toDouble()),
                ago(200),
            )
        }

        // Hari libur (tanggal tetap)
        val y = LocalDate.now().year
        listOf(y, y + 1).forEach { yr ->
            listOf(
                "$yr-01-01" to "Tahun Baru Masehi",
                "$yr-05-01" to "Hari Buruh Internasional",
                "$yr-06-01" to "Hari Lahir Pancasila",
                "$yr-08-17" to "Hari Kemerdekaan RI",
                "$yr-12-25" to "Hari Raya Natal",
            ).forEach { (d, n) ->
                seedAdd(Lists.HOLIDAYS, ADMIN, JSONObject().put("Title", n).put("HolidayDate", d), ago(200))
            }
        }

        // Pengajuan Budi (atasan: Rina)
        val b1 = sub(Lists.LEAVE, BUDI, "Tahunan", -40, 2, null, "Mudik keluarga", RINA, 50)
        decide(Lists.LEAVE, b1, RINA, true, "Selamat berlibur", 48)
        val b2 = sub(Lists.LEAVE, BUDI, "Sakit", -20, 0, null, "Demam, surat dokter terlampir", RINA, 20)
        decide(Lists.LEAVE, b2, RINA, true, "Semoga lekas sembuh", 19)
        val b3 = sub(Lists.LEAVE, BUDI, "Alasan Penting", -60, 0, null, "Urusan pribadi", RINA, 65)
        decide(Lists.LEAVE, b3, RINA, false, "Bertepatan dengan audit, mohon ajukan tanggal lain", 64)
        sub(Lists.LEAVE, BUDI, "Tahunan", 7, 2, null, "Menghadiri pernikahan saudara", RINA, 1)
        val b5 = sub(Lists.COMP_INPUT, BUDI, "Input Lembur", -5, 0, 4.0, "Lembur closing bulanan", RINA, 4)
        decide(Lists.COMP_INPUT, b5, RINA, true, "", 3)
        sub(Lists.COMP_INPUT, BUDI, "Input Lembur", -2, 0, 3.0, "Support migrasi server", RINA, 1)

        // Pengajuan Sari (atasan: Super Admin)
        val s1 = sub(Lists.LEAVE, SARI, "Tahunan", 3, 1, null, "Acara keluarga", ADMIN, 10)
        decide(Lists.LEAVE, s1, ADMIN, true, "Disetujui", 9)
        sub(Lists.LEAVE, SARI, "Tahunan", 14, 4, null, "Liburan akhir tahun", ADMIN, 2)

        // Pengajuan Rina (atasan: Super Admin)
        val r1 = sub(Lists.LEAVE, RINA, "Tahunan", 21, 0, null, "Keperluan keluarga", ADMIN, 6)
        decide(Lists.LEAVE, r1, ADMIN, true, "", 5)
        sub(Lists.COMP_INPUT, RINA, "Input Lembur", -3, 0, 2.0, "Review laporan kuartal", ADMIN, 2)

        // Rencana Budi
        val ps = weekday(LocalDate.now().plusDays(60))
        seedAdd(
            Lists.PLANS,
            BUDI,
            JSONObject()
                .put("Title", "Rencana Tahunan $ps")
                .put("StartDate", ps.toString())
                .put("EndDate", ps.plusDays(4).toString())
                .put("LeaveType", "Tahunan")
                .put("Note", "Liburan keluarga"),
            ago(15),
        )
    }
}
