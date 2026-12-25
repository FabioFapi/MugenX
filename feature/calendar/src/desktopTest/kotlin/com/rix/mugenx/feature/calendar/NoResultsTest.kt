package com.rix.mugenx.feature.calendar

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.state.LoadState
import com.rix.mugenx.core.ui.theme.MugenXTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** The message of a calendar that takes too long: only while nothing is shown, with a retry. */
@OptIn(ExperimentalTestApi::class)
class NoResultsTest {
    @Test
    fun aWeekStillLoadingBecomesTheMessage() = runBlocking {
        val state = MutableStateFlow<LoadState<Int>>(LoadState.Loading)
        state.warnIfStillLoading(10)
        assertIs<LoadState.Error>(state.value)
        state.value = LoadState.Success(1)
        assertEquals(LoadState.Success(1), state.value)
    }

    @Test
    fun aWeekAlreadyShownStays() = runBlocking {
        val state = MutableStateFlow<LoadState<Int>>(LoadState.Success(1))
        state.warnIfStillLoading(10)
        assertEquals(LoadState.Success(1), state.value)
    }

    @Test
    fun theMessageOffersToTryAgain() = runComposeUiTest {
        val title = runBlocking { getString(Res.string.calendar_no_results) }
        val retry = runBlocking { getString(Res.string.common_retry) }
        var retries = 0
        setContent { MugenXTheme { NoResults("slow", onRetry = { retries++ }) } }
        waitForIdle()
        onNodeWithText(title).assertExists()
        onNodeWithText(retry).performClick()
        assertEquals(1, retries)
    }
}
