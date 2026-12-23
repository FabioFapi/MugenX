package com.rix.mugenx.navigation

import com.rix.mugenx.core.ui.shortcut.AppShortcut
import org.jetbrains.compose.resources.StringResource
import androidx.navigation3.runtime.NavKey
import com.rix.mugenx.core.resources.*

/**
 * Main tabs of the app, each with its root navigation key, label and shortcut;
 * every tab keeps its own back stack when switching between them.
 */

enum class TopLevelDestination(val key: NavKey, val labelRes: StringResource, val shortcut: AppShortcut) {
    HOME(HomeKey, Res.string.nav_home, AppShortcut.HOME),
    CALENDAR(CalendarKey, Res.string.nav_calendar, AppShortcut.CALENDAR),
    SEARCH(SearchKey, Res.string.nav_search, AppShortcut.SEARCH_TAB),
    LIBRARY(LibraryKey, Res.string.nav_library, AppShortcut.LIBRARY),
    SETTINGS(SettingsKey, Res.string.nav_settings, AppShortcut.SETTINGS),
}
