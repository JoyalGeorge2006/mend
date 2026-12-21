package app.mend

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class Food { BEFORE, AFTER, NONE }

enum class DoseStatus { PENDING, TAKEN, SKIPPED, MISSED }

data class MedTime(val hour: Int, val minute: Int) {
    val minutes: Int get() = hour * 60 + minute
    val time: LocalTime get() = LocalTime.of(hour, minute)
}

data class Med(
    val id: Long,
    val name: String,
    val food: Food,
    val times: List<MedTime>,
    val active: Boolean
) {
    val timesText: String get() = times.sortedBy { it.minutes }.joinToString(" · ") { Logic.formatTime(it.minutes) }
    val perDayText: String get() = when (times.size) {
        1 -> "Once a day"
        2 -> "Twice a day"
        3 -> "Three times a day"
        else -> "${times.size} times a day"
    }
}

data class Dose(
    val id: Long,
    val medId: Long,
    val date: LocalDate,
    val minutes: Int,
    val status: DoseStatus,
    val at: LocalDateTime?,
    val snoozedUntil: LocalDateTime?
)

/** Pure date and scheduling maths. No Android imports, unit tested on the JVM. */
object Logic {

    /** A pending dose is shown as missed once this long past its time. */
    const val MISSED_AFTER_MINUTES = 120

    fun formatTime(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        val suffix = if (h < 12) "AM" else "PM"
        val hh = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return if (m == 0) "$hh:00 $suffix" else String.format("%d:%02d %s", hh, m, suffix)
    }

    fun formatClock(local: LocalDateTime): String {
        val h = local.hour
        val suffix = if (h < 12) "AM" else "PM"
        val hh = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return String.format("%d:%02d %s", hh, local.minute, suffix)
    }

    fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() } +
            ", " + date.dayOfMonth + " " + date.month.name.lowercase().replaceFirstChar { it.uppercase() }
    }

    fun longDate(date: LocalDate): String =
        date.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() } +
            ", " + date.dayOfMonth + " " + date.month.name.lowercase().replaceFirstChar { it.uppercase() }

    /** Effective status of a dose at a given moment, before the midnight rollover. */
    fun statusAt(dose: Dose, now: LocalDateTime): DoseStatus {
        if (dose.status != DoseStatus.PENDING) return dose.status
        val due = dose.date.atTime(dose.minutes / 60, dose.minutes % 60)
        val deadline = due.plusMinutes(MISSED_AFTER_MINUTES.toLong())
        return if (now.isAfter(deadline)) DoseStatus.MISSED else DoseStatus.PENDING
    }

    /** Minutes-of-day for every dose a medicine needs on a given date. */
    fun occurrences(med: Med): List<Int> = med.times.map { it.minutes }.distinct().sorted()

    data class ReconcilePlan(
        val markMissed: List<Long>,
        val insert: List<Pair<Long, Int>>,
        val missedAfter: LocalDate?
    )

    /**
     * What has to change in the database for `today`: every still-pending dose before
     * today becomes missed, and today gets one row per medicine per dose time.
     */
    fun planReconcile(
        today: LocalDate,
        meds: List<Med>,
        openDoses: List<Dose>,
        existingToday: List<Dose>
    ): ReconcilePlan {
        val missed = openDoses.filter { it.date.isBefore(today) && it.status == DoseStatus.PENDING }.map { it.id }
        val have = existingToday.map { it.medId to it.minutes }.toSet()
        val insert = mutableListOf<Pair<Long, Int>>()
        for (med in meds.filter { it.active }) {
            for (minute in occurrences(med)) {
                if ((med.id to minute) !in have) insert.add(med.id to minute)
            }
        }
        return ReconcilePlan(missed, insert, null)
    }

    /** The next alarm moment for a dose: its snooze time if snoozed, else its scheduled time. */
    fun dueAt(dose: Dose): LocalDateTime =
        dose.snoozedUntil ?: dose.date.atTime(dose.minutes / 60, dose.minutes % 60)

    /** True when this dose still needs an alarm at `now`. */
    fun needsAlarm(dose: Dose, now: LocalDateTime): Boolean {
        if (dose.status != DoseStatus.PENDING) return false
        val at = dueAt(dose)
        if (at.isBefore(now) && dose.snoozedUntil == null) return false
        return at.isAfter(now) || dose.snoozedUntil != null
    }

    fun nextMidnight(now: LocalDateTime): LocalDateTime = now.toLocalDate().plusDays(1).atStartOfDay()

    fun progressText(taken: Int, total: Int): String = "$taken of $total doses today"

    fun foodText(food: Food): String = when (food) {
        Food.BEFORE -> "Before food"
        Food.AFTER -> "After food"
        Food.NONE -> "Any time"
    }
}
