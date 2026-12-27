package com.vknxworks.filesctrl

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.vknxworks.filesctrl.data.lock.LockVault
import com.vknxworks.filesctrl.ui.lock.AppLockState
import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import android.provider.DocumentsContract
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import com.vknxworks.filesctrl.data.Bookmarks
import com.vknxworks.filesctrl.data.ServerStore
import com.vknxworks.filesctrl.data.Settings
import com.vknxworks.filesctrl.fs.RemoteVfs
import com.vknxworks.filesctrl.fs.VfsRegistry
import com.vknxworks.filesctrl.ops.Ops
import com.vknxworks.filesctrl.provider.NetDocumentsProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Tiny service locator. Safe to init from the Application or the documents provider, whichever runs first. */
object App {
    lateinit var context: Context
        private set
    lateinit var settings: Settings
        private set
    lateinit var servers: ServerStore
        private set
    lateinit var bookmarks: Bookmarks
        private set
    lateinit var vfs: VfsRegistry
        private set
    lateinit var lock: com.vknxworks.filesctrl.data.LockSettings
        private set
    /** The app lock's PIN, fingerprint key and the key that encrypts saved passwords while locked. */
    val vault: LockVault get() = locks.current
    /** That lock, and the ones a reset set aside. */
    lateinit var locks: com.vknxworks.filesctrl.data.lock.Locks
        private set
    /** Cryptomator vault passwords the user chose to remember. */
    lateinit var vaultPasswords: com.vknxworks.filesctrl.data.VaultPasswords
        private set

    /** Seals what's saved about servers, bookmarks and open tabs with the app's data key (encryption at rest). */
    lateinit var sealer: com.vknxworks.filesctrl.data.crypto.SealedPrefs
        private set

    /** For work that outlives a screen (file operations). */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Text from strings.xml for code that has no Context of its own (file systems, operations, errors). */
    fun str(@StringRes id: Int, vararg args: Any?): String =
        if (::context.isInitialized) context.getString(id, *args) else JvmStrings.str(id, *args)

