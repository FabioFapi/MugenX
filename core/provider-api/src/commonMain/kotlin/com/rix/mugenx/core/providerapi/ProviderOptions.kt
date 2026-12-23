package com.rix.mugenx.core.providerapi

/**
 * Provider-declared search filters and settings (API v4). Both are plain data so plugins build
 * them without depending on Android or Compose.
 */

data class FilterOption(val id: String, val label: String)

data class SearchFilter(
    val id: String,
    val label: String,
    val options: List<FilterOption>,
    val multiSelect: Boolean = true,
)

sealed interface ProviderSetting {
    val key: String
    val title: String
    val summary: String?

    data class Toggle(
        override val key: String,
        override val title: String,
        override val summary: String? = null,
        val default: Boolean = false,
    ) : ProviderSetting

    data class Choice(
        override val key: String,
        override val title: String,
        val options: List<FilterOption>,
        val default: String? = null,
        override val summary: String? = null,
    ) : ProviderSetting

    data class Text(
        override val key: String,
        override val title: String,
        override val summary: String? = null,
        val default: String = "",
        val secret: Boolean = false,
    ) : ProviderSetting
}
