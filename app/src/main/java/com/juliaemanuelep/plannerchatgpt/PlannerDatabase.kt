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
    val linkedGoalStepId: Long? = null,
    val recurrence: String = "Não se repete",
    val reminderAt: Long? = null,
    val dueDate: String = "")

@Entity(tableName = "calendar_events")
data class PlannerEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val date: String,
    val startTime: String,
    val durationMinutes: Int,
    val reminderMinutes: Int = 0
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
    @Query("SELECT * FROM goal_steps ORDER BY id")
    fun observeAllSteps(): Flow<List<PlannerGoalStep>>
    @Query("SELECT * FROM goals") suspend fun allGoals(): List<PlannerGoal>
    @Query("SELECT * FROM goal_subareas") suspend fun allSubareas(): List<PlannerGoalSubarea>
    @Query("SELECT * FROM goal_steps") suspend fun allSteps(): List<PlannerGoalStep>
    @Insert suspend fun insertGoals(items: List<PlannerGoal>)
    @Insert suspend fun insertSubareas(items: List<PlannerGoalSubarea>)
    @Insert suspend fun insertSteps(items: List<PlannerGoalStep>)
    @Query("DELETE FROM goal_steps") suspend fun clearSteps()
    @Query("DELETE FROM goal_subareas") suspend fun clearSubareas()
    @Query("DELETE FROM goals") suspend fun clearGoals()
    @Insert
    suspend fun insertGoal(goal: PlannerGoal): Long
    @Insert
    suspend fun insertSubarea(subarea: PlannerGoalSubarea)
    @Insert
    suspend fun insertStep(step: PlannerGoalStep)
    @Update
    suspend fun updateGoal(goal: PlannerGoal)
    @Update
    suspend fun updateSubarea(subarea: PlannerGoalSubarea)
    @Update
    suspend fun updateStep(step: PlannerGoalStep)
    @Query("SELECT * FROM goal_steps WHERE id = :stepId LIMIT 1")
    suspend fun getStep(stepId: Long): PlannerGoalStep?
    @Query("SELECT * FROM goal_steps WHERE linkedTaskId = :taskId LIMIT 1")
    suspend fun getStepByLinkedTaskId(taskId: Long): PlannerGoalStep?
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
    @Query("SELECT * FROM tasks") suspend fun allTasks(): List<PlannerTask>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertTasks(items: List<PlannerTask>)
    @Query("DELETE FROM tasks") suspend fun clearTasks()
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: PlannerTask): Long
    @Update
    suspend fun update(task: PlannerTask)
    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTask(taskId: Long): PlannerTask?
    @Query("DELETE FROM tasks WHERE id = :taskId")
    suspend fun delete(taskId: Long)
    @Query("UPDATE tasks SET linkedGoalStepId = NULL WHERE linkedGoalStepId IN (SELECT id FROM goal_steps WHERE goalId = :goalId)")
    suspend fun unlinkTasksFromGoal(goalId: Long)
}

@Dao
interface PlannerEventDao {
    @Query("SELECT * FROM calendar_events WHERE date = :date ORDER BY startTime ASC")
    fun observeForDate(date: String): Flow<List<PlannerEvent>>
    @Query("SELECT * FROM calendar_events WHERE date >= :start AND date <= :end ORDER BY date ASC, startTime ASC")
    fun observeBetween(start: String, end: String): Flow<List<PlannerEvent>>
    @Query("SELECT * FROM calendar_events") suspend fun allEvents(): List<PlannerEvent>
    @Insert suspend fun insertEvents(items: List<PlannerEvent>)
    @Query("DELETE FROM calendar_events") suspend fun clearEvents()
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: PlannerEvent): Long
    @Update
    suspend fun update(event: PlannerEvent)
    @Query("DELETE FROM calendar_events WHERE id = :eventId")
    suspend fun delete(eventId: Long)
}


@Entity(tableName = "habits")
data class PlannerHabit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val frequency: String,
    val area: String,
    val customDays: String = "",
    val scheduledTime: String = "",
    val repeatIntervalMinutes: Int = 0
)

@Entity(tableName = "habit_checks", primaryKeys = ["habitId", "date"])
data class PlannerHabitCheck(
    val habitId: Long,
    val date: String,
    val completedAt: Long = System.currentTimeMillis()
)

