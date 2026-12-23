package com.rix.mugenx.feature.settings.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.network.PosterSizeOption
import com.rix.mugenx.core.ui.theme.MugenXTheme
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PosterSizePreviewTest {

    @Test
    fun postersDoNotOverlapWhenTheyDoNotFit() = runComposeUiTest {
        val sizes = PosterSizeOption.entries
        var size by mutableStateOf(sizes.first())
        setContent {
            MugenXTheme {
                Box(Modifier.width(328.dp)) { PosterSizePreview(size) }
            }
        }
        for (option in sizes) {
            runOnIdle { size = option }
            mainClock.advanceTimeBy(1_000)
            val posters = onAllNodesWithTag(PosterSizePreviewTag).fetchSemanticsNodes().indices.map { index ->
                onAllNodesWithTag(PosterSizePreviewTag)[index].getUnclippedBoundsInRoot()
            }
            posters.zipWithNext().forEach { (left, right) ->
                assertTrue(right.left >= left.right, "$option: a poster at ${right.left} starts inside the one before (ends at ${left.right})")
            }
        }
    }
}
