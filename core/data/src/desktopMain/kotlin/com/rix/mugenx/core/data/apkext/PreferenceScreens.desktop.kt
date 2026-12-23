package com.rix.mugenx.core.data.apkext

import android.app.Application
import androidx.preference.PreferenceScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * An empty preference screen for a source to fill (core:android-shim: a plain list of preferences;
 * the source reads and writes its values through getSourcePreferences).
 * Android has its own (PreferenceScreens.android.kt): ApkSourceProvider is compiled for both.
 */
@Suppress("UNUSED_PARAMETER")
internal fun newPreferenceScreen(sourceId: Long): PreferenceScreen = PreferenceScreen(Injekt.get<Application>())
