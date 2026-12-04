package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest

private const val AUTH_TAG = "Auth"

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    val auth = runCatching {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        Firebase.auth
    }.getOrNull()

    if (auth == null) {
        onUnauthenticated()
        return
    }

    if (auth.currentUser != null) {
        onAuthSuccess()
        return
    }

    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        onUnauthenticated()
        return
    }

    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val activity = context.findActivity() ?: context
            val credResponse = withTimeoutOrNull(4_000L) {
                credentialManager.getCredential(activity, request)
            }
            val cred = credResponse?.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: (String) -> Unit = {}
) {
    val auth = runCatching {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        Firebase.auth
    }.getOrElse { e ->
        onAuthError(
            "Firebase belum terinisialisasi pada APK ini.\n" +
                "Pastikan app/google-services.json atau secret GOOGLE_SERVICES_JSON_BASE64 sudah benar saat build.\n" +
                "Detail: ${e.localizedMessage ?: e.javaClass.simpleName}"
        )
        return
    }

    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        val sha1 = getAppFingerprint(context, "SHA-1") ?: "-"
        onAuthError(
            "Konfigurasi Google Sign-In tidak ditemukan (default_web_client_id kosong).\n" +
                "Pastikan di Firebase Console proyek memiliki OAuth Web Client (Google Sign-In aktif) lalu unduh ulang google-services.json.\n" +
                "Package: ${context.packageName}\n" +
                "SHA-1 APK: $sha1"
        )
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val activity = context.findActivity()
                ?: throw IllegalStateException("Konteks Activity tidak ditemukan untuk membuka dialog Google Sign-In.")
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Tipe kredensial tidak dikenali (${cred.type}).")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.errorMessage}", e)
            val sha1 = getAppFingerprint(context, "SHA-1") ?: "-"
            val sha256 = getAppFingerprint(context, "SHA-256") ?: "-"
            val detail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() } ?: "Dibatalkan / RESULT_CANCELED"
            onAuthCancelled(
                "Login Google dibatalkan atau ditolak oleh Google Play Services.\n" +
                    "• Jika dialog akun langsung menutup atau Anda tidak membatalkan, pastikan SHA-1 & SHA-256 APK ini sudah ditambahkan ke Firebase Console (${context.packageName}) dan google-services.json terbaru dipakai saat build.\n" +
                    "• Package: ${context.packageName}\n" +
                    "• SHA-1 APK: $sha1\n" +
                    "• SHA-256 APK: $sha256\n" +
                    "• Detail: $detail"
            )
        } catch (e: NoCredentialException) {
            Log.w(AUTH_TAG, "No Google credential available: ${e.errorMessage}", e)
            val sha1 = getAppFingerprint(context, "SHA-1") ?: "-"
            onAuthError(
                "Tidak ada akun Google yang dapat digunakan di perangkat ini atau konfigurasi OAuth ditolak.\n" +
                    "• Pastikan ada akun Google aktif di perangkat dan SHA-1 APK sudah terdaftar di Firebase Console.\n" +
                    "• Package: ${context.packageName}\n" +
                    "• SHA-1 APK: $sha1\n" +
                    "• Detail: ${e.errorMessage ?: e.localizedMessage ?: "NoCredentialException"}"
            )
        } catch (e: GetCredentialUnsupportedException) {
            Log.e(AUTH_TAG, "Credential Manager unsupported", e)
            onAuthError(
                "Perangkat atau layanan Google Play Services belum mendukung Google Sign-In Credential Manager.\n" +
                    "Detail: ${e.errorMessage ?: e.localizedMessage ?: "Unsupported"}"
            )
        } catch (e: GetCredentialException) {
            Log.e(AUTH_TAG, "Credential Manager error: ${e.type} / ${e.errorMessage}", e)
            val sha1 = getAppFingerprint(context, "SHA-1") ?: "-"
            onAuthError(
                "Gagal mengambil akun Google (${e.type.substringAfterLast('.')}).\n" +
                    "• SHA-1 APK: $sha1\n" +
                    "• Detail: ${e.errorMessage ?: e.localizedMessage ?: "Kesalahan Credential Manager"}"
            )
        } catch (e: FirebaseAuthException) {
            Log.e(AUTH_TAG, "Firebase Auth error: ${e.errorCode}", e)
            onAuthError(
                "Autentikasi Firebase gagal [${e.errorCode}].\n" +
                    "Detail: ${e.localizedMessage ?: "Kesalahan Firebase Auth"}"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(AUTH_TAG, "Google Sign-In failed", t)
            onAuthError(
                "Gagal masuk dengan Google (${t.javaClass.simpleName}).\n" +
                    "Detail: ${t.localizedMessage ?: "Terjadi kesalahan tidak terduga"}"
            )
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                onSignOutComplete()
            }
        }
    }
}

private fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return runCatching { context.getString(resId) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun getAppFingerprint(context: Context, algorithm: String): String? {
    return runCatching {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNATURES
            )
        }
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures
        }
        val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return null
        val digest = MessageDigest.getInstance(algorithm).digest(certBytes)
        digest.joinToString(":") { "%02X".format(it) }
    }.getOrNull()
}
