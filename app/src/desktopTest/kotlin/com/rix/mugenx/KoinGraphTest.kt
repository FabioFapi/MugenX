package com.rix.mugenx

import com.rix.mugenx.feature.person.personFeatureModule
import com.rix.mugenx.core.model.Person
import androidx.lifecycle.SavedStateHandle
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.data.dataModule
import com.rix.mugenx.core.data.myanimelist.MyAnimeListConfig
import com.rix.mugenx.core.data.simkl.SimklConfig
import com.rix.mugenx.core.data.tmdb.TmdbConfig
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.network.networkModule
import com.rix.mugenx.core.player.playerModule
import com.rix.mugenx.core.watchparty.WatchPartyConfig
import com.rix.mugenx.core.watchparty.watchPartyModule
import com.rix.mugenx.core.sync.GoogleDriveConfig
import com.rix.mugenx.core.sync.SyncConfig
import com.rix.mugenx.core.sync.syncModule
import com.rix.mugenx.feature.calendar.calendarFeatureModule
import com.rix.mugenx.feature.details.detailsFeatureModule
import com.rix.mugenx.feature.downloads.downloadsFeatureModule
import com.rix.mugenx.feature.home.homeFeatureModule
import com.rix.mugenx.feature.home.section.SectionRef
import com.rix.mugenx.feature.library.libraryFeatureModule
import com.rix.mugenx.feature.search.catalog.CatalogGridRef
import com.rix.mugenx.feature.search.catalog.CatalogNodeRef
import com.rix.mugenx.feature.search.catalog.HomeCategoryRef
import com.rix.mugenx.feature.search.searchFeatureModule
import com.rix.mugenx.feature.profiles.profilesFeatureModule
import com.rix.mugenx.feature.settings.settingsFeatureModule
import kotlin.test.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.module
import org.koin.test.verify.verify

/**
 * Verifies, without starting the app, that every class registered in Koin (desktop graph) can
 * resolve all of its dependencies.
 */

@OptIn(KoinExperimentalAPI::class)
class KoinGraphTest {

    @Test
    fun tutteLeDipendenzeSonoRisolvibili() {
        val all = module {
            includes(
                networkModule, dataModule, playerModule, watchPartyModule, syncModule,
                homeFeatureModule, searchFeatureModule, detailsFeatureModule, libraryFeatureModule,
                downloadsFeatureModule, settingsFeatureModule, calendarFeatureModule, profilesFeatureModule,
                personFeatureModule,
            )
        }
        all.verify(
            extraTypes = listOf(
                SavedStateHandle::class,
                MediaItem::class,
                Person::class,
                SectionRef::class,
                CatalogNodeRef::class,
                CatalogGridRef::class,
                HomeCategoryRef::class,
                UpdateConfig::class,
                WatchPartyConfig::class,
                SyncConfig::class,
                GoogleDriveConfig::class,
                TmdbConfig::class,
                MyAnimeListConfig::class,
                SimklConfig::class,
                okio.Path::class,
                io.ktor.client.engine.HttpClientEngine::class,
                Function0::class,
                Function1::class,
            ),
        )
    }
}
