package com.vknxworks.filesctrl

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.text.style.TextOverflow
import com.vknxworks.filesctrl.ui.TabReselect
import com.vknxworks.filesctrl.ui.theme.islandSource
import com.vknxworks.filesctrl.ui.theme.pulseBackground
import com.vknxworks.filesctrl.ui.theme.PulseStatusBarHost
import com.vknxworks.filesctrl.ui.theme.LocalCtrlColors
import android.Manifest
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import com.vknxworks.filesctrl.ui.components.CtrlBottomBar
import com.vknxworks.filesctrl.ui.components.CtrlTab
import com.vknxworks.filesctrl.ui.theme.CtrlColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vknxworks.filesctrl.fs.LocalVfs
import com.vknxworks.filesctrl.fs.Location
import com.vknxworks.filesctrl.fs.RemoteVfs
import com.vknxworks.filesctrl.ops.Ops
import com.vknxworks.filesctrl.ui.BrowserPanes
import com.vknxworks.filesctrl.ui.BrowserTabs
import com.vknxworks.filesctrl.ui.EditorScreen
import com.vknxworks.filesctrl.ui.FilesTheme
import com.vknxworks.filesctrl.ui.isAppInDarkTheme
import com.vknxworks.filesctrl.ui.LocalNav
import com.vknxworks.filesctrl.ui.back
import com.vknxworks.filesctrl.ui.close
import com.vknxworks.filesctrl.ui.go
import com.vknxworks.filesctrl.ui.PlacesTab
import com.vknxworks.filesctrl.ui.ServerEditScreen
import com.vknxworks.filesctrl.ui.SettingsScreen
import com.vknxworks.filesctrl.ui.YouScreen
import com.vknxworks.filesctrl.ui.VfsTextSource
import com.vknxworks.filesctrl.ui.lock.AppLockViewModel
import com.vknxworks.filesctrl.ui.lock.LockScreen
import com.vknxworks.filesctrl.ui.lock.AppLockState
import com.vknxworks.filesctrl.ui.lock.ChooseNewPinScreen
import com.vknxworks.filesctrl.ui.lock.ForgotPinDialog
import com.vknxworks.filesctrl.ui.lock.LockWindow
import androidx.compose.ui.res.stringResource
import com.vknxworks.filesctrl.ui.lock.PinRequestScreen
import com.vknxworks.filesctrl.ui.lock.PinRequests
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import com.vknxworks.filesctrl.ui.NotificationPermission
import com.vknxworks.filesctrl.ui.lock.awaitOnScreen
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics

// FragmentActivity (a ComponentActivity) is required by the fingerprint prompt.
/** The system bars take the Signal background colour: #08080A with light icons, or #F5F5F1 with dark icons. */
internal val SIGNAL_BAR_DARK: Int = Color.rgb(0x08, 0x08, 0x0A)
internal val SIGNAL_BAR_LIGHT: Int = Color.rgb(0xF5, 0xF5, 0xF1)

internal fun signalBarStyle(dark: Boolean): SystemBarStyle =
    if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)

