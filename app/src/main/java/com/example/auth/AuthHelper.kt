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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest

private const val AUTH_TAG = "Auth"
private const val AUTH_PREFS_NAME = "buku_koperasi_auth_prefs"
private const val KEY_GUEST_MODE = "is_guest_mode"

fun isGuestModeEnabled(context: Context): Boolean {
    return context.applicationContext
        .getSharedPreferences(AUTH_PREFS_NAME, Context.MODE_PRIVATE)
        .getBoolean(KEY_GUEST_MODE, false)
}

fun setGuestModeEnabled(context: Context, enabled: Boolean) {
    context.applicationContext
        .getSharedPreferences(AUTH_PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_GUEST_MODE, enabled)
        .apply()
}

fun buildLoginDiagnostics(context: Context): String {
    val firebaseReady = runCatching {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        FirebaseApp.getApps(context).isNotEmpty()
    }.getOrDefault(false)
    val webClientId = resolveDefaultWebClientId(context)
    val sha1 = getAppFingerprint(context, "SHA-1") ?: "-"
    val sha256 = getAppFingerprint(context, "SHA-256") ?: "-"
    return buildString {
        appendLine("Package: ${context.packageName}")
        appendLine("Firebase Init: ${if (firebaseReady) "Aktif" else "Belum (google-services.json tidak termuat)"}")
        appendLine("Web Client ID: ${if (webClientId != null) "Tersedia (${webClientId.take(18)}...)" else "KOSONG (default_web_client_id tidak ada)"}")
        appendLine("SHA-1 APK: $sha1")
        append("SHA-256 APK: $sha256")
    }
}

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
            val signedIn = withTimeoutOrNull(3_500L) {
                val activity = context.findActivity() ?: context
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    true
                } else {
                    false
                }
            } ?: false

            if (signedIn) {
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
                "Pastikan app/google-services.json atau secret GOOGLE_SERVICES_JSON_BASE64 sudah benar saat build.\n\n" +
                "${buildLoginDiagnostics(context)}\n" +
                "Detail: ${e.localizedMessage ?: e.javaClass.simpleName}"
        )
        return
    }

    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        onAuthError(
            "Konfigurasi Google Sign-In tidak ditemukan (default_web_client_id kosong).\n" +
                "Aktifkan Google Sign-In di Firebase Authentication lalu unduh ulang google-services.json.\n\n" +
                buildLoginDiagnostics(context)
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
                withTimeout(25_000L) {
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                }
                onAuthSuccess()
            } else {
                onAuthError("Tipe kredensial tidak dikenali (${cred.type}).\n\n${buildLoginDiagnostics(context)}")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.errorMessage}", e)
            val detail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() } ?: "Dibatalkan / RESULT_CANCELED"
            onAuthCancelled(
                "Login Google dibatalkan atau ditolak oleh Google Play Services.\n" +
                    "Jika Anda tidak membatalkan dialog akun, pastikan SHA-1 & SHA-256 di bawah sudah ditambahkan ke Firebase Console (${context.packageName}) dan google-services.json terbaru dipakai saat build.\n\n" +
                    "${buildLoginDiagnostics(context)}\n" +
                    "Detail: $detail"
            )
        } catch (e: NoCredentialException) {
            Log.w(AUTH_TAG, "No Google credential available: ${e.errorMessage}", e)
            onAuthError(
                "Tidak ada akun Google yang dapat digunakan di perangkat ini atau konfigurasi OAuth ditolak.\n" +
                    "Pastikan sudah ada akun Google login di HP dan SHA-1 APK di bawah terdaftar di Firebase Console.\n\n" +
                    "${buildLoginDiagnostics(context)}\n" +
                    "Detail: ${e.errorMessage ?: e.localizedMessage ?: "NoCredentialException"}"
            )
        } catch (e: GetCredentialUnsupportedException) {
            Log.e(AUTH_TAG, "Credential Manager unsupported", e)
            onAuthError(
                "Perangkat atau layanan Google Play Services belum mendukung Google Sign-In Credential Manager.\n\n" +
                    "${buildLoginDiagnostics(context)}\n" +
                    "Detail: ${e.errorMessage ?: e.localizedMessage ?: "Unsupported"}"
            )
        } catch (e: GetCredentialException) {
            Log.e(AUTH_TAG, "Credential Manager error: ${e.type} / ${e.errorMessage}", e)
            onAuthError(
                "Gagal mengambil akun Google (${e.type.substringAfterLast('.')}).\n\n" +
                    "${buildLoginDiagnostics(context)}\n" +
                    "Detail: ${e.errorMessage ?: e.localizedMessage ?: "Kesalahan Credential Manager"}"
            )
        } catch (e: FirebaseAuthException) {
            Log.e(AUTH_TAG, "Firebase Auth error: ${e.errorCode}", e)
            onAuthError(
                "Autentikasi Firebase gagal [${e.errorCode}].\n\n" +
                    "${buildLoginDiagnostics(context)}\n" +
                    "Detail: ${e.localizedMessage ?: "Kesalahan Firebase Auth"}"
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(AUTH_TAG, "Firebase sign-in timed out", e)
            onAuthError(
                "Koneksi ke server autentikasi Firebase habis waktu (timeout).\n" +
                    "Periksa koneksi internet Anda lalu coba lagi.\n\n" +
                    buildLoginDiagnostics(context)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(AUTH_TAG, "Google Sign-In failed", t)
            onAuthError(
                "Gagal masuk dengan Google (${t.javaClass.simpleName}).\n\n" +
                    "${buildLoginDiagnostics(context)}\n" +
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
