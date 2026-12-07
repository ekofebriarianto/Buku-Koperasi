package com.example.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.util.formatPassbookDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

enum class BackupFormatType(val label: String) {
    BUKU_KOPERASI_V2("Buku Koperasi (v2)"),
    LEGACY_KOPERA("Kopera Backup (Legacy)")
}

data class RestorableAccount(
    val id: String,
    val name: String,
    val memberNumber: String,
    val memberName: String,
    val branchOrLocation: String,
    val themeColor: CooperativeThemeColor,
    val totalBalance: Long,
    val openingAdjustmentAmount: Long = 0L
)

data class RestorableTransaction(
    val id: String,
    val cooperativeId: String,
    val cooperativeName: String,
    val transactionDateEpochMs: Long,
    val dateLabel: String,
    val sandiCode: String,
    val description: String,
    val savingsType: SavingsType,
    val direction: TransactionDirection,
    val amount: Long,
    val runningBalance: Long,
    val verified: Boolean,
    val source: TransactionSource,
    val ocrSummary: String? = null
)

data class ParsedBackupData(
    val format: BackupFormatType,
    val backupDateEpochMs: Long,
    val accounts: List<RestorableAccount>,
    val transactions: List<RestorableTransaction>,
    val fixedInvalidDatesCount: Int,
    val openingBalanceAccountsCount: Int,
    val skippedTransactionsCount: Int
)

data class BackupStatusInfo(
    val autoBackupEnabled: Boolean,
    val folderDisplayPath: String,
    val hasCustomFolder: Boolean,
    val fileName: String,
    val lastBackupEpochMs: Long,
    val lastBackupAccountCount: Int,
    val lastBackupTxCount: Int,
    val backupFileExists: Boolean
)

