package com.tuan.cuti

import android.app.Activity
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.microsoft.identity.client.exception.MsalUiRequiredException
import com.tuan.cuti.auth.AuthManager
import com.tuan.cuti.auth.LoginCancelledException
import com.tuan.cuti.auth.NotSignedInException
import com.tuan.cuti.data.AppData
import com.tuan.cuti.data.DemoAccount
import com.tuan.cuti.data.GraphClient
import com.tuan.cuti.data.GraphException
import com.tuan.cuti.data.Plan
import com.tuan.cuti.data.Repository
import com.tuan.cuti.data.SharePoint
import com.tuan.cuti.data.Submission
import com.tuan.cuti.data.SubmissionForm
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate

sealed interface UiState {
    data object NotConfigured : UiState
    data object Loading : UiState
    data object SignedOut : UiState
    data class Error(val message: String, val needsReauth: Boolean = false) : UiState
    data class Ready(val data: AppData) : UiState
}

enum class Screen(val title: String, val approverOnly: Boolean = false) {
    HOME("Beranda"),
    PLAN("Leave Plan"),
    REQUEST_LEAVE("Request Leave"),
    REQUEST_COMP("Request Compensation Time"),
    INPUT_COMP("Input Compensation Time"),
    APPROVAL("Approval", approverOnly = true),
    HISTORY("History"),
    CALENDAR("Kalender Tim"),
    HOLIDAYS("Hari Libur"),
    SETTINGS("Pengaturan & Keamanan"),
}