private const val KEY_HANDLED_INTENTS = "handled_intents"

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        App.init(this)
        // Opened anew after being closed: start on the phone's storage, not on a server (a shortcut below still opens its folder).
        if (savedInstanceState == null) BrowserTabs.startFresh()
        handledIntents = savedInstanceState?.getStringArrayList(KEY_HANDLED_INTENTS).orEmpty()
        if (savedInstanceState == null || isNewIntent(intent)) {
            markHandled(intent)
            takeIntent(intent)
        }
        val nightNow = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        enableEdgeToEdge(signalBarStyle(nightNow), signalBarStyle(nightNow))
        setContent {
            FilesTheme {
                PulseStatusBarHost(LocalCtrlColors.current.isDark) {
                    // Follows the phone's dark theme: light bar icons in dark, dark icons in light, bars in the background colour.
                    val dark = isAppInDarkTheme()
                    LaunchedEffect(dark) {
                        enableEdgeToEdge(statusBarStyle = signalBarStyle(dark), navigationBarStyle = signalBarStyle(dark))
                    }
                    val secure = App.lock.hideScreenshots || com.vknxworks.filesctrl.ui.lock.SecureScreens.active > 0
                    // "Hide in recent apps", and always with the app lock on: a blank card instead of a snapshot.
                    val blankRecents = App.lock.hideRecents || AppLockState.enabled
                    LaunchedEffect(blankRecents) { setRecentsScreenshotEnabled(!blankRecents) }
                    LaunchedEffect(secure) {
                        if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                    Surface(Modifier.fillMaxSize().pulseBackground(), color = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground) { Root(this) }
                    if (App.askAboutSettings && (!AppLockState.enabled || AppLockState.unlocked)) com.vknxworks.filesctrl.ui.SettingsNotice(
                        { App.askAboutSettings = false },
                        { withContext(Dispatchers.IO) { App.retrySettings() }.also { if (it) App.askAboutSettings = false } },
                    ) { withContext(Dispatchers.IO) { App.startSettingsOver() }; App.askAboutSettings = false }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        markHandled(intent)
        takeIntent(intent)
    }

    /** A home screen shortcut opens its folder (behind the app lock, like any start); the progress notification opens the transfers list. */
    private fun takeIntent(intent: android.content.Intent?) {
        if (intent == null) return
        com.vknxworks.filesctrl.shortcuts.Shortcuts.locationFrom(intent)?.let { PendingOpen.location = it }
        if (intent.getBooleanExtra(EXTRA_SHOW_TRANSFERS, false)) TransfersUi.open = true
    }

    // Intents already taken, kept across process death: a task whose process Android ended in the background comes
    // back with the intent that reopened it (a shortcut, the transfers notification) as its own, and that one must be
    // taken; one taken before the process ended must not be taken twice.
    private var handledIntents: List<String> = emptyList()

    private fun intentKey(i: android.content.Intent): String =
        listOf(i.action, i.dataString, i.type, i.extras?.keySet()?.sorted()?.joinToString(",") { k -> "$k=${i.extras?.get(k)}" })
            .joinToString("|")

    private fun isNewIntent(i: android.content.Intent?): Boolean =
        i != null && ((i.action != null && i.action != android.content.Intent.ACTION_MAIN) || i.getBooleanExtra(EXTRA_SHOW_TRANSFERS, false)) &&
            intentKey(i) !in handledIntents

    private fun markHandled(i: android.content.Intent?) {
        if (i != null) handledIntents = (handledIntents - intentKey(i) + intentKey(i)).takeLast(10)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(KEY_HANDLED_INTENTS, ArrayList(handledIntents))
    }

    override fun onStart() { super.onStart(); inForeground = true }
    override fun onStop() { super.onStop(); inForeground = false }

    companion object {
        @Volatile var inForeground = false
        const val EXTRA_SHOW_TRANSFERS = "com.vknxworks.filesctrl.SHOW_TRANSFERS"
    }
}

/** A folder to open as soon as the browser is ready (from a home screen or launcher shortcut). */
object PendingOpen {
    var location by mutableStateOf<Location?>(null)
}

/** Whether the transfers list (running and finished operations) is open. */
object TransfersUi {
    var open by mutableStateOf(false)
}

/** Which tab is showing; other screens can switch it. */
object MainTab {
    const val FILES = 0
    const val PLACES = 1
    var selected by mutableIntStateOf(FILES)

    /** A tap in the bar or the rail; on the tab you're already on it takes the page back to the top. */
    fun tap(tab: Int) {
        if (tab == selected) TabReselect.fire(tab) else selected = tab
    }
}

@Composable
private fun Root(activity: FragmentActivity, lockVm: AppLockViewModel = viewModel()) {
    val nav = rememberNavController()
    // The browser's tabs (both panes), restored from last time; saved again whenever they change.
    remember { BrowserTabs.init() }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { BrowserTabs.snapshot() }.collect { App.settings.tabs = it }
    }
    var confirmReset by remember { mutableStateOf(false) }
    var backgroundSince by remember { mutableStateOf(0L) }

    // Lock when the app goes to the background (immediately, or after the chosen delay).
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> if (!activity.isChangingConfigurations) {
                    backgroundSince = System.currentTimeMillis()
                }
                Lifecycle.Event.ON_START -> {
                    // Network connections often die while the app is in the background (the phone or the server
                    // drops idle ones). Start fresh instead of waiting for a dead connection to time out, then
                    // reload what's on screen. Running transfers keep their connections and recover on their own.
                    val away = backgroundSince > 0 && System.currentTimeMillis() - backgroundSince > 30_000
                    backgroundSince = 0
                    if (away && Ops.active.isEmpty()) {
                        Thread {
                            App.vfs.dropAll()
                            activity.runOnUiThread {
                                BrowserTabs.visible().forEach { vm -> if (vm.location.vfsId.startsWith(RemoteVfs.PREFIX)) vm.load(quiet = vm.error == null) }
                            }
                        }.start()
                    } else if (away) {
                        BrowserTabs.visible().forEach { vm -> if (vm.location.vfsId.startsWith(RemoteVfs.PREFIX) && vm.error != null) vm.load() }
                    }
                }
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    // A shortcut asked for a folder: show it in the Files tab, on top of whatever screen was open.
    LaunchedEffect(PendingOpen.location) {
        val loc = PendingOpen.location ?: return@LaunchedEffect
        PendingOpen.location = null
        while (nav.previousBackStackEntry != null && nav.popBackStack()) { }
        BrowserTabs.focused.navigate(loc)
        MainTab.selected = MainTab.FILES
    }

    // After unlocking, show the server folder again: it couldn't connect while the passwords were locked away.
    LaunchedEffect(AppLockState.unlocked) {
        if (AppLockState.unlocked) BrowserTabs.visible().forEach { vm -> if (vm.location.vfsId.startsWith(RemoteVfs.PREFIX)) vm.load(quiet = vm.error == null) }
    }

    // The app stays underneath the lock screen (so a half-typed text or server form isn't lost), hidden from
    // touch, screen readers and the keyboard until it's unlocked.
    val locked = lockVm.locked

    // Ask once for notifications (progress of copies and moves), when the file browser itself is first on screen:
    // unlocked, no PIN screen on top and the window focused, so the dialog isn't hidden behind (or dropped by) the
    // lock screen. Settings → Permissions → Notifications can ask again or open Android's settings afterwards.
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val windowInfo = LocalWindowInfo.current
    val coveredByPin = AppLockState.mustChoosePin || PinRequests.request != null || com.vknxworks.filesctrl.ui.lock.OldPasswords.shown
    LaunchedEffect(locked, coveredByPin) {
        if (locked || coveredByPin) return@LaunchedEffect
        if (App.settings.askedNotifications || NotificationPermission.hasPermission(activity)) return@LaunchedEffect
        awaitOnScreen(owner.lifecycle, windowInfo)
        if (App.settings.askedNotifications || NotificationPermission.hasPermission(activity)) return@LaunchedEffect
        App.settings.askedNotifications = true
        AppLockState.expectReturn()
        permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(locked) { if (locked) { focus.clearFocus(force = true); keyboard?.hide() } }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().then(if (locked) Modifier.clearAndSetSemantics { } else Modifier)) { AppContent(nav) }
        if (TransfersUi.open && !locked) com.vknxworks.filesctrl.ui.TransfersSheet(onDismiss = { TransfersUi.open = false })
        if (locked) {
            LockWindow {
                LockScreen(vm = lockVm, onForgot = { confirmReset = true })
                if (confirmReset) ResetLockDialog { confirmReset = false }
            }
        } else if (AppLockState.mustChoosePin) {
            ChooseNewPinScreen()
        } else {
            // Turning the lock on or off, or changing the PIN (from Settings, behind the profile picture), on top of the app.
            PinRequests.request?.let { PinRequestScreen(it) }
            if (com.vknxworks.filesctrl.ui.lock.OldPasswords.shown) com.vknxworks.filesctrl.ui.lock.OldPasswordsScreen { com.vknxworks.filesctrl.ui.lock.OldPasswords.shown = false }
        }
    }
}

