package com.rix.mugenx.feature.details

import com.rix.mugenx.feature.details.share.SharedTitleViewModel
import com.rix.mugenx.core.model.MediaItem
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Koin module of the details feature.
 */

val detailsFeatureModule = module {
    viewModel { (item: MediaItem) -> DetailsViewModel(item, get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { SharedTitleViewModel(get(), get()) }
}
