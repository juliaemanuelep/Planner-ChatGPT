package com.juliaemanuelep.plannerchatgpt

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.roundToLong

/** Converts Planner 2.0 localStorage JSON (meuPlannerV2) to the native backup format. */
data class PlannerV2ImportSummary(
    val tasks: Int, val calendarItems: Int, val goals: Int, val goalSteps: Int,
    val subareas: Int, val habits: Int, val habitCompletions: Int,
    val transactions: Int, val bills: Int, val investments: Int,
    val savingsGoals: Int, val wellbeingEntries: Int
)

object PlannerV2Migration {
    private val knownSections = listOf("tasks", "goals", "habits", "transactions", "bills", "investments", "moneygoals", "moods")

    fun convertToNativeBackup(source: String): Pair<String, PlannerV2ImportSummary> {
        require(source.isNotBlank()) { "O arquivo está vazio." }
        val outer = JSONObject(source)
        val old = outer.optJSONObject("meuPlannerV2") ?: outer.optJSONObject("data") ?: outer
        require(knownSections.any { old.optJSONArray(it) != null }) {
            "Não encontrei os dados do Planner 2.0. Selecione um JSON exportado pelo Planner 2.0."
        }

        fun arr(key: String) = old.optJSONArray(key) ?: JSONArray()
        fun JSONObject.str(key: String, fallback: String = ""): String =
            if (!has(key) || isNull(key)) fallback else optString(key, fallback)
        fun JSONObject.flag(key: String): Boolean = optBoolean(key, false)
        fun JSONObject.date(key: String): String {
            val value = str(key)
            return if (value.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) value else ""
        }
        fun JSONObject.cents(key: String): Long {
            val raw = opt(key)
            val value = when (raw) {
                is Number -> raw.toDouble()
                is String -> raw.replace(",", ".").toDoubleOrNull() ?: 0.0
                else -> 0.0
            }
            return (value.coerceAtLeast(0.0) * 100.0).roundToLong()
        }
        val now = System.currentTimeMillis()
        val today = LocalDate.now().toString()
        val tasks = JSONArray()
        val events = JSONArray()
        val goals = JSONArray()
        val subareas = JSONArray()
        val steps = JSONArray()
        val habits = JSONArray()
        val checks = JSONArray()
        val finance = JSONArray()
        val savingsGoals = JSONArray()
        val wellbeing = JSONArray()
        var taskCount = 0
        var eventCount = 0
        var goalCount = 0
        var stepCount = 0
        var areaCount = 0
        var habitCount = 0
        var checkCount = 0
        var transactionCount = 0
        var billCount = 0
        var investmentCount = 0
        var savingsGoalCount = 0
        var wellbeingCount = 0

        val oldTasks = arr("tasks")
        for (i in 0 until oldTasks.length()) {
            val item = oldTasks.optJSONObject(i) ?: continue
            val title = item.str("title").trim()
            if (title.isEmpty()) continue
            val date = item.date("date")
            val priority = if (item.str("priority") == "Urgente") "Alta" else item.str("priority", "Média")
            val repeat = when (item.str("repeat")) {
                "Diariamente" -> "Diariamente"
                "Semanalmente" -> "Semanalmente"
                "Mensalmente" -> "Mensalmente"
                else -> "Não se repete"
            }
            tasks.put(JSONObject()
                .put("id", taskCount + 1).put("title", title).put("priority", priority)
                .put("completed", item.flag("done")).put("createdAt", now + i)
                .put("linkedGoalStepId", JSONObject.NULL).put("recurrence", repeat)
                .put("reminderAt", JSONObject.NULL).put("dueDate", date))
            taskCount++
            val time = item.str("time")
            if (date.isNotBlank() && time.isNotBlank()) {
                events.put(JSONObject().put("id", eventCount + 1).put("title", title)
                    .put("date", date).put("startTime", time)
                    .put("durationMinutes", item.optInt("duration", 30).coerceIn(5, 1440))
                    .put("reminderMinutes", 0))
                eventCount++
            }
        }

        val oldGoals = arr("goals")
        for (i in 0 until oldGoals.length()) {
            val item = oldGoals.optJSONObject(i) ?: continue
            val title = item.str("title").trim()
            if (title.isEmpty()) continue
            val goalId = goalCount + 1L
            val history = item.optJSONArray("history")
            val description = buildString {
                append(item.str("notes"))
                if (isNotEmpty()) append("\\n\\n")
                append("Progresso registrado no Planner 2.0: ")
                append(item.optInt("progress", 0).coerceIn(0, 100)).append("%.")
                if (history != null && history.length() > 0) {
                    append("\\nHistórico anterior: ").append(history.toString())
                }
            }
            goals.put(JSONObject().put("id", goalId).put("title", title)
                .put("description", description).put("targetDate", item.date("date"))
                .put("createdAt", now + i))
            goalCount++
            val areas = item.optJSONArray("areas")
            if (areas != null) for (a in 0 until areas.length()) {
                val area = areas.optString(a).trim()
                if (area.isNotEmpty()) {
                    subareas.put(JSONObject().put("id", areaCount + 1).put("goalId", goalId).put("title", area))
                    areaCount++
                }
            }
            val oldSteps = item.optJSONArray("steps")
            if (oldSteps != null) for (s in 0 until oldSteps.length()) {
                val raw = oldSteps.opt(s)
                val step = raw as? JSONObject
                val stepTitle = if (raw is String) raw.trim() else step?.str("title")?.trim().orEmpty()
                if (stepTitle.isEmpty()) continue
                steps.put(JSONObject().put("id", stepCount + 1).put("goalId", goalId)
                    .put("title", stepTitle).put("completed", step?.flag("done") ?: step?.flag("completed") ?: false)
                    .put("linkedTaskId", JSONObject.NULL).put("completedAt", JSONObject.NULL))
                stepCount++
            }
        }

        val oldHabits = arr("habits")
        for (i in 0 until oldHabits.length()) {
            val item = oldHabits.optJSONObject(i) ?: continue
            val title = item.str("title").trim()
            if (title.isEmpty()) continue
            val habitId = habitCount + 1L
            habits.put(JSONObject().put("id", habitId).put("title", title)
                .put("frequency", item.str("frequency", "Todos os dias"))
                .put("area", item.str("area", "Pessoal")).put("customDays", item.str("customDays")))
            habitCount++
            val oldChecks = item.optJSONObject("checks")
            if (oldChecks != null) {
                val keys = oldChecks.keys()
                while (keys.hasNext()) {
                    val date = keys.next()
                    if (oldChecks.optBoolean(date, false) && date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
                        checks.put(JSONObject().put("habitId", habitId).put("date", date).put("completedAt", now + checkCount))
                        checkCount++
                    }
                }
            }
        }

        val oldTransactions = arr("transactions")
        for (i in 0 until oldTransactions.length()) {
            val item = oldTransactions.optJSONObject(i) ?: continue
            val title = item.str("title").trim()
            if (title.isEmpty()) continue
            val note = item.str("method").let { if (it.isBlank()) "" else "Forma de pagamento: " + it }
            finance.put(JSONObject().put("id", transactionCount + 1).put("title", title)
                .put("amountCents", item.cents("amount"))
                .put("type", if (item.str("type") == "Receita") "Receita" else "Despesa")
                .put("category", item.str("category", "Outros"))
                .put("date", item.date("date").ifBlank { today }).put("note", note))
            transactionCount++
        }

        // These additional ledger types preserve imported values without adding
        // them to income or ordinary-expense totals.
        val oldBills = arr("bills")
        for (i in 0 until oldBills.length()) {
            val item = oldBills.optJSONObject(i) ?: continue
            val title = item.str("title").trim()
            if (title.isEmpty()) continue
            finance.put(JSONObject().put("id", transactionCount + 1).put("title", title)
                .put("amountCents", item.cents("amount")).put("type", "Conta")
                .put("category", "Contas").put("date", item.date("date").ifBlank { today })
                .put("note", "Importado do Planner 2.0; status original: " + item.str("status", "Pendente")))
            transactionCount++
            billCount++
        }

        val oldInvestments = arr("investments")
        for (i in 0 until oldInvestments.length()) {
            val item = oldInvestments.optJSONObject(i) ?: continue
            val title = item.str("title").trim()
            if (title.isEmpty()) continue
            val invested = item.cents("amount")
            val current = if (item.has("current")) item.cents("current") else invested
            finance.put(JSONObject().put("id", transactionCount + 1).put("title", title)
                .put("amountCents", current).put("type", "Investimento")
                .put("category", item.str("kind", "Outro"))
                .put("date", item.date("date").ifBlank { today })
                .put("note", "Saldo atual em centavos: " + current + "; valor aplicado em centavos: " + invested))
            transactionCount++
            investmentCount++
        }

        val oldSavingsGoals = arr("moneygoals")
        for (i in 0 until oldSavingsGoals.length()) {
            val item = oldSavingsGoals.optJSONObject(i) ?: continue
            val title = item.str("title").trim()
            if (title.isEmpty()) continue
            savingsGoals.put(JSONObject().put("id", savingsGoalCount + 1).put("title", title)
                .put("targetCents", item.cents("target")).put("savedCents", item.cents("saved"))
                .put("targetDate", item.date("date")))
            savingsGoalCount++
        }

        val oldMoods = arr("moods")
        for (i in 0 until oldMoods.length()) {
            val item = oldMoods.optJSONObject(i) ?: continue
            val date = item.date("date")
            if (date.isBlank()) continue
            wellbeing.put(JSONObject().put("date", date).put("mood", item.str("mood", "Neutro"))
                .put("energy", item.optInt("energy", 3).coerceIn(1, 5))
                .put("sleepQuality", item.optInt("sleep", 3).coerceIn(1, 5))
                .put("note", item.str("journal")))
            wellbeingCount++
        }

        val native = JSONObject().put("format", "meu-planner-backup").put("version", 1)
            .put("tasks", tasks).put("events", events).put("goals", goals)
            .put("subareas", subareas).put("steps", steps).put("habits", habits)
            .put("checks", checks).put("finance", finance)
            .put("financeBudgets", JSONArray()).put("financeRecurring", JSONArray())
            .put("financeSavingsGoals", savingsGoals)
            .put("financeSavingsContributions", JSONArray()).put("wellbeing", wellbeing)

        return native.toString(2) to PlannerV2ImportSummary(
            taskCount, eventCount, goalCount, stepCount, areaCount, habitCount,
            checkCount, transactionCount - billCount - investmentCount,
            billCount, investmentCount, savingsGoalCount, wellbeingCount
        )
    }
}
