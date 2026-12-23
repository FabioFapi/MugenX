package com.rix.mugenx.core.data.apkext

import android.app.Application
import android.content.Context
import android.view.ContextThemeWrapper
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * An empty preference screen for a source to fill, bound to its SharedPreferences "source_<id>".
 * Desktop has its own (PreferenceScreens.desktop.kt): ApkSourceProvider is compiled for both.
 */
internal fun newPreferenceScreen(sourceId: Long): PreferenceScreen {
    val themed = ContextThemeWrapper(Injekt.get<Application>(), androidx.preference.R.style.PreferenceThemeOverlay)
    @Suppress("RestrictedApi")
    val manager = PreferenceManager(themed)
    manager.sharedPreferencesName = "source_$sourceId"
    manager.sharedPreferencesMode = Context.MODE_PRIVATE
    return manager.createPreferenceScreen(themed)
}
