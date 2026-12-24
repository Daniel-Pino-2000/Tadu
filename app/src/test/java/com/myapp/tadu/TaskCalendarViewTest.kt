package com.myapp.tadu

import com.myapp.tadu.data.Deadline
import com.myapp.tadu.data.Task
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TaskCalendarViewTest {

    private val day = LocalDate.of(2026, 11, 21)

    @Test
    fun aDayIsFoundByItsDate() {
        val tasks = listOf(
            Task(id = 1, deadline = Deadline.from(day)),
            Task(id = 2, deadline = "Nov 21 2026"),
            Task(id = 3, deadline = "Nov 21"),
            Task(id = 4, deadline = Deadline.from(day.plusDays(1))),
        )

        val byDate = groupTasksByDate(tasks, currentYear = day.year)

        assertEquals(listOf(1L, 2L, 3L), byDate[day]?.map { it.id })
        assertEquals(1, byDate[day.plusDays(1)]?.size)
    }

    @Test
    fun deletedAndUndatedTasksAreNotCounted() {
        val tasks = listOf(
            Task(id = 1, deadline = Deadline.from(day), isDeleted = true),
            Task(id = 2, deadline = Deadline.EMPTY),
            Task(id = 3, deadline = "someday"),
        )

        assertEquals(emptyMap<LocalDate, List<Task>>(), groupTasksByDate(tasks, currentYear = day.year))
    }
}
