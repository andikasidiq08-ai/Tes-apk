package com.tuan.cuti

import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.tuan.cuti.ui.AppRoot
import com.tuan.cuti.ui.CutiTheme

class MainActivity : FragmentActivity() {
    private val vm: AppViewModel by viewModels()
    private var stoppedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Cegah tangkapan layar, rekam layar, dan pratinjau di daftar aplikasi terbaru.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        setContent {
            CutiTheme {
                AppRoot(vm = vm, activity = this, onUnlock = ::unlock)
            }
        }
        vm.start()
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        if (stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt > AppConfig.LOCK_TIMEOUT_MS) {
            vm.lock()
        }
    }

    /** Kunci aplikasi: sidik jari/wajah atau PIN/pola perangkat. */
    fun unlock() {
        val authenticators = if (Build.VERSION.SDK_INT >= 30) {
            BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        } else {
            BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        }
        val can = BiometricManager.from(this).canAuthenticate(authenticators)
        if (can != BiometricManager.BIOMETRIC_SUCCESS && vm.isDemo) {
            // APK DEMO: tablet tanpa kunci layar tetap bisa dipakai untuk presentasi.
            vm.unlocked()
            return
        }
        if (can != BiometricManager.BIOMETRIC_SUCCESS) {
            vm.lockError = "Tablet belum memiliki kunci layar. Demi keamanan, aktifkan PIN/pola/sidik jari " +
                "di Setelan perangkat terlebih dahulu."
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    vm.unlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    vm.lockError = errString.toString()
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Buka Sistem Cuti")
                .setSubtitle("Verifikasi bahwa ini benar Anda")
                .setAllowedAuthenticators(authenticators)
                .build(),
        )
    }
}
