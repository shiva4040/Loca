package com.loca.app.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.loca.app.core.detection.*
import org.json.JSONObject
import java.util.UUID

/**
 * Phase 5 & 20: Persistent Offline Synchronization Queue.
 * Uses native Android SQLite to queue real GPS observations, SOS triggers,
 * and emergency actions when connectivity is unavailable.
 * Strictly account-scoped to guarantee user data isolation and prevent cross-account leakage.
 */
data class OfflineQueueItem(
    val localId: String,
    val userId: String = "",
    val eventType: String,
    val payload: String,
    val createdAt: Long,
    val attemptCount: Int,
    val lastAttemptAt: Long?,
    val status: String,
    val idempotencyKey: String
)

class OfflineQueueDbHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {

    companion object {
        const val DATABASE_NAME = "loca_offline_queue.db"
        const val DATABASE_VERSION = 3

        const val TABLE_NAME = "offline_queue"
        const val COL_LOCAL_ID = "local_id"
        const val COL_USER_ID = "user_id"
        const val COL_EVENT_TYPE = "event_type"
        const val COL_PAYLOAD = "payload"
        const val COL_CREATED_AT = "created_at"
        const val COL_ATTEMPT_COUNT = "attempt_count"
        const val COL_LAST_ATTEMPT_AT = "last_attempt_at"
        const val COL_STATUS = "status"
        const val COL_IDEMPOTENCY_KEY = "idempotency_key"

        // Impact Events Table
        const val TABLE_IMPACT = "impact_events_local"
        const val COL_IMP_ID = "id"
        const val COL_IMP_USER_ID = "user_id"
        const val COL_IMP_CIRCLE_ID = "circle_id"
        const val COL_IMP_TYPE = "event_type"
        const val COL_IMP_DETECTED_AT = "detected_at"
        const val COL_IMP_CONFIDENCE = "confidence_score"
        const val COL_IMP_CONF_KIND = "confidence_kind"
        const val COL_IMP_SEVERITY = "severity"
        const val COL_IMP_EVIDENCE = "evidence_summary"
        const val COL_IMP_LAT = "latitude"
        const val COL_IMP_LNG = "longitude"
        const val COL_IMP_ACCURACY = "accuracy"
        const val COL_IMP_LOC_TIME = "location_time"
        const val COL_IMP_RESPONSE = "user_response"
        const val COL_IMP_ESCALATION = "escalation_status"
        const val COL_IMP_SYNCED = "is_synced"
        const val COL_IMP_SYNC_ERROR = "sync_error"

        const val STATUS_PENDING = "PENDING"
        const val STATUS_SYNCING = "SYNCING"
        const val STATUS_SYNC_ERROR = "SYNC_ERROR"

        private const val MAX_QUEUE_ITEMS_PER_USER = 2000

        @Volatile
        private var instance: OfflineQueueDbHelper? = null

        fun getInstance(context: Context): OfflineQueueDbHelper {
            return instance ?: synchronized(this) {
                instance ?: OfflineQueueDbHelper(context.applicationContext).also { instance = it }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS $TABLE_NAME (
                $COL_LOCAL_ID TEXT PRIMARY KEY,
                $COL_USER_ID TEXT NOT NULL DEFAULT '',
                $COL_EVENT_TYPE TEXT NOT NULL,
                $COL_PAYLOAD TEXT NOT NULL,
                $COL_CREATED_AT INTEGER NOT NULL,
                $COL_ATTEMPT_COUNT INTEGER NOT NULL DEFAULT 0,
                $COL_LAST_ATTEMPT_AT INTEGER,
                $COL_STATUS TEXT NOT NULL,
                $COL_IDEMPOTENCY_KEY TEXT NOT NULL UNIQUE
            )
        """.trimIndent())

        db.execSQL("""
            CREATE INDEX IF NOT EXISTS idx_offline_queue_user_status_time
            ON $TABLE_NAME ($COL_USER_ID, $COL_STATUS, $COL_CREATED_AT)
        """.trimIndent())

        createImpactTable(db)
    }

    private fun createImpactTable(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS $TABLE_IMPACT (
                $COL_IMP_ID TEXT PRIMARY KEY,
                $COL_IMP_USER_ID TEXT NOT NULL DEFAULT '',
                $COL_IMP_CIRCLE_ID TEXT NOT NULL DEFAULT '',
                $COL_IMP_TYPE TEXT NOT NULL,
                $COL_IMP_DETECTED_AT INTEGER NOT NULL,
                $COL_IMP_CONFIDENCE REAL NOT NULL,
                $COL_IMP_CONF_KIND TEXT NOT NULL,
                $COL_IMP_SEVERITY TEXT NOT NULL,
                $COL_IMP_EVIDENCE TEXT,
                $COL_IMP_LAT REAL,
                $COL_IMP_LNG REAL,
                $COL_IMP_ACCURACY REAL,
                $COL_IMP_LOC_TIME INTEGER,
                $COL_IMP_RESPONSE TEXT NOT NULL,
                $COL_IMP_ESCALATION TEXT NOT NULL,
                $COL_IMP_SYNCED INTEGER NOT NULL DEFAULT 0,
                $COL_IMP_SYNC_ERROR TEXT
            )
        """.trimIndent())

        db.execSQL("""
            CREATE INDEX IF NOT EXISTS idx_impact_user_time
            ON $TABLE_IMPACT ($COL_IMP_USER_ID, $COL_IMP_DETECTED_AT DESC)
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            try {
                db.execSQL("ALTER TABLE $TABLE_NAME ADD COLUMN $COL_USER_ID TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_offline_queue_user_status_time ON $TABLE_NAME ($COL_USER_ID, $COL_STATUS, $COL_CREATED_AT)")
            } catch (_: Exception) {}
        }
        if (oldVersion < 3) {
            try {
                createImpactTable(db)
            } catch (_: Exception) {}
        }
    }

    /**
     * Enqueues an offline item with account ownership and idempotency key.
     * Enforces queue bounding to avoid unbounded storage growth.
     */
    fun enqueue(
        userId: String = "",
        eventType: String,
        payloadJson: String,
        idempotencyKey: String = UUID.randomUUID().toString()
    ): String {
        val localId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val db = writableDatabase

        // Bounded queue enforcement: trim oldest items for this user if queue exceeds maximum limit
        pruneExcessItems(db, userId)

        val values = ContentValues().apply {
            put(COL_LOCAL_ID, localId)
            put(COL_USER_ID, userId)
            put(COL_EVENT_TYPE, eventType)
            put(COL_PAYLOAD, payloadJson)
            put(COL_CREATED_AT, now)
            put(COL_ATTEMPT_COUNT, 0)
            put(COL_STATUS, STATUS_PENDING)
            put(COL_IDEMPOTENCY_KEY, idempotencyKey)
        }
        db.insertWithOnConflict(TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_IGNORE)
        return localId
    }

    private fun pruneExcessItems(db: SQLiteDatabase, userId: String) {
        try {
            val cursor = db.rawQuery(
                "SELECT COUNT(*) FROM $TABLE_NAME WHERE $COL_USER_ID = ?",
                arrayOf(userId)
            )
            val count = cursor.use { if (it.moveToFirst()) it.getInt(0) else 0 }
            if (count >= MAX_QUEUE_ITEMS_PER_USER) {
                val excess = count - MAX_QUEUE_ITEMS_PER_USER + 1
                db.execSQL("""
                    DELETE FROM $TABLE_NAME WHERE $COL_LOCAL_ID IN (
                        SELECT $COL_LOCAL_ID FROM $TABLE_NAME
                        WHERE $COL_USER_ID = ?
                        ORDER BY $COL_CREATED_AT ASC
                        LIMIT $excess
                    )
                """.trimIndent(), arrayOf(userId))
            }
        } catch (_: Exception) {}
    }

    /**
     * Retrieves up to [limit] pending or retryable items strictly for [userId],
     * ordered chronologically for faithful playback.
     */
    fun getPendingItems(userId: String? = null, limit: Int = 50): List<OfflineQueueItem> {
        val items = mutableListOf<OfflineQueueItem>()
        val db = readableDatabase
        val selection: String
        val selectionArgs: Array<String>
        if (!userId.isNullOrBlank()) {
            selection = "$COL_USER_ID = ? AND $COL_STATUS IN (?, ?)"
            selectionArgs = arrayOf(userId, STATUS_PENDING, STATUS_SYNC_ERROR)
        } else {
            selection = "$COL_STATUS IN (?, ?)"
            selectionArgs = arrayOf(STATUS_PENDING, STATUS_SYNC_ERROR)
        }

        val cursor = db.query(
            TABLE_NAME,
            null,
            selection,
            selectionArgs,
            null,
            null,
            "$COL_CREATED_AT ASC",
            limit.toString()
        )
        cursor.use {
            while (it.moveToNext()) {
                val localId = it.getString(it.getColumnIndexOrThrow(COL_LOCAL_ID))
                val itemUserId = it.getString(it.getColumnIndexOrThrow(COL_USER_ID))
                val eventType = it.getString(it.getColumnIndexOrThrow(COL_EVENT_TYPE))
                val payload = it.getString(it.getColumnIndexOrThrow(COL_PAYLOAD))
                val createdAt = it.getLong(it.getColumnIndexOrThrow(COL_CREATED_AT))
                val attemptCount = it.getInt(it.getColumnIndexOrThrow(COL_ATTEMPT_COUNT))
                val lastAttemptAt = if (it.isNull(it.getColumnIndexOrThrow(COL_LAST_ATTEMPT_AT))) null else it.getLong(it.getColumnIndexOrThrow(COL_LAST_ATTEMPT_AT))
                val status = it.getString(it.getColumnIndexOrThrow(COL_STATUS))
                val idempotencyKey = it.getString(it.getColumnIndexOrThrow(COL_IDEMPOTENCY_KEY))

                items.add(
                    OfflineQueueItem(
                        localId = localId,
                        userId = itemUserId,
                        eventType = eventType,
                        payload = payload,
                        createdAt = createdAt,
                        attemptCount = attemptCount,
                        lastAttemptAt = lastAttemptAt,
                        status = status,
                        idempotencyKey = idempotencyKey
                    )
                )
            }
        }
        return items
    }

    /**
     * Marks batch of items as SYNCING to avoid duplicate flight during synchronization.
     */
    fun markSyncing(localIds: List<String>) {
        if (localIds.isEmpty()) return
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            for (id in localIds) {
                val values = ContentValues().apply {
                    put(COL_STATUS, STATUS_SYNCING)
                    put(COL_LAST_ATTEMPT_AT, now)
                }
                db.update(TABLE_NAME, values, "$COL_LOCAL_ID = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Resets items back to PENDING if synchronization could not complete (e.g. network failure).
     */
    fun resetSyncingToPending(localIds: List<String>) {
        if (localIds.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (id in localIds) {
                val values = ContentValues().apply {
                    put(COL_STATUS, STATUS_PENDING)
                }
                db.update(TABLE_NAME, values, "$COL_LOCAL_ID = ? AND $COL_STATUS = ?", arrayOf(id, STATUS_SYNCING))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Removes only acknowledged items from the offline queue.
     */
    fun removeAcknowledged(localIds: List<String>) {
        if (localIds.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (id in localIds) {
                db.delete(TABLE_NAME, "$COL_LOCAL_ID = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Marks item as SYNC_ERROR and increments attempt count for exponential retry.
     */
    fun markError(localId: String) {
        val db = writableDatabase
        db.execSQL("""
            UPDATE $TABLE_NAME
            SET $COL_STATUS = '$STATUS_SYNC_ERROR',
                $COL_ATTEMPT_COUNT = $COL_ATTEMPT_COUNT + 1,
                $COL_LAST_ATTEMPT_AT = ?
            WHERE $COL_LOCAL_ID = ?
        """.trimIndent(), arrayOf(System.currentTimeMillis(), localId))
    }

    /**
     * Returns count of items pending sync for [userId], or all items if null.
     */
    fun getPendingCount(userId: String? = null): Int {
        val db = readableDatabase
        val sql: String
        val args: Array<String>?
        if (!userId.isNullOrBlank()) {
            sql = "SELECT COUNT(*) FROM $TABLE_NAME WHERE $COL_USER_ID = ? AND $COL_STATUS != '$STATUS_SYNCING'"
            args = arrayOf(userId)
        } else {
            sql = "SELECT COUNT(*) FROM $TABLE_NAME WHERE $COL_STATUS != '$STATUS_SYNCING'"
            args = null
        }

        val cursor = db.rawQuery(sql, args)
        cursor.use {
            if (it.moveToFirst()) {
                return it.getInt(0)
            }
        }
        return 0
    }

    /**
     * Clears offline records belonging exclusively to [userId].
     * Preserves other users' queued records on shared devices.
     */
    fun clearForUser(userId: String) {
        if (userId.isBlank()) return
        val db = writableDatabase
        db.delete(TABLE_NAME, "$COL_USER_ID = ?", arrayOf(userId))
    }

    fun clearAll() {
        val db = writableDatabase
        db.delete(TABLE_NAME, null, null)
    }

    // ==========================================
    // Phase 13 & 14: Impact Events Persistence
    // ==========================================

    fun saveImpactEvent(event: ImpactEvent, userId: String, circleId: String = "") {
        val db = writableDatabase
        val evidenceMap = event.evidenceSummary.toMutableMap()
        if (event.detectedByUserId != null) evidenceMap["detectedByUserId"] = event.detectedByUserId
        if (event.detectedByUserName != null) evidenceMap["detectedByUserName"] = event.detectedByUserName
        if (event.detectedByDeviceId != null) evidenceMap["detectedByDeviceId"] = event.detectedByDeviceId
        if (event.detectedByDeviceName != null) evidenceMap["detectedByDeviceName"] = event.detectedByDeviceName
        if (event.affectedUserId != null) evidenceMap["affectedUserId"] = event.affectedUserId
        if (event.affectedUserName != null) evidenceMap["affectedUserName"] = event.affectedUserName

        val evidenceJson = JSONObject(evidenceMap as Map<*, *>).toString()
        val values = ContentValues().apply {
            put(COL_IMP_ID, event.id)
            put(COL_IMP_USER_ID, event.detectedByUserId ?: userId)
            put(COL_IMP_CIRCLE_ID, event.circleId ?: circleId)
            put(COL_IMP_TYPE, event.eventType.name)
            put(COL_IMP_DETECTED_AT, event.detectedAtMillis)
            put(COL_IMP_CONFIDENCE, event.confidenceScore)
            put(COL_IMP_CONF_KIND, event.confidenceKind.name)
            put(COL_IMP_SEVERITY, event.severity.name)
            put(COL_IMP_EVIDENCE, evidenceJson)
            put(COL_IMP_LAT, event.latitude)
            put(COL_IMP_LNG, event.longitude)
            put(COL_IMP_ACCURACY, event.locationAccuracyM)
            put(COL_IMP_LOC_TIME, event.locationTimestampMillis)
            put(COL_IMP_RESPONSE, event.userResponse.name)
            put(COL_IMP_ESCALATION, event.escalationStatus.name)
            put(COL_IMP_SYNCED, if (event.isSynced) 1 else 0)
            put(COL_IMP_SYNC_ERROR, event.syncError)
        }
        db.insertWithOnConflict(TABLE_IMPACT, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun updateImpactUserResponse(
        eventId: String,
        response: UserSafetyResponse,
        escalation: ImpactEscalationStatus
    ) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_IMP_RESPONSE, response.name)
            put(COL_IMP_ESCALATION, escalation.name)
            put(COL_IMP_SYNCED, 0) // Mark dirty for sync
        }
        db.update(TABLE_IMPACT, values, "$COL_IMP_ID = ?", arrayOf(eventId))
    }

    fun markImpactEventSynced(eventId: String) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_IMP_SYNCED, 1)
            putNull(COL_IMP_SYNC_ERROR)
        }
        db.update(TABLE_IMPACT, values, "$COL_IMP_ID = ?", arrayOf(eventId))
    }

    fun getUnsyncedImpactEvents(userId: String): List<ImpactEvent> {
        val db = readableDatabase
        val list = mutableListOf<ImpactEvent>()
        val cursor = db.query(
            TABLE_IMPACT,
            null,
            "$COL_IMP_USER_ID = ? AND $COL_IMP_SYNCED = 0",
            arrayOf(userId),
            null,
            null,
            "$COL_IMP_DETECTED_AT ASC",
            "50"
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(cursorToImpactEvent(c))
            }
        }
        return list
    }

    fun getRecentImpactEvents(userId: String, limit: Int = 50): List<ImpactEvent> {
        val db = readableDatabase
        val list = mutableListOf<ImpactEvent>()
        val cursor = db.query(
            TABLE_IMPACT,
            null,
            "$COL_IMP_USER_ID = ?",
            arrayOf(userId),
            null,
            null,
            "$COL_IMP_DETECTED_AT DESC",
            limit.toString()
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(cursorToImpactEvent(c))
            }
        }
        return list
    }

    fun deleteImpactEvent(eventId: String) {
        val db = writableDatabase
        db.delete(TABLE_IMPACT, "$COL_IMP_ID = ?", arrayOf(eventId))
    }

    fun clearImpactEvents(userId: String) {
        val db = writableDatabase
        if (userId.isNotBlank()) {
            db.delete(TABLE_IMPACT, "$COL_IMP_USER_ID = ? OR $COL_IMP_USER_ID = 'local_user'", arrayOf(userId))
        } else {
            db.delete(TABLE_IMPACT, null, null)
        }
    }

    private fun cursorToImpactEvent(c: android.database.Cursor): ImpactEvent {
        val id = c.getString(c.getColumnIndexOrThrow(COL_IMP_ID))
        val typeStr = c.getString(c.getColumnIndexOrThrow(COL_IMP_TYPE))
        val detectedAt = c.getLong(c.getColumnIndexOrThrow(COL_IMP_DETECTED_AT))
        val confidence = c.getFloat(c.getColumnIndexOrThrow(COL_IMP_CONFIDENCE))
        val kindStr = c.getString(c.getColumnIndexOrThrow(COL_IMP_CONF_KIND))
        val severityStr = c.getString(c.getColumnIndexOrThrow(COL_IMP_SEVERITY))
        val evidenceStr = c.getString(c.getColumnIndexOrThrow(COL_IMP_EVIDENCE))
        val lat = if (c.isNull(c.getColumnIndexOrThrow(COL_IMP_LAT))) null else c.getDouble(c.getColumnIndexOrThrow(COL_IMP_LAT))
        val lng = if (c.isNull(c.getColumnIndexOrThrow(COL_IMP_LNG))) null else c.getDouble(c.getColumnIndexOrThrow(COL_IMP_LNG))
        val accuracy = if (c.isNull(c.getColumnIndexOrThrow(COL_IMP_ACCURACY))) null else c.getFloat(c.getColumnIndexOrThrow(COL_IMP_ACCURACY))
        val locTime = if (c.isNull(c.getColumnIndexOrThrow(COL_IMP_LOC_TIME))) null else c.getLong(c.getColumnIndexOrThrow(COL_IMP_LOC_TIME))
        val responseStr = c.getString(c.getColumnIndexOrThrow(COL_IMP_RESPONSE))
        val escalationStr = c.getString(c.getColumnIndexOrThrow(COL_IMP_ESCALATION))
        val isSynced = c.getInt(c.getColumnIndexOrThrow(COL_IMP_SYNCED)) == 1
        val syncError = c.getString(c.getColumnIndexOrThrow(COL_IMP_SYNC_ERROR))

        val eventType = runCatching { ImpactEventType.valueOf(typeStr) }.getOrDefault(ImpactEventType.INDETERMINATE)
        val severity = runCatching { ImpactSeverity.valueOf(severityStr) }.getOrDefault(ImpactSeverity.LOW)
        val confKind = runCatching { ConfidenceKind.valueOf(kindStr) }.getOrDefault(ConfidenceKind.HEURISTIC)
        val userResponse = runCatching { UserSafetyResponse.valueOf(responseStr) }.getOrDefault(UserSafetyResponse.PENDING)
        val escalation = runCatching { ImpactEscalationStatus.valueOf(escalationStr) }.getOrDefault(ImpactEscalationStatus.NONE)

        val evidenceMap = mutableMapOf<String, Any?>()
        if (!evidenceStr.isNullOrBlank()) {
            try {
                val json = JSONObject(evidenceStr)
                for (key in json.keys()) {
                    evidenceMap[key] = json.opt(key)
                }
            } catch (_: Exception) {}
        }

        val circleId = c.getString(c.getColumnIndexOrThrow(COL_IMP_CIRCLE_ID))
        val userId = c.getString(c.getColumnIndexOrThrow(COL_IMP_USER_ID))

        return ImpactEvent(
            id = id,
            eventType = eventType,
            detectedAtMillis = detectedAt,
            confidenceScore = confidence,
            confidenceKind = confKind,
            severity = severity,
            evidenceSummary = evidenceMap,
            userResponse = userResponse,
            escalationStatus = escalation,
            latitude = lat,
            longitude = lng,
            locationAccuracyM = accuracy,
            locationTimestampMillis = locTime,
            isSynced = isSynced,
            syncError = syncError,
            circleId = circleId.takeIf { it.isNotBlank() },
            detectedByUserId = (evidenceMap["detectedByUserId"] as? String) ?: userId.takeIf { it.isNotBlank() },
            detectedByUserName = evidenceMap["detectedByUserName"] as? String,
            detectedByDeviceId = evidenceMap["detectedByDeviceId"] as? String,
            detectedByDeviceName = evidenceMap["detectedByDeviceName"] as? String,
            affectedUserId = evidenceMap["affectedUserId"] as? String,
            affectedUserName = evidenceMap["affectedUserName"] as? String
        )
    }
}
