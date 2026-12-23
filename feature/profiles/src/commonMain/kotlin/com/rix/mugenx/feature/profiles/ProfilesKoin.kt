package com.rix.mugenx.feature.profiles

import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Koin module of the profiles feature. */
val profilesFeatureModule = module {
    viewModelOf(::ProfilesViewModel)
}
