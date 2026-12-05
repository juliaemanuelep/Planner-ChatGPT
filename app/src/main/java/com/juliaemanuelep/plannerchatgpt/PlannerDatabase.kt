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
    val createdAt: Long = System.currentTimeMillis(),
    val linkedGoalStepId: Long? = null
)

@Entity(tableName = "calendar_events")
data class PlannerEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val date: String,
    val startTime: String,
    val durationMinutes: Int
)


@Entity(tableName = "goals")
data class PlannerGoal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val targetDate: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "goal_subareas")
data class PlannerGoalSubarea(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val title: String
)

@Entity(tableName = "goal_steps")
data class PlannerGoalStep(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val title: String,
    val completed: Boolean = false,
    val linkedTaskId: Long? = null,
    val completedAt: Long? = null
)

@Dao
interface PlannerGoalDao {
    @Query("SELECT * FROM goals ORDER BY createdAt DESC")
    fun observeGoals(): Flow<List<PlannerGoal>>
    @Query("SELECT * FROM goal_subareas WHERE goalId = :goalId ORDER BY id")
    fun observeSubareas(goalId: Long): Flow<List<PlannerGoalSubarea>>
    @Query("SELECT * FROM goal_steps WHERE goalId = :goalId ORDER BY id")
    fun observeSteps(goalId: Long): Flow<List<PlannerGoalStep>>
    @Insert
    suspend fun insertGoal(goal: PlannerGoal): Long
    @Insert
    suspend fun insertSubarea(subarea: PlannerGoalSubarea)
    @Insert
    suspend fun insertStep(step: PlannerGoalStep)
    @Update
    suspend fun updateStep(step: PlannerGoalStep)
    @Query("SELECT * FROM goal_steps WHERE id = :stepId LIMIT 1")
    suspend fun getStep(stepId: Long): PlannerGoalStep?
    @Query("DELETE FROM goals WHERE id = :goalId")
    suspend fun deleteGoal(goalId: Long)
    @Query("DELETE FROM goal_steps WHERE goalId = :goalId")
    suspend fun deleteStepsForGoal(goalId: Long)
    @Query("DELETE FROM goal_subareas WHERE goalId = :goalId")
    suspend fun deleteSubareasForGoal(goalId: Long)
}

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

@Database(entities = [PlannerTask::class, PlannerEvent::class, PlannerGoal::class, PlannerGoalSubarea::class, PlannerGoalStep::class], version = 3, exportSchema = false)
abstract class PlannerDatabase : RoomDatabase() {
    abstract fun taskDao(): PlannerTaskDao
    abstract fun eventDao(): PlannerEventDao
    abstract fun goalDao(): PlannerGoalDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN linkedGoalStepId INTEGER")
                db.execSQL("CREATE TABLE IF NOT EXISTS goals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, description TEXT NOT NULL, targetDate TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS goal_subareas (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, goalId INTEGER NOT NULL, title TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS goal_steps (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, goalId INTEGER NOT NULL, title TEXT NOT NULL, completed INTEGER NOT NULL, linkedTaskId INTEGER, completedAt INTEGER)")
            }
        }
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS calendar_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, date TEXT NOT NULL, startTime TEXT NOT NULL, durationMinutes INTEGER NOT NULL)")
            }
        }
    }
}
