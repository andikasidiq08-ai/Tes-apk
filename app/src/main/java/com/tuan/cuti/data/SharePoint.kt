package com.tuan.cuti.data

import com.tuan.cuti.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class GraphException(val code: Int, message: String) : Exception(message)

/**
 * Klien HTTP minimal untuk Microsoft Graph.
 * Hanya boleh menghubungi https://graph.microsoft.com — URL lain ditolak.
 */
class GraphClient(private val tokenProvider: suspend () -> String) {
    private val json = "application/json".toMediaType()

    suspend fun get(url: String): JSONObject = exec("GET", url, null)
    suspend fun post(url: String, body: JSONObject): JSONObject = exec("POST", url, body)
    suspend fun patch(url: String, body: JSONObject): JSONObject = exec("PATCH", url, body)
    suspend fun delete(url: String): JSONObject = exec("DELETE", url, null)

    private suspend fun exec(method: String, url: String, body: JSONObject?): JSONObject {
        require(url.startsWith(BASE + "/")) { "URL tidak diizinkan" }
        val token = tokenProvider()
        val reqBody: RequestBody? = body?.toString()?.toRequestBody(json)
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .method(method, reqBody)
            .build()
        return withContext(Dispatchers.IO) {
            http.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (!r.isSuccessful) throw GraphException(r.code, errorMessage(r.code, text))
                if (text.isBlank()) JSONObject() else JSONObject(text)
            }
        }
    }

    private fun errorMessage(code: Int, text: String): String {
        val detail = runCatching { JSONObject(text).getJSONObject("error").optString("message") }
            .getOrNull().orEmpty().take(200)
        return when (code) {
            401 -> "Sesi tidak sah. Silakan masuk ulang."
            403 -> "Akses ditolak oleh SharePoint. Hubungi admin untuk izin."
            404 -> "Data/daftar SharePoint tidak ditemukan. $detail"
            429, 503 -> "Server sedang sibuk. Coba lagi sebentar."
            else -> "Kesalahan server ($code). $detail"
        }
    }

    companion object {
        const val BASE = "https://graph.microsoft.com/v1.0"
        private val http = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
    }
}

/** Satu baris (item) daftar SharePoint. Pembuat item diisi oleh server dan tidak bisa dipalsukan via aplikasi. */
data class SpItem(
    val id: String,
    val createdByEmail: String,
    val createdByName: String,
    val created: String,
    val lastModified: String,
    val fields: JSONObject,
)

/** Sumber data. Produksi = SharePoint; versi demo = data contoh di memori. */
interface DataSource {
    suspend fun me(): JSONObject
    suspend fun items(list: String): List<SpItem>
    suspend fun create(list: String, fields: JSONObject): SpItem
    suspend fun update(list: String, id: String, fields: JSONObject)
    suspend fun delete(list: String, id: String)
}

class SharePoint(private val graph: GraphClient) : DataSource {
    private var siteId: String? = null

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    suspend fun site(): String {
        siteId?.let { return it }
        val r = graph.get("${GraphClient.BASE}/sites/${AppConfig.spHost}:${AppConfig.spSitePath}?\$select=id")
        return r.getString("id").also { siteId = it }
    }

    private suspend fun listUrl(list: String) = "${GraphClient.BASE}/sites/${site()}/lists/${enc(list)}"

    override suspend fun me(): JSONObject =
        graph.get("${GraphClient.BASE}/me?\$select=displayName,mail,userPrincipalName")

    override suspend fun items(list: String): List<SpItem> {
        val out = mutableListOf<SpItem>()
        var url: String? = "${listUrl(list)}/items?\$expand=fields&\$top=500"
        var guard = 0
        while (url != null && guard++ < 50) {
            val r = graph.get(url)
            val arr = r.optJSONArray("value") ?: JSONArray()
            for (i in 0 until arr.length()) out += parse(arr.getJSONObject(i))
            url = r.optString("@odata.nextLink").takeIf { it.startsWith(GraphClient.BASE) }
        }
        return out
    }

    override suspend fun create(list: String, fields: JSONObject): SpItem =
        parse(graph.post("${listUrl(list)}/items", JSONObject().put("fields", fields)))

