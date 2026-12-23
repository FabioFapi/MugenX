package com.rix.mugenx.core.resources

import okio.IOException
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/**
 * User-facing text produced where there is no UI (ViewModels, data layer, exceptions) and
 * resolved in the app language only when displayed: string resources with arguments, plurals or
 * raw provider text. Includes exceptions that carry such a text. In Compose use
 * UiText.asString() (core:ui); elsewhere the suspending [resolve].
 */

sealed interface UiText {
    data class Res(val id: StringResource, val args: List<Any> = emptyList()) : UiText {
        constructor(id: StringResource, vararg args: Any) : this(id, args.toList())
    }

    data class Plural(val id: PluralStringResource, val count: Int, val args: List<Any> = listOf(count)) : UiText

    data class Raw(val text: String) : UiText

    suspend fun resolve(): String = when (this) {
        is Res -> getString(id, *args.map { if (it is UiText) it.resolve() else it }.toTypedArray())
        is Plural -> getPluralString(id, count, *args.toTypedArray())
        is Raw -> text
    }

    companion object {
        fun from(error: Throwable, fallback: StringResource): UiText =
            (error as? UiTextException)?.uiText
                ?: error.message?.takeIf { it.isNotBlank() }?.let(::Raw)
                ?: Res(fallback)
    }
}

interface UiTextException {
    val uiText: UiText
}

class LocalizedException(override val uiText: UiText) :
    IOException((uiText as? UiText.Raw)?.text ?: uiText.toString()), UiTextException {
    constructor(id: StringResource, vararg args: Any) : this(UiText.Res(id, args.toList()))
}
