package com.rix.mugenx.feature.search

import com.rix.mugenx.feature.search.catalog.CatalogGridRef
import com.rix.mugenx.feature.search.catalog.CatalogGridViewModel
import com.rix.mugenx.feature.search.catalog.CatalogNodeRef
import com.rix.mugenx.feature.search.catalog.CatalogNodeViewModel
import com.rix.mugenx.feature.search.catalog.CatalogViewModel
import com.rix.mugenx.feature.search.catalog.HomeCategoryRef
import com.rix.mugenx.feature.search.catalog.HomeCategoryViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * Koin module of the search feature (search and catalog).
 */

val searchFeatureModule = module {
    viewModelOf(::SearchViewModel)
    viewModelOf(::CatalogViewModel)
    viewModel { (ref: CatalogNodeRef) -> CatalogNodeViewModel(ref, get()) }
    viewModel { (ref: CatalogGridRef) -> CatalogGridViewModel(ref, get()) }
    viewModel { (ref: HomeCategoryRef) -> HomeCategoryViewModel(ref, get(), get()) }
}
