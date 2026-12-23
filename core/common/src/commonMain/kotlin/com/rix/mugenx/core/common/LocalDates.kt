@file:OptIn(ExperimentalTime::class)

package com.rix.mugenx.core.common

import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** Conversions between epoch milliseconds and kotlinx-datetime dates in a time zone (device zone by default). */

fun Long.toLocalDateTime(zone: TimeZone = TimeZone.currentSystemDefault()): LocalDateTime =
    Instant.fromEpochMilliseconds(this).toLocalDateTime(zone)

fun Long.toLocalDate(zone: TimeZone = TimeZone.currentSystemDefault()): LocalDate = toLocalDateTime(zone).date

fun LocalDate.startOfDayEpochMillis(zone: TimeZone = TimeZone.currentSystemDefault()): Long =
    atStartOfDayIn(zone).toEpochMilliseconds()

fun LocalDateTime.toEpochMillis(zone: TimeZone = TimeZone.currentSystemDefault()): Long =
    toInstant(zone).toEpochMilliseconds()

fun today(zone: TimeZone = TimeZone.currentSystemDefault()): LocalDate = currentTimeMillis().toLocalDate(zone)