@Dao
interface PlannerHabitDao {
    @Query("SELECT * FROM habits ORDER BY title COLLATE NOCASE")
    fun observeHabits(): Flow<List<PlannerHabit>>
    @Query("SELECT * FROM habits") suspend fun allHabits(): List<PlannerHabit>
    @Query("SELECT * FROM habits WHERE id = :habitId LIMIT 1") suspend fun getHabit(habitId: Long): PlannerHabit?
    @Query("SELECT * FROM habit_checks") suspend fun allChecks(): List<PlannerHabitCheck>
    @Insert suspend fun insertHabits(items: List<PlannerHabit>)
    @Insert suspend fun insertChecks(items: List<PlannerHabitCheck>)
    @Query("DELETE FROM habit_checks") suspend fun clearChecks()
    @Query("DELETE FROM habits") suspend fun clearHabits()
    @Query("SELECT * FROM habit_checks WHERE date >= :start AND date <= :end ORDER BY date DESC")
    fun observeChecks(start: String, end: String): Flow<List<PlannerHabitCheck>>
    @Query("SELECT * FROM habit_checks ORDER BY date DESC")
    fun observeAllChecks(): Flow<List<PlannerHabitCheck>>
    @Query("SELECT * FROM habit_checks WHERE habitId = :habitId ORDER BY date DESC")
    fun observeHistory(habitId: Long): Flow<List<PlannerHabitCheck>>
    @Query("SELECT * FROM habit_checks WHERE habitId = :habitId AND date = :date LIMIT 1")
    suspend fun getCheck(habitId: Long, date: String): PlannerHabitCheck?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabit(habit: PlannerHabit)
    @Update
    suspend fun updateHabit(habit: PlannerHabit)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun mark(check: PlannerHabitCheck)
    @Query("DELETE FROM habit_checks WHERE habitId = :habitId AND date = :date")
    suspend fun unmark(habitId: Long, date: String)
    @Query("DELETE FROM habits WHERE id = :habitId")
    suspend fun deleteHabit(habitId: Long)
    @Query("DELETE FROM habit_checks WHERE habitId = :habitId")
    suspend fun deleteChecks(habitId: Long)
}


@Entity(tableName = "financial_entries")
data class PlannerFinanceEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amountCents: Long,
    val type: String,
    val category: String,
    val date: String,
    val note: String = ""
)

@Dao
interface PlannerFinanceDao {
    @Query("SELECT * FROM financial_entries ORDER BY date DESC, id DESC")
    fun observeEntries(): Flow<List<PlannerFinanceEntry>>
    @Query("SELECT * FROM financial_entries") suspend fun allEntries(): List<PlannerFinanceEntry>
    @Insert suspend fun insert(entry: PlannerFinanceEntry)
    @Update suspend fun update(entry: PlannerFinanceEntry)
    @Query("DELETE FROM financial_entries WHERE id = :id") suspend fun delete(id: Long)
    @Insert suspend fun insertEntries(items: List<PlannerFinanceEntry>)
    @Query("DELETE FROM financial_entries") suspend fun clearEntries()
}


@Entity(tableName = "finance_budgets", primaryKeys = ["month", "category"])
data class PlannerFinanceBudget(
    val month: String,
    val category: String,
    val amountCents: Long
)

@Dao
interface PlannerFinanceBudgetDao {
    @Query("SELECT * FROM finance_budgets ORDER BY category")
    fun observeBudgets(): Flow<List<PlannerFinanceBudget>>
    @Query("SELECT * FROM finance_budgets") suspend fun allBudgets(): List<PlannerFinanceBudget>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(budget: PlannerFinanceBudget)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertBudgets(items: List<PlannerFinanceBudget>)
    @Query("DELETE FROM finance_budgets") suspend fun clearBudgets()
    @Query("DELETE FROM finance_budgets WHERE month = :month AND category = :category") suspend fun delete(month: String, category: String)
}

@Entity(tableName = "finance_recurring")
data class PlannerRecurringBill(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amountCents: Long,
    val category: String,
    val dueDay: Int,
    val active: Boolean = true,
    val lastLaunchedMonth: String = ""
)



@Entity(tableName = "finance_savings_contributions")
data class PlannerSavingsContribution(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val amountCents: Long,
    val date: String = java.time.LocalDate.now().toString()
)

@Entity(tableName = "finance_savings_goals")
data class PlannerSavingsGoal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val targetCents: Long,
    val savedCents: Long = 0,
    val targetDate: String = ""
)

@Dao
interface PlannerSavingsContributionDao {
    @Query("SELECT * FROM finance_savings_contributions WHERE goalId = :goalId ORDER BY date DESC, id DESC") fun observeForGoal(goalId: Long): Flow<List<PlannerSavingsContribution>>
    @Query("SELECT * FROM finance_savings_contributions") suspend fun all(): List<PlannerSavingsContribution>
    @Insert suspend fun insert(item: PlannerSavingsContribution)
    @Update suspend fun update(item: PlannerSavingsContribution)
    @Query("DELETE FROM finance_savings_contributions WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM finance_savings_contributions WHERE goalId = :goalId") suspend fun deleteForGoal(goalId: Long)
    @Insert suspend fun insertAll(items: List<PlannerSavingsContribution>)
    @Query("DELETE FROM finance_savings_contributions") suspend fun clear()
}

@Dao
interface PlannerSavingsGoalDao {
    @Query("SELECT * FROM finance_savings_goals ORDER BY id DESC") fun observeGoals(): Flow<List<PlannerSavingsGoal>>
    @Query("SELECT * FROM finance_savings_goals") suspend fun allGoals(): List<PlannerSavingsGoal>
    @Insert suspend fun insert(goal: PlannerSavingsGoal)
    @Update suspend fun update(goal: PlannerSavingsGoal)
    @Query("DELETE FROM finance_savings_goals WHERE id = :id") suspend fun delete(id: Long)
    @Insert suspend fun insertGoals(items: List<PlannerSavingsGoal>)
    @Query("DELETE FROM finance_savings_goals") suspend fun clearGoals()
}

