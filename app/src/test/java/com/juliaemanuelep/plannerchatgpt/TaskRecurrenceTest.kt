package com.juliaemanuelep.plannerchatgpt

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskRecurrenceTest {
    private val today = LocalDate.parse("2026-12-04") // Friday

    @Test
    fun dailyTaskMovesToNextDay() {
        val task = PlannerTask(title = "Daily", priority = "Normal", recurrence = "Diariamente", dueDate = "2026-12-04")
        assertEquals("2026-12-05", nextTaskOccurrenceDate(task, today))
    }

    @Test
    fun weekdayTaskSkipsWeekend() {
        val task = PlannerTask(title = "Work", priority = "Normal", recurrence = "Dias úteis", dueDate = "2026-12-04")
        assertEquals("2026-12-07", nextTaskOccurrenceDate(task, today))
    }

    @Test
    fun weeklyTaskMovesSevenDays() {
        val task = PlannerTask(title = "Weekly", priority = "Normal", recurrence = "Semanalmente", dueDate = "2026-12-04")
        assertEquals("2026-12-11", nextTaskOccurrenceDate(task, today))
    }

    @Test
    fun monthlyTaskMovesOneMonth() {
        val task = PlannerTask(title = "Monthly", priority = "Normal", recurrence = "Mensalmente", dueDate = "2026-12-04")
        assertEquals("2027-01-04", nextTaskOccurrenceDate(task, today))
    }

    @Test
    fun overdueTaskDoesNotCreateAnotherPastOccurrence() {
        val task = PlannerTask(title = "Overdue", priority = "Normal", recurrence = "Diariamente", dueDate = "2026-12-01")
        assertEquals("2026-12-05", nextTaskOccurrenceDate(task, today))
    }
}
