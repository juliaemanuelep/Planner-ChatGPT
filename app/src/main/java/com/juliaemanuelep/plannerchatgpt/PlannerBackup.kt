package com.juliaemanuelep.plannerchatgpt

import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject

data class BackupRestoreSummary(
    val tasks: Int, val events: Int, val goals: Int, val steps: Int,
    val habits: Int, val finance: Int, val budgets: Int, val recurring: Int,
    val savingsGoals: Int, val savingsContributions: Int, val wellbeing: Int
)

object PlannerBackup {
    suspend fun export(database: PlannerDatabase): String = database.withTransaction {
        val root = JSONObject()
        root.put("format", "meu-planner-backup")
        root.put("version", 1)
        val tasks = JSONArray()
        database.taskDao().allTasks().forEach { tasks.put(JSONObject().put("id",it.id).put("title",it.title).put("priority",it.priority).put("completed",it.completed).put("createdAt",it.createdAt).put("linkedGoalStepId",it.linkedGoalStepId ?: JSONObject.NULL).put("recurrence",it.recurrence).put("reminderAt",it.reminderAt ?: JSONObject.NULL).put("dueDate",it.dueDate)) }
        root.put("tasks",tasks)
        val events = JSONArray()
        database.eventDao().allEvents().forEach { events.put(JSONObject().put("id",it.id).put("title",it.title).put("date",it.date).put("startTime",it.startTime).put("durationMinutes",it.durationMinutes).put("reminderMinutes",it.reminderMinutes)) }
        root.put("events",events)
        val goals = JSONArray()
        database.goalDao().allGoals().forEach { goals.put(JSONObject().put("id",it.id).put("title",it.title).put("description",it.description).put("targetDate",it.targetDate).put("createdAt",it.createdAt)) }
        root.put("goals",goals)
        val subs = JSONArray()
        database.goalDao().allSubareas().forEach { subs.put(JSONObject().put("id",it.id).put("goalId",it.goalId).put("title",it.title)) }
        root.put("subareas",subs)
        val steps = JSONArray()
        database.goalDao().allSteps().forEach { steps.put(JSONObject().put("id",it.id).put("goalId",it.goalId).put("title",it.title).put("completed",it.completed).put("linkedTaskId",it.linkedTaskId ?: JSONObject.NULL).put("completedAt",it.completedAt ?: JSONObject.NULL)) }
        root.put("steps",steps)
        val habits = JSONArray()
        database.habitDao().allHabits().forEach { habits.put(JSONObject().put("id",it.id).put("title",it.title).put("frequency",it.frequency).put("area",it.area).put("customDays",it.customDays).put("scheduledTime",it.scheduledTime).put("repeatIntervalMinutes",it.repeatIntervalMinutes)) }
        root.put("habits",habits)
        val checks = JSONArray()
        database.habitDao().allChecks().forEach { checks.put(JSONObject().put("habitId",it.habitId).put("date",it.date).put("completedAt",it.completedAt)) }
        root.put("checks",checks)
        val finance = JSONArray()
        database.financeDao().allEntries().forEach { finance.put(JSONObject().put("id",it.id).put("title",it.title).put("amountCents",it.amountCents).put("type",it.type).put("category",it.category).put("date",it.date).put("note",it.note)) }
        root.put("finance", finance)
        val budgets = JSONArray()
        database.financeBudgetDao().allBudgets().forEach { budgets.put(JSONObject().put("month",it.month).put("category",it.category).put("amountCents",it.amountCents)) }
        root.put("financeBudgets", budgets)
        val recurring = JSONArray()
        database.recurringBillDao().allBills().forEach { recurring.put(JSONObject().put("id",it.id).put("title",it.title).put("amountCents",it.amountCents).put("category",it.category).put("dueDay",it.dueDay).put("active",it.active).put("lastLaunchedMonth",it.lastLaunchedMonth)) }
        root.put("financeRecurring", recurring)
        val savingsGoals = JSONArray()
        database.savingsGoalDao().allGoals().forEach { savingsGoals.put(JSONObject().put("id",it.id).put("title",it.title).put("targetCents",it.targetCents).put("savedCents",it.savedCents).put("targetDate",it.targetDate)) }
        root.put("financeSavingsGoals", savingsGoals)
        val savingsContributions = JSONArray()
        database.savingsContributionDao().all().forEach { savingsContributions.put(JSONObject().put("id",it.id).put("goalId",it.goalId).put("amountCents",it.amountCents).put("date",it.date)) }
        root.put("financeSavingsContributions", savingsContributions)
        val wellbeing = JSONArray()
        database.wellbeingDao().all().forEach { wellbeing.put(JSONObject().put("date",it.date).put("mood",it.mood).put("energy",it.energy).put("sleepQuality",it.sleepQuality).put("note",it.note)) }
        root.put("wellbeing", wellbeing)
        root.toString(2)
    }

