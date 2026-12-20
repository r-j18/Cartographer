package com.cartographer.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.cartographer.app.data.db.CartographerDatabase
import com.cartographer.app.data.db.NodeProgressEntity
import com.cartographer.app.data.db.PracticeDayEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ProgressBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtEpochMs: Long,
    val nodeProgress: List<NodeProgressEntity>,
    val practiceDays: List<PracticeDayEntity>
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

/**
 * Pure-Kotlin JSON serializer/deserializer for Settings backup export & import.
 */
object ProgressBackupCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun encode(payload: ProgressBackupPayload): String = json.encodeToString(payload)

    fun decode(rawJson: String): Result<ProgressBackupPayload> = runCatching {
        val decoded = json.decodeFromString<ProgressBackupPayload>(rawJson)
        require(decoded.schemaVersion in 1..ProgressBackupPayload.CURRENT_SCHEMA_VERSION) {
            "Unsupported backup schemaVersion: ${decoded.schemaVersion}"
        }
        decoded
    }
}

/**
 * Exports and imports Cartographer progress JSON via Storage Access Framework [Uri]s.
 */
class ProgressBackupManager(
    private val context: Context,
    private val database: CartographerDatabase
) {

    suspend fun exportToUri(uri: Uri, nowEpochMs: Long = System.currentTimeMillis()): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val nodes = database.nodeProgressDao().getAll()
                val days = database.practiceDayDao().getAll()
                val payload = ProgressBackupPayload(
                    exportedAtEpochMs = nowEpochMs,
                    nodeProgress = nodes,
                    practiceDays = days
                )
                val encoded = ProgressBackupCodec.encode(payload)
                val outputStream = context.contentResolver.openOutputStream(uri)
                    ?: error("Unable to open output stream for $uri")
                outputStream.bufferedWriter().use { writer ->
                    writer.write(encoded)
                }
            }
        }

    suspend fun importFromUri(uri: Uri): Result<ProgressBackupPayload> =
        withContext(Dispatchers.IO) {
            runCatching {
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: error("Unable to open input stream for $uri")
                val raw = inputStream.bufferedReader().use { it.readText() }
                val payload = ProgressBackupCodec.decode(raw).getOrThrow()

                database.withTransaction {
                    database.nodeProgressDao().clearAll()
                    database.practiceDayDao().clearAll()
                    database.nodeProgressDao().upsertAll(payload.nodeProgress)
                    database.practiceDayDao().upsertAll(payload.practiceDays)
                }
                payload
            }
        }
}
