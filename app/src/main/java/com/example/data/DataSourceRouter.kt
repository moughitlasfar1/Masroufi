package com.example.data

import android.content.Context
import com.example.data.local.DatabaseHealthState
import com.example.data.local.MasroufiDatabase
import com.example.data.local.MasroufiDatabaseProvider
import com.example.data.local.NoOpRemoteMirror
import com.example.data.local.RemoteMirror
import com.example.data.local.RoomMasroufiRepository
import com.example.platform.PlatformCloudBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

enum class ActiveDataSourceMode {
    FIRESTORE_LEGACY,
    ROOM_PRIMARY
}

/**
 * Tracks one-time legacy Firestore -> Room migration metadata flags.
 *
 * Phase 1 enforces strict local-first Room persistence for all normal app operations:
 * [activeMode] is always [ActiveDataSourceMode.ROOM_PRIMARY], and runtime dual-source
 * Firestore switching has been removed.
 */
object DataSourceConfigStore {
    private const val PREFS_NAME = "masroufi_datasource_prefs"
    private const val KEY_FORCE_FIRESTORE_KILL_SWITCH = "force_firestore_fallback_kill_switch"
    private const val KEY_IMPORT_COMPLETED_PREFIX = "room_import_completed_v1_"
    private const val KEY_ANY_IMPORT_COMPLETED = "any_user_room_import_completed_v1"

    private val _activeMode = MutableStateFlow(ActiveDataSourceMode.ROOM_PRIMARY)
    val activeMode: StateFlow<ActiveDataSourceMode> = _activeMode.asStateFlow()

    private val _killSwitchEnabled = MutableStateFlow(false)
    val killSwitchEnabled: StateFlow<Boolean> = _killSwitchEnabled.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isRoomImportCompleted(context: Context, userId: String): Boolean {
        if (userId.isBlank()) return false
        return prefs(context).getBoolean("$KEY_IMPORT_COMPLETED_PREFIX$userId", false)
    }

    fun isAnyUserRoomImportCompleted(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_ANY_IMPORT_COMPLETED, false)
    }

    fun markRoomImportCompleted(context: Context, userId: String) {
        if (userId.isBlank()) return
        prefs(context).edit()
            .putBoolean("$KEY_IMPORT_COMPLETED_PREFIX$userId", true)
            .putBoolean(KEY_ANY_IMPORT_COMPLETED, true)
            .apply()
        _activeMode.value = ActiveDataSourceMode.ROOM_PRIMARY
    }

    fun clearRoomImportCompletedForUser(context: Context, userId: String) {
        if (userId.isBlank()) return
        prefs(context).edit()
            .putBoolean("$KEY_IMPORT_COMPLETED_PREFIX$userId", false)
            .apply()
        _activeMode.value = ActiveDataSourceMode.ROOM_PRIMARY
    }

    fun isFirestoreKillSwitchEnabled(context: Context): Boolean {
        val enabled = prefs(context).getBoolean(KEY_FORCE_FIRESTORE_KILL_SWITCH, false)
        _killSwitchEnabled.value = enabled
        return enabled
    }

    /**
     * Retained for settings preference compatibility; daily operations always remain
     * local-first on Room in Phase 1+.
     */
    fun setFirestoreKillSwitchEnabled(context: Context, enabled: Boolean, currentUserId: String? = null) {
        prefs(context).edit()
            .putBoolean(KEY_FORCE_FIRESTORE_KILL_SWITCH, enabled)
            .apply()
        _killSwitchEnabled.value = enabled
        _activeMode.value = ActiveDataSourceMode.ROOM_PRIMARY
    }

    fun resolveEffectiveMode(
        context: Context,
        userId: String,
        isRoomHealthy: Boolean = MasroufiDatabaseProvider.healthState.value is DatabaseHealthState.Healthy
    ): ActiveDataSourceMode = ActiveDataSourceMode.ROOM_PRIMARY

    fun refreshActiveMode(
        context: Context,
        userId: String,
        isRoomHealthy: Boolean = MasroufiDatabaseProvider.healthState.value is DatabaseHealthState.Healthy
    ): ActiveDataSourceMode {
        _activeMode.value = ActiveDataSourceMode.ROOM_PRIMARY
        return ActiveDataSourceMode.ROOM_PRIMARY
    }

    internal fun resetForTesting(context: Context) {
        prefs(context).edit().clear().commit()
        _killSwitchEnabled.value = false
        _activeMode.value = ActiveDataSourceMode.ROOM_PRIMARY
    }
}

