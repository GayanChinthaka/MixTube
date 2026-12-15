package com.pokerlanka.mixtube.data.account

internal object YouTubeSyncPolicy {
    const val SYNC_COOLDOWN_SECONDS = 4L * 3600L
    const val CATEGORY_SYNC_COOLDOWN_MS = 5L * 60L * 1000L

    /**
     * Guards against wiping a local library when YouTube returns 0 items due to an expired session,
     * network glitch, or changed renderer shape. Deletion of local-missing items is allowed when
     * remote is non-empty, or when local only holds at most 1 item.
     */
    fun shouldCleanupMissingLocalItems(
        remoteCount: Int,
        localCount: Int,
    ): Boolean = remoteCount > 0 || localCount <= 1

    fun accountIdentityKey(account: YouTubeAccount): String =
        account.dataSyncId?.takeIf(String::isNotBlank)
            ?: account.email?.takeIf(String::isNotBlank)
            ?: account.channelHandle?.takeIf(String::isNotBlank)
            ?: account.name.takeIf(String::isNotBlank)
            ?: "cookie:${account.cookie.hashCode()}"

    fun shouldMergePreLoginLibrary(
        lastSyncedAccountId: String,
        currentAccountId: String,
    ): Boolean = lastSyncedAccountId.isBlank() && currentAccountId.isNotBlank()

    fun isAccountSwitch(
        lastSyncedAccountId: String,
        currentAccountId: String,
    ): Boolean = lastSyncedAccountId.isNotBlank() && currentAccountId.isNotBlank() && lastSyncedAccountId != currentAccountId

    fun hasCooldownElapsed(
        lastSyncEpochSec: Long,
        nowEpochSec: Long,
        cooldownSeconds: Long = SYNC_COOLDOWN_SECONDS,
    ): Boolean = nowEpochSec - lastSyncEpochSec >= cooldownSeconds

    fun sortPendingForExecution(actions: List<PendingSyncAction>): List<PendingSyncAction> =
        actions.sortedWith(compareBy<PendingSyncAction>({ it.executionPriority }, { it.timestamp }))
}