    /** A plural from strings.xml, for code that has no Context of its own. */
    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any?): String =
        if (::context.isInitialized) context.resources.getQuantityString(id, count, *args) else JvmStrings.plural(id, count, *args)

    @Volatile private var cryptoSetup: Thread? = null

    /** Returns once the full BouncyCastle provider is in place (right away, except in the first moments after the start). */
    fun awaitCrypto() {
        cryptoSetup?.let { t -> try { t.join() } catch (_: InterruptedException) { Thread.currentThread().interrupt() } }
    }

    @Synchronized
    fun init(ctx: Context) {
        if (::context.isInitialized) return
        context = ctx.applicationContext
        // The data key for encryption at rest. Nothing is read or asked of the Keystore here: that happens on
        // the background threads that load the saved servers and the bookmarks.
        sealer = com.vknxworks.filesctrl.data.crypto.SealedPrefs(
            com.vknxworks.filesctrl.data.crypto.DataKeyStore(
                context.filesDir,
                com.vknxworks.filesctrl.data.crypto.KeystoreWrapper("filesctrl_data_at_rest"),
            ),
        )
        settings = Settings(context, sealer)
        locks = com.vknxworks.filesctrl.data.lock.Locks(context, "filesctrl")
        servers = ServerStore(context, locks, sealer)
        // SFTP needs the full BouncyCastle provider; Android ships a cut-down one under the same name. Building it
        // takes a while, so it happens beside the start of the app, after the saved servers are read (the first screen
        // waits for those, not for this); whatever needs it waits in [awaitCrypto].
        cryptoSetup = Thread {
            servers.awaitLoaded()
            try {
                val bc = org.bouncycastle.jce.provider.BouncyCastleProvider()
                java.security.Security.removeProvider("BC")
                java.security.Security.insertProviderAt(bc, 1)
            } catch (_: Throwable) {}
        }.also { it.start() }
        vaultPasswords = com.vknxworks.filesctrl.data.VaultPasswords(context, locks)
        bookmarks = Bookmarks(context, sealer)
        vfs = VfsRegistry(context, servers)
        lock = com.vknxworks.filesctrl.data.LockSettings(context)
        settingsKept()
        if (settings.shizuku) com.vknxworks.filesctrl.shizuku.ShellFiles.listen()
        bookmarks.onChange { com.vknxworks.filesctrl.shortcuts.Shortcuts.updateDynamic(context) }
        servers.onChange { id ->
            if (servers.get(id) == null) {
                bookmarks.removeVfs(RemoteVfs.idFor(id))
                com.vknxworks.filesctrl.shortcuts.Shortcuts.disableForVfs(context, RemoteVfs.idFor(id))
            }
            // Let the system file picker see the new list of shares.
            context.contentResolver.notifyChange(DocumentsContract.buildRootsUri(NetDocumentsProvider.AUTHORITY), null)
            lookForOldPasswords()
        }
        lookForOldPasswords()
        Ops.init(context)
        // A fresh process with the app lock on starts locked: pictures the viewer copied from servers before the
        // process was killed (without locking first) don't stay on the phone either.
        if (vault.enabled || lock.pinSet) Thread { com.vknxworks.filesctrl.viewer.ImageCache.clear() }.start()
        // Launcher shortcuts follow the bookmarks (kept off the main thread: it's a call into the launcher).
        Thread { com.vknxworks.filesctrl.shortcuts.Shortcuts.updateDynamic(context) }.start()
        // Once the data key is there (the server load asks for it), seal what's left from before encryption.
        Thread {
            servers.awaitLoaded()
            settings.sealStored()
            // Often the secure storage only takes a moment.
            bookmarks.awaitLoaded()
            for (pause in listOf(1_000L, 4_000L, 15_000L, 60_000L, 300_000L)) {
                if (!servers.unreadable && !bookmarks.unreadable && !vaultPasswords.unreadable) break
                Thread.sleep(pause)
                retryUnreadable()
            }
        }.start()
    }

    /** The files with the servers or bookmarks are damaged; the phone's secure storage has nothing to do with it. */
    fun savedDamaged(): Boolean = servers.damaged || bookmarks.damaged

    /** The servers and bookmarks may only be waiting for the phone's secure storage to answer. */
    fun onlyBusy(): Boolean = sealer.busy

    /** Asks what to do about settings that can't be read: once per start, and when a change was refused. */
    var askAboutSettings by androidx.compose.runtime.mutableStateOf(false)

    private fun settingsUnreadable() = settings.unreadable || lock.unreadable

    /** Settings can be saved. If not, nothing changes and the question comes (back). */
    fun settingsKept(): Boolean = !settingsUnreadable().also { if (it) askAboutSettings = true }

    /** Looks for the settings again. True when they are there. Off the main thread. */
    fun retrySettings(): Boolean {
        settings.reload()
        lock.reload()
        return !settingsUnreadable()
    }

    /** Your own choice: what can't be read is put aside, and those settings start with the defaults. Off the main thread. */
    fun startSettingsOver() {
        if (!retrySettings() && !(settings.startNew() && lock.startNew())) throw java.io.IOException("not saved")
    }

    /** Something you changed couldn't be saved; it lasts until the app stops. */
    fun notSaved() {
        android.os.Handler(android.os.Looper.getMainLooper()).post { android.widget.Toast.makeText(context, R.string.not_saved, android.widget.Toast.LENGTH_LONG).show() }
    }

    /**
     * The saved servers or bookmarks are encrypted and couldn't be opened: ask the secure hardware for the key
     * again and read them again. Slow; call it off the main thread.
     */
    fun retryUnreadable() {
        runCatching {
            sealer.retry()
            servers.retryUnreadable()
            bookmarks.retryUnreadable()
            vaultPasswords.retryUnreadable()
        }
        notifyRoots()
    }

    /**
     * Gives up on saved servers and bookmarks that can't be opened and starts without them. What couldn't be
     * opened is kept aside (under another name in the same files, and the key file as `data.key.unreadable`),
     * not deleted. Slow; call it off the main thread.
     */
    fun startEmptyUnreadable() {
        runCatching {
            // The key first: cut off in between, the lists still say that they can't be opened.
            if (!sealer.startNew()) return@runCatching notSaved()
            servers.startEmpty()
            bookmarks.startEmpty()
        }
        notifyRoots()
    }

    /** Lets Android's file picker see the shares again, or not while FilesCtrl is locked. */
    fun notifyRoots() {
        runCatching { context.contentResolver.notifyChange(DocumentsContract.buildRootsUri(NetDocumentsProvider.AUTHORITY), null) }
    }

    /**
     * Locked: the vault key and every saved password leave memory, and connections close right away, each with
     * the password it holds. File operations that are already running keep only the connections they use, each
     * until its last operation finishes; nothing new can connect until you unlock.
     */
    fun onLocked() {
        servers.lockSecrets()
        // Pictures the viewer copied from servers don't stay on the phone while FilesCtrl is locked.
        Thread { com.vknxworks.filesctrl.viewer.ImageCache.clear() }.start()
        // Decoded pictures and server thumbnails held in memory go too.
        runCatching { SingletonImageLoader.get(context).memoryCache?.clear() }
        vault.close()
        notifyRoots()
        Thread {
            // Unused connections close now; the rest as the operations using them finish.
            while (!AppLockState.unlocked) {
                val busy = Ops.inUse()
                if (AppLockState.unlocked) break
                if (busy.isEmpty()) { vfs.closeAll(); break }
                vfs.closeUnused(busy)
                Thread.sleep(2_000)
            }
        }.start()
    }

    /** Drops decoded pictures held in memory (after a vault locks, so none of its photos stay on screen caches). */
    fun clearImageMemory() {
        runCatching { SingletonImageLoader.get(context).memoryCache?.clear() }
    }

    fun onUnlocked() {
        locks.opened()
        servers.unlockSecrets()
        notifyRoots()
        lookForOldPasswords()
        if (lock.sealAgain) scope.launch { com.vknxworks.filesctrl.ui.lock.sealWhatIsLeft() }
    }

    /** After a reset of the lock: whether something is left that only the old one opens. */
    fun lookForOldPasswords() {
        if (locks.aside.isNotEmpty() || com.vknxworks.filesctrl.ui.lock.OldPasswords.waiting) scope.launch {
            runCatching { com.vknxworks.filesctrl.ui.lock.OldPasswords.refresh() }
        }
    }
}

