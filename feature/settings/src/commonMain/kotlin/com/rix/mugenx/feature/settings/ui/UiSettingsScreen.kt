package com.rix.mugenx.feature.settings.ui

import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.network.ContentLayoutOption
import com.rix.mugenx.core.network.DarkModeOption
import com.rix.mugenx.core.network.PosterSizeOption
import com.rix.mugenx.core.network.posterSizeFor
import com.rix.mugenx.core.network.PrimaryColorOption
import com.rix.mugenx.core.model.Person
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.PersonPhoto
import com.rix.mugenx.core.ui.component.SettingsCard
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.component.SettingsSegmentedItem
import com.rix.mugenx.core.ui.component.SettingsSwitchItem
import com.rix.mugenx.feature.settings.SettingsResetAction
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.platform.dynamicColorSupported
import com.rix.mugenx.feature.settings.SettingsSubScreen
import org.koin.compose.viewmodel.koinViewModel
import com.rix.mugenx.core.network.AnimeRatingOption

/**
 * Appearance settings: theme mode (system, light, dark), pure black, dynamic color (Android 12+
 * phones only), seed color picker, the way to the page that arranges Home, grid layout, poster size (with a preview), which
 * platform rates anime and whether title pages show the others too, and the behavior of
 * the app when leaving it (exit confirmation, close to tray on desktop). The header action puts
 * them back to their defaults.
 */

private fun PosterSizeOption.labelRes(): StringResource = when (this) {
    PosterSizeOption.SMALL -> Res.string.settings_size_small
    PosterSizeOption.MEDIUM -> Res.string.settings_size_medium
    PosterSizeOption.LARGE -> Res.string.settings_size_large
}


@Composable
fun UiSettingsScreen(
    onBack: () -> Unit,
    onCustomizeHome: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UiSettingsViewModel = koinViewModel(),
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()

    SettingsSubScreen(
        title = stringResource(Res.string.settings_ui),
        onBack = onBack,
        modifier = modifier,
        actions = { SettingsResetAction(onReset = viewModel::resetToDefaults) },
    ) {

        val dynamicColorAvailable = dynamicColorSupported && !LocalIsTv.current && !LocalIsDesktop.current
        val dynamicColorOn = dynamicColorAvailable && preferences.useDynamicColor

        SettingsGroup(title = stringResource(Res.string.settings_theme)) {
            SettingsSegmentedItem(
                title = stringResource(Res.string.settings_dark_theme),
                options = DarkModeOption.entries,
                selected = preferences.darkMode,
                optionLabel = {
                    stringResource(
                        when (it) {
                            DarkModeOption.SYSTEM -> Res.string.settings_dark_theme_system
                            DarkModeOption.LIGHT -> Res.string.settings_dark_theme_light
                            DarkModeOption.DARK -> Res.string.settings_dark_theme_dark
                        },
                    )
                },
                onSelect = viewModel::setDarkMode,
            )
            val pureBlackEnabled = preferences.darkMode != DarkModeOption.LIGHT
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_pure_black),
                subtitle = stringResource(Res.string.settings_pure_black_summary),
                checked = preferences.usePureBlack && pureBlackEnabled,
                onCheckedChange = viewModel::setPureBlack,
                enabled = pureBlackEnabled,
            )
            if (dynamicColorAvailable) {
                SettingsSwitchItem(
                    title = stringResource(Res.string.settings_dynamic_color),
                    subtitle = stringResource(Res.string.settings_dynamic_color_summary),
                    checked = preferences.useDynamicColor,
                    onCheckedChange = viewModel::setDynamicColor,
                )
            }
            SettingsCard {
                PrimaryColorPicker(
                    selected = preferences.primaryColor.takeUnless { dynamicColorOn },
                    customColor = Color(preferences.customPrimaryColor),
                    currentColor = Color(preferences.primarySeedArgb),
                    onSelect = viewModel::setPrimaryColor,
                    onCustomColor = viewModel::setCustomPrimaryColor,
                )
            }
        }

        SettingsGroup(title = stringResource(Res.string.settings_layout)) {
            SettingsListItem(
                title = stringResource(Res.string.home_customize),
                subtitle = stringResource(Res.string.home_customize_summary),
                onClick = onCustomizeHome,
            )
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_grid),
                subtitle = stringResource(Res.string.settings_grid_summary),
                checked = preferences.contentLayout == ContentLayoutOption.GRID,
                onCheckedChange = {
                    viewModel.setContentLayout(if (it) ContentLayoutOption.GRID else ContentLayoutOption.LIST)
                },
            )
            val posterSize = preferences.posterSizeFor(LocalIsTv.current)
            SettingsSegmentedItem(
                title = stringResource(Res.string.settings_poster_size),
                subtitle = stringResource(Res.string.settings_poster_size_summary),
                options = PosterSizeOption.entries,
                selected = posterSize,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = viewModel::setPosterSize,
            )
            SettingsCard { PosterSizePreview(posterSize) }
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_expressive_avatars),
                subtitle = stringResource(Res.string.settings_expressive_avatars_summary),
                checked = preferences.expressiveAvatars,
                onCheckedChange = viewModel::setExpressiveAvatars,
            )
            SettingsCard { AvatarShapesPreview() }
        }

        RatingSettings(
            animeRating = preferences.animeRating,
            onAnimeRating = viewModel::setAnimeRating,
        )

        SettingsGroup(title = stringResource(Res.string.settings_behavior)) {
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_confirm_exit),
                subtitle = stringResource(Res.string.settings_confirm_exit_summary),
                checked = preferences.confirmExit,
                onCheckedChange = viewModel::setConfirmExit,
            )
        }
    }
}

