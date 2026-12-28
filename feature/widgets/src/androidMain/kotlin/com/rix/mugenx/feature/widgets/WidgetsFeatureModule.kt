package com.rix.mugenx.feature.widgets

import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/**
 * Koin module of the home screen widgets.
 */
val widgetsFeatureModule = module {
    single { WidgetContents(androidContext(), get(), get(), get(), get()) }
    single { WidgetUpdates(androidContext(), get(), get(), get(), get(), get()) }
}
