package com.example.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun friendlyFirestoreErrorMessage(
    exception: Throwable,
    fallback: String
): String {
    val causes = generateSequence(exception) { it.cause }
    val firestoreError = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    if (firestoreError != null) {
        return when (firestoreError.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Akses cloud ditolak. Pastikan akun Google masih login atau verifikasi aplikasi aktif."
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "Sesi login Google berakhir. Silakan keluar lalu masuk kembali."
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                "Koneksi ke server lambat atau terputus. Coba lagi saat sinyal stabil."
            FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
                "Format data tidak valid. Periksa kembali isian form."
            FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                "Sinkronisasi cloud tertahan karena kondisi data berubah. Muat ulang lalu coba lagi."
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
                "Batas akses server sementara tercapai. Tunggu beberapa saat lalu coba lagi."
            FirebaseFirestoreException.Code.NOT_FOUND ->
                "Data tujuan sudah tidak ditemukan atau telah dihapus."
            FirebaseFirestoreException.Code.ABORTED ->
                "Transaksi bertabrakan dengan perubahan lain. Silakan coba lagi."
            else -> firestoreError.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
        }
    }
    if (exception is IllegalArgumentException || exception is IllegalStateException) {
        return exception.message?.takeIf { it.isNotBlank() } ?: fallback
    }
    return exception.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
}

