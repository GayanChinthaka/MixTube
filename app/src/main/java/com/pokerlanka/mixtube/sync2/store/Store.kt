package com.pokerlanka.mixtube.sync2.store

import com.pokerlanka.mixtube.sync.crypto.SyncBytes
import com.pokerlanka.mixtube.sync2.crypto.ProtocolError
import com.pokerlanka.mixtube.sync2.crypto.reject
import com.pokerlanka.mixtube.sync2.roster.Entry
import com.pokerlanka.mixtube.sync2.roster.EpochField

/** What the sync engine needs from a store: what this device holds of its group. */
interface Store {
    suspend fun rosterAfter(after: Long): List<Entry>

    /** Every roster entry held, fork candidates included. */
    suspend fun rosterView(): List<Entry> = rosterAfter(-1)

    suspend fun appendRoster(
        head: String,
        entry: Entry,
        wraps: Map<String, String>,
        chain: String?,
    ): Appended

    /** A wrap or chain box: [kc] is the `<kc:16>` of its path. */
    suspend fun key(
        epoch: Int,
        kc: String,
        name: String,
    ): ByteArray?

    suspend fun putObject(
        path: String,
        bytes: ByteArray,
    )

    suspend fun getObject(path: String): ByteArray?

    /** Deletes an object; one that is already gone counts as deleted. */
    suspend fun deleteObject(path: String)

    /** Lets go of a held wrap or chain box that failed its checks, so the next sync asks for it again. */
    suspend fun forgetKey(
        epoch: Int,
        kc: String,
        name: String,
    ) = Unit
}

/** A store that lists what arrived after a cursor. */
interface ChangeList : Store {
    /** Objects that arrived after [cursor], and the cursor to pass next time. */
    suspend fun changes(cursor: Long): Pair<List<ChangedObject>, Long>
}

/** Where a wrap or chain box lives under `keys/`: its epoch, its `<kc:16>`, and a member's id or `chain`. */
data class KeyName(
    val epoch: Int,
    val kc: String,
    val name: String,
)

/** An epoch's `<kc:16>`, from the `kc` an entry names. */
internal fun kcNameOf(field: EpochField): String = kcName(wrapBytes(field.kc))

/** The epoch and `<kc:16>` an appended [entry]'s wraps belong to: the epoch it starts, or the one in force on [chain]. */
internal fun wrapsEpoch(
    entry: Entry,
    chain: List<Entry>,
): Pair<Int, String> {
    val field = entry.epoch ?: chain.lastOrNull { it.epoch != null }?.epoch ?: reject(ProtocolError.ROSTER_CHAIN)
    return field.n to kcNameOf(field)
}

/**
 * The wraps and chain boxes a store holds for [me] along [chain] and for the [standing] entries that lost: a chain box for
 * every epoch after genesis, and [me]'s wrap only for the epochs since it joined.
 */
internal fun keyNames(
    chain: List<Entry>,
    standing: List<Entry>,
    me: String,
): List<KeyName> {
    val names = ArrayList<KeyName>()
    for ((index, entry) in (chain + standing).withIndex()) {
        val started = entry.epoch
        if (started != null) {
            val kc = kcNameOf(started)
            if (started.n > 0) names += KeyName(started.n, kc, "chain")
            if (me in started.to) names += KeyName(started.n, kc, me)
        } else if (entry.add.orEmpty().any { it.did == me }) {
            val (epoch, kc) = wrapsEpoch(entry, chain.take(index))
            names += KeyName(epoch, kc, me)
        }
    }
    return names
}

/** A wrap or chain box as an append carries it, in base64url. */
internal fun wrapBytes(b64: String): ByteArray =
    runCatching { SyncBytes.b64urlDecode(b64) }.getOrNull() ?: reject(ProtocolError.ROSTER_FORMAT)

/** Whether an append landed, or lost to another device's append at the same head. */
sealed interface Appended {
    data object Done : Appended

    data class Conflict(
        val head: String,
    ) : Appended
}

data class ChangedObject(
    val path: String,
    val size: Long,
)
