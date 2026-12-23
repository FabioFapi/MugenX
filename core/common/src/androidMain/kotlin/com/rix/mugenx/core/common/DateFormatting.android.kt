package com.rix.mugenx.core.common

import java.time.DayOfWeek
import java.time.Instant
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private fun DateStyle.toFormatStyle() = when (this) {
    DateStyle.SHORT -> FormatStyle.SHORT
    DateStyle.MEDIUM -> FormatStyle.MEDIUM
    DateStyle.LONG -> FormatStyle.LONG
    DateStyle.FULL -> FormatStyle.FULL
}

private fun zoned(epochMillis: Long) = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())

actual fun formatDate(epochMillis: Long, style: DateStyle): String =
    zoned(epochMillis).format(DateTimeFormatter.ofLocalizedDate(style.toFormatStyle()).withLocale(Locale.getDefault()))

actual fun formatTime(epochMillis: Long): String =
    zoned(epochMillis).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()))

actual fun formatDateTime(epochMillis: Long, style: DateStyle): String =
    zoned(epochMillis).format(
        DateTimeFormatter.ofLocalizedDateTime(style.toFormatStyle(), FormatStyle.SHORT).withLocale(Locale.getDefault()),
    )

actual fun weekdayName(isoDayNumber: Int, short: Boolean): String =
    DayOfWeek.of(isoDayNumber).getDisplayName(if (short) TextStyle.SHORT else TextStyle.FULL, Locale.getDefault())

actual fun monthName(month: Int, short: Boolean): String =
    Month.of(month).getDisplayName(if (short) TextStyle.SHORT_STANDALONE else TextStyle.FULL_STANDALONE, Locale.getDefault())

actual fun firstDayOfWeekIso(): Int = WeekFields.of(Locale.getDefault()).firstDayOfWeek.value

actual fun formatFileTimestamp(epochMillis: Long): String =
    zoned(epochMillis).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US))

actual fun formatPattern(epochMillis: Long, pattern: String): String =
    zoned(epochMillis).format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
