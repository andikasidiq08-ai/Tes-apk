package com.tuan.cuti.auth

import android.app.Activity
import android.content.Context
import com.microsoft.identity.client.AcquireTokenParameters
import com.microsoft.identity.client.AcquireTokenSilentParameters
import com.microsoft.identity.client.AuthenticationCallback
import com.microsoft.identity.client.IAccount
import com.microsoft.identity.client.IAuthenticationResult
import com.microsoft.identity.client.IPublicClientApplication
import com.microsoft.identity.client.ISingleAccountPublicClientApplication
import com.microsoft.identity.client.Logger
import com.microsoft.identity.client.PublicClientApplication
import com.microsoft.identity.client.SignInParameters
import com.microsoft.identity.client.exception.MsalException
import com.tuan.cuti.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class NotSignedInException : Exception("Belum masuk")

/**
 * Login Microsoft (Entra ID) memakai MSAL:
 * - OAuth 2.0 Authorization Code + PKCE, tanpa client secret.
 * - Token disimpan terenkripsi oleh MSAL (Android Keystore), tidak pernah kita simpan sendiri.
 * - Mendukung broker (Microsoft Authenticator / Company Portal) sehingga MFA,
 *   Conditional Access, dan kebijakan perangkat perusahaan berlaku penuh.
 */
class AuthManager(private val context: Context) {
    private var app: ISingleAccountPublicClientApplication? = null
    private val initLock = Mutex()

    init {
        // Jangan pernah mencetak token / data pribadi ke log.
        Logger.getInstance().setEnableLogcatLog(false)
        Logger.getInstance().setEnablePII(false)
    }

    private suspend fun client(): ISingleAccountPublicClientApplication = initLock.withLock {
        app?.let { return it }
        val file = withContext(Dispatchers.IO) {
            File(context.noBackupFilesDir, "msal_config.json").apply {
                writeText(AppConfig.msalConfigJson(context.packageName))
            }
        }
        val created = suspendCancellableCoroutine { cont ->
            PublicClientApplication.createSingleAccountPublicClientApplication(
                context,
                file,
                object : IPublicClientApplication.ISingleAccountApplicationCreatedListener {
                    override fun onCreated(application: ISingleAccountPublicClientApplication) {
                        cont.resume(application)
                    }

                    override fun onError(exception: MsalException) {
                        cont.resumeWithException(exception)
                    }
                },
            )
        }
        app = created
        created
    }

    suspend fun currentAccount(): IAccount? {
        val c = client()
        return withContext(Dispatchers.IO) { c.currentAccount?.currentAccount }
    }

    suspend fun signIn(activity: Activity): IAuthenticationResult {
        val c = client()
        return suspendCancellableCoroutine { cont ->
            c.signIn(
                SignInParameters.builder()
                    .withActivity(activity)
                    .withScopes(AppConfig.graphScopes)
                    .withCallback(callback(cont))
                    .build(),
            )
        }
    }

    /** Token diam-diam (tanpa layar). Melempar MsalUiRequiredException jika perlu login ulang. */
    suspend fun token(scopes: List<String>): String {
        val c = client()
        return withContext(Dispatchers.IO) {
            val acc = c.currentAccount?.currentAccount ?: throw NotSignedInException()
            c.acquireTokenSilent(
                AcquireTokenSilentParameters.Builder()
                    .forAccount(acc)
                    .fromAuthority(acc.authority)
                    .withScopes(scopes)
                    .build(),
            ).accessToken
        }
    }

    /** Token dengan layar login/persetujuan (mis. untuk izin admin atau sesi kedaluwarsa). */
    suspend fun tokenInteractive(activity: Activity, scopes: List<String>): String {
        val c = client()
        val acc = withContext(Dispatchers.IO) { c.currentAccount?.currentAccount }
            ?: throw NotSignedInException()
        val result: IAuthenticationResult = suspendCancellableCoroutine { cont ->
            c.acquireToken(
                AcquireTokenParameters.Builder()
                    .startAuthorizationFromActivity(activity)
                    .forAccount(acc)
                    .withScopes(scopes)
                    .withCallback(callback(cont))
                    .build(),
            )
        }
        return result.accessToken
    }

    suspend fun signOut() {
        val c = client()
        withContext(Dispatchers.IO) { c.signOut() }
    }

    private fun callback(
        cont: kotlinx.coroutines.CancellableContinuation<IAuthenticationResult>,
    ) = object : AuthenticationCallback {
        override fun onSuccess(authenticationResult: IAuthenticationResult) {
            if (cont.isActive) cont.resume(authenticationResult)
        }

        override fun onError(exception: MsalException) {
            if (cont.isActive) cont.resumeWithException(exception)
        }

        override fun onCancel() {
            if (cont.isActive) cont.resumeWithException(LoginCancelledException())
        }
    }
}

class LoginCancelledException : Exception("Login dibatalkan")