/** Data awal untuk form Request Leave (mis. dari Leave Plan). */
data class LeavePrefill(val start: LocalDate, val end: LocalDate, val type: String, val note: String)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    /** Hanya ada di APK DEMO; null di APK produksi. */
    val demo = Backends.demo
    val isDemo get() = demo != null
    var demoAccount by mutableStateOf<DemoAccount?>(null); private set

    private val auth by lazy { AuthManager(app) }
    private var repo: Repository =
        if (demo != null) Repository(demo.dataSource(demo.accounts.first()))
        else Repository(SharePoint(GraphClient { auth.token(AppConfig.graphScopes) }))

    var state by mutableStateOf<UiState>(UiState.Loading); private set
    var screen by mutableStateOf(Screen.HOME)
    var locked by mutableStateOf(true); private set
    var lockError by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null)
    var prefill by mutableStateOf<LeavePrefill?>(null)
    val setupLog = mutableStateListOf<String>()

    private val data get() = (state as? UiState.Ready)?.data
    private var started = false

    fun start() {
        if (started) return
        started = true
        if (isDemo) {
            state = UiState.SignedOut
            return
        }
        if (!AppConfig.isConfigured) {
            state = UiState.NotConfigured
            return
        }
        viewModelScope.launch {
            state = try {
                if (auth.currentAccount() == null) UiState.SignedOut else return@launch refresh()
            } catch (e: Exception) {
                UiState.Error(friendly(e))
            }
        }
    }

    fun lock() { locked = true }
    fun unlocked() { locked = false; lockError = null }

    /** Login akun demo (hanya APK DEMO). */
    fun demoSignIn(username: String, password: String) {
        val d = demo ?: return
        val acc = d.login(username, password)
        if (acc == null) {
            message = "Username atau password demo salah."
            return
        }
        demoAccount = acc
        repo = Repository(d.dataSource(acc))
        screen = Screen.HOME
        refresh()
    }

    fun signIn(activity: Activity) = viewModelScope.launch {
        busy = true
        try {
            auth.signIn(activity)
            refresh()
        } catch (e: Exception) {
            if (e !is LoginCancelledException) message = friendly(e)
        } finally {
            busy = false
        }
    }

    fun reauth(activity: Activity) = viewModelScope.launch {
        busy = true
        try {
            auth.tokenInteractive(activity, AppConfig.graphScopes)
            refresh()
        } catch (e: Exception) {
            if (e is NotSignedInException) state = UiState.SignedOut else message = friendly(e)
        } finally {
            busy = false
        }
    }

    fun refresh() {
        viewModelScope.launch {
            if (state !is UiState.Ready) state = UiState.Loading
            busy = true
            try {
                state = UiState.Ready(repo.load())
            } catch (e: MsalUiRequiredException) {
                state = UiState.Error("Sesi login berakhir. Silakan masuk ulang.", needsReauth = true)
            } catch (e: NotSignedInException) {
                state = UiState.SignedOut
            } catch (e: Exception) {
                if (state is UiState.Ready) message = friendly(e) else state = UiState.Error(friendly(e))
            } finally {
                busy = false
            }
        }
    }

    fun signOut() = viewModelScope.launch {
        if (isDemo) demoAccount = null else runCatching { auth.signOut() }
        prefill = null
        screen = Screen.HOME
        state = UiState.SignedOut
    }

    // ----------------------------------------------------------- aksi bisnis

    fun validate(form: SubmissionForm): String? = data?.let { repo.validate(it, form) }

    fun workDays(start: LocalDate, end: LocalDate): Int =
        repo.workDays(start, end, data?.holidays.orEmpty())

    fun submit(form: SubmissionForm, onDone: () -> Unit) = action("Pengajuan terkirim ke atasan.") { d ->
        repo.validate(d, form)?.let { throw IllegalArgumentException(it) }
        repo.submit(d, form)
        onDone()
    }

    fun cancel(s: Submission) = action("Pengajuan dibatalkan.") { d -> repo.cancel(d, s) }

    fun decide(s: Submission, approve: Boolean, comment: String) =
        action(if (approve) "Pengajuan disetujui." else "Pengajuan ditolak.") { d ->
            repo.decide(d, s, approve, comment)
        }

    fun addPlan(start: LocalDate, end: LocalDate, type: String, note: String, onDone: () -> Unit) =
        action("Rencana disimpan.") { repo.addPlan(start, end, type, note); onDone() }

    fun deletePlan(p: Plan) = action("Rencana dihapus.") { repo.deletePlan(p) }

    fun planToRequest(p: Plan) {
        prefill = LeavePrefill(p.start, p.end, p.type, p.note)
        screen = Screen.REQUEST_LEAVE
    }

    /** Admin: membuat daftar SharePoint. Meminta izin tambahan (Sites.Manage.All) secara interaktif. */
    fun provision(activity: Activity) = viewModelScope.launch {
        if (isDemo) {
            setupLog.clear()
            setupLog += "Mode DEMO: tidak terhubung ke SharePoint. Fitur ini aktif di APK produksi."
            return@launch
        }
        busy = true
        setupLog.clear()
        try {
            val token = auth.tokenInteractive(activity, AppConfig.setupScopes)
            val sp = SharePoint(GraphClient { token })
            sp.provision { setupLog += it }
            setupLog += "Selesai. Lanjutkan pengaturan hak akses di SharePoint (lihat panduan)."
            refresh()
        } catch (e: Exception) {
            if (e !is LoginCancelledException) setupLog += "Gagal: ${friendly(e)}"
        } finally {
            busy = false
        }
    }

    private fun action(success: String, block: suspend (AppData) -> Unit) {
        val d = data ?: return
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                block(d)
                message = success
                state = UiState.Ready(repo.load())
            } catch (e: MsalUiRequiredException) {
                state = UiState.Error("Sesi login berakhir. Silakan masuk ulang.", needsReauth = true)
            } catch (e: Exception) {
                message = friendly(e)
            } finally {
                busy = false
            }
        }
    }

    private fun friendly(e: Throwable): String = when (e) {
        is GraphException -> e.message.orEmpty()
        is IllegalArgumentException -> e.message.orEmpty()
        is IllegalStateException -> e.message.orEmpty()
        is IOException -> "Tidak ada koneksi internet atau server tidak dapat dihubungi."
        is MsalUiRequiredException -> "Sesi login berakhir. Silakan masuk ulang."
        is com.microsoft.identity.client.exception.MsalException ->
            "Login gagal: ${e.errorCode}"
        else -> "Terjadi kesalahan: ${e.javaClass.simpleName}"
    }
}