/** "Forgot PIN?" on the lock screen. */
@Composable
fun ResetLockDialog(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val screenLock = remember { com.vknxworks.filesctrl.ui.lock.screenLockSet(context) }
    ForgotPinDialog(
        body = stringResource(R.string.lock_forgot_body) +
            (if (screenLock) " " + stringResource(R.string.lock_forgot_screen_lock) else ""),
        confirm = stringResource(R.string.lock_forgot_confirm),
        onDismiss = onDismiss,
    ) {
        onDismiss()
        // Only the phone's owner may reset it: the phone's own screen lock is asked for first, if it has one.
        com.vknxworks.filesctrl.ui.lock.confirmAndResetLock(context)
    }
}

@Composable
private fun AppContent(nav: androidx.navigation.NavHostController) {
    CompositionLocalProvider(LocalNav provides nav) {
        NavHost(
            nav, startDestination = "main",
            // Sideways, the navigation buttons and the camera cutout sit at the left or right edge: the screens keep
            // clear of them (the background still runs edge to edge).
            modifier = Modifier.windowInsetsPadding(
                androidx.compose.foundation.layout.WindowInsets.navigationBars.union(androidx.compose.foundation.layout.WindowInsets.displayCutout)
                    .only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal),
            ),
            enterTransition = { slideInHorizontally(tween(300)) { it / 5 } + fadeIn(tween(220)) },
            exitTransition = { slideOutHorizontally(tween(300)) { -it / 8 } + fadeOut(tween(160)) },
            popEnterTransition = { slideInHorizontally(tween(300)) { -it / 5 } + fadeIn(tween(220)) },
            popExitTransition = { slideOutHorizontally(tween(300)) { it / 8 } + fadeOut(tween(160)) },
        ) {
            composable("main") { MainShell() }
            // The profile picture opens the You page; Settings opens from there.
            composable("you") { YouScreen() }
            composable("settings") { SettingsScreen() }
            composable("server/{id}") { entry ->
                val id = entry.arguments?.getString("id")?.takeIf { it != "new" }
                ServerEditScreen(id) { openId ->
                    // Guarded: a second call (double tap) or one after the screen already closed does nothing.
                    if (!nav.close("server/{id}")) return@ServerEditScreen
                    if (openId != null) {
                        BrowserTabs.focused.navigate(Location(RemoteVfs.idFor(openId), "/"))
                        MainTab.selected = MainTab.FILES
                    } else if (id != null) {
                        val gone = App.servers.get(id) == null
                        BrowserTabs.all().filter { it.location.vfsId == RemoteVfs.idFor(id) }.forEach { vm ->
                            // A tab looking at a removed location goes back to phone storage.
                            if (gone) vm.navigate(Location(LocalVfs.ID, App.vfs.local.primaryRoot), addToHistory = false) else vm.load()
                        }
                    }
                }
            }
            composable("edit?loc={loc}") { entry ->
                val raw = entry.arguments?.getString("loc").orEmpty()
                val loc = Location.fromKey(raw)
                if (loc == null) LaunchedEffect(Unit) { nav.close("edit?loc={loc}") }
                else EditorScreen(remember(loc) { VfsTextSource(loc) }, onBack = { nav.back() })
            }
            composable("analyse?loc={loc}") { entry ->
                val loc = Location.fromKey(entry.arguments?.getString("loc").orEmpty())
                if (loc == null) LaunchedEffect(Unit) { nav.close("analyse?loc={loc}") }
                else com.vknxworks.filesctrl.ui.AnalyserScreen(loc, onBack = { nav.back() })
            }
            composable("sync?loc={loc}") { entry ->
                val loc = Location.fromKey(entry.arguments?.getString("loc").orEmpty())
                if (loc == null) LaunchedEffect(Unit) { nav.close("sync?loc={loc}") }
                else com.vknxworks.filesctrl.ui.SyncScreen(loc, onBack = { nav.back() })
            }
            // The built-in PDF viewer, hex viewer and audio player.
            composable("pdf?loc={loc}") { entry ->
                val loc = Location.fromKey(entry.arguments?.getString("loc").orEmpty())
                if (loc == null) LaunchedEffect(Unit) { nav.close("pdf?loc={loc}") }
                else com.vknxworks.filesctrl.viewer.PdfViewerScreen(loc, onBack = { nav.back() })
            }
            composable("hex?loc={loc}") { entry ->
                val loc = Location.fromKey(entry.arguments?.getString("loc").orEmpty())
                if (loc == null) LaunchedEffect(Unit) { nav.close("hex?loc={loc}") }
                else com.vknxworks.filesctrl.viewer.HexViewerScreen(loc, onBack = { nav.back() })
            }
            composable("audio?loc={loc}") { entry ->
                val loc = Location.fromKey(entry.arguments?.getString("loc").orEmpty())
                if (loc == null) LaunchedEffect(Unit) { nav.close("audio?loc={loc}") }
                else com.vknxworks.filesctrl.viewer.AudioPlayerScreen(loc, onBack = { nav.back() })
            }
            // The built-in picture viewer.
            composable("view?loc={loc}") { entry ->
                val loc = Location.fromKey(entry.arguments?.getString("loc").orEmpty())
                if (loc == null) LaunchedEffect(Unit) { nav.close("view?loc={loc}") }
                else com.vknxworks.filesctrl.viewer.ImageViewerScreen(loc, onBack = { nav.back() })
            }
        }
    }
}

