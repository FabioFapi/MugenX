package com.rix.mugenx.provider.archiveorg

import com.rix.mugenx.core.providerapi.ContentProvider
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * Koin module registering the Internet Archive provider.
 */

val archiveOrgModule = module {
    single { ArchiveOrgNetworkModule.archiveOrgApi(get(), get()) }
    single { ArchiveOrgContentProvider(get()) } bind ContentProvider::class
}
