package com.rix.mugenx.desktop

import com.rix.mugenx.core.data.share.SharedTitleRequests
import com.rix.mugenx.core.ui.shortcut.ShortcutDispatcher
import com.rix.mugenx.core.ui.shortcut.AppShortcut
import com.rix.mugenx.core.player.WatchedDownloadCleaner
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.awt.ComposeWindow
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowStateListener
import javax.swing.JFrame
import javax.swing.Timer
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import com.rix.mugenx.core.ui.platform.SearchShortcut
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.rix.mugenx.core.common.AppPaths
import coil3.compose.setSingletonImageLoaderFactory
import com.rix.mugenx.core.ui.image.IMAGE_CACHE_DIR
import com.rix.mugenx.core.ui.image.newAppImageLoader
import com.rix.mugenx.MugenXRoot
import com.rix.mugenx.appModules
import com.rix.mugenx.core.common.applyLocaleTag
import com.rix.mugenx.core.data.DesktopAppExit
import com.rix.mugenx.core.data.DesktopTray
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.tray_open
import com.rix.mugenx.core.resources.tray_quit
import com.rix.mugenx.core.resources.tray_running_text
import com.rix.mugenx.core.resources.tray_running_title
import org.jetbrains.compose.resources.stringResource
import com.rix.mugenx.core.data.PluginUpdateScheduler
import com.rix.mugenx.core.data.ReleaseReminderRepository
import com.rix.mugenx.core.data.TitleUpdateScheduler
import com.rix.mugenx.core.data.anilist.AniListRepository
import com.rix.mugenx.core.data.myanimelist.MyAnimeListConfig
import com.rix.mugenx.core.data.myanimelist.MyAnimeListRepository
import com.rix.mugenx.core.data.simkl.SimklConfig
import com.rix.mugenx.core.data.tmdb.TmdbConfig
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.data.update.UpdateManager
import com.rix.mugenx.core.network.AppLocaleOption
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.player.PlayerController
import com.rix.mugenx.core.sync.GoogleDriveConfig
import com.rix.mugenx.core.sync.SyncConfig
import com.rix.mugenx.core.sync.SyncManager
import com.rix.mugenx.core.ui.device.LocalFocusVisible
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalWindowFullscreen
import com.rix.mugenx.core.ui.device.WindowFullscreen
import com.rix.mugenx.core.watchparty.WatchPartyController
import com.rix.mugenx.core.ui.platform.BackPriority
import com.rix.mugenx.core.ui.platform.DesktopBackDispatcher
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.core.watchparty.WatchPartyConfig
import com.rix.mugenx.feature.settings.extensions.RepositoryLinkRequests
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import org.jetbrains.skia.Image
import org.koin.core.context.startKoin
import java.awt.Rectangle
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner

