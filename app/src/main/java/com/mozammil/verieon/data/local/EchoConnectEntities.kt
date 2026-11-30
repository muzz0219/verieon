package com.mozammil.verieon.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

// ---------------------------------------------------------------------------
// Echo Connect tables (Room v8, 1 Dec 2026).
//
// Echo Connect (§9.3 in echo-features-ui.md) pairs this phone with a
// desktop client — or with another Verieon phone — over the local
// Wi-Fi only. No cloud, no account. The pairing is a 6-digit code
// (rotates every 60 s) that buys one shared token; the token is what
// every later LAN request presents. Two tables:
//
//  * echo_paired_devices — one row per paired peer: the peer's stable
//    device id, its display name, its last known LAN address, and the
//    shared token. The token is generated per pairing with
//    UUID.randomUUID (never hard-coded, never shared between pairs).
//  * echo_sync_log — the timestamped sync history Echo shows next to
//    Force Sync: every pair / sync / failure lands here, newest first,
//    capped at 100 rows so the table cannot grow without bound.
// ---------------------------------------------------------------------------

@Entity(tableName = "echo_paired_devices")
data class EchoPairedDeviceEntity(
    /** The peer's stable device id (its own UUID, not ours). */
    @PrimaryKey val deviceId: String,
    val deviceName: String,
    /** Last known LAN address — DHCP moves it, so this is a hint, not an identity. */
    val host: String,
    val port: Int,
    /** Shared pairing token for this pair (UUID, generated at pairing time). */
    val token: String,
    val pairedAt: Long,
    val lastSeenAt: Long,
)

@Entity(tableName = "echo_sync_log")
data class EchoSyncLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    /** MANUAL or AUTO. */
    val trigger: String,
    /** Peer display name, or "—" for server-local events. */
    val peerName: String,
    /** PAIR / SYNC / UNPAIR / SERVER. */
    val kind: String,
    /** One plain-English line, e.g. "Synced 3 playlists, 12 liked songs". */
    val summary: String,
    val success: Boolean,
)

@Dao
interface EchoPairedDeviceDao {

    @Query("SELECT * FROM echo_paired_devices ORDER BY pairedAt ASC")
    fun getAll(): Flow<List<EchoPairedDeviceEntity>>

    @Query("SELECT * FROM echo_paired_devices")
    suspend fun getAllNow(): List<EchoPairedDeviceEntity>

    @Query("SELECT * FROM echo_paired_devices WHERE deviceId = :deviceId")
    suspend fun get(deviceId: String): EchoPairedDeviceEntity?

    @Query("SELECT * FROM echo_paired_devices WHERE token = :token")
    suspend fun getByToken(token: String): EchoPairedDeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: EchoPairedDeviceEntity)

    @Query("UPDATE echo_paired_devices SET host = :host, lastSeenAt = :seenAt WHERE deviceId = :deviceId")
    suspend fun updateSeen(deviceId: String, host: String, seenAt: Long)

    @Query("DELETE FROM echo_paired_devices WHERE deviceId = :deviceId")
    suspend fun delete(deviceId: String)
}

@Dao
interface EchoSyncLogDao {

    @Query("SELECT * FROM echo_sync_log ORDER BY timestamp DESC LIMIT 100")
    fun getRecent(): Flow<List<EchoSyncLogEntity>>

    @Insert
    suspend fun insert(entry: EchoSyncLogEntity)

    /**
     * Keeps the newest 100 rows. Called after every insert — the log
     * is a history, not an archive.
     */
    @Query(
        "DELETE FROM echo_sync_log WHERE id NOT IN " +
            "(SELECT id FROM echo_sync_log ORDER BY timestamp DESC LIMIT 100)",
    )
    suspend fun prune()

    @Query("DELETE FROM echo_sync_log")
    suspend fun deleteAll()
}