    suspend fun restore(database: PlannerDatabase, json: String): BackupRestoreSummary {
        val root = JSONObject(json)
        require(root.optString("format") == "meu-planner-backup") { "Este arquivo não é um backup do Meu Planner." }
        require(root.optInt("version") == 1) { "Versão de backup não compatível." }
        val requiredSections = listOf("tasks", "events", "goals", "subareas", "steps", "habits", "checks")
        requiredSections.forEach { key -> require(root.optJSONArray(key) != null) { "Backup incompleto: seção " + key + " ausente ou inválida." } }
        fun JSONArray.items(block: (JSONObject) -> Unit) { for (i in 0 until length()) block(getJSONObject(i)) }
        fun JSONObject.nullableLong(key: String): Long? = if (isNull(key) || !has(key)) null else getLong(key)
        val tasks = mutableListOf<PlannerTask>()
        root.getJSONArray("tasks").items { tasks.add(PlannerTask(it.getLong("id"),it.getString("title"),it.getString("priority"),it.getBoolean("completed"),it.getLong("createdAt"),it.nullableLong("linkedGoalStepId"),it.optString("recurrence","Não se repete"),it.nullableLong("reminderAt"),it.optString("dueDate",""))) }
        val events = mutableListOf<PlannerEvent>()
        root.getJSONArray("events").items { events.add(PlannerEvent(it.getLong("id"),it.getString("title"),it.getString("date"),it.getString("startTime"),it.getInt("durationMinutes"),it.optInt("reminderMinutes",0))) }
        val goals = mutableListOf<PlannerGoal>()
        root.getJSONArray("goals").items { goals.add(PlannerGoal(it.getLong("id"),it.getString("title"),it.optString("description"),it.optString("targetDate"),it.getLong("createdAt"))) }
        val subs = mutableListOf<PlannerGoalSubarea>()
        root.getJSONArray("subareas").items { subs.add(PlannerGoalSubarea(it.getLong("id"),it.getLong("goalId"),it.getString("title"))) }
        val steps = mutableListOf<PlannerGoalStep>()
        root.getJSONArray("steps").items { steps.add(PlannerGoalStep(it.getLong("id"),it.getLong("goalId"),it.getString("title"),it.getBoolean("completed"),it.nullableLong("linkedTaskId"),it.nullableLong("completedAt"))) }
        val habits = mutableListOf<PlannerHabit>()
        root.getJSONArray("habits").items { habits.add(PlannerHabit(it.getLong("id"),it.getString("title"),it.getString("frequency"),it.getString("area"),it.optString("customDays"),it.optString("scheduledTime",""),it.optInt("repeatIntervalMinutes",0))) }
        val checks = mutableListOf<PlannerHabitCheck>()
        root.getJSONArray("checks").items { checks.add(PlannerHabitCheck(it.getLong("habitId"),it.getString("date"),it.getLong("completedAt"))) }
        val finance = mutableListOf<PlannerFinanceEntry>()
        (root.optJSONArray("finance") ?: JSONArray()).items { finance.add(PlannerFinanceEntry(it.getLong("id"),it.getString("title"),it.getLong("amountCents"),it.getString("type"),it.getString("category"),it.getString("date"),it.optString("note"))) }
        val budgets = mutableListOf<PlannerFinanceBudget>()
        (root.optJSONArray("financeBudgets") ?: JSONArray()).items { budgets.add(PlannerFinanceBudget(it.getString("month"),it.getString("category"),it.getLong("amountCents"))) }
        val recurring = mutableListOf<PlannerRecurringBill>()
        (root.optJSONArray("financeRecurring") ?: JSONArray()).items { recurring.add(PlannerRecurringBill(it.getLong("id"),it.getString("title"),it.getLong("amountCents"),it.getString("category"),it.getInt("dueDay"),it.optBoolean("active",true),it.optString("lastLaunchedMonth",""))) }
        val savingsGoals = mutableListOf<PlannerSavingsGoal>()
        (root.optJSONArray("financeSavingsGoals") ?: JSONArray()).items { savingsGoals.add(PlannerSavingsGoal(it.getLong("id"),it.getString("title"),it.getLong("targetCents"),it.optLong("savedCents",0),it.optString("targetDate",""))) }
        val savingsContributions = mutableListOf<PlannerSavingsContribution>()
        (root.optJSONArray("financeSavingsContributions") ?: JSONArray()).items { savingsContributions.add(PlannerSavingsContribution(it.getLong("id"),it.getLong("goalId"),it.getLong("amountCents"),it.optString("date"))) }
        val wellbeing = mutableListOf<PlannerWellbeingEntry>()
        (root.optJSONArray("wellbeing") ?: JSONArray()).items { wellbeing.add(PlannerWellbeingEntry(it.getString("date"),it.getString("mood"),it.getInt("energy"),it.getInt("sleepQuality"),it.optString("note",""))) }
        database.withTransaction {
            database.financeDao().clearEntries()
            database.financeBudgetDao().clearBudgets()
            database.recurringBillDao().clearBills()
            database.savingsGoalDao().clearGoals()
            database.savingsContributionDao().clear()
            database.habitDao().clearChecks()
            database.habitDao().clearHabits()
            database.goalDao().clearSteps()
            database.goalDao().clearSubareas()
            database.goalDao().clearGoals()
            database.taskDao().clearTasks()
            database.eventDao().clearEvents()
            database.wellbeingDao().clear()
            if (tasks.isNotEmpty()) database.taskDao().insertTasks(tasks)
            if (events.isNotEmpty()) database.eventDao().insertEvents(events)
            if (goals.isNotEmpty()) database.goalDao().insertGoals(goals)
            if (subs.isNotEmpty()) database.goalDao().insertSubareas(subs)
            if (steps.isNotEmpty()) database.goalDao().insertSteps(steps)
            if (habits.isNotEmpty()) database.habitDao().insertHabits(habits)
            if (checks.isNotEmpty()) database.habitDao().insertChecks(checks)
            if (finance.isNotEmpty()) database.financeDao().insertEntries(finance)
            if (budgets.isNotEmpty()) database.financeBudgetDao().insertBudgets(budgets)
            if (recurring.isNotEmpty()) database.recurringBillDao().insertBills(recurring)
            if (savingsGoals.isNotEmpty()) database.savingsGoalDao().insertGoals(savingsGoals)
            if (savingsContributions.isNotEmpty()) database.savingsContributionDao().insertAll(savingsContributions)
            if (wellbeing.isNotEmpty()) database.wellbeingDao().insertAll(wellbeing)
        }
        val restoredChecks = listOf(
            "tarefas" to (tasks.size to database.taskDao().allTasks().size),
            "compromissos" to (events.size to database.eventDao().allEvents().size),
            "metas" to (goals.size to database.goalDao().allGoals().size),
            "etapas" to (steps.size to database.goalDao().allSteps().size),
            "hábitos" to (habits.size to database.habitDao().allHabits().size),
            "lançamentos financeiros" to (finance.size to database.financeDao().allEntries().size),
            "orçamentos" to (budgets.size to database.financeBudgetDao().allBudgets().size),
            "contas recorrentes" to (recurring.size to database.recurringBillDao().allBills().size),
            "metas financeiras" to (savingsGoals.size to database.savingsGoalDao().allGoals().size),
            "aportes financeiros" to (savingsContributions.size to database.savingsContributionDao().all().size),
            "registros de bem-estar" to (wellbeing.size to database.wellbeingDao().all().size)
        )
        restoredChecks.forEach { (name, counts) ->
            check(counts.first == counts.second) {
                "Falha ao conferir " + name + ": esperados " + counts.first + ", gravados " + counts.second + "."
            }
        }
        return BackupRestoreSummary(
            tasks.size, events.size, goals.size, steps.size, habits.size, finance.size,
            budgets.size, recurring.size, savingsGoals.size, savingsContributions.size, wellbeing.size
        )
    }
}
