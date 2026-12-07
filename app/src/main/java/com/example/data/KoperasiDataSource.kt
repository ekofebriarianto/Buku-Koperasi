package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow

/**
 * Common storage contract for both Google-authenticated Firestore ([KoperasiRepository])
 * and strictly on-device Guest Mode ([GuestLocalRepository]).
 *
 * Guest Mode NEVER initializes Firestore queries, listeners, or network sync.
 */
interface KoperasiDataSource {
    val hasPendingCloudWrites: Flow<Boolean>
    val delayedSyncWarnings: SharedFlow<String>

    fun observeCooperatives(userId: String): Flow<List<CooperativeAccount>>
    fun observeTransactions(userId: String): Flow<List<SavingsTransaction>>

    suspend fun backupToCloud(userId: String): Result<CloudSyncSummary>
    suspend fun restoreFromCloud(userId: String): Result<CloudSyncSummary>

    suspend fun addAccount(
        userId: String,
        name: String,
        accountNumber: String,
        ownerName: String,
        address: String,
        themeColor: CooperativeThemeColor,
        initialBalance: Long
    ): Result<WriteResult<String>>

    suspend fun updateAccount(
        userId: String,
        accountId: String,
        name: String,
        accountNumber: String,
        ownerName: String,
        address: String,
        themeColor: CooperativeThemeColor,
        existingTransactions: List<SavingsTransaction> = emptyList()
    ): Result<WriteResult<Unit>>

    suspend fun deleteAccountAndTransactions(
        userId: String,
        accountId: String,
        knownTransactionIds: List<String> = emptyList()
    ): Result<WriteResult<Unit>>

    suspend fun deleteAllSampleData(userId: String): Result<WriteResult<Int>>

    suspend fun recordTransaction(
        userId: String,
        account: CooperativeAccount,
        existingAccountTransactions: List<SavingsTransaction>,
        transactionDateEpochMs: Long,
        sandiCode: String,
        description: String,
        savingsType: SavingsType,
        direction: TransactionDirection,
        amount: Long,
        source: TransactionSource,
        receiptImageLocalUri: String? = null,
        ocrSummary: String? = null
    ): Result<WriteResult<String>>

    suspend fun updateTransaction(
        userId: String,
        account: CooperativeAccount,
        existingAccountTransactions: List<SavingsTransaction>,
        originalTransaction: SavingsTransaction,
        newDateEpochMs: Long,
        newDirection: TransactionDirection,
        newAmount: Long,
        newDescription: String,
        newSandiCode: String = newDirection.defaultSandi
    ): Result<WriteResult<Unit>>

    suspend fun toggleTransactionVerified(
        userId: String,
        transactionId: String,
        newVerified: Boolean
    ): Result<WriteResult<Unit>>

    suspend fun deleteTransactionAndAdjustBalance(
        userId: String,
        account: CooperativeAccount,
        existingAccountTransactions: List<SavingsTransaction>,
        transaction: SavingsTransaction
    ): Result<WriteResult<Unit>>

    suspend fun seedSampleData(
        userId: String,
        ownerDisplayName: String,
        onlyIfEmpty: Boolean
    ): Result<WriteResult<Boolean>>

    suspend fun restoreBackupData(
        userId: String,
        backup: ParsedBackupData,
        replaceExisting: Boolean
    ): Result<WriteResult<Pair<Int, Int>>>
}
