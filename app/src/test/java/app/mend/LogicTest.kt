package app.mend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class LogicTest {

    private val meds = listOf(
        Med(1, "Taxim", Food.AFTER, listOf(MedTime(8, 0), MedTime(21, 0)), true),
        Med(2, "Colospa 135", Food.BEFORE, listOf(MedTime(8, 0), MedTime(21, 0)), true),
        Med(3, "Kabvie 20", Food.BEFORE, listOf(MedTime(8, 0)), true),
        Med(4, "Old", Food.NONE, listOf(MedTime(12, 0)), false)
    )

    @Test
    fun formatsTimesTheWayTheScreenShowsThem() {
        assertEquals("8:00 AM", Logic.formatTime(480))
        assertEquals("9:00 PM", Logic.formatTime(1260))
        assertEquals("12:00 PM", Logic.formatTime(720))
        assertEquals("12:30 AM", Logic.formatTime(30))
        assertEquals("9:05 PM", Logic.formatClock(LocalDateTime.of(2026, 12, 20, 21, 5)))
    }

    @Test
    fun todayGetsOneRowPerActiveMedicinePerTime() {
        val today = LocalDate.of(2026, 12, 20)
        val plan = Logic.planReconcile(today, meds, emptyList(), emptyList())
        assertEquals(5, plan.insert.size)
        assertTrue(plan.insert.contains(1L to 480))
        assertTrue(plan.insert.contains(1L to 1260))
        assertTrue(plan.insert.contains(3L to 480))
        assertFalse("stopped medicine must not be scheduled", plan.insert.any { it.first == 4L })
    }

    @Test
    fun reconcileDoesNotDuplicateDoses() {
        val today = LocalDate.of(2026, 12, 20)
        val existing = listOf(
            Dose(10, 1, today, 480, DoseStatus.TAKEN, today.atTime(8, 2), null),
            Dose(11, 2, today, 480, DoseStatus.PENDING, null, null),
            Dose(12, 3, today, 480, DoseStatus.PENDING, null, null),
            Dose(13, 1, today, 1260, DoseStatus.PENDING, null, null),
            Dose(14, 2, today, 1260, DoseStatus.PENDING, null, null)
        )
        val plan = Logic.planReconcile(today, meds, emptyList(), existing)
        assertTrue(plan.insert.isEmpty())
    }

    @Test
    fun untickedDosesFromYesterdayBecomeMissed() {
        val today = LocalDate.of(2026, 12, 20)
        val open = listOf(
            Dose(20, 1, today.minusDays(1), 480, DoseStatus.PENDING, null, null),
            Dose(21, 2, today.minusDays(1), 480, DoseStatus.TAKEN, today.minusDays(1).atTime(8, 3), null),
            Dose(22, 3, today.minusDays(2), 480, DoseStatus.PENDING, null, null)
        )
        val plan = Logic.planReconcile(today, meds, open, emptyList())
        assertEquals(listOf(20L, 22L), plan.markMissed)
    }

    @Test
    fun pendingDoseShowsAsMissedOnlyAfterTheGraceWindow() {
        val today = LocalDate.of(2026, 12, 20)
        val dose = Dose(1, 1, today, 480, DoseStatus.PENDING, null, null)
        assertEquals(DoseStatus.PENDING, Logic.statusAt(dose, today.atTime(8, 30)))
        assertEquals(DoseStatus.PENDING, Logic.statusAt(dose, today.atTime(9, 59)))
        assertEquals(DoseStatus.MISSED, Logic.statusAt(dose, today.atTime(10, 1)))
    }

    @Test
    fun takenDoseKeepsItsStatus() {
        val today = LocalDate.of(2026, 12, 20)
        val dose = Dose(1, 1, today, 480, DoseStatus.TAKEN, today.atTime(8, 2), null)
        assertEquals(DoseStatus.TAKEN, Logic.statusAt(dose, today.atTime(23, 0)))
    }

    @Test
    fun alarmOnlyForFuturePendingDoses() {
        val today = LocalDate.of(2026, 12, 20)
        val dose = Dose(1, 1, today, 1260, DoseStatus.PENDING, null, null)
        assertTrue(Logic.needsAlarm(dose, today.atTime(8, 0)))
        assertFalse(Logic.needsAlarm(dose, today.atTime(21, 30)))
        assertFalse(Logic.needsAlarm(dose.copy(status = DoseStatus.TAKEN), today.atTime(8, 0)))
    }

    @Test
    fun snoozedDoseKeepsAnAlarmEvenAfterItsTime() {
        val today = LocalDate.of(2026, 12, 20)
        val dose = Dose(1, 1, today, 480, DoseStatus.PENDING, null, today.atTime(8, 20))
        assertEquals(today.atTime(8, 20), Logic.dueAt(dose))
        assertTrue(Logic.needsAlarm(dose, today.atTime(8, 10)))
    }

    @Test
    fun midnightRollsToTheNextDay() {
        assertEquals(
            LocalDateTime.of(2026, 12, 21, 0, 0),
            Logic.nextMidnight(LocalDateTime.of(2026, 12, 20, 23, 59))
        )
        assertEquals(
            LocalDateTime.of(2026, 12, 21, 0, 0),
            Logic.nextMidnight(LocalDateTime.of(2026, 12, 20, 0, 1))
        )
    }

    @Test
    fun progressAndDayLabels() {
        assertEquals("3 of 5 doses today", Logic.progressText(3, 5))
        assertEquals("Today", Logic.dayLabel(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 20)))
        assertEquals("Yesterday", Logic.dayLabel(LocalDate.of(2026, 12, 19), LocalDate.of(2026, 12, 20)))
        assertEquals("Friday, 18 December", Logic.dayLabel(LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 20)))
    }
}
