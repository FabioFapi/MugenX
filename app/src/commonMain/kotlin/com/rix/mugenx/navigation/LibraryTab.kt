package com.rix.mugenx.navigation

import com.rix.mugenx.core.ui.shortcut.SectionShortcuts
import com.rix.mugenx.core.ui.device.LocalIsTv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.rix.mugenx.core.ui.platform.rememberIsOnline
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.feature.downloads.DownloadsScreen
import com.rix.mugenx.feature.library.LibraryScreen
import com.rix.mugenx.feature.library.LibrarySection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.player.DownloadRepository
import com.rix.mugenx.core.ui.platform.windowSizeDp
import com.rix.mugenx.feature.library.DesktopLibraryScreen
import com.rix.mugenx.feature.library.DesktopLibrarySection
import org.koin.compose.koinInject

/**
 * Library tab: saved titles, new episodes and downloads (the history is in Settings › Stats and
 * history). When the app is offline the first time the tab is shown, it opens on the downloads,
 * the only content that works without a connection; the chosen section is kept across tab switches
 * and configuration changes. Phones and narrow windows show LibraryScreen; TV and wide windows
 * (desktop, tablets) show DesktopLibraryScreen: one page with the sections, statuses and
 * categories in a column on the left.
 */

@Composable
internal fun LibraryTab(
    onNavigateToDetails: (MediaItem) -> Unit,
    onSearchTitle: (String) -> Unit,
    modifier: Modifier = Modifier,
    onBrowseCatalog: () -> Unit = {},
) {
    val online = rememberIsOnline()
    val isTv = LocalIsTv.current
    if (isTv || windowSizeDp().width >= WideLayoutMinWidth) {
        val downloads by koinInject<DownloadRepository>().downloads.collectAsStateWithLifecycle()
        DesktopLibraryScreen(
            onNavigateToDetails = onNavigateToDetails,
            onSearchTitle = onSearchTitle,
            downloadsCount = downloads.size,
            downloads = { DownloadsScreen() },
            initialSection = if (online) DesktopLibrarySection.SAVED else DesktopLibrarySection.DOWNLOADS,
            modifier = modifier,
            onBrowseCatalog = onBrowseCatalog.takeIf { isTv },
        )
        return
    }
    var section by rememberSaveable {
        mutableStateOf(if (online) LibrarySection.SAVED else LibrarySection.DOWNLOADS)
    }
    SectionShortcuts(LibrarySection.entries, section) { section = it }
    LibraryScreen(
        section = section,
        onSectionChange = { section = it },
        onNavigateToDetails = onNavigateToDetails,
        onSearchTitle = onSearchTitle,
        downloads = { header -> DownloadsScreen(header = header) },
        modifier = modifier,
    )
}

private val WideLayoutMinWidth = 840.dp