/**
 * Thin single-repository Room facade implementing [MasroufiDataSource].
 *
 * Binds reactively to [MasroufiDatabaseProvider.dbGeneration] so ViewModels never need to be
 * recreated when the encrypted Room database opens asynchronously on cold start or reopens
 * after recovery. Never touches Firestore or requires network connectivity.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LocalRoomMasroufiDataSource(
    context: Context,
    private val remoteMirror: RemoteMirror = NoOpRemoteMirror,
    private val userIdProvider: () -> String = {
        PlatformCloudBridge.currentAuthenticatedUidOrNull() ?: LOCAL_DEVICE_USER_ID
    }
) : MasroufiDataSource {

    private val appContext = context.applicationContext

    @Volatile
    private var cachedDbRef: MasroufiDatabase? = null

    @Volatile
    private var cachedRepo: RoomMasroufiRepository? = null

    private fun currentOpenRepoOrNull(): RoomMasroufiRepository? {
        val openDb = MasroufiDatabaseProvider.getOpenInstanceOrNull() ?: return null
        if (openDb === cachedDbRef) {
            cachedRepo?.let { return it }
        }
        return RoomMasroufiRepository(
            dao = openDb.masroufiDao(),
            remoteMirror = remoteMirror,
            userIdProvider = userIdProvider
        ).also {
            cachedDbRef = openDb
            cachedRepo = it
        }
    }

    private suspend fun requireOpenRepo(): RoomMasroufiRepository? {
        currentOpenRepoOrNull()?.let { return it }
        val db = withContext(Dispatchers.IO) {
            MasroufiDatabaseProvider.getOrOpen(appContext)
        } ?: return null
        return RoomMasroufiRepository(
            dao = db.masroufiDao(),
            remoteMirror = remoteMirror,
            userIdProvider = userIdProvider
        ).also {
            cachedDbRef = db
            cachedRepo = it
        }
    }

    override fun requireUserId(explicitUserId: String?): String {
        return explicitUserId?.takeIf { it.isNotBlank() } ?: userIdProvider()
    }

    override fun observeProfile(userId: String): Flow<UserProfile?> =
        MasroufiDatabaseProvider.dbGeneration.flatMapLatest {
            currentOpenRepoOrNull()?.observeProfile(userId) ?: flowOf(null)
        }

    override fun observeTransactions(userId: String, minIsoDate: String?): Flow<List<TransactionItem>> =
        MasroufiDatabaseProvider.dbGeneration.flatMapLatest {
            currentOpenRepoOrNull()?.observeTransactions(userId, minIsoDate) ?: flowOf(emptyList())
        }

    override fun observeAccounts(userId: String): Flow<List<AccountItem>> =
        MasroufiDatabaseProvider.dbGeneration.flatMapLatest {
            currentOpenRepoOrNull()?.observeAccounts(userId) ?: flowOf(emptyList())
        }

    override fun observeEnvelopes(userId: String): Flow<List<EnvelopeConfig>> =
        MasroufiDatabaseProvider.dbGeneration.flatMapLatest {
            currentOpenRepoOrNull()?.observeEnvelopes(userId) ?: flowOf(emptyList())
        }

    override fun observeFinancialItems(userId: String): Flow<List<FinancialItem>> =
        MasroufiDatabaseProvider.dbGeneration.flatMapLatest {
            currentOpenRepoOrNull()?.observeFinancialItems(userId) ?: flowOf(emptyList())
        }

    override suspend fun saveProfile(profile: UserProfile, userId: String) {
        requireOpenRepo()?.saveProfile(profile, userId)
    }

    override suspend fun upsertTransaction(tx: TransactionItem, userId: String): String {
        val repo = requireOpenRepo() ?: return tx.id
        return repo.upsertTransaction(tx, userId)
    }

    override suspend fun getTransactionById(targetUserId: String, txId: String): TransactionItem? {
        return requireOpenRepo()?.getTransactionById(targetUserId, txId)
    }

    override suspend fun deleteTransaction(txId: String, userId: String) {
        requireOpenRepo()?.deleteTransaction(txId, userId)
    }

    override suspend fun upsertAccount(account: AccountItem, userId: String): String {
        val repo = requireOpenRepo() ?: return account.id
        return repo.upsertAccount(account, userId)
    }

    override suspend fun deleteAccount(accId: String, userId: String) {
        requireOpenRepo()?.deleteAccount(accId, userId)
    }

    override suspend fun upsertEnvelope(envelope: EnvelopeConfig, userId: String): String {
        val repo = requireOpenRepo() ?: return envelope.id
        return repo.upsertEnvelope(envelope, userId)
    }

    override suspend fun upsertEnvelopesAtomically(envelopes: List<EnvelopeConfig>, userId: String) {
        requireOpenRepo()?.upsertEnvelopesAtomically(envelopes, userId)
    }

    override suspend fun deleteEnvelope(envId: String, userId: String) {
        requireOpenRepo()?.deleteEnvelope(envId, userId)
    }

    override suspend fun upsertFinancialItem(item: FinancialItem, userId: String): String {
        val repo = requireOpenRepo() ?: return item.id
        return repo.upsertFinancialItem(item, userId)
    }

    override suspend fun upsertItemAndTransactionAtomically(
        item: FinancialItem,
        tx: TransactionItem,
        userId: String
    ) {
        requireOpenRepo()?.upsertItemAndTransactionAtomically(item, tx, userId)
    }

    override suspend fun deleteFinancialItem(itemId: String, userId: String) {
        requireOpenRepo()?.deleteFinancialItem(itemId, userId)
    }

    override suspend fun ensureSeeded(userId: String) {
        requireOpenRepo()?.ensureSeeded(userId)
    }

    override suspend fun loadDemoData(
        existingAccounts: List<AccountItem>,
        existingEnvelopes: List<EnvelopeConfig>,
        existingItems: List<FinancialItem>,
        existingTransactions: List<TransactionItem>,
        userId: String
    ) {
        requireOpenRepo()?.loadDemoData(
            existingAccounts,
            existingEnvelopes,
            existingItems,
            existingTransactions,
            userId
        )
    }

    override suspend fun resetToCleanAccount(
        existingTxIds: List<String>,
        existingItemIdsToClear: List<String>,
        existingAccounts: List<AccountItem>,
        userId: String
    ) {
        requireOpenRepo()?.resetToCleanAccount(
            existingTxIds,
            existingItemIdsToClear,
            existingAccounts,
            userId
        )
    }

    override suspend fun getSavedCredits(userId: String): List<com.masroufi.credit.data.SavedCreditEntity> {
        return requireOpenRepo()?.getSavedCredits(userId) ?: emptyList()
    }

    override fun observeLoans(userId: String): Flow<List<com.example.domain.LoanItem>> =
        MasroufiDatabaseProvider.dbGeneration.flatMapLatest {
            currentOpenRepoOrNull()?.observeLoans(userId) ?: flowOf(emptyList())
        }

    override suspend fun getLoans(userId: String): List<com.example.domain.LoanItem> {
        return requireOpenRepo()?.getLoans(userId) ?: emptyList()
    }

    override fun observeLoanRepayments(userId: String): Flow<List<com.example.domain.LoanRepaymentItem>> =
        MasroufiDatabaseProvider.dbGeneration.flatMapLatest {
            currentOpenRepoOrNull()?.observeLoanRepayments(userId) ?: flowOf(emptyList())
        }

    override suspend fun getLoanRepayments(userId: String): List<com.example.domain.LoanRepaymentItem> {
        return requireOpenRepo()?.getLoanRepayments(userId) ?: emptyList()
    }

    override suspend fun upsertLoan(loan: com.example.domain.LoanItem, userId: String): String {
        val repo = requireOpenRepo() ?: return loan.id
        return repo.upsertLoan(loan, userId)
    }

    override suspend fun deleteLoan(loanId: String, userId: String) {
        requireOpenRepo()?.deleteLoan(loanId, userId)
    }

    override suspend fun executeInternalTransfer(
        fromAccountId: String,
        toAccountId: String,
        amount: com.masroufi.core.Money,
        isoDate: String,
        desc: String,
        userId: String
    ): com.example.domain.InternalTransferResult {
        val repo = requireOpenRepo() ?: return com.example.domain.InternalTransferResult.InvalidAccounts
        return repo.executeInternalTransfer(fromAccountId, toAccountId, amount, isoDate, desc, userId)
    }

    override suspend fun deleteTransferGroup(transferGroupId: String, userId: String): Int {
        return requireOpenRepo()?.deleteTransferGroup(transferGroupId, userId) ?: 0
    }

    override suspend fun recordLoanRepayment(
        loanId: String,
        amount: com.masroufi.core.Money,
        linkedAccountId: String?,
        isoDate: String,
        note: String,
        userId: String
    ): com.example.domain.LoanRepaymentResult {
        val repo = requireOpenRepo() ?: return com.example.domain.LoanRepaymentResult.LoanNotFound(loanId)
        return repo.recordLoanRepayment(loanId, amount, linkedAccountId, isoDate, note, userId)
    }

    override suspend fun promoteSavedCreditToLoan(
        savedCreditId: String,
        linkedAccountId: String?,
        titleOverride: String?,
        userId: String
    ): Result<com.example.domain.LoanItem> {
        val repo = requireOpenRepo()
            ?: return Result.failure(IllegalStateException("Base de données locale indisponible."))
        return repo.promoteSavedCreditToLoan(savedCreditId, linkedAccountId, titleOverride, userId)
    }

    // --- Phase 6: Recurrence Engine ---

    override fun observeRecurringRules(userId: String): Flow<List<com.example.domain.RecurringRuleItem>> =
        MasroufiDatabaseProvider.dbGeneration.flatMapLatest {
            currentOpenRepoOrNull()?.observeRecurringRules(userId) ?: flowOf(emptyList())
        }

    override suspend fun getRecurringRules(userId: String): List<com.example.domain.RecurringRuleItem> {
        return requireOpenRepo()?.getRecurringRules(userId) ?: emptyList()
    }

    override suspend fun upsertRecurringRule(
        rule: com.example.domain.RecurringRuleItem,
        userId: String
    ): String {
        val repo = requireOpenRepo() ?: return rule.id
        return repo.upsertRecurringRule(rule, userId)
    }

    override suspend fun deleteRecurringRule(ruleId: String, userId: String) {
        requireOpenRepo()?.deleteRecurringRule(ruleId, userId)
    }

    override suspend fun postRecurringOccurrence(
        ruleId: String,
        occurrenceIsoDate: String,
        amountOverride: com.masroufi.core.Money?,
        userId: String
    ): com.example.domain.RecurringPostResult {
        val repo = requireOpenRepo() ?: return com.example.domain.RecurringPostResult.RuleNotFound(ruleId)
        return repo.postRecurringOccurrence(ruleId, occurrenceIsoDate, amountOverride, userId)
    }

    override suspend fun skipRecurringOccurrence(
        ruleId: String,
        occurrenceIsoDate: String,
        userId: String
    ): Boolean {
        return requireOpenRepo()?.skipRecurringOccurrence(ruleId, occurrenceIsoDate, userId) ?: false
    }

    override suspend fun processDueAutoPostRules(
        todayIso: String,
        userId: String
    ): Int {
        return requireOpenRepo()?.processDueAutoPostRules(todayIso, userId) ?: 0
    }

    override fun observeSearchTransactions(
        criteria: com.example.domain.TransactionSearchCriteria,
        userId: String
    ): Flow<List<TransactionItem>> =
        MasroufiDatabaseProvider.dbGeneration.flatMapLatest {
            currentOpenRepoOrNull()?.observeSearchTransactions(criteria, userId) ?: flowOf(emptyList())
        }

    override suspend fun searchTransactions(
        criteria: com.example.domain.TransactionSearchCriteria,
        userId: String
    ): List<TransactionItem> {
        return requireOpenRepo()?.searchTransactions(criteria, userId) ?: emptyList()
    }

    // --- Phase 8A: Split Transactions & Custom Tags ---

    override fun observeTags(userId: String): Flow<List<com.example.domain.TagItem>> =
        MasroufiDatabaseProvider.dbGeneration.flatMapLatest {
            currentOpenRepoOrNull()?.observeTags(userId) ?: flowOf(emptyList())
        }

    override suspend fun getTags(userId: String): List<com.example.domain.TagItem> {
        return requireOpenRepo()?.getTags(userId) ?: emptyList()
    }

    override suspend fun getSplitsForUser(userId: String): List<com.example.domain.TransactionSplitItem> {
        return requireOpenRepo()?.getSplitsForUser(userId) ?: emptyList()
    }

    override suspend fun getTransactionTagsForUser(userId: String): List<com.example.domain.TransactionTagLink> {
        return requireOpenRepo()?.getTransactionTagsForUser(userId) ?: emptyList()
    }

    override suspend fun upsertTag(tag: com.example.domain.TagItem, userId: String): com.example.domain.TagItem {
        return requireOpenRepo()?.upsertTag(tag, userId) ?: tag
    }

    override suspend fun renameOrUpdateTag(
        tagId: String,
        newName: String,
        newColorHex: String,
        userId: String
    ): com.example.domain.TagItem? {
        return requireOpenRepo()?.renameOrUpdateTag(tagId, newName, newColorHex, userId)
    }

    override suspend fun deleteTag(tagId: String, userId: String) {
        requireOpenRepo()?.deleteTag(tagId, userId)
    }

    override suspend fun upsertTransactionWithSplitsAndTags(
        tx: TransactionItem,
        splits: List<com.example.domain.TransactionSplitItem>,
        tags: List<com.example.domain.TagItem>,
        explicitlyClearSplitsForTransfer: Boolean,
        userId: String
    ): String {
        val repo = requireOpenRepo() ?: return tx.id
        return repo.upsertTransactionWithSplitsAndTags(
            tx = tx,
            splits = splits,
            tags = tags,
            explicitlyClearSplitsForTransfer = explicitlyClearSplitsForTransfer,
            userId = userId
        )
    }

    override suspend fun restoreFullBackupAtomically(
        profile: UserProfile?,
        customPrefsItem: FinancialItem?,
        accounts: List<AccountItem>,
        envelopes: List<EnvelopeConfig>,
        financialItems: List<FinancialItem>,
        transactions: List<TransactionItem>,
        staleTxIdsToDelete: List<String>,
        staleItemIdsToDelete: List<String>,
        staleAccountIdsToDelete: List<String>,
        staleEnvelopeIdsToDelete: List<String>,
        onChunkProgress: (completedChunks: Int, totalChunks: Int) -> Unit,
        userId: String,
        savedCredits: List<com.masroufi.credit.data.SavedCreditEntity>,
        staleSavedCreditIdsToDelete: List<String>,
        loans: List<com.example.domain.LoanItem>,
        loanRepayments: List<com.example.domain.LoanRepaymentItem>,
        staleLoanIdsToDelete: List<String>,
        staleLoanRepaymentIdsToDelete: List<String>,
        recurringRules: List<com.example.domain.RecurringRuleItem>,
        staleRecurringRuleIdsToDelete: List<String>,
        transactionSplits: List<com.example.domain.TransactionSplitItem>,
        tags: List<com.example.domain.TagItem>,
        transactionTags: List<com.example.domain.TransactionTagLink>
    ) {
        requireOpenRepo()?.restoreFullBackupAtomically(
            profile,
            customPrefsItem,
            accounts,
            envelopes,
            financialItems,
            transactions,
            staleTxIdsToDelete,
            staleItemIdsToDelete,
            staleAccountIdsToDelete,
            staleEnvelopeIdsToDelete,
            onChunkProgress,
            userId,
            savedCredits,
            staleSavedCreditIdsToDelete,
            loans,
            loanRepayments,
            staleLoanIdsToDelete,
            staleLoanRepaymentIdsToDelete,
            recurringRules,
            staleRecurringRuleIdsToDelete,
            transactionSplits,
            tags,
            transactionTags
        )
    }

    override suspend fun adoptLocalDataIntoUser(sourceUserId: String, targetUserId: String): Int {
        return requireOpenRepo()?.adoptLocalDataIntoUser(sourceUserId, targetUserId) ?: 0
    }
}