@Composable
internal fun RatingSettings(
    animeRating: AnimeRatingOption,
    onAnimeRating: (AnimeRatingOption) -> Unit,
) {
    SettingsGroup(title = stringResource(Res.string.settings_ratings)) {
        SettingsSegmentedItem(
            title = stringResource(Res.string.settings_anime_rating),
            subtitle = stringResource(Res.string.settings_anime_rating_summary),
            options = AnimeRatingOption.entries,
            selected = animeRating,
            optionLabel = {
                when (it) {
                    AnimeRatingOption.ANILIST -> "AniList"
                    AnimeRatingOption.MYANIMELIST -> "MyAnimeList"
                    AnimeRatingOption.BOTH -> stringResource(Res.string.settings_anime_rating_both)
                }
            },
            onSelect = onAnimeRating,
            longLabels = true,
        )
    }
}

@Composable
internal fun PosterSizePreview(size: PosterSizeOption) {
    val width by animateDpAsState(PreviewPosterWidth * size.scale, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "poster")
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().clipToBounds().wrapContentWidth(Alignment.Start, unbounded = true),
    ) {
        repeat(PreviewPosterCount) { index ->
            Column(modifier = Modifier.testTag(PosterSizePreviewTag).width(width)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f + index * 0.05f),
                                ),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .fillMaxWidth(0.8f)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                )
            }
        }
    }
}

@Composable
private fun AvatarShapesPreview() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().clipToBounds().wrapContentWidth(Alignment.Start, unbounded = true),
    ) {
        PreviewPeople.forEach { PersonPhoto(Person(it), size = 56.dp) }
    }
}

private val PreviewPeople = listOf("A", "B", "C", "D", "E", "F")

private val PreviewPosterWidth = 100.dp
private const val PreviewPosterCount = 6

internal const val PosterSizePreviewTag = "poster-size-preview"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrimaryColorPicker(
    selected: PrimaryColorOption?,
    customColor: Color,
    currentColor: Color,
    onSelect: (PrimaryColorOption) -> Unit,
    onCustomColor: (argb: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickerOpen by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Text(stringResource(Res.string.settings_theme_color), style = MaterialTheme.typography.bodyLarge)
        Text(
            text = stringResource(Res.string.settings_theme_color_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) {
            PrimaryColorOption.entries.filter { it != PrimaryColorOption.CUSTOM }.forEach { option ->
                val isSelected = option == selected
                val colorName = stringResource(option.labelRes)
                val color = Color(option.argb)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .border(
                            width = 2.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                            shape = CircleShape,
                        )
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(color)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(option) },
                        )
                        .semantics { contentDescription = colorName },
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = if (color.luminance() > 0.5f) Color.Black else Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            CustomColorButton(
                color = customColor.takeIf { selected == PrimaryColorOption.CUSTOM },
                onClick = { pickerOpen = true },
            )
        }
    }

    if (pickerOpen) {
        ColorPickerDialog(
            initial = if (selected == PrimaryColorOption.CUSTOM) customColor else currentColor,
            onDismiss = { pickerOpen = false },
            onConfirm = { argb ->
                onCustomColor(argb)
                pickerOpen = false
            },
        )
    }
}

@Composable
private fun CustomColorButton(color: Color?, onClick: () -> Unit) {
    val label = stringResource(Res.string.color_custom)
    val spectrum = remember { listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .border(
                width = 2.dp,
                color = if (color != null) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                shape = CircleShape,
            )
            .padding(4.dp)
            .clip(CircleShape)
            .background(if (color != null) Brush.linearGradient(listOf(color, color)) else Brush.sweepGradient(spectrum))
            .selectable(selected = color != null, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
    ) {
        Icon(
            imageVector = Icons.Rounded.Colorize,
            contentDescription = null,
            tint = when {
                color == null -> Color.White
                color.luminance() > 0.5f -> Color.Black
                else -> Color.White
            },
            modifier = Modifier.size(20.dp),
        )
    }
}
