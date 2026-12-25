package com.rix.mugenx.core.ui.component

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import com.rix.mugenx.core.common.normalizeForSearch

/**
 * The shape of the photo of a person, wherever it is shown. With [LocalExpressiveAvatars] (a
 * setting, on by default) it is one of the Material shapes that leave a face whole, chosen by the
 * name: it looks random, but a person keeps the same one on every page and at every start.
 * Without, it is a circle. Every photo of a person asks [avatarShape] instead of using its own.
 */
val LocalExpressiveAvatars = staticCompositionLocalOf { true }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val FaceShapes by lazy {
    listOf(
        MaterialShapes.Cookie4Sided,
        MaterialShapes.Cookie6Sided,
        MaterialShapes.Cookie7Sided,
        MaterialShapes.Cookie9Sided,
        MaterialShapes.Cookie12Sided,
        MaterialShapes.Clover4Leaf,
        MaterialShapes.Clover8Leaf,
        MaterialShapes.Sunny,
        MaterialShapes.Gem,
        MaterialShapes.Pentagon,
    )
}

internal const val AVATAR_SHAPE_COUNT = 10

internal fun avatarShapeIndex(name: String): Int {
    val words = normalizeForSearch(name).split(Regex("[\\s.,·-]+")).filter { it.isNotEmpty() }.sorted()
    var hash = 17
    for (char in words.joinToString(" ")) hash = hash * 31 + char.code
    hash = (hash xor (hash ushr 16)) * 0x45d9f3b
    return (hash xor (hash ushr 16)).mod(AVATAR_SHAPE_COUNT)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun avatarShape(name: String): Shape =
    if (LocalExpressiveAvatars.current) FaceShapes[avatarShapeIndex(name)].toShape() else CircleShape
