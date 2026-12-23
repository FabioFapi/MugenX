package com.rix.mugenx.feature.library

import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * Koin module of the library feature.
 */

val libraryFeatureModule = module {
    viewModelOf(::LibraryViewModel)
    viewModelOf(::UpdatesViewModel)
}
