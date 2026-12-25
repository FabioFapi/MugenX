package com.rix.mugenx.feature.person

import com.rix.mugenx.core.model.Person
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Koin module of the page of a person. */
val personFeatureModule = module {
    viewModel { (person: Person) -> PersonViewModel(person, get(), get()) }
}