@Dao
interface PlannerRecurringBillDao {
    @Query("SELECT * FROM finance_recurring ORDER BY dueDay, title COLLATE NOCASE")
    fun observeBills(): Flow<List<PlannerRecurringBill>>
    @Query("SELECT * FROM finance_recurring") suspend fun allBills(): List<PlannerRecurringBill>
    @Insert suspend fun insert(bill: PlannerRecurringBill)
    @Update suspend fun update(bill: PlannerRecurringBill)
    @Query("DELETE FROM finance_recurring WHERE id = :id") suspend fun delete(id: Long)
    @Insert suspend fun insertBills(items: List<PlannerRecurringBill>)
    @Query("DELETE FROM finance_recurring") suspend fun clearBills()
}


@Entity(tableName = "wellbeing_entries")
data class PlannerWellbeingEntry(
    @PrimaryKey val date: String,
    val mood: String,
    val energy: Int,
    val sleepQuality: Int,
    val note: String = ""
)

@Dao
interface PlannerWellbeingDao {
    @Query("SELECT * FROM wellbeing_entries ORDER BY date DESC")
    fun observeAll(): Flow<List<PlannerWellbeingEntry>>
    @Query("SELECT * FROM wellbeing_entries WHERE date >= :start AND date <= :end ORDER BY date DESC")
    fun observeBetween(start: String, end: String): Flow<List<PlannerWellbeingEntry>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(entry: PlannerWellbeingEntry)
    @Query("DELETE FROM wellbeing_entries WHERE date = :date")
    suspend fun delete(date: String)
    @Query("SELECT * FROM wellbeing_entries")
    suspend fun all(): List<PlannerWellbeingEntry>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<PlannerWellbeingEntry>)
    @Query("DELETE FROM wellbeing_entries")
    suspend fun clear()
}

@Database(entities = [PlannerTask::class, PlannerEvent::class, PlannerGoal::class, PlannerGoalSubarea::class, PlannerGoalStep::class, PlannerHabit::class, PlannerHabitCheck::class, PlannerFinanceEntry::class, PlannerFinanceBudget::class, PlannerRecurringBill::class, PlannerSavingsGoal::class, PlannerSavingsContribution::class, PlannerWellbeingEntry::class], version = 15, exportSchema = false)
abstract class PlannerDatabase : RoomDatabase() {
    abstract fun taskDao(): PlannerTaskDao
    abstract fun eventDao(): PlannerEventDao
    abstract fun goalDao(): PlannerGoalDao
    abstract fun habitDao(): PlannerHabitDao
    abstract fun financeDao(): PlannerFinanceDao
    abstract fun financeBudgetDao(): PlannerFinanceBudgetDao
    abstract fun recurringBillDao(): PlannerRecurringBillDao
    abstract fun savingsGoalDao(): PlannerSavingsGoalDao
    abstract fun savingsContributionDao(): PlannerSavingsContributionDao
    abstract fun wellbeingDao(): PlannerWellbeingDao

    companion object {
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN repeatIntervalMinutes INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN scheduledTime TEXT NOT NULL DEFAULT ''")
            }
        }
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS wellbeing_entries (date TEXT NOT NULL PRIMARY KEY, mood TEXT NOT NULL, energy INTEGER NOT NULL, sleepQuality INTEGER NOT NULL, note TEXT NOT NULL)")
            }
        }
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN dueDate TEXT NOT NULL DEFAULT ''")
            }
        }
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS finance_savings_contributions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, goalId INTEGER NOT NULL, amountCents INTEGER NOT NULL, date TEXT NOT NULL)")
            }
        }
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS finance_savings_goals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, targetCents INTEGER NOT NULL, savedCents INTEGER NOT NULL, targetDate TEXT NOT NULL)")
            }
        }
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS finance_recurring (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, amountCents INTEGER NOT NULL, category TEXT NOT NULL, dueDay INTEGER NOT NULL, active INTEGER NOT NULL, lastLaunchedMonth TEXT NOT NULL)")
            }
        }
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS finance_budgets (month TEXT NOT NULL, category TEXT NOT NULL, amountCents INTEGER NOT NULL, PRIMARY KEY(month, category))")
            }
        }
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS financial_entries (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, amountCents INTEGER NOT NULL, type TEXT NOT NULL, category TEXT NOT NULL, date TEXT NOT NULL, note TEXT NOT NULL)")
            }
        }
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN reminderAt INTEGER")
                db.execSQL("ALTER TABLE calendar_events ADD COLUMN reminderMinutes INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN recurrence TEXT NOT NULL DEFAULT 'Não se repete'")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS habits (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, frequency TEXT NOT NULL, area TEXT NOT NULL, customDays TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS habit_checks (habitId INTEGER NOT NULL, date TEXT NOT NULL, completedAt INTEGER NOT NULL, PRIMARY KEY(habitId, date))")
            }
        }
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
