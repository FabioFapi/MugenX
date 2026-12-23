package com.rix.mugenx.feature.home

import com.rix.mugenx.feature.home.section.SectionGridViewModel
import com.rix.mugenx.feature.home.section.SectionRef
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * Koin module of the home feature.
 */

val homeFeatureModule = module {
    viewModelOf(::HomeViewModel)
    viewModel { (ref: SectionRef) -> SectionGridViewModel(ref, get()) }
}
