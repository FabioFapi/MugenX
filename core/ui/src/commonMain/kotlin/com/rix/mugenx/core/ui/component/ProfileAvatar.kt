package com.rix.mugenx.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp

private class AvatarArt(val icon: ImageVector, val top: Color, val bottom: Color)

private val AvatarArts = listOf(
    AvatarArt(Icons.Filled.Face, Color(0xFFE0A526), Color(0xFF9A5B12)),
    AvatarArt(Icons.Filled.LocalFireDepartment, Color(0xFFF0653A), Color(0xFF9C1F2E)),
    AvatarArt(Icons.Filled.Bolt, Color(0xFF3D8BF2), Color(0xFF1C3C9E)),
    AvatarArt(Icons.Filled.LocalFlorist, Color(0xFFF07BA8), Color(0xFFA02C6B)),
    AvatarArt(Icons.Filled.Pets, Color(0xFF3FB37F), Color(0xFF12645A)),
    AvatarArt(Icons.Filled.NightsStay, Color(0xFF7C6BF0), Color(0xFF35217F)),
    AvatarArt(Icons.Filled.RocketLaunch, Color(0xFF35B5C9), Color(0xFF14517A)),
    AvatarArt(Icons.Filled.SportsEsports, Color(0xFFB05CE0), Color(0xFF5A1C8C)),
    AvatarArt(Icons.Filled.Favorite, Color(0xFFE94B5F), Color(0xFF8A1538)),
    AvatarArt(Icons.Filled.MusicNote, Color(0xFF8BB63A), Color(0xFF3F6A1C)),
    AvatarArt(Icons.Filled.AcUnit, Color(0xFF6FB6E8), Color(0xFF2A6394)),
    AvatarArt(Icons.Filled.AutoAwesome, Color(0xFF7D8794), Color(0xFF363E4A)),
)

val ProfileAvatarCount: Int get() = AvatarArts.size

/** The picture of a profile; [index] may come from a newer version of the app with more of them. */
@Composable
fun ProfileAvatar(index: Int, size: Dp, modifier: Modifier = Modifier) {
    val art = AvatarArts[index.mod(AvatarArts.size)]
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * CORNER_SHARE))
            .background(Brush.linearGradient(listOf(art.top, art.bottom))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(art.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * ICON_SHARE))
    }
}

private const val CORNER_SHARE = 0.24f
private const val ICON_SHARE = 0.54f
