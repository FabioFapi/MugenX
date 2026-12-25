package com.rix.mugenx.navigation

import androidx.navigation3.runtime.NavKey
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.Person
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/**
 * Typed, serializable navigation destinations. Being serializable, the back stacks
 * survive configuration changes and process death on their own. The details key carries the whole
 * MediaItem, so the screen can be reopened without any in-memory hand-off.
 */

@Serializable
data object HomeKey : NavKey

@Serializable
data class HomeSectionKey(val providerId: String, val sectionId: String, val title: String) : NavKey

@Serializable
data object HomeLayoutKey : NavKey

@Serializable
data class HomeCategoriesKey(val providerId: String) : NavKey

@Serializable
data object CalendarKey : NavKey

@Serializable
data object SearchKey : NavKey

@Serializable
data class CatalogNodeKey(val providerId: String, val sourceName: String, val path: List<String>, val title: String) : NavKey

@Serializable
data class CatalogGridKey(
    val providerId: String,
    val filters: List<CatalogFilterArg>,
    val title: String,
    val subtitle: String,
    val path: List<String> = emptyList(),
) : NavKey

@Serializable
data class CatalogFilterArg(val filterId: String, val optionIds: List<String>)

@Serializable
data object LibraryKey : NavKey

@Serializable
data class SearchQueryKey(val query: String = "") : NavKey

@Serializable
data object SettingsKey : NavKey

@Serializable
data class DetailsKey(val item: MediaItem) : NavKey

@Serializable
data class PersonKey(val person: Person) : NavKey

val NavKeySavedStateConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(HomeKey::class, HomeKey.serializer())
            subclass(HomeSectionKey::class, HomeSectionKey.serializer())
            subclass(HomeLayoutKey::class, HomeLayoutKey.serializer())
            subclass(HomeCategoriesKey::class, HomeCategoriesKey.serializer())
            subclass(CalendarKey::class, CalendarKey.serializer())
            subclass(SearchKey::class, SearchKey.serializer())
            subclass(CatalogNodeKey::class, CatalogNodeKey.serializer())
            subclass(CatalogGridKey::class, CatalogGridKey.serializer())
            subclass(LibraryKey::class, LibraryKey.serializer())
            subclass(SearchQueryKey::class, SearchQueryKey.serializer())
            subclass(SettingsKey::class, SettingsKey.serializer())
            subclass(DetailsKey::class, DetailsKey.serializer())
            subclass(PersonKey::class, PersonKey.serializer())
        }
    }
}
