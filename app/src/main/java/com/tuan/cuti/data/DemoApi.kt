package com.tuan.cuti.data

/** Akun pada APK DEMO. Tidak ada implementasinya di APK produksi. */
data class DemoAccount(val username: String, val name: String, val email: String, val role: String)

interface DemoBackend {
    val accounts: List<DemoAccount>
    fun login(username: String, password: String): DemoAccount?
    fun dataSource(account: DemoAccount): DataSource
}
