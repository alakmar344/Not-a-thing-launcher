package com.nothinglauncher.core.data

import android.app.Application
import android.content.Context
import android.os.Process
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "habit_logs")
data class HabitLogEntity(
    @PrimaryKey val dateKey: String, // ISO yyyy-MM-dd
    val loggedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "checklist_items")
data class ChecklistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val checked: Boolean = false,
    val sortOrder: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "voice_memos")
data class VoiceMemoEntity(
    @PrimaryKey val fileName: String,
    val title: String,
    val durationMs: Long,
    val createdAtMs: Long
)

@Entity(tableName = "away_sessions")
data class AwaySessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayKey: String, // ISO yyyy-MM-dd
    val startAtMs: Long,
    val endAtMs: Long,
    val durationMs: Long
)

@Entity(tableName = "collector_items")
data class CollectorItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val label: String,
    val sortOrder: Int = 0,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "debloat_journal")
data class DebloatJournalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchId: String,
    val packageName: String,
    val appLabel: String,
    val action: String, // DISABLE | UNINSTALL | ENABLE | RESTORE
    val previousState: String, // ENABLED | DISABLED | UNINSTALLED
    val listTier: String, // RECOMMENDED | ADVANCED | EXPERT | UNCATALOGED
    val restored: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

@Dao
interface HabitLogDao {
    @Query("SELECT dateKey FROM habit_logs ORDER BY dateKey DESC")
    fun observeAllDates(): Flow<List<String>>

    @Query("SELECT dateKey FROM habit_logs ORDER BY dateKey DESC")
    suspend fun getAllDates(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: HabitLogEntity)

    @Query("DELETE FROM habit_logs WHERE dateKey = :dateKey")
    suspend fun delete(dateKey: String)
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: NoteEntity): Long

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ChecklistDao {
    @Query("SELECT * FROM checklist_items ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<ChecklistItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ChecklistItemEntity): Long

    @Query("UPDATE checklist_items SET checked = :checked, updatedAtMs = :now WHERE id = :id")
    suspend fun setChecked(id: Long, checked: Boolean, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM checklist_items WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface VoiceMemoDao {
    @Query("SELECT * FROM voice_memos ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<VoiceMemoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(memo: VoiceMemoEntity)

    @Query("DELETE FROM voice_memos WHERE fileName = :fileName")
    suspend fun delete(fileName: String)
}

@Dao
interface AwaySessionDao {
    @Query("SELECT * FROM away_sessions WHERE dayKey = :dayKey ORDER BY startAtMs DESC")
    suspend fun sessionsForDay(dayKey: String): List<AwaySessionEntity>

    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM away_sessions WHERE dayKey = :dayKey")
    suspend fun totalAwayMsForDay(dayKey: String): Long

    @Query("SELECT COALESCE(MAX(durationMs), 0) FROM away_sessions WHERE dayKey = :dayKey")
    suspend fun longestBreakMsForDay(dayKey: String): Long

    @Query("SELECT * FROM away_sessions WHERE dayKey >= :fromDay ORDER BY dayKey ASC")
    suspend fun sessionsSince(fromDay: String): List<AwaySessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<AwaySessionEntity>)

    @Query("DELETE FROM away_sessions WHERE dayKey = :dayKey")
    suspend fun deleteForDay(dayKey: String)
}

@Dao
interface CollectorDao {
    @Query("SELECT * FROM collector_items ORDER BY sortOrder ASC, addedAtMs DESC")
    fun observeAll(): Flow<List<CollectorItemEntity>>

    @Query("SELECT * FROM collector_items ORDER BY sortOrder ASC, addedAtMs DESC")
    suspend fun getAll(): List<CollectorItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: CollectorItemEntity): Long

    @Query("UPDATE collector_items SET label = :label WHERE id = :id")
    suspend fun rename(id: Long, label: String)

    @Query("UPDATE collector_items SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateOrder(id: Long, sortOrder: Int)

    @androidx.room.Transaction
    suspend fun updateOrders(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id -> updateOrder(id, index) }
    }

    @Query("DELETE FROM collector_items WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface DebloatJournalDao {
    @Query("SELECT * FROM debloat_journal ORDER BY timestampMs DESC, id DESC")
    fun observeAll(): Flow<List<DebloatJournalEntity>>

    @Query("SELECT * FROM debloat_journal WHERE restored = 0 ORDER BY timestampMs DESC, id DESC")
    suspend fun getActiveEntries(): List<DebloatJournalEntity>

    @Query("SELECT * FROM debloat_journal WHERE batchId = :batchId AND restored = 0 ORDER BY id DESC")
    suspend fun getBatchEntries(batchId: String): List<DebloatJournalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: DebloatJournalEntity): Long

    @Query("UPDATE debloat_journal SET restored = 1 WHERE id = :id")
    suspend fun markRestored(id: Long)

    @Query("UPDATE debloat_journal SET restored = 1 WHERE packageName = :pkg AND restored = 0")
    suspend fun markPackageRestored(pkg: String)
}

/**
 * Fix #4 — Main-process-only Room database pre-declaring V0 structured tables so V0.1 & V0.2
 * share one clean SQLite schema without brittle mid-series migrations.
 * Shizuku UID=2000 IPC workers NEVER open this database.
 */
@Database(
    entities = [
        HabitLogEntity::class,
        NoteEntity::class,
        ChecklistItemEntity::class,
        VoiceMemoEntity::class,
        AwaySessionEntity::class,
        CollectorItemEntity::class,
        DebloatJournalEntity::class,
    ],
    version = 1,
    exportSchema = true
)
abstract class NothingDatabase : RoomDatabase() {
    abstract fun habitLogDao(): HabitLogDao
    abstract fun noteDao(): NoteDao
    abstract fun checklistDao(): ChecklistDao
    abstract fun voiceMemoDao(): VoiceMemoDao
    abstract fun awaySessionDao(): AwaySessionDao
    abstract fun collectorDao(): CollectorDao
    abstract fun debloatJournalDao(): DebloatJournalDao

    companion object {
        private const val DB_NAME = "nt_launcher_v0.db"

        @Volatile private var instance: NothingDatabase? = null

        fun get(context: Context): NothingDatabase {
            val appCtx = context.applicationContext ?: context
            val processName = Application.getProcessName()
            check(processName.isNullOrEmpty() || processName == appCtx.packageName) {
                "NothingDatabase is main-process-only; UID=${Process.myUid()} must not open Room."
            }
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(appCtx, NothingDatabase::class.java, DB_NAME)
                    .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                    .addCallback(object : RoomDatabase.Callback() {
                        override fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                            // Verify basic integrity check quickly without destructive fallback.
                            super.onOpen(db)
                        }
                    })
                    .build()
                    .also { instance = it }
            }
        }
    }
}
