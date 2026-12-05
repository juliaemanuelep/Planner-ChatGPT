package com.juliaemanuelep.plannerchatgpt

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tasks")
data class PlannerTask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val priority: String,
    val completed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "calendar_events")
data class PlannerEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val date: String,
    val startTime: String,
    val durationMinutes: Int
)

@Dao
interface PlannerTaskDao {
    @Query("SELECT * FROM tasks ORDER BY completed ASC, createdAt DESC")
    fun observeAll(): Flow<List<PlannerTask>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: PlannerTask)
    @Update
    suspend fun update(task: PlannerTask)
    @Query("DELETE FROM tasks WHERE id = :taskId")
    suspend fun delete(taskId: Long)
}

@Dao
interface PlannerEventDao {
    @Query("SELECT * FROM calendar_events WHERE date = :date ORDER BY startTime ASC")
    fun observeForDate(date: String): Flow<List<PlannerEvent>>
    @Query("SELECT * FROM calendar_events WHERE date >= :start AND date <= :end ORDER BY date ASC, startTime ASC")
    fun observeBetween(start: String, end: String): Flow<List<PlannerEvent>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: PlannerEvent)
    @Query("DELETE FROM calendar_events WHERE id = :eventId")
    suspend fun delete(eventId: Long)
}

@Database(entities = [PlannerTask::class, PlannerEvent::class], version = 2, exportSchema = false)
abstract class PlannerDatabase : RoomDatabase() {
    abstract fun taskDao(): PlannerTaskDao
    abstract fun eventDao(): PlannerEventDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS calendar_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, date TEXT NOT NULL, startTime TEXT NOT NULL, durationMinutes INTEGER NOT NULL)")
            }
        }
    }
}