    override suspend fun update(list: String, id: String, fields: JSONObject) {
        graph.patch("${listUrl(list)}/items/${enc(id)}/fields", fields)
    }

    override suspend fun delete(list: String, id: String) {
        graph.delete("${listUrl(list)}/items/${enc(id)}")
    }

    private fun parse(o: JSONObject): SpItem {
        val user = o.optJSONObject("createdBy")?.optJSONObject("user")
        return SpItem(
            id = o.optString("id"),
            createdByEmail = user?.optString("email").orEmpty().trim().lowercase(),
            createdByName = user?.optString("displayName").orEmpty(),
            created = o.optString("createdDateTime"),
            lastModified = o.optString("lastModifiedDateTime"),
            fields = o.optJSONObject("fields") ?: JSONObject(),
        )
    }

    // ------------------------------------------------------------------
    // Penyiapan (khusus admin): membuat daftar & kolom bila belum ada.
    // Hak akses daftar tetap WAJIB diatur manual di SharePoint (lihat PANDUAN-SETUP.md).
    // ------------------------------------------------------------------
    suspend fun provision(onProgress: (String) -> Unit) {
        val base = "${GraphClient.BASE}/sites/${site()}/lists"
        for ((name, cols) in Schema.lists) {
            val exists = try {
                graph.get("$base/${enc(name)}?\$select=id"); true
            } catch (e: GraphException) {
                if (e.code == 404) false else throw e
            }
            if (exists) {
                onProgress("✓ $name sudah ada")
                continue
            }
            val columns = JSONArray()
            cols.forEach { columns.put(it.toJson()) }
            graph.post(
                base,
                JSONObject()
                    .put("displayName", name)
                    .put("columns", columns)
                    .put("list", JSONObject().put("template", "genericList")),
            )
            onProgress("＋ $name dibuat")
        }
    }
}

/** Definisi daftar SharePoint yang dipakai aplikasi. */
object Lists {
    const val EMPLOYEES = "CutiKaryawan"
    const val PLANS = "CutiRencana"
    const val LEAVE = "CutiPengajuan"
    const val COMP_INPUT = "CutiLemburInput"
    const val COMP_REQUEST = "CutiLemburPengajuan"
    const val DECISIONS = "CutiKeputusan"
    const val HOLIDAYS = "CutiHariLibur"
}

data class Col(val name: String, val type: String) {
    fun toJson(): JSONObject {
        val o = JSONObject().put("name", name)
        when (type) {
            "text" -> o.put("text", JSONObject())
            "note" -> o.put("text", JSONObject().put("allowMultipleLines", true))
            "number" -> o.put("number", JSONObject())
            "bool" -> o.put("boolean", JSONObject())
        }
        return o
    }
}

object Schema {
    private val submission = listOf(
        Col("LeaveType", "text"), Col("StartDate", "text"), Col("EndDate", "text"),
        Col("Value", "number"), Col("Reason", "note"), Col("ApproverEmail", "text"),
        Col("RequesterEmail", "text"), Col("Cancelled", "bool"),
    )
    val lists: Map<String, List<Col>> = linkedMapOf(
        Lists.EMPLOYEES to listOf(
            Col("EmployeeEmail", "text"), Col("EmployeeName", "text"),
            Col("ApproverEmail", "text"), Col("AnnualQuota", "number"),
        ),
        Lists.HOLIDAYS to listOf(Col("HolidayDate", "text")),
        Lists.PLANS to listOf(
            Col("StartDate", "text"), Col("EndDate", "text"),
            Col("LeaveType", "text"), Col("Note", "note"),
        ),
        Lists.LEAVE to submission,
        Lists.COMP_INPUT to submission,
        Lists.COMP_REQUEST to submission,
        Lists.DECISIONS to listOf(
            Col("RefList", "text"), Col("RefId", "text"), Col("Decision", "text"),
            Col("Comment", "note"), Col("RefModified", "text"), Col("SnapStart", "text"),
            Col("SnapEnd", "text"), Col("SnapValue", "number"),
        ),
    )
}
