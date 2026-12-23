package com.rix.mugenx.feature.downloads

import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * Koin module of the downloads feature.
 */

val downloadsFeatureModule = module {
    viewModelOf(::DownloadsViewModel)
}
