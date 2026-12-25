package com.rix.mugenx.core.ui.component

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The shape follows the name, is spread over all the shapes and gives way to the circle. */
@OptIn(ExperimentalTestApi::class)
class AvatarShapeTest {
    @Test
    fun aPersonKeepsTheirShape() {
        assertEquals(avatarShapeIndex("Ada Rossi"), avatarShapeIndex(" ada  rossi "))
        assertEquals(avatarShapeIndex("Ada Rossi"), avatarShapeIndex("Rossi Ada"))
        assertEquals(avatarShapeIndex("José Peña"), avatarShapeIndex("Jose Pena"))
        assertTrue(avatarShapeIndex("") in 0 until AVATAR_SHAPE_COUNT)
        assertTrue(avatarShapeIndex("森葵") in 0 until AVATAR_SHAPE_COUNT)
    }

    @Test
    fun everyShapeIsUsedAboutAsOften() {
        val first = listOf("Ada", "Bruno", "Carla", "Dario", "Elena", "Fabio", "Gina", "Hugo", "Ines", "Luca")
        val last = listOf("Rossi", "Bianchi", "Verdi", "Neri", "Russo", "Costa", "Greco", "Conti", "Gallo", "Riva")
        val counts = first.flatMap { a -> last.map { b -> avatarShapeIndex("$a $b") } }.groupingBy { it }.eachCount()
        assertEquals(AVATAR_SHAPE_COUNT, counts.size)
        assertTrue(counts.values.all { it in 3..20 }, "$counts")
    }

    @Test
    fun theSettingTurnsEveryPhotoIntoACircle() = runComposeUiTest {
        var expressive by mutableStateOf(true)
        val shapes = mutableListOf<Shape>()
        setContent {
            CompositionLocalProvider(LocalExpressiveAvatars provides expressive) {
                shapes.clear()
                repeat(AVATAR_SHAPE_COUNT * 5) { shapes += avatarShape("Person $it") }
            }
        }
        waitForIdle()
        assertTrue(shapes.none { it == CircleShape })
        assertNotEquals(1, shapes.distinct().size)
        expressive = false
        waitForIdle()
        assertTrue(shapes.all { it == CircleShape })
    }
}
