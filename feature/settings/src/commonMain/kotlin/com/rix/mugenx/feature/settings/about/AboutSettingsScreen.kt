package com.rix.mugenx.feature.settings.about

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.common.currentLocaleTag
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsCard
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.core.ui.platform.rememberExternalLauncher
import com.rix.mugenx.feature.settings.SettingsSubScreen
import com.rix.mugenx.feature.settings.platform.rememberCopyText
import com.rix.mugenx.feature.settings.platform.systemDescription
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * About: the app and its version, the pages with the changelog and the privacy policy, the legal
 * notice, the technical details to paste in a bug report and the [ProjectSection].
 */

private enum class AboutPage { MAIN, CHANGELOG, PRIVACY }

@Composable
fun AboutSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    config: UpdateConfig = koinInject(),
) {
    var page by rememberSaveable { mutableStateOf(AboutPage.MAIN) }
    val closePage = { page = AboutPage.MAIN }
    PlatformBackHandler(enabled = page != AboutPage.MAIN, onBack = closePage)
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    AnimatedContent(
        targetState = page,
        transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
        modifier = modifier,
        label = "about-page",
    ) { shown ->
        when (shown) {
            AboutPage.MAIN -> AboutMainPage(onBack = onBack, onOpen = { page = it }, config = config)
            AboutPage.CHANGELOG -> AppDocumentScreen(stringResource(Res.string.settings_changelog), CHANGELOG_FILE, closePage)
            AboutPage.PRIVACY -> AppDocumentScreen(
                title = stringResource(Res.string.settings_privacy_policy),
                file = privacyPolicyFile(currentLocaleTag()),
                onBack = closePage,
            )
        }
    }
}

@Composable
private fun AboutMainPage(onBack: () -> Unit, onOpen: (AboutPage) -> Unit, config: UpdateConfig) {
    val copyText = rememberCopyText()
    val external = rememberExternalLauncher()
    var showLegal by remember { mutableStateOf(false) }
    var debugInfoCopied by remember { mutableStateOf(false) }
    val appName = stringResource(Res.string.app_name)

    SettingsSubScreen(title = stringResource(Res.string.settings_about), onBack = onBack) {
        SettingsGroup {
            SettingsCard {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                ) {
                    Text(appName, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = stringResource(Res.string.settings_about_version, config.currentVersionName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        SettingsGroup(title = stringResource(Res.string.settings_about_info)) {
            SettingsListItem(
                title = stringResource(Res.string.settings_changelog),
                subtitle = stringResource(Res.string.settings_changelog_summary),
                onClick = { onOpen(AboutPage.CHANGELOG) },
            )
            SettingsListItem(
                title = stringResource(Res.string.settings_privacy_policy),
                subtitle = stringResource(Res.string.settings_privacy_policy_summary),
                onClick = { onOpen(AboutPage.PRIVACY) },
            )
            SettingsListItem(
                title = stringResource(Res.string.settings_legal),
                subtitle = stringResource(Res.string.settings_legal_summary),
                onClick = { showLegal = true },
            )
            SettingsListItem(
                title = stringResource(Res.string.settings_copy_debug_info),
                subtitle = stringResource(
                    if (debugInfoCopied) Res.string.settings_copy_debug_info_done else Res.string.settings_copy_debug_info_summary,
                ),
                onClick = {
                    copyText(debugInfo(appName, config))
                    debugInfoCopied = true
                },
            )
        }

        ProjectSection(onOpenUrl = external::openUri)
    }

    if (showLegal) {
        AlertDialog(
            onDismissRequest = { showLegal = false },
            title = { Text(stringResource(Res.string.settings_legal)) },
            text = { Text(stringResource(Res.string.settings_legal_text)) },
            confirmButton = { TextButton(onClick = { showLegal = false }) { Text(stringResource(Res.string.common_ok)) } },
        )
    }
}

private fun debugInfo(appName: String, config: UpdateConfig): String = buildString {
    appendLine("$appName ${config.currentVersionName} (${config.currentVersionCode})${if (config.isDebugBuild) " debug" else ""}")
    appendLine(systemDescription())
    append("Locale: ${currentLocaleTag()}")
}
