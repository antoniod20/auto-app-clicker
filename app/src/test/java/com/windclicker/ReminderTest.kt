package com.windclicker

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderTest {
    private val zone = ZoneId.of("Europe/Rome")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int) = ZonedDateTime.of(y, m, d, h, min, 0, 0, zone)

    @Test
    fun `tuesday before 23 fires the same evening`() =
        assertEquals(at(2026, 11, 17, 23, 0), Reminder.nextTrigger(at(2026, 11, 17, 10, 0)))

    @Test
    fun `tuesday after 23 moves to thursday`() =
        assertEquals(at(2026, 11, 19, 23, 0), Reminder.nextTrigger(at(2026, 11, 17, 23, 0)))

    @Test
    fun `friday night moves to next tuesday`() =
        assertEquals(at(2026, 11, 24, 23, 0), Reminder.nextTrigger(at(2026, 11, 20, 23, 30)))

    @Test
    fun `wednesday moves to thursday`() =
        assertEquals(at(2026, 11, 19, 23, 0), Reminder.nextTrigger(at(2026, 11, 18, 8, 0)))
}
