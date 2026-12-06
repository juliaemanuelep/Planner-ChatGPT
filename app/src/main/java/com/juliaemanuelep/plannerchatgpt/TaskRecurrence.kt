package com.juliaemanuelep.plannerchatgpt

import java.time.LocalDate

internal fun nextTaskOccurrenceDate(task: PlannerTask, today: LocalDate = LocalDate.now()): String {
    val scheduled = runCatching {
        if (task.dueDate.isBlank()) today else LocalDate.parse(task.dueDate)
    }.getOrDefault(today)
    val base = if (scheduled.isBefore(today)) today else scheduled
    return when (task.recurrence) {
        "Diariamente" -> base.plusDays(1).toString()
        "Dias úteis" -> {
            var next = base.plusDays(1)
            while (next.dayOfWeek.value > 5) next = next.plusDays(1)
            next.toString()
        }
        "Semanalmente" -> base.plusWeeks(1).toString()
        "Mensalmente" -> base.plusMonths(1).toString()
        else -> task.dueDate
    }
}
