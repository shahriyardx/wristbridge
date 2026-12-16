package dev.wristbridge.health

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Health samples waiting for (or already synced to) the iPhone. */
class HealthStore private constructor(context: Context) :
    SQLiteOpenHelper(context, "health.db", null, 1), SampleSource {

    private val prefs = context.getSharedPreferences("health", Context.MODE_PRIVATE)

    /** New id whenever the database is (re)created, so the iPhone can tell a fresh store from an old cursor. */
    val storeId: String
        get() = prefs.getString(KEY_STORE_ID, null) ?: newStoreId()

    private fun newStoreId(): String = java.util.UUID.randomUUID().toString().take(8).also {
        prefs.edit().putString(KEY_STORE_ID, it).apply()
    }

    override fun onCreate(db: SQLiteDatabase) {
        newStoreId()
        db.execSQL(
            "CREATE TABLE samples (id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL, start INTEGER NOT NULL, " +
                "`end` INTEGER NOT NULL, value REAL NOT NULL, acked INTEGER NOT NULL DEFAULT 0, UNIQUE(type, start, `end`))",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    /** Redelivered points (same type and time range) are ignored. */
    fun insert(type: String, start: Long, end: Long, value: Double) {
        writableDatabase.insertWithOnConflict(
            "samples", null,
            ContentValues().apply {
                put("type", type); put("start", start); put("`end`", end); put("value", value)
            },
            SQLiteDatabase.CONFLICT_IGNORE,
        )
    }

    fun latestId(): Long = readableDatabase.rawQuery("SELECT COALESCE(MAX(id), 0) FROM samples", null).use { it.moveToFirst(); it.getLong(0) }

    fun count(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM samples", null).use { it.moveToFirst(); it.getInt(0) }

    override fun after(id: Long, max: Int): List<HealthSample> =
        readableDatabase.rawQuery(
            "SELECT id, type, start, `end`, value, acked FROM samples WHERE id > ? ORDER BY id LIMIT ?",
            arrayOf(id.toString(), max.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(HealthSample(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), c.getDouble(4), c.getInt(5) == 1))
            }
        }

    fun since(ms: Long): List<HealthSample> =
        readableDatabase.rawQuery("SELECT id, type, start, `end`, value, acked FROM samples WHERE `end` >= ? ORDER BY id", arrayOf(ms.toString())).use { c ->
            buildList { while (c.moveToNext()) add(HealthSample(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), c.getDouble(4), c.getInt(5) == 1)) }
        }

    override fun ack(upTo: Long) {
        writableDatabase.execSQL("UPDATE samples SET acked = 1 WHERE id <= ?", arrayOf(upTo))
        prefs.edit().putLong(KEY_LAST_ACK, System.currentTimeMillis()).putBoolean(KEY_EVER_ACKED, true).apply()
    }

    override fun delete(ackedBefore: Long, unackedBefore: Long) {
        writableDatabase.execSQL("DELETE FROM samples WHERE (acked = 1 AND `end` < ?) OR (acked = 0 AND `end` < ?)", arrayOf(ackedBefore, unackedBefore))
    }

    /** Last iPhone confirmation, for display; null before the first sync. */
    fun lastAckOrNull(): Long? = prefs.getLong(KEY_LAST_ACK, 0L).takeIf { it > 0 && prefs.getBoolean(KEY_EVER_ACKED, false) }

    /** Last iPhone confirmation, or first use if there has been none. */
    fun lastAckAt(): Long = prefs.getLong(KEY_LAST_ACK, 0L).takeIf { it > 0 }
        ?: System.currentTimeMillis().also { prefs.edit().putLong(KEY_LAST_ACK, it).apply() }

    companion object {
        private const val KEY_LAST_ACK = "last_ack_at"
        private const val KEY_STORE_ID = "store_id"
        private const val KEY_EVER_ACKED = "ever_acked"
        @Volatile private var instance: HealthStore? = null

        fun get(context: Context): HealthStore =
            instance ?: synchronized(this) { instance ?: HealthStore(context.applicationContext).also { instance = it } }
    }
}
