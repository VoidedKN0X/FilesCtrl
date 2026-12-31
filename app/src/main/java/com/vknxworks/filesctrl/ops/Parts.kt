package com.vknxworks.filesctrl.ops

import com.vknxworks.filesctrl.fs.Paths
import com.vknxworks.filesctrl.fs.Vfs
import java.io.File
import java.io.IOException
import kotlin.random.Random

/**
 * A new file gets its name only once it is whole. Until then it is called ".filesctrl-part-", eight hex digits of this
 * installation, "-" and eight more, in the same folder. A copy that is cut off (the app ended, the battery empty) so never
 * leaves half a file that looks like the real one, and what it leaves is taken away by the next job in that folder: only
 * this installation's own, as another device may be writing one there. FilesCtrl for Linux does the same.
 */
object Parts {
    private const val START = ".filesctrl-part-"
    private val HEX = Regex("[0-9a-f]{8}")
    /** Names this process is writing under now. Names, not places: one folder can be reached two ways. */
    private val writing = HashSet<String>()
    private var file: File? = null

    /** [dir]: the app's own, and not in a backup, or a second phone would get the same number. */
    fun init(dir: File) { file = File(dir, "part-id") }

    /** Chosen once for this installation. When it can't be read or kept, it is good for this run only. */
    private val mine: String by lazy {
        val f = file
        val kept = try { f?.takeIf { it.exists() }?.readText() } catch (_: IOException) { return@lazy hex() }
        if (kept != null && HEX.matches(kept)) kept
        else hex().also { id ->
            if (f != null) try {
                val tmp = File(f.path + ".tmp")
                tmp.writeText(id)
                tmp.renameTo(f)
            } catch (_: IOException) {}
        }
    }

    private fun hex() = "%08x".format(Random.nextInt())

    /** A new name, for this process alone until [release]. */
    fun take(): String = synchronized(writing) {
        var n: String
        do n = "$START$mine-${hex()}" while (!writing.add(n))
        n
    }

    fun release(name: String) { synchronized(writing) { writing.remove(name) } }

    /** Exactly the names [take] gives. */
    fun isOurs(name: String): Boolean = name.startsWith("$START$mine-") && HEX.matches(name.substring(START.length + 9))

    /** Takes away the part files in [dir] that no copy will finish any more. */
    fun sweep(v: Vfs, dir: String) {
        val left = try { v.list(dir) } catch (_: IOException) { return }
        for (e in left) {
            if (!isOurs(e.name) || e.isDir || e.isLink || synchronized(writing) { e.name in writing }) continue
            try { v.delete(e.path, false) } catch (_: IOException) {}
        }
    }
}

/** A file on its way to [target], written to [path] until it is whole. The two are the same where such a name, or renaming, is refused. */
class Part(val dst: Vfs, path: String, target: String, /** In a folder this job made, under a name it hasn't used. */ val free: Boolean = false) {
    private val name = Paths.name(path)
    var path = path
        private set
    var target = target
        private set
    val straight: Boolean get() = path == target
    fun straightTo(at: String) { path = at; target = at }
    fun release() = Parts.release(name)
}