/**
 * Locks unlocked Cryptomator vaults (wiping their keys) once FilesCtrl has been in the background for the time
 * chosen in Settings. A trip FilesCtrl started itself (opening a vault file in another app) gets at least 5 minutes,
 * like the app lock. Vaults a running copy or move still uses lock as soon as it finishes.
 */
object VaultLocker {
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val task = Runnable { lockAll() }
    private var backgroundAt = 0L
    private var limitMs = 0L
    @Volatile private var foreground = true

    fun onBackground(exemptTrip: Boolean) {
        handler.removeCallbacks(task)
        foreground = false
        backgroundAt = android.os.SystemClock.elapsedRealtime()
        if (App.vfs.unlockedVaults().isEmpty()) { limitMs = -1; return }
        val s = App.settings.vaultLockSeconds.toLong()
        limitMs = (if (exemptTrip) maxOf(s, EXEMPT_TRIP_SECONDS) else s) * 1000L
        if (limitMs == 0L) lockAll() else handler.postDelayed(task, limitMs)
    }

    fun onForeground() {
        handler.removeCallbacks(task)
        foreground = true
        val since = backgroundAt
        backgroundAt = 0L
        // The handler doesn't run while the phone sleeps, so check the real time away too.
        if (since > 0 && limitMs >= 0 && android.os.SystemClock.elapsedRealtime() - since >= limitMs) lockAll()
    }

    /** Locks every vault now, except those a running operation uses, which lock when it finishes. */
    fun lockAll() {
        if (App.vfs.unlockedVaults().isEmpty()) return
        Thread {
            while (true) {
                val left = App.vfs.lockVaults(Ops.inUse())
                App.clearImageMemory()
                if (left == 0 || foreground) break
                Thread.sleep(2_000)
            }
        }.start()
    }

    private const val EXEMPT_TRIP_SECONDS = 300L
}

class FilesApplication : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        App.init(this)
        com.vknxworks.filesctrl.ui.lock.finishReset()
        // The lock follows the whole app (the file browser and the text editor), not one screen.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var started = 0
            override fun onActivityStarted(activity: Activity) {
                if (started++ == 0) AppLockState.onForeground()
            }
            override fun onActivityStopped(activity: Activity) {
                started = (started - 1).coerceAtLeast(0)
                if (started == 0 && !activity.isChangingConfigurations) AppLockState.onBackground()
            }
            // The saved servers and bookmarks are read in the background while the app starts. The start doesn't wait
            // for them here: whatever shows them does ([ServerStore.all], [Bookmarks.all]), so nothing is half loaded.
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(VideoFrameDecoder.Factory())
                // Animated GIF and WebP in the picture viewer.
                add(coil3.gif.AnimatedImageDecoder.Factory())
                // Pictures from any file system (servers, archives) for the viewer, cached by FilesCtrl itself.
                add(com.vknxworks.filesctrl.viewer.VfsImageFetcher.Factory())
                add(com.vknxworks.filesctrl.viewer.VfsImageFetcher.keyer)
            }
            .crossfade(true)
            .build()
}