class BackupManager(
    context: Context,
    private val isGuestMode: Boolean = false
) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val activeBackupFileName: String
        get() = if (isGuestMode) GUEST_BACKUP_FILE_NAME else BACKUP_FILE_NAME
    private val keyPrefix: String
        get() = if (isGuestMode) "guest_" else ""

    fun isAutoBackupEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_BACKUP, true)

    fun setAutoBackupEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_BACKUP, enabled).apply()
    }

    fun getCustomTreeUri(): Uri? {
        val raw = prefs.getString(KEY_CUSTOM_TREE_URI, null).orEmpty().trim()
        if (raw.isBlank()) return null
        return runCatching { Uri.parse(raw) }.getOrNull()
    }

    fun saveCustomTreeUri(treeUri: Uri): Boolean {
        return try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            appContext.contentResolver.takePersistableUriPermission(treeUri, flags)
            prefs.edit()
                .putString(KEY_CUSTOM_TREE_URI, treeUri.toString())
                .putString(KEY_CUSTOM_FOLDER_LABEL, formatTreeUriLabel(treeUri))
                .apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun clearCustomTreeUri() {
        val existing = getCustomTreeUri()
        if (existing != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                appContext.contentResolver.releasePersistableUriPermission(existing, flags)
            }
        }
        prefs.edit()
            .remove(KEY_CUSTOM_TREE_URI)
            .remove(KEY_CUSTOM_FOLDER_LABEL)
            .apply()
    }

    suspend fun getStatus(): BackupStatusInfo = withContext(Dispatchers.IO) {
        val customUri = getCustomTreeUri()
        val hasCustom = customUri != null && hasPersistedWritePermission(customUri)
        val pathLabel = if (hasCustom) {
            prefs.getString(KEY_CUSTOM_FOLDER_LABEL, null).orEmpty()
                .ifBlank { "backups/BukuKoperasi (Folder Pilihan)" }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "Documents/$RELATIVE_SUBFOLDER"
        } else {
            "Android/data/${appContext.packageName}/files/$RELATIVE_SUBFOLDER"
        }

        val exists = findLatestBackupUri() != null
        BackupStatusInfo(
            autoBackupEnabled = isAutoBackupEnabled(),
            folderDisplayPath = pathLabel,
            hasCustomFolder = hasCustom,
            fileName = activeBackupFileName,
            lastBackupEpochMs = prefs.getLong("${keyPrefix}$KEY_LAST_BACKUP_MS", 0L),
            lastBackupAccountCount = prefs.getInt("${keyPrefix}$KEY_LAST_BACKUP_ACCOUNTS", 0),
            lastBackupTxCount = prefs.getInt("${keyPrefix}$KEY_LAST_BACKUP_TXS", 0),
            backupFileExists = exists
        )
    }

    suspend fun writeBackupOverwriting(
        accounts: List<CooperativeAccount>,
        transactions: List<SavingsTransaction>
    ): Result<BackupStatusInfo> = withContext(Dispatchers.IO) {
        try {
            val nowMs = System.currentTimeMillis()
            val jsonText = encodeBackupJson(accounts, transactions, nowMs)
            val bytes = jsonText.toByteArray(Charsets.UTF_8)

            val customUri = getCustomTreeUri()
            val wroteToCustom = if (customUri != null && hasPersistedWritePermission(customUri)) {
                writeToSafFolderOverwriting(customUri, bytes)
            } else {
                false
            }

            if (!wroteToCustom) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    writeToMediaStoreOverwriting(bytes)
                } else {
                    writeToLegacyAppExternalOverwriting(bytes)
                }
            }

            prefs.edit()
                .putLong("${keyPrefix}$KEY_LAST_BACKUP_MS", nowMs)
                .putInt("${keyPrefix}$KEY_LAST_BACKUP_ACCOUNTS", accounts.size)
                .putInt("${keyPrefix}$KEY_LAST_BACKUP_TXS", transactions.size)
                .apply()

            Result.success(getStatus())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun readLatestBackup(defaultOwnerName: String): Result<ParsedBackupData> =
        withContext(Dispatchers.IO) {
            try {
                val uri = findLatestBackupUri()
                    ?: return@withContext Result.failure(
                        IllegalStateException(
                            "File backup '$activeBackupFileName' belum ditemukan di folder backups/BukuKoperasi."
                        )
                    )
                val content = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).readText()
                } ?: return@withContext Result.failure(
                    IllegalStateException("Tidak dapat membuka file backup.")
                )
                Result.success(parseBackupJson(content, defaultOwnerName))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun readBackupFromUri(uri: Uri, defaultOwnerName: String): Result<ParsedBackupData> =
        withContext(Dispatchers.IO) {
            try {
                val content = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).readText()
                } ?: return@withContext Result.failure(
                    IllegalStateException("File tidak bisa dibaca.")
                )
                Result.success(parseBackupJson(content, defaultOwnerName))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun findLatestBackupUri(): Uri? = withContext(Dispatchers.IO) {
        val customUri = getCustomTreeUri()
        if (customUri != null && hasPersistedWritePermission(customUri)) {
            findFileInSafFolder(customUri)?.let { return@withContext it }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            findMediaStoreBackupUri()?.let { return@withContext it }
        }
        val legacyFile = getLegacyBackupFile()
        if (legacyFile.exists() && legacyFile.length() > 0L) {
            return@withContext runCatching {
                FileProvider.getUriForFile(
                    appContext,
                    "${appContext.packageName}.fileprovider",
                    legacyFile
                )
            }.getOrNull()
        }
        null
    }

    private fun hasPersistedWritePermission(treeUri: Uri): Boolean {
        return appContext.contentResolver.persistedUriPermissions.any { perm ->
            perm.uri == treeUri && perm.isReadPermission && perm.isWritePermission
        }
    }

    private fun resolveTargetSafDirDocumentId(treeUri: Uri): String {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val lower = rootDocId.lowercase()
        // If user already picked a folder ending in BukuKoperasi, write right inside it.
        if (lower.endsWith("/bukukoperasi") || lower == "bukukoperasi" || lower.endsWith(":bukukoperasi")) {
            return rootDocId
        }
        // If user picked "backups", create/reuse "BukuKoperasi" child folder.
        if (lower.endsWith("/backups") || lower == "backups" || lower.endsWith(":backups")) {
            return findOrCreateSafSubdir(treeUri, rootDocId, FOLDER_APP) ?: rootDocId
        }
        // Otherwise create/reuse backups/BukuKoperasi inside the selected root!
        val backupsId = findOrCreateSafSubdir(treeUri, rootDocId, FOLDER_BACKUPS) ?: return rootDocId
        return findOrCreateSafSubdir(treeUri, backupsId, FOLDER_APP) ?: backupsId
    }

    private fun findSafChild(treeUri: Uri, parentDocId: String, displayName: String): Pair<String, String>? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        return runCatching {
            appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameCol).orEmpty()
                    if (name.equals(displayName, ignoreCase = true)) {
                        return@use cursor.getString(idCol) to cursor.getString(mimeCol).orEmpty()
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun findOrCreateSafSubdir(treeUri: Uri, parentDocId: String, folderName: String): String? {
        val existing = findSafChild(treeUri, parentDocId, folderName)
        if (existing != null && existing.second == DocumentsContract.Document.MIME_TYPE_DIR) {
            return existing.first
        }
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        val createdUri = runCatching {
            DocumentsContract.createDocument(
                appContext.contentResolver,
                parentUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                folderName
            )
        }.getOrNull() ?: return null
        return DocumentsContract.getDocumentId(createdUri)
    }

    private fun findFileInSafFolder(treeUri: Uri): Uri? {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val lower = rootDocId.lowercase()
        val targetDirId = when {
            lower.endsWith("/bukukoperasi") || lower == "bukukoperasi" || lower.endsWith(":bukukoperasi") -> rootDocId
            lower.endsWith("/backups") || lower == "backups" || lower.endsWith(":backups") ->
                findSafChild(treeUri, rootDocId, FOLDER_APP)?.first ?: return null
            else -> {
                val backups = findSafChild(treeUri, rootDocId, FOLDER_BACKUPS)?.first ?: return null
                findSafChild(treeUri, backups, FOLDER_APP)?.first ?: return null
            }
        }
        val fileChild = findSafChild(treeUri, targetDirId, activeBackupFileName) ?: return null
        return DocumentsContract.buildDocumentUriUsingTree(treeUri, fileChild.first)
    }

    private fun writeToSafFolderOverwriting(treeUri: Uri, bytes: ByteArray): Boolean {
        return try {
            val targetDirId = resolveTargetSafDirDocumentId(treeUri)
            val existing = findSafChild(treeUri, targetDirId, activeBackupFileName)
            val fileUri = if (existing != null) {
                DocumentsContract.buildDocumentUriUsingTree(treeUri, existing.first)
            } else {
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, targetDirId)
                DocumentsContract.createDocument(
                    appContext.contentResolver,
                    parentUri,
                    "application/json",
                    activeBackupFileName
                ) ?: return false
            }
            // "wt" truncates the existing file in place so only ONE backup file ever exists.
            appContext.contentResolver.openOutputStream(fileUri, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return false
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun findMediaStoreBackupUri(): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val relPathWithSlash = "${Environment.DIRECTORY_DOCUMENTS}/$RELATIVE_SUBFOLDER/"
        val relPathNoSlash = "${Environment.DIRECTORY_DOCUMENTS}/$RELATIVE_SUBFOLDER"
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND (${MediaStore.MediaColumns.RELATIVE_PATH} = ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} = ?)"
        val selectionArgs = arrayOf(activeBackupFileName, relPathWithSlash, relPathNoSlash)
        return runCatching {
            appContext.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    ContentUris.withAppendedId(collection, id)
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun writeToMediaStoreOverwriting(bytes: ByteArray) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            writeToLegacyAppExternalOverwriting(bytes)
            return
        }
        val resolver = appContext.contentResolver
        val existingUri = findMediaStoreBackupUri()
        if (existingUri != null) {
            val overwritten = runCatching {
                resolver.openOutputStream(existingUri, "wt")?.use { out ->
                    out.write(bytes)
                    out.flush()
                } != null
            }.getOrDefault(false)
            if (overwritten) return
            // If we cannot open in place (e.g. stale entry), try removing it first.
            runCatching { resolver.delete(existingUri, null, null) }
        }

        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, activeBackupFileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_DOCUMENTS}/$RELATIVE_SUBFOLDER"
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val insertedUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Gagal membuat file backup di Documents/$RELATIVE_SUBFOLDER.")
        try {
            resolver.openOutputStream(insertedUri, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: throw IllegalStateException("Gagal menulis data backup.")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(insertedUri, values, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(insertedUri, null, null) }
            throw e
        }
    }

    private fun getLegacyBackupFile(): File {
        val base = appContext.getExternalFilesDir(null) ?: appContext.filesDir
        val dir = File(base, RELATIVE_SUBFOLDER).apply { mkdirs() }
        return File(dir, activeBackupFileName)
    }

    private fun writeToLegacyAppExternalOverwriting(bytes: ByteArray) {
        val file = getLegacyBackupFile()
        file.writeBytes(bytes)
    }

    private fun formatTreeUriLabel(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        val cleaned = docId.substringAfter(":", docId).trim('/')
        return when {
            cleaned.lowercase().endsWith("bukukoperasi") -> cleaned
            cleaned.lowercase().endsWith("backups") -> "$cleaned/$FOLDER_APP"
            cleaned.isBlank() -> RELATIVE_SUBFOLDER
            else -> "$cleaned/$RELATIVE_SUBFOLDER"
        }
    }

    companion object {
        private const val PREFS_NAME = "buku_koperasi_backup_prefs"
        private const val KEY_AUTO_BACKUP = "auto_backup_enabled"
        private const val KEY_CUSTOM_TREE_URI = "custom_tree_uri"
        private const val KEY_CUSTOM_FOLDER_LABEL = "custom_folder_label"
        private const val KEY_LAST_BACKUP_MS = "last_backup_epoch_ms"
        private const val KEY_LAST_BACKUP_ACCOUNTS = "last_backup_account_count"
        private const val KEY_LAST_BACKUP_TXS = "last_backup_tx_count"

        const val FOLDER_BACKUPS = "backups"
        const val FOLDER_APP = "BukuKoperasi"
        const val RELATIVE_SUBFOLDER = "$FOLDER_BACKUPS/$FOLDER_APP"
        const val BACKUP_FILE_NAME = "buku_koperasi_backup.json"
        const val GUEST_BACKUP_FILE_NAME = "buku_koperasi_guest_backup.json"
        private const val MIN_VALID_EPOCH_MS = 631_152_000_000L // 1990-01-01 UTC
        private const val MAX_BALANCE = 10_000_000_000L

        fun encodeBackupJson(
            accounts: List<CooperativeAccount>,
            transactions: List<SavingsTransaction>,
            backupDateEpochMs: Long = System.currentTimeMillis()
        ): String {
            val root = JSONObject()
            root.put("format", "buku_koperasi_backup")
            root.put("schemaVersion", 2)
            root.put("appVersion", BuildConfig.VERSION_NAME)
            root.put("backupDate", backupDateEpochMs)

            val accArray = JSONArray()
            accounts.forEach { acc ->
                accArray.put(
                    JSONObject().apply {
                        put("id", acc.id)
                        put("name", acc.name)
                        put("accountNumber", acc.memberNumber)
                        put("ownerName", acc.memberName)
                        put("address", acc.branchOrLocation)
                        put("themeColorKey", acc.themeColor.name)
                        put("totalBalance", acc.totalBalance)
                    }
                )
            }
            root.put("accounts", accArray)

            val txArray = JSONArray()
            transactions.forEach { tx ->
                txArray.put(
                    JSONObject().apply {
                        put("id", tx.id)
                        put("accountId", tx.cooperativeId)
                        put("accountName", tx.cooperativeName)
                        put("dateEpochMs", tx.transactionDateEpochMs)
                        put("sandiCode", tx.sandiCode)
                        put("description", tx.description)
                        put("savingsType", tx.savingsTypeEnum.name)
                        put("direction", tx.directionEnum.name)
                        put("amount", tx.amount)
                        put("runningBalance", tx.runningBalance)
                        put("verified", tx.verified)
                        put("source", tx.sourceEnum.name)
                        if (!tx.ocrSummary.isNullOrBlank()) {
                            put("ocrSummary", tx.ocrSummary)
                        }
                    }
                )
            }
            root.put("transactions", txArray)
            return root.toString(2)
        }

        fun parseBackupJson(rawJson: String, defaultOwnerName: String): ParsedBackupData {
            val cleaned = rawJson.trimStart('\uFEFF').trim()
            require(cleaned.startsWith("{")) { "File backup bukan format JSON yang valid." }
            val root = JSONObject(cleaned)

            return when {
                root.has("accounts") -> parseNativeV2(root, defaultOwnerName)
                root.has("koperasis") -> parseLegacyKopera(root, defaultOwnerName)
                else -> throw IllegalArgumentException(
                    "Format JSON tidak dikenali. Pastikan file berasal dari backup Buku Koperasi atau Kopera."
                )
            }
        }

        private fun sanitizeDocId(raw: String, prefix: String): String {
            val safe = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100)
            return if (safe.isNotBlank()) safe else "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        }

        private fun parseNativeV2(root: JSONObject, defaultOwnerName: String): ParsedBackupData {
            val backupDate = root.optLong("backupDate", System.currentTimeMillis())
                .takeIf { it > 0L } ?: System.currentTimeMillis()
            val cleanDefaultOwner = defaultOwnerName.trim().ifBlank { "Pemilik Rekening" }.take(60)
            val colorPalette = CooperativeThemeColor.entries

            val rawAccounts = root.optJSONArray("accounts") ?: JSONArray()
            val idMap = mutableMapOf<String, String>()
            val accountMeta = mutableMapOf<String, RestorableAccount>()

            for (i in 0 until rawAccounts.length()) {
                val obj = rawAccounts.optJSONObject(i) ?: continue
                val origId = obj.optString("id", "").ifBlank { "acc_$i" }
                val newId = sanitizeDocId(
                    if (origId.startsWith("coop_")) origId else "coop_bk_$origId",
                    "coop_bk"
                )
                idMap[origId] = newId
                val name = obj.optString("name", "").trim().ifBlank { "Rekening ${i + 1}" }.take(80)
                val number = obj.optString("accountNumber", obj.optString("memberNumber", ""))
                    .trim().ifBlank { "-" }.take(40)
                val owner = obj.optString("ownerName", obj.optString("memberName", cleanDefaultOwner))
                    .trim().ifBlank { cleanDefaultOwner }.take(60)
                val address = obj.optString("address", obj.optString("branchOrLocation", ""))
                    .trim().take(160)
                val themeColor = CooperativeThemeColor.safeFrom(
                    obj.optString("themeColorKey", colorPalette[i % colorPalette.size].name)
                )
                val storedBalance = obj.optDouble("totalBalance", 0.0)
                    .roundToLong().coerceIn(0L, MAX_BALANCE)

                accountMeta[newId] = RestorableAccount(
                    id = newId,
                    name = name,
                    memberNumber = number,
                    memberName = owner,
                    branchOrLocation = address,
                    themeColor = themeColor,
                    totalBalance = storedBalance
                )
            }

            val rawTxs = root.optJSONArray("transactions") ?: JSONArray()
            val txByAccount = mutableMapOf<String, MutableList<RestorableTransaction>>()
            var fixedDates = 0
            var skippedTxs = 0

            for (i in 0 until rawTxs.length()) {
                val obj = rawTxs.optJSONObject(i) ?: continue
                val origAccId = obj.optString("accountId", obj.optString("cooperativeId", ""))
                val mappedAccId = idMap[origAccId]
                val acc = mappedAccId?.let { accountMeta[it] }
                if (acc == null) {
                    skippedTxs++
                    continue
                }
                val amount = obj.optDouble("amount", 0.0).roundToLong()
                if (amount <= 0L || amount > MAX_BALANCE) {
                    skippedTxs++
                    continue
                }
                val rawDate = obj.optLong("dateEpochMs", obj.optLong("transactionDateEpochMs", 0L))
                val safeDate = if (rawDate >= MIN_VALID_EPOCH_MS) {
                    rawDate
                } else {
                    fixedDates++
                    backupDate
                }
                val direction = TransactionDirection.safeFrom(obj.optString("direction", "KREDIT"))
                val savingsType = SavingsType.safeFrom(obj.optString("savingsType", SavingsType.TABUNGAN_SUKARELA.name))
                val source = TransactionSource.safeFrom(obj.optString("source", TransactionSource.MANUAL.name))
                val sandi = obj.optString("sandiCode", direction.defaultSandi)
                    .trim().uppercase().ifBlank { direction.defaultSandi }.take(12)
                val desc = obj.optString("description", "")
                    .trim().ifBlank { if (direction == TransactionDirection.KREDIT) "Setor Tabungan" else "Tarik Tabungan" }
                    .take(160)
                val origTxId = obj.optString("id", "").ifBlank { "tx_${i + 1}" }
                val newTxId = sanitizeDocId(
                    if (origTxId.startsWith("tx_")) origTxId else "tx_bk_$origTxId",
                    "tx_bk"
                )
                val ocrSummary = obj.optString("ocrSummary", "").trim().take(200).ifBlank { null }

                txByAccount.getOrPut(acc.id) { mutableListOf() }.add(
                    RestorableTransaction(
                        id = newTxId,
                        cooperativeId = acc.id,
                        cooperativeName = acc.name,
                        transactionDateEpochMs = safeDate,
                        dateLabel = formatPassbookDate(safeDate),
                        sandiCode = sandi,
                        description = desc,
                        savingsType = savingsType,
                        direction = direction,
                        amount = amount,
                        runningBalance = 0L,
                        verified = obj.optBoolean("verified", true),
                        source = source,
                        ocrSummary = ocrSummary
                    )
                )
            }

            val finalAccounts = mutableListOf<RestorableAccount>()
            val finalTxs = mutableListOf<RestorableTransaction>()

            accountMeta.values.forEach { acc ->
                val list = txByAccount[acc.id].orEmpty()
                if (list.isEmpty()) {
                    finalAccounts.add(acc)
                } else {
                    val recomputed = recomputeRunningBalances(list)
                    val endBalance = recomputed.last().runningBalance.coerceIn(0L, MAX_BALANCE)
                    finalAccounts.add(acc.copy(totalBalance = endBalance))
                    finalTxs.addAll(recomputed)
                }
            }

            return ParsedBackupData(
                format = BackupFormatType.BUKU_KOPERASI_V2,
                backupDateEpochMs = backupDate,
                accounts = finalAccounts,
                transactions = finalTxs,
                fixedInvalidDatesCount = fixedDates,
                openingBalanceAccountsCount = 0,
                skippedTransactionsCount = skippedTxs
            )
        }

        private data class RawLegacyTx(
            val orderIndex: Int,
            val id: String,
            val koperasiId: String,
            val amount: Long,
            val rawType: String,
            val rawDate: Long,
            val notes: String
        )

        private fun parseLegacyKopera(root: JSONObject, defaultOwnerName: String): ParsedBackupData {
            val backupDate = root.optLong("backupDate", System.currentTimeMillis())
                .takeIf { it >= MIN_VALID_EPOCH_MS } ?: System.currentTimeMillis()
            val cleanDefaultOwner = defaultOwnerName.trim().ifBlank { "Pemilik Rekening" }.take(60)
            val colorPalette = CooperativeThemeColor.entries

            val rawKops = root.optJSONArray("koperasis") ?: JSONArray()
            val kopMap = linkedMapOf<String, Pair<RestorableAccount, Long>>() // key = origId -> (account, createdAt)

            for (i in 0 until rawKops.length()) {
                val obj = rawKops.optJSONObject(i) ?: continue
                val origId = obj.opt("id")?.toString()?.trim().orEmpty().ifBlank { "${i + 1}" }
                val newId = sanitizeDocId("coop_kopera_$origId", "coop_kopera")
                val name = obj.optString("name", "").trim().ifBlank { "Rekening ${i + 1}" }.take(80)
                val address = obj.optString("description", "").trim().take(160)
                val accountNumber = obj.optString("accountNumber", "").trim().ifBlank { "REK-$origId" }.take(40)
                val ownerName = obj.optString("ownerName", cleanDefaultOwner)
                    .trim().ifBlank { cleanDefaultOwner }.take(60)
                val targetSavings = obj.optDouble("totalSavings", 0.0)
                    .roundToLong().coerceIn(0L, MAX_BALANCE)
                val createdAt = obj.optLong("createdAt", backupDate)
                    .takeIf { it >= MIN_VALID_EPOCH_MS } ?: backupDate

                kopMap[origId] = RestorableAccount(
                    id = newId,
                    name = name,
                    memberNumber = accountNumber,
                    memberName = ownerName,
                    branchOrLocation = address,
                    themeColor = colorPalette[i % colorPalette.size],
                    totalBalance = targetSavings
                ) to createdAt
            }

            val rawTxArray = root.optJSONArray("transactions") ?: JSONArray()
            val rawTxList = mutableListOf<RawLegacyTx>()
            var skippedTxs = 0

            for (i in 0 until rawTxArray.length()) {
                val obj = rawTxArray.optJSONObject(i) ?: continue
                val kopId = obj.opt("koperasiId")?.toString()?.trim().orEmpty()
                if (!kopMap.containsKey(kopId)) {
                    skippedTxs++
                    continue
                }
                val rawAmt = obj.optDouble("amount", 0.0).roundToLong()
                if (rawAmt == 0L || abs(rawAmt) > MAX_BALANCE) {
                    skippedTxs++
                    continue
                }
                val txId = obj.opt("id")?.toString()?.trim().orEmpty().ifBlank { "${i + 1}" }
                val rawType = obj.optString("type", "DEPOSIT").trim().uppercase()
                val rawDate = obj.optLong("date", 0L)
                val notes = if (obj.isNull("notes")) "" else obj.optString("notes", "").trim()

                rawTxList.add(
                    RawLegacyTx(
                        orderIndex = i,
                        id = txId,
                        koperasiId = kopId,
                        amount = rawAmt,
                        rawType = rawType,
                        rawDate = rawDate,
                        notes = notes
                    )
                )
            }

            // Repair invalid/negative dates using nearest valid neighbor transaction date
            var fixedDates = 0
            val fixedDateByOrder = mutableMapOf<Int, Pair<Long, Boolean>>()
            rawTxList.forEachIndexed { idx, item ->
                if (item.rawDate >= MIN_VALID_EPOCH_MS) {
                    fixedDateByOrder[item.orderIndex] = item.rawDate to false
                } else {
                    fixedDates++
                    val fallback = findNearestValidDate(rawTxList, idx)
                        ?: kopMap[item.koperasiId]?.second
                        ?: backupDate
                    fixedDateByOrder[item.orderIndex] = fallback to true
                }
            }

            val finalAccounts = mutableListOf<RestorableAccount>()
            val finalTxs = mutableListOf<RestorableTransaction>()
            var openingAccountsCount = 0

            kopMap.forEach { (origKopId, pair) ->
                val (acc, accCreatedAt) = pair
                val targetSavings = acc.totalBalance
                val kopRawTxs = rawTxList.filter { it.koperasiId == origKopId }

                if (kopRawTxs.isEmpty()) {
                    finalAccounts.add(acc)
                    return@forEach
                }

                val hasAdjustment = kopRawTxs.any { it.rawType == "ADJUSTMENT" && it.amount > 0L }

                // Test building with ADJUSTMENT as KREDIT first; if clamping creates a discrepancy
                // vs targetSavings, also test ADJUSTMENT as DEBET and choose whichever matches exact balance!
                val candidateKredit = buildLegacyAccountLedger(
                    acc = acc,
                    accCreatedAt = accCreatedAt,
                    rawTxs = kopRawTxs,
                    fixedDateByOrder = fixedDateByOrder,
                    targetSavings = targetSavings,
                    positiveAdjustmentAsDebet = false
                )
                val chosen = if (hasAdjustment && candidateKredit.first.totalBalance != targetSavings) {
                    val candidateDebet = buildLegacyAccountLedger(
                        acc = acc,
                        accCreatedAt = accCreatedAt,
                        rawTxs = kopRawTxs,
                        fixedDateByOrder = fixedDateByOrder,
                        targetSavings = targetSavings,
                        positiveAdjustmentAsDebet = true
                    )
                    if (abs(candidateDebet.first.totalBalance - targetSavings) <
                        abs(candidateKredit.first.totalBalance - targetSavings)
                    ) {
                        candidateDebet
                    } else {
                        candidateKredit
                    }
                } else {
                    candidateKredit
                }

                if (chosen.first.openingAdjustmentAmount > 0L) {
                    openingAccountsCount++
                }
                finalAccounts.add(chosen.first)
                finalTxs.addAll(chosen.second)
            }

            return ParsedBackupData(
                format = BackupFormatType.LEGACY_KOPERA,
                backupDateEpochMs = backupDate,
                accounts = finalAccounts,
                transactions = finalTxs,
                fixedInvalidDatesCount = fixedDates,
                openingBalanceAccountsCount = openingAccountsCount,
                skippedTransactionsCount = skippedTxs
            )
        }

        private fun buildLegacyAccountLedger(
            acc: RestorableAccount,
            accCreatedAt: Long,
            rawTxs: List<RawLegacyTx>,
            fixedDateByOrder: Map<Int, Pair<Long, Boolean>>,
            targetSavings: Long,
            positiveAdjustmentAsDebet: Boolean
        ): Pair<RestorableAccount, List<RestorableTransaction>> {
            val mapped = rawTxs.map { item ->
                val (safeDate, wasFixed) = fixedDateByOrder[item.orderIndex] ?: (accCreatedAt to false)
                val absAmt = abs(item.amount).coerceIn(1L, MAX_BALANCE)
                val direction = when (item.rawType) {
                    "WITHDRAWAL", "DEBET", "DEBIT", "TARIK" -> TransactionDirection.DEBET
                    "ADJUSTMENT" -> if (item.amount < 0L || positiveAdjustmentAsDebet) {
                        TransactionDirection.DEBET
                    } else {
                        TransactionDirection.KREDIT
                    }
                    else -> if (item.amount < 0L) TransactionDirection.DEBET else TransactionDirection.KREDIT
                }
                val sandi = when (item.rawType) {
                    "WITHDRAWAL", "DEBET", "DEBIT", "TARIK" -> "TRK"
                    "INTEREST", "BUNGA" -> "BNG"
                    "ADJUSTMENT" -> "ADJ"
                    else -> "STR"
                }
                val baseDesc = item.notes.ifBlank {
                    when (item.rawType) {
                        "WITHDRAWAL", "DEBET", "DEBIT", "TARIK" -> "Tarik Tabungan"
                        "INTEREST", "BUNGA" -> "Bunga / Bagi Hasil"
                        "ADJUSTMENT" -> "Penyesuaian Saldo"
                        else -> "Setor Tabungan"
                    }
                }
                val fullDesc = if (wasFixed) {
                    val suffix = " (tgl disesuaikan)"
                    baseDesc.take(160 - suffix.length) + suffix
                } else {
                    baseDesc.take(160)
                }
                val source = if (item.notes.startsWith("Scan Bukti", ignoreCase = true)) {
                    TransactionSource.SCAN_STRUK
                } else {
                    TransactionSource.MANUAL
                }
                RestorableTransaction(
                    id = sanitizeDocId("tx_kopera_${item.id}", "tx_kopera"),
                    cooperativeId = acc.id,
                    cooperativeName = acc.name,
                    transactionDateEpochMs = safeDate,
                    dateLabel = formatPassbookDate(safeDate),
                    sandiCode = sandi,
                    description = fullDesc,
                    savingsType = SavingsType.TABUNGAN_SUKARELA,
                    direction = direction,
                    amount = absAmt,
                    runningBalance = 0L,
                    verified = true,
                    source = source
                )
            }.toMutableList()

            val signedNet = mapped.sumOf { tx ->
                if (tx.direction == TransactionDirection.KREDIT) tx.amount else -tx.amount
            }
            val openingDelta = targetSavings - signedNet
            var openingInserted = 0L

            if (openingDelta > 0L && openingDelta <= MAX_BALANCE) {
                val earliestDate = mapped.minOfOrNull { it.transactionDateEpochMs } ?: accCreatedAt
                val openingDate = (earliestDate - 60_000L).coerceAtLeast(1L)
                openingInserted = openingDelta
                mapped.add(
                    0,
                    RestorableTransaction(
                        id = sanitizeDocId("tx_kopera_open_${acc.id}", "tx_kopera_open"),
                        cooperativeId = acc.id,
                        cooperativeName = acc.name,
                        transactionDateEpochMs = openingDate,
                        dateLabel = formatPassbookDate(openingDate),
                        sandiCode = "SLD",
                        description = "Saldo Awal (dari Backup)",
                        savingsType = SavingsType.TABUNGAN_SUKARELA,
                        direction = TransactionDirection.KREDIT,
                        amount = openingDelta,
                        runningBalance = openingDelta,
                        verified = true,
                        source = TransactionSource.MANUAL
                    )
                )
            }

            val recomputed = recomputeRunningBalances(mapped)
            val endBalance = (recomputed.lastOrNull()?.runningBalance ?: targetSavings)
                .coerceIn(0L, MAX_BALANCE)
            return acc.copy(
                totalBalance = endBalance,
                openingAdjustmentAmount = openingInserted
            ) to recomputed
        }

        private fun findNearestValidDate(list: List<RawLegacyTx>, index: Int): Long? {
            for (offset in 1 until list.size) {
                val prev = index - offset
                if (prev >= 0 && list[prev].rawDate >= MIN_VALID_EPOCH_MS) {
                    return list[prev].rawDate
                }
                val next = index + offset
                if (next < list.size && list[next].rawDate >= MIN_VALID_EPOCH_MS) {
                    return list[next].rawDate
                }
            }
            return null
        }

        private fun recomputeRunningBalances(
            transactions: List<RestorableTransaction>
        ): List<RestorableTransaction> {
            val sorted = transactions.sortedWith(
                compareBy<RestorableTransaction> { it.transactionDateEpochMs }
                    .thenBy { if (it.sandiCode == "SLD") 0 else 1 }
                    .thenBy { it.id }
            )
            var running = 0L
            return sorted.map { tx ->
                running = if (tx.direction == TransactionDirection.KREDIT) {
                    (running + tx.amount).coerceAtMost(MAX_BALANCE)
                } else {
                    (running - tx.amount).coerceAtLeast(0L)
                }
                tx.copy(runningBalance = running)
            }
        }
    }
}
