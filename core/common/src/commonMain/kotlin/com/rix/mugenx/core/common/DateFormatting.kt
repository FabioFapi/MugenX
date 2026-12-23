package com.rix.mugenx.core.common

/**
 * Locale-aware date and time formatting (the multiplatform date library has no localized
 * formats). Instants are epoch milliseconds in the device time zone.
 */

enum class DateStyle { SHORT, MEDIUM, LONG, FULL }

expect fun formatDate(epochMillis: Long, style: DateStyle = DateStyle.MEDIUM): String

expect fun formatTime(epochMillis: Long): String

expect fun formatDateTime(epochMillis: Long, style: DateStyle = DateStyle.MEDIUM): String

expect fun weekdayName(isoDayNumber: Int, short: Boolean): String

expect fun monthName(month: Int, short: Boolean): String

expect fun firstDayOfWeekIso(): Int

expect fun formatFileTimestamp(epochMillis: Long): String

expect fun formatPattern(epochMillis: Long, pattern: String): String
