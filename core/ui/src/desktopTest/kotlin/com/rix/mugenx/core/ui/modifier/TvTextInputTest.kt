package com.rix.mugenx.core.ui.modifier

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import com.rix.mugenx.core.ui.device.LocalIsTv
import androidx.compose.ui.focus.onFocusChanged
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * TV text fields: the remote stops on the field without entering it (on Android, entering a text
 * field opens the keyboard); OK enters it; leaving with the D-pad turns it back into a stop.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class TvTextInputTest {
    private val start = FocusRequester()
    private lateinit var focus: FocusManager

    private var inputFocused = false

    private fun androidx.compose.ui.test.ComposeUiTest.move(direction: FocusDirection) {
        runOnIdle { focus.moveFocus(direction) }
        waitForIdle()
    }

    private fun runTv(block: androidx.compose.ui.test.ComposeUiTest.() -> Unit) = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalIsTv provides true) {
                focus = LocalFocusManager.current
                var text by remember { mutableStateOf("") }
                Column {
                    Button(onClick = {}, modifier = Modifier.testTag("button").focusRequester(start)) { Text("Before") }
                    OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.testTag("field").tvTextInput().onFocusChanged { inputFocused = it.isFocused })
                    Button(onClick = {}, modifier = Modifier.testTag("after")) { Text("After") }
                }
            }
        }
        runOnIdle { start.requestFocus() }
        block()
    }

    @Test
    fun dpadStopsOnTheFieldWithoutEnteringIt() = runTv {
        move(FocusDirection.Down)
        onNodeWithTag("field").assertIsFocused()
        assertFalse(inputFocused)
    }

    @Test
    fun okEntersTheFieldAndTheDpadLeavesIt() = runTv {
        move(FocusDirection.Down)
        assertFalse(inputFocused)
        onNodeWithTag("field").performKeyInput { pressKey(Key.DirectionCenter) }
        waitForIdle()
        assertTrue(inputFocused)
        move(FocusDirection.Down)
        onNodeWithTag("after").assertIsFocused()
        assertFalse(inputFocused)
        move(FocusDirection.Up)
        onNodeWithTag("field").assertIsFocused()
        assertFalse(inputFocused)
    }

    @Test
    fun nextKeyGoesStraightIntoTheNextField() = runComposeUiTest {
        var firstFocused = false
        var secondFocused = false
        setContent {
            CompositionLocalProvider(LocalIsTv provides true) {
                focus = LocalFocusManager.current
                var a by remember { mutableStateOf("") }
                var b by remember { mutableStateOf("") }
                Column {
                    OutlinedTextField(
                        value = a, onValueChange = { a = it }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = tvFormKeyboardActions(),
                        modifier = Modifier.testTag("first").focusRequester(start).tvTextInput().onFocusChanged { firstFocused = it.isFocused },
                    )
                    OutlinedTextField(
                        value = b, onValueChange = { b = it }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.testTag("second").tvTextInput().onFocusChanged { secondFocused = it.isFocused },
                    )
                }
            }
        }
        runOnIdle { start.requestFocus() }
        waitForIdle()
        onNodeWithTag("first").performKeyInput { pressKey(Key.DirectionCenter) }
        waitForIdle()
        assertTrue(firstFocused)
        onNodeWithTag("first").performImeAction()
        waitForIdle()
        assertFalse(firstFocused)
        assertTrue(secondFocused)
    }
}
