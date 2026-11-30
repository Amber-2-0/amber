// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.model.appointment

/*
 * Recurrences shared by the app's validation test and both Firestore rules tests, like the
 * reminder lists. They all check the same inputs, so the app and the rules can't drift apart.
 *
 * Whether a recurrence is valid depends on the start of its appointment, so the cases are built
 * from it. Each case has a zone, since the rules need one.
 *
 * Some bad recurrences can't be written as a Recurrence, such as every as text. Only the rules
 * tests check them. A zone that java.time doesn't know is refused by the app only, since the rules
 * can't check it. Only the validation test checks that one.
 */

private const val ZONE = "Europe/Zurich"

/**
 * @return recurrences the app and the rules both accept for an appointment starting at [startAt],
 *   the bounds included.
 */
fun validRecurrences(startAt: Long): List<Recurrence> =
    listOf(
        Recurrence(zoneId = ZONE),
        // A series that ends at its first start has one occurrence.
        Recurrence(unit = RecurrenceUnit.DAY, every = 3, untilAt = startAt, zoneId = ZONE),
        Recurrence(unit = RecurrenceUnit.MONTH, every = 2, untilAt = MAX_UNTIL_AT, zoneId = ZONE),
        Recurrence(cancelledStarts = List(MAX_CANCELLED_STARTS) { startAt + it }, zoneId = ZONE),
    )

/**
 * @return recurrences the app and the rules both refuse for an appointment starting at [startAt]:
 *   one just past each bound.
 */
fun invalidRecurrences(startAt: Long): List<Recurrence> =
    listOf(
        Recurrence(every = 0, zoneId = ZONE),
        Recurrence(every = -1, zoneId = ZONE),
        Recurrence(untilAt = startAt - 1, zoneId = ZONE),
        Recurrence(untilAt = MAX_UNTIL_AT + 1, zoneId = ZONE),
        Recurrence(
            cancelledStarts = List(MAX_CANCELLED_STARTS + 1) { startAt + it },
            zoneId = ZONE,
        ),
        Recurrence(zoneId = ""),
    )

/**
 * A lastEndAt the rules accept for this recurrence, so a rules test refuses a case because of the
 * recurrence alone. It is the largest long without an end, or the end of the first occurrence.
 *
 * An untilAt before the start has no such lastEndAt: the rules refuse every lastEndAt for it.
 *
 * @return the lastEndAt for an appointment starting at [startAt] that lasts [durationMillis].
 */
fun Recurrence.fittingLastEndAt(startAt: Long, durationMillis: Long): Long =
    if (untilAt == null) Long.MAX_VALUE else startAt + durationMillis