/**
 * Desktop entry point: starts Koin with the shared modules (desktop UpdateConfig: in-app updates
 * of the packaged app, see DesktopAppInstaller), the background schedules, Coil on the
 * app's OkHttp client, the system tray icon (DesktopTray: closing the window hides it there
 * when "close to tray" is on, its menu reopens or quits the app; starting the app again shows the
 * running one, see SingleInstance) and one window showing the
 * shared MugenXRoot. The app language
 * setting changes the JVM default locale and recomposes.
 *
 * Desktop input conventions are set up here for the whole UI:
 *  - Escape and the mouse back button run the back action (DesktopBackDispatcher). Escape is
 *    taken on key down and both its down and up events are consumed when a handler ran, so
 *    Navigation 3 does not run a second back for the same key press.
 *  - The keyboard shortcuts (AppShortcut) are looked up here, whatever has the focus; the ones of
 *    the full player are plain keys, which it takes itself.
 *  - Focus rings are drawn only while the keyboard is in use (LocalFocusVisible): a mouse press
 *    hides them, a key press shows them again.
 *  - The window frame is the app's own on Windows (WindowTitleBar) and the system's on macOS and
 *    Linux, where a tiling window manager rightly shows none. Hyprland ignores maximize and
 *    minimize while AWT reports them as done, so they are not asked for there.
 *  - In a Wayland session the windows are Wayland's own (LinuxToolkit, AppWindow).
 *  - LocalIsDesktop and the window's full screen control (LocalWindowFullscreen) are provided.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
    LinuxToolkit.choose()
    val startLink = DesktopLinks.linkIn(args)
    if (startLink != null && DesktopLinks.handToSources(startLink)) return
    val instance = DesktopLinks.instance()
    if (!instance.claim(startLink ?: SingleInstance.OPEN)) return
    disableDriverVsyncOnWayland()
    val koin = startKoin {
        modules(
            appModules(
                UpdateConfig(
                    baseUrl = DesktopBuildConfig.UPDATE_URL,
                    currentVersionCode = DesktopBuildConfig.VERSION_CODE,
                    currentVersionName = DesktopBuildConfig.VERSION_NAME,
                    isDebugBuild = System.getProperty("jpackage.app-path") == null,
                ),
                WatchPartyConfig(DesktopBuildConfig.ROOMS_URL),
                SyncConfig(
                    DesktopBuildConfig.SUPABASE_URL,
                    DesktopBuildConfig.SUPABASE_KEY,
                    GoogleDriveConfig(DesktopBuildConfig.GOOGLE_CLIENT_ID, DesktopBuildConfig.GOOGLE_CLIENT_SECRET),
                ),
                TmdbConfig(DesktopBuildConfig.TMDB_API_KEY),
                MyAnimeListConfig(DesktopBuildConfig.MAL_CLIENT_ID),
                SimklConfig(DesktopBuildConfig.SIMKL_CLIENT_ID, DesktopBuildConfig.VERSION_NAME),
            ),
        )
    }.koin
    val settings = koin.get<SettingsRepository>()
    applyLocaleTag(settings.preferences.value.appLocale.tag)
    koin.get<PluginUpdateScheduler>().start()
    koin.get<TitleUpdateScheduler>().start()
    koin.get<WatchedDownloadCleaner>().start()
    koin.get<SyncManager>().start()
    koin.get<UpdateManager>().checkAtStartup()
    DesktopTray.init()
    CoroutineScope(Dispatchers.Default).launch {
        runCatching { koin.get<ReleaseReminderRepository>().restore() }
    }
    val aniList = koin.get<AniListRepository>()
    val myAnimeList = koin.get<MyAnimeListRepository>()
    val repositoryLinks = koin.get<RepositoryLinkRequests>()
    val sharedTitles = koin.get<SharedTitleRequests>()
    val linkScope = CoroutineScope(Dispatchers.Default)
    val onLink: (String) -> Unit = { link ->
        when {
            aniList.isRedirect(link) -> linkScope.launch { aniList.handleRedirect(link) }
            myAnimeList.isRedirect(link) -> linkScope.launch { myAnimeList.handleRedirect(link) }
            else -> repositoryLinks.handle(link) || sharedTitles.handle(link)
        }
        OpenRequests.tryEmit(Unit)
    }
    val onOpen: () -> Unit = { OpenRequests.tryEmit(Unit) }
    instance.listen { message -> DesktopLinks.linkIn(arrayOf(message))?.let(onLink) ?: onOpen() }
    DesktopLinks.installMacHandlers(onLink, onOpen)
    CoroutineScope(Dispatchers.IO).launch {
        DesktopLinks.registerSchemes()
        DesktopLinks.registerMenuEntry()
    }
    startLink?.let(onLink)

    application {
        val saved = remember { WindowMemory.load() }
        val linuxFrame = remember { if (isLinuxDesktop()) LinuxWindowFrame() else null }
        val windowState = rememberWindowState(
            placement = if (saved.maximized && !HyprlandSocket.available) WindowPlacement.Maximized else WindowPlacement.Floating,
            position = saved.position,
            size = saved.size,
        )
        val ownFrame = remember { isWindowsOs() }
        val borderless = remember(windowState) { BorderlessFullscreen(windowState) }
        var macFullscreen by remember { mutableStateOf<WindowFullscreen?>(null) }
        val fullscreen: WindowFullscreen = when {
            linuxFrame != null -> linuxFrame
            ownFrame -> borderless
            else -> macFullscreen ?: borderless
        }
        val maximized = windowState.placement == WindowPlacement.Maximized
        RememberWindowBounds(
            windowState,
            paused = { fullscreen.isFullscreen && fullscreen !== macFullscreen },
        )
        val appIcon = remember { loadAppIcon() }
        var focusVisible by remember { mutableStateOf(false) }
        var escapeHandled by remember { mutableStateOf(false) }
        var navigationEvents by remember { mutableStateOf<NavigationEventDispatcher?>(null) }
        var windowVisible by remember { mutableStateOf(true) }
        var trayNoticeShown by remember { mutableStateOf(false) }
        val saveWindow: () -> Unit = {
            if (!fullscreen.isFullscreen || fullscreen === macFullscreen) WindowMemory.save(windowState)
            WindowMemory.flush()
        }
        val closeApp: () -> Unit = {
            instance.stopListening()
            saveWindow()
            val player = koin.get<PlayerController>()
            runBlocking { withTimeoutOrNull(CLOSE_SAVE_TIMEOUT_MS) { runCatching { player.saveProgress() } } }
            player.stop()
            runBlocking { koin.get<WatchPartyController>().leaveRoomAndWait() }
            DesktopTray.remove()
            exitApplication()
        }
        val closeWindow: () -> Unit = {
            if (settings.preferences.value.closeToTray && DesktopTray.available) {
                saveWindow()
                koin.get<PlayerController>().player.value.pause()
                windowVisible = false
            } else {
                closeApp()
            }
        }
        DesktopAppExit.handler = closeApp
        var mainWindow by remember { mutableStateOf<JFrame?>(null) }
        PictureInPictureWindow(
            controller = koin.get<PlayerController>(),
            settings = settings,
            cache = koin.get<AppPaths>().cache.toNioPath(),
            appWindow = mainWindow,
            appWindowShown = { windowVisible && !windowState.isMinimized },
            onOpenApp = {
                windowVisible = true
                windowState.isMinimized = false
                mainWindow?.let { bringToFront(it) }
            },
        )
        var shortcutHandled by remember { mutableStateOf(false) }

        fun runShortcut(shortcut: AppShortcut): Boolean {
            when (shortcut) {
                AppShortcut.FULLSCREEN -> fullscreen.toggle()
                AppShortcut.MINIMIZE -> if (!HyprlandSocket.available) windowState.isMinimized = true
                AppShortcut.CLOSE_WINDOW -> closeWindow()
                AppShortcut.QUIT -> closeApp()
                else -> {
                    if (navigationEvents.topIsComposeOverlay()) return false
                    when (shortcut) {
                        AppShortcut.SEARCH -> SearchShortcut.request()
                        AppShortcut.BACK -> return DesktopBackDispatcher.dispatch()
                        else -> return ShortcutDispatcher.dispatch(shortcut)
                    }
                }
            }
            return true
        }

        AppWindow(
            onCloseRequest = closeWindow,
            visible = windowVisible,
            state = windowState,
            title = MAIN_TITLE,
            icon = appIcon,
            undecorated = ownFrame,
            onPreviewKeyEvent = { event ->
                if (event.type == KeyEventType.KeyDown) focusVisible = true
                if (event.type == KeyEventType.Unknown) return@AppWindow shortcutHandled
                if (event.key != Key.Escape) {
                    shortcutHandled = event.type == KeyEventType.KeyDown && AppShortcut.ofWindow(event)?.let(::runShortcut) == true
                    return@AppWindow shortcutHandled
                }
                shortcutHandled = false
                if (event.type == KeyEventType.KeyDown && navigationEvents.topIsComposeOverlay()) {
                    escapeHandled = false
                    return@AppWindow false
                }
                when (event.type) {
                    KeyEventType.KeyDown -> DesktopBackDispatcher.dispatch().also { escapeHandled = it }
                    KeyEventType.KeyUp -> escapeHandled.also { escapeHandled = false }
                    else -> false
                }
            },
        ) {
            SideEffect { mainWindow = window }
            if (linuxFrame != null) {
                DisposableEffect(window) {
                    linuxFrame.attach(window)
                    onDispose { linuxFrame.detach() }
                }
            } else if (ownFrame) {
                LaunchedEffect(Unit) { window.maximizedBounds = usableScreenBounds() }
                SideEffect { borderless.window = window }
            } else if (frame != null) {
                val controller = remember(frame) { WindowFullscreenController(frame.window, windowState) }
                DisposableEffect(controller) {
                    controller.attach()
                    macFullscreen = controller
                    onDispose { controller.detach() }
                }
            }
            navigationEvents = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
            PlatformBackHandler(enabled = fullscreen.isFullscreen, priority = BackPriority.FULLSCREEN) {
                fullscreen.setFullscreen(false)
            }
            LaunchedEffect(Unit) {
                OpenRequests.collect {
                    windowVisible = true
                    windowState.isMinimized = false
                    bringToFront(window)
                }
            }
            setSingletonImageLoaderFactory { context ->
                newAppImageLoader(
                    context = context,
                    cacheDir = koin.get<AppPaths>().cache / IMAGE_CACHE_DIR,
                    callFactory = { imageClient(koin.get()) },
                    diskCacheMaxBytes = 512L * 1024 * 1024,
                )
            }
            CompositionLocalProvider(
                LocalIsDesktop provides true,
                LocalFocusVisible provides focusVisible,
                LocalWindowFullscreen provides fullscreen,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
                            focusVisible = false
                            if (event.button == PointerButton.Back) {
                                DesktopBackDispatcher.dispatch()
                                event.changes.forEach { it.consume() }
                            }
                        },
                ) {
                    LocalizedContent(settings) {
                        val trayTitle = stringResource(Res.string.tray_running_title)
                        val trayText = stringResource(Res.string.tray_running_text)
                        TrayMenu(
                            onOpen = {
                                windowVisible = true
                                windowState.isMinimized = false
                                window.toFront()
                                window.requestFocus()
                            },
                            onQuit = closeApp,
                        )
                        LaunchedEffect(windowVisible) {
                            if (!windowVisible && !trayNoticeShown) {
                                trayNoticeShown = true
                                DesktopTray.message(trayTitle, trayText)
                            }
                        }
                        MugenXRoot(
                            onExit = ::exitApplication,
                            windowBar = {
                                if (frame != null && ownFrame && !fullscreen.isFullscreen) {
                                    frame.WindowTitleBar(
                                        maximized = maximized,
                                        onToggleMaximized = {
                                            if (!maximized) window.maximizedBounds = usableScreenBounds()
                                            windowState.placement = if (maximized) WindowPlacement.Floating else WindowPlacement.Maximized
                                        },
                                        onMinimize = { windowState.isMinimized = true },
                                        icon = appIcon,
                                        onClose = closeWindow,
                                    )
                                }
                            },
                        )
                    }
                    if (frame != null && ownFrame && !fullscreen.isFullscreen) {
                        val floating = windowState.placement == WindowPlacement.Floating && !maximized
                        if (floating) {
                            Box(Modifier.fillMaxSize().border(1.dp, MaterialTheme.colorScheme.outlineVariant))
                        }
                        frame.WindowResizeEdges(enabled = floating)
                    }
                }
            }
        }
    }
}

private val OpenRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

internal const val MAIN_TITLE = "MugenX"
private const val CLOSE_SAVE_TIMEOUT_MS = 2_000L
private const val IMAGES_PER_HOST = 12

internal fun isMacOs(): Boolean = System.getProperty("os.name").orEmpty().lowercase().startsWith("mac")

private fun imageClient(client: OkHttpClient): OkHttpClient =
    client.newBuilder().dispatcher(Dispatcher().apply { maxRequestsPerHost = IMAGES_PER_HOST }).build()

private fun isWindowsOs(): Boolean = System.getProperty("os.name").orEmpty().lowercase().startsWith("windows")

internal fun isLinuxDesktop(): Boolean = !isMacOs() && !isWindowsOs()

private fun loadAppIcon(): Painter? = runCatching {
    val bytes = Thread.currentThread().contextClassLoader.getResourceAsStream("app_icon.png")!!.use { it.readBytes() }
    BitmapPainter(Image.makeFromEncoded(bytes).toComposeImageBitmap())
}.getOrNull()

private class BorderlessFullscreen(private val state: WindowState) : WindowFullscreen {
    var window: java.awt.Frame? = null

    private var active by mutableStateOf(false)
    override val isFullscreen: Boolean get() = active

    private var wasMaximized = false
    private var floatingBounds: Rectangle? = null

    override fun setFullscreen(fullscreen: Boolean) {
        val window = window ?: return
        if (fullscreen == isFullscreen) return
        if (fullscreen) {
            wasMaximized = state.placement == WindowPlacement.Maximized
            floatingBounds = if (wasMaximized) null else Rectangle(window.bounds)
            active = true
            val screen = window.graphicsConfiguration.bounds
            window.maximizedBounds = screen
            window.bounds = screen
        } else {
            active = false
            window.maximizedBounds = usableScreenBounds()
            if (wasMaximized) {
                window.bounds = usableScreenBounds()
            } else {
                floatingBounds?.let { window.bounds = it }
            }
        }
    }
}

private class WindowFullscreenController(
    private val window: ComposeWindow,
    private val state: WindowState,
) : WindowFullscreen {
    private var fullscreenState by mutableStateOf(window.placement == WindowPlacement.Fullscreen)

    override val isFullscreen: Boolean get() = fullscreenState

    private var previous = WindowPlacement.Floating

    private val settleTimer = Timer(SETTLE_DELAY_MS) { refresh() }.apply { isRepeats = false }

    private val resizeListener = object : ComponentAdapter() {
        override fun componentResized(e: ComponentEvent) {
            refresh()
            settleTimer.restart()
        }
    }

    private val stateListener = WindowStateListener {
        refresh()
        settleTimer.restart()
    }

    fun attach() {
        window.addComponentListener(resizeListener)
        window.addWindowStateListener(stateListener)
        refresh()
    }

    fun detach() {
        settleTimer.stop()
        window.removeComponentListener(resizeListener)
        window.removeWindowStateListener(stateListener)
    }

    private fun refresh() {
        fullscreenState = window.placement == WindowPlacement.Fullscreen
    }

    override fun setFullscreen(fullscreen: Boolean) {
        val current = window.placement
        if (fullscreen == (current == WindowPlacement.Fullscreen)) {
            fullscreenState = fullscreen
            return
        }
        val target = if (fullscreen) {
            previous = current
            WindowPlacement.Fullscreen
        } else {
            previous
        }
        state.placement = target
        if (window.placement != target) window.placement = target
        fullscreenState = fullscreen
        settleTimer.restart()
    }

    private companion object {
        const val SETTLE_DELAY_MS = 800
    }
}

@Composable
private fun TrayMenu(onOpen: () -> Unit, onQuit: () -> Unit) {
    val openLabel = stringResource(Res.string.tray_open)
    val quitLabel = stringResource(Res.string.tray_quit)
    DisposableEffect(openLabel, quitLabel) {
        DesktopTray.setMenu(openLabel, quitLabel, onOpen = onOpen, onQuit = onQuit)
        onDispose {}
    }
}

@Composable
private fun LocalizedContent(settings: SettingsRepository, content: @Composable () -> Unit) {
    val preferences by settings.preferences.collectAsState()
    val tag = preferences.appLocale.tag
    LaunchedEffect(tag) { applyLocaleTag(tag) }
    applyLocaleTag(tag)
    key(tag) { content() }
}

private val AppLocaleOption.tag: String?
    get() = when (this) {
        AppLocaleOption.SYSTEM -> null
        AppLocaleOption.ITALIAN -> "it"
        AppLocaleOption.ENGLISH -> "en"
        AppLocaleOption.GERMAN -> "de"
        AppLocaleOption.SPANISH -> "es"
        AppLocaleOption.FRENCH -> "fr"
    }

private fun NavigationEventDispatcher?.topIsComposeOverlay(): Boolean {
    val history = this?.history?.value ?: return false
    val current = history.mergedHistory.getOrNull(history.currentIndex) ?: return false
    return current::class.qualifiedName.orEmpty().startsWith("androidx.compose.ui.window.")
}
