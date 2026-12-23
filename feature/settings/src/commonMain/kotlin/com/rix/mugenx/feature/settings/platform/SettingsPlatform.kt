package com.rix.mugenx.feature.settings.platform

import androidx.compose.runtime.Composable

/**
 * Settings features that only some platforms have: opening the AniList login page (Custom Tab on Android, browser on desktop), battery optimization (Android),
 * the per-app language (AppCompat on Android, default locale on desktop).
 */

@Composable
expect fun rememberOpenAuthPage(): (url: String) -> Unit

class BatteryOptimization(val isIgnoring: () -> Boolean, val request: () -> Unit)

@Composable
expect fun rememberBatteryOptimization(): BatteryOptimization?

expect fun applyAppLanguage(tag: String?)

expect fun readAppLog(): String

expect fun backupFolderLabel(folder: String): String

@Composable
expect fun rememberCopyText(): (text: String) -> Unit

data class VideoPlayerApp(val id: String, val label: String)

@Composable
expect fun rememberVideoPlayers(): List<VideoPlayerApp>

@Composable
expect fun rememberShareApp(versionName: String): (suspend () -> Boolean)?

expect fun systemDescription(): String
