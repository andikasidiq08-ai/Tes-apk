package com.tuan.cuti

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Konfigurasi aplikasi. Semua nilai disuntikkan saat build oleh GitHub Actions.
 *
 * PENTING: tidak ada rahasia di sini. Aplikasi ini adalah "public client" —
 * tidak ada client secret, sertifikat, maupun service account di dalam APK.
 * Setiap pengguna masuk dengan akun Microsoft 365-nya sendiri.
 */
object AppConfig {
    val tenantId: String = BuildConfig.TENANT_ID
    val clientId: String = BuildConfig.CLIENT_ID
    val spHost: String = BuildConfig.SP_HOST
    val spSitePath: String = BuildConfig.SP_SITE
    val signatureHash: String = BuildConfig.SIG_HASH

    val isConfigured: Boolean
        get() = tenantId.isNotEmpty() && clientId.isNotEmpty() && spHost.isNotEmpty() &&
            spSitePath.isNotEmpty() && signatureHash != "belum-dikonfigurasi"

    /** Izin minimum untuk pemakaian harian (atas nama pengguna, bukan aplikasi). */
    val graphScopes = listOf(
        "https://graph.microsoft.com/User.Read",
        "https://graph.microsoft.com/Sites.ReadWrite.All",
    )

    /** Hanya diminta saat admin menekan "Siapkan SharePoint". */
    val setupScopes = listOf("https://graph.microsoft.com/Sites.Manage.All")

    /** Aplikasi terkunci lagi jika ditinggal di latar belakang lebih dari ini. */
    const val LOCK_TIMEOUT_MS = 60_000L

    fun msalConfigJson(packageName: String): String {
        val redirect = "msauth://$packageName/" + URLEncoder.encode(signatureHash, "UTF-8")
        val authority = JSONObject()
            .put("type", "AAD")
            .put("default", true)
            .put(
                "audience",
                JSONObject().put("type", "AzureADMyOrg").put("tenant_id", tenantId),
            )
        return JSONObject()
            .put("client_id", clientId)
            .put("authorization_user_agent", "DEFAULT")
            .put("redirect_uri", redirect)
            .put("account_mode", "SINGLE")
            .put("broker_redirect_uri_registered", true)
            .put("authorities", JSONArray().put(authority))
            .toString()
    }
}
