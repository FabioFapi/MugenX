package com.rix.mugenx.feature.search.components

import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.text.KeyboardOptions
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.platform.BackPriority
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.core.ui.platform.rememberVoiceSearchLauncher

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarState
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*

/**
 * Material 3 search bar with loading indicator, filter button and voice search through the
 * system speech recognizer. It edits [field], the text state owned by the SearchViewModel, so it
 * keeps no copy of the text of its own.
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchBar(
    field: TextFieldState,
    isSubmitted: Boolean,
    showProgress: Boolean,
    refocusTick: Int,
    onSearch: (String) -> Unit,
    onBack: () -> Unit,
    onVoiceResult: (String) -> Unit,
    onOpenFilters: () -> Unit,
    modifier: Modifier = Modifier,
    focusOnOpen: Boolean = false,
) {
    val barState = rememberSearchBarState(initialValue = SearchBarValue.Expanded)
    val colors = SearchBarDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)

    Surface(
        shape = SearchBarDefaults.inputFieldShape,
        color = colors.containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth().padding(horizontal = SearchHorizontalPadding, vertical = 8.dp),
    ) {
        SearchInputField(
            field = field,
            barState = barState,
            showBack = isSubmitted,
            showProgress = showProgress,
            refocusTick = refocusTick,
            onSearch = onSearch,
            onBack = onBack,
            onVoiceResult = onVoiceResult,
            onOpenFilters = onOpenFilters,
            colors = colors.inputFieldColors,
            focusOnDesktop = !isSubmitted,
            focusOnOpen = focusOnOpen,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchInputField(
    field: TextFieldState,
    barState: SearchBarState,
    showBack: Boolean,
    showProgress: Boolean,
    refocusTick: Int,
    onSearch: (String) -> Unit,
    onBack: () -> Unit,
    onVoiceResult: (String) -> Unit,
    onOpenFilters: () -> Unit,
    colors: TextFieldColors,
    modifier: Modifier = Modifier,
    focusOnDesktop: Boolean = false,
    focusOnOpen: Boolean = false,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    val isDesktop = LocalIsDesktop.current
    val isTv = LocalIsTv.current
    var fieldFocused by remember { mutableStateOf(false) }
    var tvKeyboardArmed by remember { mutableStateOf(false) }
    LaunchedEffect(tvKeyboardArmed) {
        if (tvKeyboardArmed) {
            withFrameNanos { }
            keyboard?.show()
        }
    }

    LaunchedEffect(refocusTick) {
        if (refocusTick > 0) {
            runCatching { focusRequester.requestFocus() }
            if (!isTv) keyboard?.show()
        }
    }
    var openFocusDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if ((isDesktop && focusOnDesktop) || (focusOnOpen && !(isTv && openFocusDone))) {
            openFocusDone = true
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
            if (focusOnOpen && !isTv) keyboard?.show()
        }
    }
    PlatformBackHandler(enabled = isDesktop && fieldFocused, priority = BackPriority.FOCUSED_FIELD) {
        if (field.text.isNotEmpty()) field.clearText() else focusManager.clearFocus()
    }

    val submit: (String) -> Unit = { text ->
        onSearch(text)
        keyboard?.hide()
        if (!isTv) focusManager.clearFocus()
    }
    val voice = rememberVoiceSearch(onVoiceResult)

    SearchBarDefaults.InputField(
        textFieldState = field,
        searchBarState = barState,
        onSearch = submit,
        keyboardOptions = KeyboardOptions(showKeyboardOnFocus = !isTv || tvKeyboardArmed),
        modifier = modifier
            .focusRequester(focusRequester)
            .onFocusChanged {
                fieldFocused = it.isFocused || it.hasFocus
                if (!it.hasFocus) tvKeyboardArmed = false
            }
            .onPreviewKeyEvent { event ->
                if (isTv && (event.key == Key.DirectionCenter || event.key == Key.Enter)) {
                    if (event.type == KeyEventType.KeyUp) {
                        if (tvKeyboardArmed) keyboard?.show() else tvKeyboardArmed = true
                    }
                    return@onPreviewKeyEvent true
                }
                if (isDesktop && event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                    focusManager.moveFocus(FocusDirection.Down)
                } else {
                    false
                }
            },
        placeholder = { Text(stringResource(Res.string.search_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = {
            if (showBack) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.common_back))
                }
            } else {
                Icon(Icons.Filled.Search, contentDescription = null)
            }
        },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    showProgress -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                    field.text.isNotEmpty() -> IconButton(onClick = { field.clearText() }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.common_clear))
                    }
                    voice != null -> IconButton(onClick = voice) {
                        Icon(Icons.Filled.Mic, contentDescription = stringResource(Res.string.search_voice))
                    }
                }
                IconButton(onClick = onOpenFilters) {
                    Icon(Icons.Filled.Tune, contentDescription = stringResource(Res.string.search_filters))
                }
            }
        },
        colors = colors,
    )
}

@Composable
private fun rememberVoiceSearch(onResult: (String) -> Unit): (() -> Unit)? =
    rememberVoiceSearchLauncher { text -> text.takeIf { it.isNotBlank() }?.let(onResult) }
