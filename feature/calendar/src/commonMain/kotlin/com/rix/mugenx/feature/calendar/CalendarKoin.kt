package com.rix.mugenx.feature.calendar

import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * Koin module of the calendar feature.
 */

val calendarFeatureModule = module {
    viewModelOf(::CalendarViewModel)
}
