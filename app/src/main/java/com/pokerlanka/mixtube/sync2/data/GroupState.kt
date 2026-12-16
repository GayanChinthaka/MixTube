package com.pokerlanka.mixtube.sync2.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.pokerlanka.mixtube.sync2.roster.Entry
import com.pokerlanka.mixtube.sync2.roster.canonicalEntry
import com.pokerlanka.mixtube.sync2.roster.parseEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** A roster entry the user kept between sides of a contested roster. It never leaves this device. */
@Entity(tableName = "roster_pin")
data class RosterPinRow(
    @PrimaryKey val hash: String,
)

/** The group this device belongs to, and how far it has written and read. */
@Entity(tableName = "group_record")
data class GroupRecord(
    val groupId: String,
    val link: String,
    val ownSeq: Long = 0,
    val ownPrev: String = "00".repeat(32),
    val cursor: Long = 0,
    @PrimaryKey val id: Int = 1,
)

/** The verified roster, entry by entry, as canonical JSON. */
@Entity(tableName = "roster")
data class RosterRow(
    @PrimaryKey val seq: Long,
    val entry: String,
)

/** How far this device has read each other device's log. */
@Entity(tableName = "streams")
data class StreamRow(
    @PrimaryKey val did: String,
    val seq: Long,
    val hash: String,
)

@Dao
interface GroupDao {
    @Query("SELECT * FROM group_record WHERE id = 1")
    suspend fun group(): GroupRecord?

    @Query("SELECT * FROM group_record WHERE id = 1")
    fun observeGroup(): Flow<GroupRecord?>

    @Query("UPDATE group_record SET ownSeq = :seq, ownPrev = :prev WHERE id = 1")
    suspend fun setOwn(
        seq: Long,
        prev: String,
    )

    @Upsert
    suspend fun saveGroup(record: GroupRecord)

    @Query("SELECT * FROM roster ORDER BY seq")
    suspend fun roster(): List<RosterRow>

    @Query("SELECT * FROM roster ORDER BY seq")
    fun observeRoster(): Flow<List<RosterRow>>

    @Upsert
    suspend fun addRoster(rows: List<RosterRow>)

    @Query("DELETE FROM roster")
    suspend fun clearRoster()

    /** Takes the fork winner's chain in place of the one this device had. */
    @Transaction
    suspend fun replaceRoster(rows: List<RosterRow>) {
        clearRoster()
        addRoster(rows)
    }

    @Query("SELECT hash FROM roster_pin")
    suspend fun rosterPins(): List<String>

    @Upsert
    suspend fun addRosterPin(pin: RosterPinRow)

    @Query("SELECT * FROM streams")
    suspend fun streams(): List<StreamRow>

    @Upsert
    suspend fun saveStreamRows(rows: List<StreamRow>)

    @Query("UPDATE group_record SET cursor = :cursor WHERE id = 1")
    suspend fun saveCursor(cursor: Long)

    /** How far reading got, in one transaction so streams and the cursor never disagree. */
    @Transaction
    suspend fun saveStreams(
        rows: List<StreamRow>,
        cursor: Long,
    ) {
        saveStreamRows(rows)
        saveCursor(cursor)
    }
}

private fun rows(entries: List<Entry>) = entries.map { RosterRow(it.seq, canonicalEntry(it)) }

fun List<RosterRow>.toEntries(): List<Entry> = map { parseEntry(Json.parseToJsonElement(it.entry)) }

/** The verified roster's current epoch, or null while this device holds no roster. */
fun GroupDao.observeEpoch(): Flow<Int?> =
    observeRoster().map { rows -> rows.toEntries().mapNotNull { it.epoch?.n }.lastOrNull() }.distinctUntilChanged()

suspend fun GroupDao.addEntries(entries: List<Entry>) = addRoster(rows(entries))

suspend fun GroupDao.replaceRoster(entries: List<Entry>) = replaceRoster(rows(entries))