/**
 * Same shell as the other Ctrl apps: on phones the tabs float in the Signal bottom bar over the content; on wide
 * windows (tablets, unfolded foldables, landscape) they sit in a side rail.
 */
@Composable
private fun MainShell() {
    val nav = LocalNav.current
    val tabs = listOf(
        CtrlTab(MainTab.FILES, Icons.Outlined.Folder, App.str(R.string.files)),
        CtrlTab(MainTab.PLACES, Icons.Outlined.Storage, App.str(R.string.places)),
    )

    // Back from another tab returns to Files; the Files tab handles its own back (folder history).
    BackHandler(MainTab.selected != MainTab.FILES) { MainTab.selected = MainTab.FILES }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rail = maxWidth >= 600.dp
        // Two browsers side by side on wide windows (never on a phone held upright), unless switched off.
        val wide = maxWidth >= 700.dp
        val dual = wide && App.settings.dualPane
        androidx.compose.runtime.SideEffect { BrowserTabs.wideWindow = wide; BrowserTabs.dualPane = dual }
        // One content for both layouts: turning the phone keeps the tab as it was and what you typed in it.
        val content = remember(nav) { androidx.compose.runtime.movableContentOf<Boolean, Boolean> { dual, rail ->
            AnimatedContent(MainTab.selected, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tab") { t ->
                when (t) {
                    MainTab.PLACES -> Box(Modifier.statusBarsPadding()) {
                        PlacesTab(
                            current = BrowserTabs.focused.location,
                            onOpen = { BrowserTabs.focused.jump(it, 0); MainTab.selected = MainTab.FILES },
                            onAddServer = { nav.go("server/new") },
                            onEditServer = { nav.go("server/$it") },
                        )
                    }
                    else -> BrowserPanes(dual, islandSpace = if (rail) 0.dp else 80.dp)
                }
            }
        } }

        if (rail) {
            Row(Modifier.fillMaxSize()) {
                NavigationRail(Modifier.statusBarsPadding(), containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = CtrlColors.Muted) {
                    Spacer(Modifier.height(8.dp))
                    tabs.forEach { t ->
                        NavigationRailItem(
                            selected = MainTab.selected == t.index,
                            onClick = { MainTab.tap(t.index) },
                            icon = {
                                BadgedBox(badge = { if (t.badge > 0) Badge { Text("${t.badge}") } }) { Icon(t.icon, null) }
                            },
                            label = { Text(t.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = CtrlColors.Ink,
                                selectedTextColor = CtrlColors.Text,
                                indicatorColor = CtrlColors.Accent,
                                unselectedIconColor = CtrlColors.Muted,
                                unselectedTextColor = CtrlColors.Muted,
                            ),
                        )
                    }
                }
                Box(Modifier.weight(1f).fillMaxSize().navigationBarsPadding()) { content(dual, rail) }
            }
        } else {
            // Content runs edge to edge under the floating bottom bar.
            Box(Modifier.fillMaxSize()) {
                // The content is what the floating bar blurs.
                Box(Modifier.fillMaxSize().islandSource()) { content(dual, rail) }
                CtrlBottomBar(
                    tabs = tabs,
                    selected = MainTab.selected,
                    onSelect = MainTab::tap,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}
