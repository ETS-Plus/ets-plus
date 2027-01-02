package app.etsprivate.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.atStartOfDayIn

fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

fun localNow(): LocalDateTime = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())

fun localToday(): LocalDate = localNow().date

fun localDateTimeOf(millis: Long): LocalDateTime =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault())

fun startOfDay(day: LocalDate): Long = day.atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds()

fun pickedDay(utcMillis: Long): LocalDate = Instant.fromEpochMilliseconds(utcMillis).toLocalDateTime(TimeZone.UTC).date

fun pickerMillis(day: LocalDate): Long = day.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
