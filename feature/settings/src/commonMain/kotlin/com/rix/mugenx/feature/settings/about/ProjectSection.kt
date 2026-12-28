package com.rix.mugenx.feature.settings.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.component.avatarShape
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.feature.settings.guide.RepositoryUrl
import org.jetbrains.compose.resources.stringResource

/**
 * The people and the project behind the app, in About: who created it, with their GitHub picture
 * and profile, two large buttons for the public repository and its contributors, and the license.
 */

@Composable
internal fun ProjectSection(onOpenUrl: (String) -> Unit) {
    SettingsGroup(title = stringResource(Res.string.settings_about_creator)) {
        SettingsListItem(
            title = CREATOR,
            subtitle = stringResource(Res.string.settings_about_creator_role),
            leading = {
                AppAsyncImage(
                    model = "$CREATOR_URL.png?size=$PICTURE_PIXELS",
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(72.dp).clip(avatarShape(CREATOR)),
                    loadingShimmer = RectangleShape,
                )
            },
            trailing = { OpenIcon() },
            onClick = { onOpenUrl(CREATOR_URL) },
        )
    }

    SettingsGroup(title = stringResource(Res.string.settings_about_project)) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            LinkTile(GitHubMark, "GitHub", Modifier.weight(1f)) { onOpenUrl(RepositoryUrl) }
            LinkTile(Icons.Filled.Groups, stringResource(Res.string.settings_contributors), Modifier.weight(1f)) {
                onOpenUrl("$RepositoryUrl/graphs/contributors")
            }
        }
        SettingsListItem(
            title = "GNU GPL v3.0",
            subtitle = stringResource(Res.string.settings_license_summary),
            trailing = { OpenIcon() },
            onClick = { onOpenUrl("$RepositoryUrl/blob/main/LICENSE") },
        )
    }
}

@Composable
private fun LinkTile(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.extraSmall
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.focusHighlight(shape = shape, focusedScale = 1f),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 12.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun OpenIcon() {
    Icon(
        Icons.AutoMirrored.Filled.OpenInNew,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
    )
}

private const val CREATOR = "FabioFapi"
private const val CREATOR_URL = "https://github.com/$CREATOR"
private const val PICTURE_PIXELS = 240

private val GitHubMark: ImageVector by lazy {
    ImageVector.Builder("GitHub", 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes(GITHUB_MARK_PATH), fill = SolidColor(Color.Black))
        .build()
}

private const val GITHUB_MARK_PATH =
    "M10.226 17.284c-2.965-.36-5.054-2.493-5.054-5.256 0-1.123.404-2.336 1.078-3.144-.292-.741-.247-2.314.09-2.965." +
    "898-.112 2.111.36 2.83 1.01.853-.269 1.752-.404 2.853-.404 1.1 0 1.999.135 2.807.382.696-.629 1.932-1.1 2.83-." +
    "988.315.606.36 2.179.067 2.942.72.854 1.101 2 1.101 3.167 0 2.763-2.089 4.852-5.098 5.234.763.494 1.28 1.572 1" +
    ".28 2.807v2.336c0 .674.561 1.056 1.235.786 4.066-1.55 7.255-5.615 7.255-10.646C23.5 6.188 18.334 1 11.978 1 5." +
    "62 1 .5 6.188.5 12.545c0 4.986 3.167 9.12 7.435 10.669.606.225 1.19-.18 1.19-.786V20.63a2.9 2.9 0 0 1-1.078.22" +
    "4c-1.483 0-2.359-.808-2.987-2.313-.247-.607-.517-.966-1.034-1.033-.27-.023-.359-.135-.359-.27 0-.27.45-.471.89" +
    "8-.471.652 0 1.213.404 1.797 1.235.45.651.921.943 1.483.943.561 0 .92-.202 1.437-.719.382-.381.674-.718.944-.9" +
    "43"
