package com.rix.mugenx.core.data

import com.rix.mugenx.core.data.open.AppOpenRequests
import com.rix.mugenx.core.data.share.SharedTitleRequests
import com.rix.mugenx.core.data.profile.PROFILE_STORE_NAME
import com.rix.mugenx.core.data.profile.ProfileDataStores
import com.rix.mugenx.core.data.profile.ProfileRepository
import com.rix.mugenx.core.data.profile.ProfileStore
import com.rix.mugenx.core.database.ActiveProfileSource
import com.rix.mugenx.core.database.ProfileDatabases
import org.koin.dsl.bind
import com.rix.mugenx.core.data.anilist.ANILIST_STORE_NAME
import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.anilist.AniListRepository
import com.rix.mugenx.core.data.aniskip.AniSkipApi
import com.rix.mugenx.core.data.aniskip.AniSkipRepository
import com.rix.mugenx.core.data.backup.AUTO_BACKUP_STORE_NAME
import com.rix.mugenx.core.data.importer.ExternalImportRepository
import com.rix.mugenx.core.data.kitsu.KITSU_STORE_NAME
import com.rix.mugenx.core.data.kitsu.KitsuApi
import com.rix.mugenx.core.data.kitsu.KitsuRepository
import com.rix.mugenx.core.data.myanimelist.MYANIMELIST_STORE_NAME
import com.rix.mugenx.core.data.myanimelist.JikanApi
import com.rix.mugenx.core.data.myanimelist.MyAnimeListApi
import com.rix.mugenx.core.data.myanimelist.MyAnimeListConfig
import com.rix.mugenx.core.data.myanimelist.MyAnimeListRepository
import com.rix.mugenx.core.data.backup.AutoBackupManager
import com.rix.mugenx.core.data.update.UpdateManager
import com.rix.mugenx.core.data.reviews.RatingsRepository
import com.rix.mugenx.core.data.reviews.TitleReviewsRepository
import com.rix.mugenx.core.data.metadata.TitleMetadataRepository
import com.rix.mugenx.core.data.people.PeopleRepository
import com.rix.mugenx.core.data.people.SourceTitleFinder
import com.rix.mugenx.core.data.simkl.SIMKL_STORE_NAME
import com.rix.mugenx.core.data.simkl.SimklApi
import com.rix.mugenx.core.data.simkl.SimklConfig
import com.rix.mugenx.core.data.simkl.SimklRepository
import com.rix.mugenx.core.data.tmdb.TmdbConfig
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.database.databaseModule
import com.rix.mugenx.core.network.PreferenceStoreFactory
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

/**
 * Koin module of the data layer: repositories, the provider registry (installed plugin
 * providers), plugin updates, automatic backup and in-app updates. UpdateConfig is provided by
 * the app module. [platformDataModule] provides the PluginLoader, BackgroundScheduler,
 * AppNotifier, BackupFolderAccess and AppInstaller of each platform.
 */

val dataModule = module {
    includes(databaseModule, platformDataModule)
    single { ProfileStore(get<PreferenceStoreFactory>().create(PROFILE_STORE_NAME)) } bind ActiveProfileSource::class
    singleOf(::ProfileDataStores)
    singleOf(::ProfileRepository)
    singleOf(::BackupRepository)
    singleOf(::ExtensionRepository)
    singleOf(::AdultContentRepository)
    singleOf(::LibraryRepository)
    single { PlaybackProgressRepository(get(), get(), get(), get()) }
    singleOf(::SearchHistoryRepository)
    singleOf(::RecentSearchItemsRepository)
    single { AniListApi(get(), get()) }
    single { AniListRepository(get<ProfileDataStores>().create(ANILIST_STORE_NAME), get()) }
    single { MyAnimeListApi(get(), get(), getOrNull() ?: MyAnimeListConfig()) }
    single { MyAnimeListRepository(get<ProfileDataStores>().create(MYANIMELIST_STORE_NAME), get()) }
    single { KitsuApi(get(), get()) }
    single { KitsuRepository(get<ProfileDataStores>().create(KITSU_STORE_NAME), get()) }
    single { SimklApi(get(), get(), getOrNull() ?: SimklConfig()) }
    single { SimklRepository(get<ProfileDataStores>().create(SIMKL_STORE_NAME), get(), get()) }
    single { TmdbApi(get(), get(), getOrNull() ?: TmdbConfig(), get()) }
    single { SharedTitleRequests() }
    single { AppOpenRequests() }
    single { RatingsRepository(get<PreferenceStoreFactory>().create(RatingsRepository.STORE_NAME), get(), get(), get(), get()) }
    single { JikanApi(get(), get()) }
    single { TitleReviewsRepository(get(), get(), get(), get(), get()) }
    single { TitleMetadataRepository(get(), get(), get()) }
    single { AiringAnimeRepository(get(), get<PreferenceStoreFactory>().create(AiringAnimeRepository.STORE_NAME)) }
    single { ExternalScheduleRepository(get(), get(), get()) }
    single { AniSkipApi(get(), get()) }
    singleOf(::AniSkipRepository)
    single { ProviderRegistry(get(), get(), get()) }
    single { ProviderAggregator(get()) }
    singleOf(::PeopleRepository)
    singleOf(::SourceTitleFinder)
    single { SelectedSourceRepository(get(), get()) }
    single { HomeLayoutRepository(get(), get()) }
    single { AutoBackupManager(get<PreferenceStoreFactory>().create(AUTO_BACKUP_STORE_NAME), get(), get(), get()) }
    single { UpdateManager(get(), get(), get(), get(), get()) }
    single { PluginUpdater(get(), get()) }
    single { PluginUpdateScheduler(get(), get()) }
    single { PluginAutoUpdateJob(get(), get(), get()) }
    singleOf(::LibraryCategoryRepository)
    singleOf(::ExternalImportRepository)
    single { TitleUpdatesRepository(get(), get(), get()) }
    single { TitleUpdateScheduler(get(), get()) }
    single { TitleUpdateJob(get(), get(), get(), getOrNull()) }
    single {
        UpcomingReleasesRepository(get<PreferenceStoreFactory>().create(UpcomingReleasesRepository.STORE_NAME), get(), get(), get(), get(), get())
    }
    single { BackgroundJobRunner(get(), get(), get()) { get<AutoBackupManager>() } }
    single {
        val profiles: ProfileRepository = get()
        val databases: ProfileDatabases = get()
        ReleaseReminderRepository(get(), get(), get()) { profiles.current().map { databases.of(it.id).releaseReminderDao() } }
    }
}

expect val platformDataModule: Module
