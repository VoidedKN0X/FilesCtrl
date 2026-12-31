package com.vknxworks.filesctrl.ops

import com.vknxworks.filesctrl.App
import com.vknxworks.filesctrl.R
import com.vknxworks.filesctrl.fs.CrossDeviceException
import com.vknxworks.filesctrl.fs.FileEntry
import com.vknxworks.filesctrl.fs.LocalVfs
import com.vknxworks.filesctrl.fs.Location
import com.vknxworks.filesctrl.fs.OutcomeUnknownException
import com.vknxworks.filesctrl.fs.Paths
import com.vknxworks.filesctrl.fs.Vfs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.Normalizer
import java.util.UUID
import kotlin.coroutines.coroutineContext

/** What a copy or move tells its [OpTask]. */
interface Progress {
    /** Between steps: waits while paused. */
    suspend fun step()
    /** How often it was paused. */
    val pauses: Int get() = 0
    fun now(name: String)
    fun bytes(n: Long)
    fun file()
    fun total(bytes: Long, files: Int)
    fun warn(text: String)
}

/** What one paste already did. A retry gets the same one: it trusts what is in here, never just a name and a size. */
class TransferState {
    /** A file that arrived whole: where, how many bytes, and the date the original had. */
    class Arrived(val target: Location, val size: Long, val modified: Long)

    val arrived = HashMap<Location, Arrived>()
    /** Folders this paste made or was told to merge into. */
    val folders = HashMap<Location, String>()
    /** Every target written, as [oneName]. */
    val written = HashSet<String>()

    fun wrote(target: String) { written += oneName(target) }
    fun wroteBefore(target: String) = oneName(target) in written

    /** What was written under [from] has been renamed to [to]. */
    fun renamed(vfsId: String, from: String, to: String) {
        for ((k, a) in arrived.entries.map { it.key to it.value }) {
            if (a.target.vfsId == vfsId && Paths.isWithin(a.target.path, from))
                arrived[k] = Arrived(Location(vfsId, to + a.target.path.removePrefix(from)), a.size, a.modified)
        }
        wrote(to)
    }

    companion object {
        /**
         * The same for names that some storage takes for one: in upper and lower case, with an accent as one sign or as two, and with
         * points or spaces at their end.
         */
        fun oneName(path: String): String = path.split('/').joinToString("/") { part ->
            Normalizer.normalize(Normalizer.normalize(part, Normalizer.Form.NFC).uppercase().lowercase(), Normalizer.Form.NFC).trimEnd('.', ' ').ifEmpty { part }
        }
    }
}

/**
 * Copies and moves files between file systems. A move only takes away what is known to have arrived: the original was
 * read to its end, what the destination holds is exactly as big, and the original didn't change meanwhile. In doubt the
 * original stays and a warning says so. An existing file is only replaced once the new one is complete next to it.
 * A new file is written under a name of [Parts] first.
 */
class Transfer(private val vfs: (String) -> Vfs, private val p: Progress, private val inside: (Vfs, String, String) -> Unit = { _, _, _ -> }) {

    suspend fun paste(items: List<FileEntry>, dest: Location, move: Boolean, conflict: Conflict, st: TransferState, resume: Boolean) {
        val dst = vfs(dest.vfsId)
        for (src in items) {
            if (src.isDir && src.vfsId == dest.vfsId && Paths.isWithin(dest.path, src.path))
                throw IOException(App.str(if (move) R.string.cant_move_into_itself else R.string.cant_copy_into_itself, src.name))
        }
        for (src in items) {
            if (!src.isDir || src.isLink || src.vfsId == dest.vfsId || !dst.isRemote) continue
            val from = vfs(src.vfsId)
            if (from.isRemote && insideItself(from, src, dst, dest.path))
                throw IOException(App.str(if (move) R.string.cant_move_into_itself else R.string.cant_copy_into_itself, src.name))
        }
        // A retried move: what was already moved isn't at its old place any more.
        val todo = if (resume && move) items.filter { runCatching { vfs(it.vfsId).exists(it.path) }.getOrDefault(true) } else items
        // Count what needs copying (moves within one file system are just renames).
        for (src in todo) {
            step()
            if (move && src.vfsId == dest.vfsId) { p.total(0, 1); continue }
            val (bytes, files) = measure(vfs(src.vfsId), src)
            p.total(bytes, files)
        }
        Parts.sweep(dst, dest.path)
        val same = HashMap<Location, Boolean>()
        for (item in todo) {
            step()
            val from = vfs(item.vfsId)
            if (!Paths.isSafeName(item.name)) { p.warn(App.str(R.string.skipped_unsafe_name, item.name)); p.file(); continue }
            // The list on the screen can be older than the file: a move compares with how it is now.
            val src = if (move) from.stat(item.path).copy(name = item.name) else item
            var sameFolder = src.vfsId == dest.vfsId && src.parentLocation.path == dest.path
            if (sameFolder && move) { p.file(); continue }
            var target = Paths.join(dest.path, src.name)
            // Replacing a folder that contains the item itself would delete the item; never do that.
            if (src.vfsId == dest.vfsId && target != src.path && Paths.isWithin(src.path, target)) {
                p.warn(App.str(R.string.skipped_it_s_inside_the_item_it, src.name))
                p.file()
                continue
            }
            // Retrying a folder: carry on in the one that was made for it.
            replacing = conflict == Conflict.Replace && !sameFolder
            val begun = st.folders[src.location]
            if (begun != null && src.isDir && !src.isLink && dst.exists(begun)) {
                copyTree(from, src, dst, begun, move, st, fresh = false)
                if (move) takeAwayNow(from, src, st)
                continue
            }
            // Retrying a file that already arrived whole.
            val before = st.arrived[src.location]
            if (before != null && stillThere(src, before)) {
                p.bytes(src.size)
                p.file()
                if (move) takeAway(from, src, st)
                continue
            }
            var swap = false
            if (dst.exists(target)) {
                // The same folder can be reached two ways (a server saved twice, a link, other upper and lower case).
                // Then the file "in the way" is the original itself.
                if (conflict != Conflict.Skip && !sameFolder && !from.id.startsWith(ArchivePrefix)) {
                    sameFolder = same.getOrPut(src.parentLocation) {
                        // Without a file to look for, nobody knows: then nothing is replaced. A second name does no harm.
                        probe(dst, dest.path) { from.exists(Paths.join(src.parentLocation.path, it)) }
                            ?: if (conflict == Conflict.Replace) throw IOException(App.str(R.string.place_not_writable)) else false
                    }
                    if (sameFolder && move) { p.warn(App.str(R.string.move_same_place, src.name)); p.file(); continue }
                }
                val existing = dst.stat(target)
                when (if (sameFolder || st.wroteBefore(target)) Conflict.KeepBoth else conflict) {
                    Conflict.Skip -> { p.warn(App.str(R.string.skipped_2, src.name)); p.file(); continue }
                    Conflict.KeepBoth -> target = Paths.join(dest.path, Paths.unique(dest.path, src.name) { dst.exists(it) })
                    // Folders onto folders merge; anything else replaces what's there.
                    Conflict.Replace -> swap = !(existing.isDir && !existing.isLink && src.isDir && !src.isLink)
                }
            }
            if (move && src.vfsId == dest.vfsId && (swap || !dst.exists(target))) {
                p.now(src.name)
                if (renameInto(dst, src, target, swap)) { st.wrote(target); p.file(); continue }
                // Different volume: go on with copy + delete.
                val (bytes, files) = measure(from, src)
                p.total(bytes, files - 1)
            }
            inside(dst, target, dest.path)
            replacing = conflict == Conflict.Replace && !sameFolder
            if (swap) replace(from, src, dst, target, move, st)
            else {
                val merge = dst.exists(target)
                copyTree(from, src, dst, target, move, st, fresh = !merge)
            }
            if (move) takeAwayNow(from, src, st)
        }
    }

    /** The user chose to replace what is there. */
    private var replacing = false

    /** What a warning has already named, so a move doesn't name it again when it stays. */
    private val told = HashSet<Location>()

    private fun skip(e: FileEntry) {
        p.warn(App.str(R.string.skipped_2, e.name))
        told += e.location
        p.file()
    }

    private suspend fun step() {
        coroutineContext.ensureActive()
        p.step()
        if (p.pauses != pauses) { pauses = p.pauses; ownFolders.clear() }
    }

    private var pauses = p.pauses

    /**
     * Folders this run made itself, without a pause or a fault since, and the connection they were made on: nobody else has put
     * anything in them. A retry ("Try again") is another run and knows none of them.
     */
    private val ownFolders = HashMap<Location, Int>()

    /** This run has made the folder [path] itself. */
    fun madeFolder(dst: Vfs, path: String) { ownFolders[Location(dst.id, path)] = dst.connection }

    suspend fun measure(v: Vfs, e: FileEntry): Pair<Long, Int> {
        if (!e.isDir || e.isLink) return e.size to 1
        var bytes = 0L
        var files = 1
        for (c in v.list(e.path)) {
            coroutineContext.ensureActive()
            val (b, f) = measure(v, c)
            bytes += b; files += f
        }
        return bytes to files
    }

    /** True when an earlier try of this paste brought [e] over and both sides are still as they were then. */
    private fun stillThere(e: FileEntry, a: TransferState.Arrived): Boolean =
        e.size == a.size && e.modified == a.modified &&
            try { vfs(a.target.vfsId).fileSize(a.target.path) == a.size } catch (_: IOException) { false }

    /**
     * Puts an empty file with a name nobody has in [dir] and lets [look] search for that name elsewhere: where it shows up is
     * the same place. The file is always taken away again. Null when it can't be put there.
     */
    private fun probe(dst: Vfs, dir: String, look: (String) -> Boolean): Boolean? {
        val name = tempName("")
        val path = Paths.join(dir, name)
        try { dst.createFile(path) } catch (e: IOException) {
            // Refused, or made without an answer.
            if (try { !dst.exists(path) } catch (_: IOException) { false }) return null
            clear(dst, path)
            throw e
        }
        try { return look(name) } finally { clear(dst, path) }
    }

    /** A connection that breaks once is made again by the next question; if it stays away, say what may be left there. */
    private fun clear(v: Vfs, path: String) {
        repeat(3) { try { remove(v, path, false); return } catch (_: IOException) {} }
        p.warn(App.str(R.string.incomplete_left, Paths.name(path)))
    }

    /** Whether [dest] is somewhere inside the folder [src], seen through another address of the same server. */
    private fun insideItself(from: Vfs, src: FileEntry, dst: Vfs, dest: String): Boolean {
        val parts = dest.split('/').filter { it.isNotEmpty() }
        // The other address may start higher or lower on the server, so every end of the path can be the part below src.
        val below = (0..parts.size).map { (listOf(src.path.trimEnd('/')) + parts.drop(it)).joinToString("/") }
        return probe(dst, dest) { name -> below.any { from.exists(Paths.join(it, name)) } } == true
    }

    /**
     * A move within one file system. False when that can't be done by renaming (another volume). What is in the way
     * is put aside first and only deleted when the move is done.
     */
    private suspend fun renameInto(v: Vfs, src: FileEntry, target: String, swap: Boolean): Boolean {
        val aside = if (swap) Paths.join(Paths.parent(target), tempName(Paths.name(target))) else null
        if (aside != null) renameOrLook(v, target, aside)
        try {
            renameOrLook(v, src.path, target)
        } catch (e: Exception) {
            if (aside != null) try { renameOrLook(v, aside, target) } catch (_: Exception) {
                throw IOException(App.str(R.string.replace_kept_aside, src.name, Paths.name(aside)), e)
            }
            if (e is CrossDeviceException) return false
            throw e
        }
        if (aside != null) {
            // The move is done. When only the old one can't be deleted, say where it is.
            var gone = false
            try { deleteTree(v, v.stat(aside)); gone = true } catch (_: IOException) {} finally { if (!gone) p.warn(App.str(R.string.kept_in_the_way, src.name, Paths.name(aside))) }
        }
        return true
    }

    /** Renames; when that fails without a clear answer, looks whether it was done after all. */
    private fun renameOrLook(v: Vfs, from: String, to: String, file: Boolean = false, free: Boolean = false) {
        try {
            if (file) v.renameFile(from, to, free) else v.rename(from, to)
        } catch (e: CrossDeviceException) {
            throw e
        } catch (e: IOException) {
            val done = try { !v.exists(from) && v.exists(to) } catch (_: IOException) { false }
            if (!done) throw e
        }
    }

    /** Copies [e] next to [target] under a temporary name, and only then lets it take the place of what is there. */
    private suspend fun replace(from: Vfs, e: FileEntry, dst: Vfs, target: String, move: Boolean, st: TransferState): Boolean {
        val tmp = Paths.join(Paths.parent(target), tempName(e.name))
        val whole = try {
            copyTree(from, e, dst, tmp, move, st, fresh = true, quiet = true)
        } catch (ex: Throwable) {
            cleanUp(dst, tmp, st)
            throw ex
        }
        if (!whole || !dst.exists(tmp)) {
            cleanUp(dst, tmp, st)
            p.warn(App.str(R.string.replace_unchecked, e.name))
            told += e.location
            return false
        }
        swapIn(from, e, dst, tmp, target)
        st.renamed(dst.id, tmp, target)
        dst.setModified(target, e.modified)
        return true
    }

    private suspend fun cleanUp(dst: Vfs, tmp: String, st: TransferState) {
        st.arrived.entries.removeAll { it.value.target.vfsId == dst.id && Paths.isWithin(it.value.target.path, tmp) }
        st.folders.entries.removeAll { Paths.isWithin(it.value, tmp) }
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            try { if (dst.exists(tmp)) deleteTree(dst, dst.stat(tmp)) } catch (_: Exception) {}
        }
    }

    /** Deletes the old [target] and gives [tmp], the complete copy of [e], its name. */
    private suspend fun swapIn(from: Vfs, e: FileEntry, dst: Vfs, tmp: String, target: String) {
        val name = e.name
        try {
            deleteTree(dst, dst.stat(target))
        } catch (ex: Exception) {
            // The new copy only goes away again when the original is certainly still there, whole, and the old one too. The old
            // one can be the original itself, reached another way, and a delete that failed can have been carried out.
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                val spare = try {
                    dst.exists(target) && measure(from, from.stat(e.path)) == measure(dst, dst.stat(tmp))
                } catch (_: IOException) { false }
                if (!spare) throw IOException(App.str(R.string.sync_kept_temporary, name, Paths.name(tmp)), ex)
                try { deleteTree(dst, dst.stat(tmp)) } catch (_: Exception) {}
            }
            throw ex
        }
        try {
            // Where nothing can be renamed, its content goes over instead.
            try { renameOrLook(dst, tmp, target) } catch (ex: IOException) {
                if (!straight || dst.stat(tmp).isDir) throw ex
                copyOver(dst, tmp, target, coroutineContext[Job])
                clear(dst, tmp)
            }
        } catch (ex: Exception) {
            // The old file is gone, so the new copy stays, under its temporary name.
            throw IOException(App.str(R.string.sync_kept_temporary, name, Paths.name(tmp)), ex)
        }
    }

    /** Copies [e] to [target]; true when every file in it is known to have arrived. [fresh]: nothing is there yet. */
    private suspend fun copyTree(from: Vfs, e: FileEntry, dst: Vfs, target: String, move: Boolean, st: TransferState, fresh: Boolean, quiet: Boolean = false): Boolean {
        step()
        if (e.isLink && e.isDir) {
            // Following folder links could loop or copy a whole other tree; leave them out.
            p.warn(App.str(R.string.skipped_folder_link, e.name))
            told += e.location
            p.file()
            return true
        }
        if (!e.isDir || e.isLink) return copyFile(from, e, dst, target, move, st, fresh, quiet)
        var new = fresh
        if (!fresh && dst.exists(target)) {
            if (dst.stat(target).let { !it.isDir || it.isLink }) { skip(e); return true }
            Parts.sweep(dst, target)
        } else {
            new = true
            makeFolder(dst, target)
        }
        st.folders[e.location] = target
        st.wrote(target)
        p.file()
        var whole = true
        for (c in from.list(e.path)) {
            // Names come from the source (maybe a remote server): never let one climb out of the target folder.
            if (!Paths.isSafeName(c.name)) { p.warn(App.str(R.string.skipped_unsafe_name, c.name)); continue }
            val childTarget = Paths.join(target, c.name)
            inside(dst, childTarget, target)
            // Two names that only differ in upper and lower case, on storage that takes them for one.
            val mine = if (c.isDir) st.folders[c.location] == childTarget else st.arrived[c.location]?.target?.path == childTarget
            if (st.wroteBefore(childTarget) && !mine && dst.exists(childTarget)) { skip(c); continue }
            if (!copyTree(from, c, dst, childTarget, move, st, new, quiet)) whole = false
        }
        dst.setModified(target, e.modified)
        return whole
    }

    /** Makes a folder. When the answer got lost, a folder that is there now is the one that was asked for. */
    private fun makeFolder(dst: Vfs, path: String) {
        try { dst.mkdir(path); madeFolder(dst, path) } catch (e: IOException) {
            val made = try { dst.stat(path).isDir } catch (_: IOException) { false }
            if (!made) throw e
        }
    }

    private suspend fun copyFile(from: Vfs, e: FileEntry, dst: Vfs, target: String, move: Boolean, st: TransferState, fresh: Boolean, quiet: Boolean): Boolean {
        // (Under another name in the same folder when its own was taken.)
        st.arrived[e.location]?.let {
            if (it.target.vfsId == dst.id && Paths.parent(it.target.path) == Paths.parent(target) && stillThere(e, it)) { p.bytes(e.size); p.file(); return true }
        }
        if (!fresh && dst.exists(target)) {
            if (dst.stat(target).isDir) { skip(e); return true }
            // Without "Replace" it is somebody else's: the new one gets another name in the end.
            if (replacing) return replace(from, e, dst, target, move, st)
        }
        p.now(e.name)
        var read = 0L
        var whole = false
        // What had to be replaced after all, because it came while this was being copied.
        var late = false
        suspend fun once(): String {
            val part = begin(dst, target, unused = !st.wroteBefore(target))
            try {
                read = 0
                read = stream({ from.openRead(e.path) }, part, quiet, e.size)
                whole = try { check(from, e, read, dst, part.path) } catch (ex: IOException) {
                    leaveNothing(dst, part.path, ex)
                    throw ex
                }
                if (part.straight || !replacing || !whole || quiet || st.wroteBefore(target)) return finish(part, coroutineContext[Job])
                val there = try { if (named(part, target, coroutineContext[Job])) return target else dst.stat(target) } catch (ex: Throwable) {
                    leaveNothing(dst, part.path, ex)
                    throw ex
                }
                if (there.isDir || there.isLink) return finish(part, coroutineContext[Job])
                // A name that is never cleared away: what can't be put in place is kept there.
                val tmp = Paths.join(Paths.parent(target), tempName(e.name))
                try { renameOrLook(dst, part.path, tmp) } catch (ex: Throwable) {
                    leaveNothing(dst, part.path, ex)
                    throw ex
                }
                swapIn(from, e, dst, tmp, target)
                late = true
                return target
            } finally { part.release() }
        }
        val at = try {
            val before = straight
            try { once() } catch (ex: FileNotFoundException) { throw ex } catch (ex: IOException) {
                ownFolders.clear()
                // Nothing can be renamed there, and the part file can't be read back either: once more, straight to its name.
                if (before || !straight) throw ex
                p.bytes(-read)
                once()
            }
        } catch (ex: FileNotFoundException) {
            if (!e.isLink) throw ex
            p.warn(App.str(R.string.skipped_broken_link, e.name))
            told += e.location
            p.file()
            return true
        }
        dst.setModified(at, e.modified)
        st.wrote(at)
        // (After a late replacement a move leaves the original where it is: nobody asked whether it was the file replaced.)
        if (whole) { if (!late) st.arrived[e.location] = TransferState.Arrived(Location(dst.id, at), read, e.modified) }
        else if (!quiet) {
            p.warn(App.str(if (move) R.string.move_unchecked else R.string.copy_unchecked, e.name))
            told += e.location
        }
        p.file()
        return whole
    }

    // ---------- New files ----------

    /** Nothing can be renamed at the destination: the rest of this job is written straight under its own names, as it always was before. */
    private var straight = false

    /** Where to write what will be [target]. Give it back with [Part.release]. [unused]: this job has written nothing under that name. */
    fun begin(dst: Vfs, target: String, unused: Boolean = false): Part {
        if (!straight) return Part(dst, Paths.join(Paths.parent(target), Parts.take()), target, unused)
        return straightTarget(dst, target).let { Part(dst, it, it) }
    }

    private val unpacked = HashSet<String>()

    /** The same for a file out of an archive, where a name can be twice, also in other letters that the storage takes for the same. */
    fun beginUnpacked(dst: Vfs, target: String): Part = begin(dst, target, unused = unpacked.add(TransferState.oneName(target)))

    /** [target], or the next free name when it is taken. */
    private fun straightTarget(dst: Vfs, target: String): String =
        if (!dst.exists(target)) target else free(dst, target).also { tellTaken(target, it) }

    /** A part file was made at the destination, so such names are allowed there. */
    private var allowed = false

    /** Opens [part] for writing. Some servers refuse names that begin with a dot: there it goes straight to its own name, and so does the rest of this job. */
    fun open(part: Part): OutputStream {
        openPart(part)?.let { return it }
        part.straightTo(straightTarget(part.dst, part.target))
        straight = true
        try { return part.dst.openWrite(part.path) } catch (e: IOException) { straight = false; throw e }
    }

    /**
     * Null when the place answers and refuses the name of a part file, twice, with nothing made. A connection that breaks, or a full
     * disk, says something else: that is thrown.
     */
    private fun openPart(part: Part): OutputStream? {
        val dst = part.dst
        var why: IOException? = null
        repeat(2) {
            try {
                if (!part.straight && dst.refusesLate && !allowed) dst.createFile(part.path)
                return dst.openWrite(part.path).also { allowed = true }
            } catch (e: IOException) {
                if (part.straight || allowed || e is OutcomeUnknownException) throw realName(part, e)
                why = why ?: e
                val made = try { dst.exists(part.path) } catch (_: IOException) { throw realName(part, e) }
                if (made) { leaveNothing(dst, part.path, e); throw realName(part, e) }
            }
        }
        if (dst.space(Paths.parent(part.path))?.free == 0L) throw realName(part, why!!)
        return null
    }

    private fun free(dst: Vfs, target: String): String =
        Paths.parent(target).let { dir -> Paths.join(dir, Paths.unique(dir, Paths.name(target)) { dst.exists(it) }) }

    private fun tellTaken(target: String, now: String) = p.warn(App.str(R.string.rename_kept_temporary, Paths.name(target), Paths.name(now)))

    /**
     * [part] is whole: gives it its name, or the next free one when that was taken meanwhile. Returns where it is now. When it
     * can't be done, nothing is left. (Between the last look and the rename somebody else could still put a file there; WebDAV
     * and Windows shares refuse the rename then, Android has no such call for the phone's own storage.)
     */
    fun finish(part: Part, job: Job?): String {
        if (part.straight) return part.path
        try {
            if (named(part, part.target, job)) return part.target
            repeat(50) {
                val to = free(part.dst, part.target)
                if (named(part, to, job)) { tellTaken(part.target, to); return to }
            }
            throw IOException(App.str(R.string.already_exists, Paths.name(part.target)))
        } catch (e: Throwable) {
            leaveNothing(part.dst, part.path, e)
            throw e
        }
    }

    /** Gives [part] the name [to]. False when that is taken. */
    private fun named(part: Part, to: String, job: Job?): Boolean {
        val dst = part.dst
        // Twice: a connection that broke doesn't mean that nothing can be renamed there.
        repeat(2) {
            // In a folder made a moment ago, under a name that wasn't used, there is nothing to look for.
            val free = part.unused && to == part.target && ownFolders[Location(dst.id, Paths.parent(to))] == dst.connection
            try { renameOrLook(dst, part.path, to, file = true, free); return true } catch (_: IOException) {
                ownFolders.clear()
                if (dst.exists(to)) return !dst.exists(part.path)
            }
        }
        straight = true
        // (Not found: some servers take uploads and don't show them. That is no missing original.)
        try { copyOver(dst, part.path, to, job) } catch (e: FileNotFoundException) { throw IOException(e.message, e) }
        clear(dst, part.path)
        return true
    }

    /** Copies one file within [dst] where it can't be renamed. */
    private fun copyOver(dst: Vfs, from: String, to: String, job: Job?) {
        var created = false
        try {
            val size = dst.fileSize(from)
            var n = 0L
            dst.openRead(from).use { i ->
                dst.openWrite(to).also { created = true }.use { o ->
                    val buf = ByteArray(1024 * 1024)
                    while (true) {
                        job?.ensureActive()
                        val r = i.read(buf)
                        if (r < 0) break
                        o.write(buf, 0, r)
                        n += r
                    }
                }
            }
            if (size != null && n < size) throw IOException(App.str(R.string.copy_incomplete, Paths.name(to), n, size))
            notShort(Paths.name(to), n, dst, to)
        } catch (e: Throwable) {
            if (created) leaveNothing(dst, to, e)
            throw e
        }
    }

    /** Writes what [open] gives as a new file: [target], or a free name like it. Not from a file system: nothing to compare with but its length. */
    suspend fun save(name: String, open: () -> InputStream, dst: Vfs, target: String): String {
        val part = begin(dst, target)
        try {
            checkStored(name, stream(open, part), dst, part.path)
            return finish(part, coroutineContext[Job])
        } finally { part.release() }
    }

    /**
     * Whether [read] bytes are all of [e], and all of them are at [target]. Throws when something is missing, gives false
     * when that can't be told.
     */
    private fun check(from: Vfs, e: FileEntry, read: Long, dst: Vfs, target: String): Boolean {
        val onPhone = from.id == LocalVfs.ID || from.id.startsWith(ArchivePrefix)
        val source = if (e.size == read) read else try { from.fileSize(e.path) } catch (_: IOException) { null }
        // Special files on the phone (/proc, /sys) have a size that means nothing; reading them ends where they end.
        if (source != null && read < source && !onPhone) throw IOException(App.str(R.string.read_ended_early, e.name))
        val stored = storedSize(dst, target)
        if (stored != null && stored < read) throw IOException(App.str(R.string.copy_incomplete, e.name, stored, read))
        return stored == read && (source == read || onPhone)
    }

    /** What [target] takes up now, 0 when it isn't there, null when that can't be told. */
    private fun storedSize(dst: Vfs, target: String): Long? =
        try { dst.fileSize(target) } catch (_: FileNotFoundException) { 0L } catch (_: IOException) { null }

    /** For files that don't come from a file system: throws when not everything [read] is there, warns when unsure. */
    private fun checkStored(name: String, read: Long, dst: Vfs, path: String) {
        if (notShort(name, read, dst, path) != read) p.warn(App.str(R.string.copy_unchecked, name))
    }

    /** Throws, and leaves nothing, when less than [read] bytes are at [path]. Returns how many there are, null when that can't be told. */
    fun notShort(name: String, read: Long, dst: Vfs, path: String): Long? {
        val stored = storedSize(dst, path)
        if (stored != null && stored < read) {
            val e = IOException(App.str(R.string.copy_incomplete, name, stored, read))
            leaveNothing(dst, path, e)
            throw e
        }
        return stored
    }

    /**
     * Streams [open] into [part] with progress and returns how much it read. A half-written file is removed.
     * [quiet]: it is to replace another one. [size]: what the original has, 0 when not known.
     */
    private suspend fun stream(open: () -> InputStream, part: Part, quiet: Boolean = false, size: Long = 0): Long {
        val buf = ByteArray(1024 * 1024)
        var total = 0L
        var created = false
        try {
            open().use { input ->
                open(part).also { created = true }.use { out ->
                    var lastUi = 0L
                    var pending = 0L
                    while (true) {
                        step()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        total += n
                        pending += n
                        val now = System.nanoTime()
                        if (now - lastUi > 150_000_000) { p.bytes(pending); pending = 0; lastUi = now }
                    }
                    p.bytes(pending)
                }
            }
        } catch (e: Throwable) {
            // Don't leave half-copied files behind on failure or cancel (only ones this copy created).
            if (created && e is OutcomeUnknownException) throw afterNoAnswer(part, maxOf(total, size), quiet, e, coroutineContext[Job])
            if (created) leaveNothing(part.dst, part.path, e)
            throw realName(part, e)
        }
        return total
    }

    /** A message about [part] names the file it was to become. */
    private fun realName(part: Part, e: Throwable): Throwable {
        val tmp = Paths.name(part.path)
        val m = e.message
        return if (part.straight || e !is IOException || e is OutcomeUnknownException || m == null || tmp !in m) e
        else m.replace(tmp, Paths.name(part.target)).let { if (e is FileNotFoundException) FileNotFoundException(it).apply { initCause(e) } else IOException(it, e) }
    }

    /**
     * An upload went out and no answer came; the whole file has [all] bytes. Looks once what is there now, so that what is said fits what
     * someone finds there: whole by its size, it gets its name and stays; nothing, nothing is done; less, it goes; no answer to that
     * either, nothing is touched.
     */
    private fun afterNoAnswer(part: Part, all: Long, quiet: Boolean, why: OutcomeUnknownException, job: Job?): IOException {
        val dst = part.dst
        val name = Paths.name(part.target)
        val left = App.str(R.string.incomplete_left, Paths.name(part.path))
        if (quiet) {
            try { remove(dst, part.path, false) } catch (_: Exception) { p.warn(left) }
            return IOException(App.str(R.string.unanswered_old_stays), why)
        }
        val size = try { dst.fileSize(part.path) } catch (_: FileNotFoundException) { -1L } catch (_: IOException) { null }
        if (size == null) { p.warn(left); return why }
        if (size < 0) return IOException(App.str(R.string.unanswered_nothing, name), why)
        if (size == all) return try {
            IOException(App.str(R.string.unanswered_left, Paths.name(finish(part, job))), why)
        } catch (_: IOException) { IOException(App.str(R.string.unanswered_removed, name), why) }
        try { remove(dst, part.path, false) } catch (_: Exception) { p.warn(left); return why }
        return IOException(App.str(R.string.unanswered_removed, name), why)
    }

    /** Removes the half-written [target]. When even that can't be done, a warning says it may still be there. */
    private fun leaveNothing(dst: Vfs, target: String, why: Throwable) {
        try { remove(dst, target, false) } catch (_: Exception) {
            if (why !is CancellationException) p.warn(App.str(R.string.incomplete_left, Paths.name(target)))
        }
    }

    /** For a file written elsewhere (an archive): whatever went wrong, it goes. */
    fun giveUp(part: Part, why: Throwable) = leaveNothing(part.dst, part.path, why)

    private suspend fun takeAwayNow(from: Vfs, src: FileEntry, st: TransferState) {
        val now = try { from.stat(src.path) } catch (_: FileNotFoundException) { return }
        takeAway(from, now.copy(name = src.name), st)
    }

    /**
     * After a move: deletes what arrived whole and hasn't changed since. Everything else stays (skipped links, names
     * that can't be used, files that couldn't be checked or came in the meantime), with the folders it's in.
     */
    private suspend fun takeAway(from: Vfs, e: FileEntry, st: TransferState): Boolean {
        step()
        if (e.isDir && !e.isLink) {
            var all = true
            for (c in from.list(e.path)) if (!takeAway(from, c, st)) all = false
            if (all && from.list(e.path).isNotEmpty()) { all = false; p.warn(App.str(R.string.move_stayed, e.name)) }
            if (all) remove(from, e.path, true)
            return all
        }
        val a = st.arrived[e.location]
        if (a == null || !stillThere(e, a)) {
            if (told.add(e.location)) p.warn(App.str(R.string.move_stayed, e.name))
            return false
        }
        remove(from, e.path, false)
        return true
    }

    /** Deletes [items]. With [resume] (a retry) those that are certainly gone are left out; no answer is not "gone". */
    suspend fun deleteAll(items: List<FileEntry>, resume: Boolean, name: (String) -> Unit) {
        for (e in items) {
            step()
            val v = vfs(e.vfsId)
            if (!resume || v.exists(e.path)) deleteTree(v, e, name)
            p.file()
        }
    }

    suspend fun deleteTree(v: Vfs, e: FileEntry, name: ((String) -> Unit)? = null) {
        if (name != null) step() else coroutineContext.ensureActive()
        name?.invoke(e.name)
        if (e.isDir && !e.isLink) {
            for (c in v.list(e.path)) deleteTree(v, c, name)
        }
        remove(v, e.path, e.isDir && !e.isLink)
    }

    /** Deletes one thing. When that fails but it's gone (the answer got lost, or it was already away), that's fine. */
    private fun remove(v: Vfs, path: String, isDir: Boolean) {
        try { v.delete(path, isDir) } catch (e: IOException) {
            val there = try { v.exists(path) } catch (_: IOException) { true }
            if (there) throw e
        }
    }

    // ---------- A changed text ----------

    /**
     * Puts [bytes] in the place of the file [path]. The old one stays as it is until the new one is complete next to it. Written straight
     * over it, as it always was, only where that can't be: a link, a file whose rights or owner the new one wouldn't have, or a place that
     * refuses the new name or renaming.
     */
    suspend fun saveOver(v: Vfs, path: String, bytes: ByteArray) {
        val old = try { v.stat(path) } catch (_: FileNotFoundException) { null }
        if (old == null || old.isLink || old.isDir) return overwrite(v, path, bytes)
        Parts.sweep(v, Paths.parent(path))
        val part = begin(v, path)
        try {
            val out = openPart(part) ?: return overwrite(v, path, bytes)
            try {
                try { out.use { it.write(bytes) } } catch (e: OutcomeUnknownException) { if (!holds(v, part.path, bytes)) throw e }
                if (notShort(Paths.name(path), bytes.size.toLong(), v, part.path) == null && !holds(v, part.path, bytes)) throw IOException(App.str(R.string.copy_unchecked, Paths.name(path)))
                if (v.canChmod && old.mode != 0) try { v.chmod(part.path, old.mode and 0xFFF) } catch (_: IOException) {}
            } catch (e: Throwable) {
                leaveNothing(v, part.path, e)
                throw realName(part, e)
            }
            val now = v.stat(part.path)
            if (now.mode != old.mode || now.uid != old.uid || now.gid != old.gid) {
                clear(v, part.path)
                return overwrite(v, path, bytes)
            }
            if (v.replace(part.path, path)) return
            // A name that is never cleared away, also when this is cut off between the two renames.
            val tmp = Paths.join(Paths.parent(path), tempName(Paths.name(path)))
            try { renameOrLook(v, part.path, tmp) } catch (e: IOException) {
                clear(v, part.path)
                if (!v.exists(path)) throw e
                return overwrite(v, path, bytes)
            }
            val done = try { renameInto(v, v.stat(tmp), path, swap = true) } catch (e: IOException) {
                // Put back: then it is as if nothing had happened. Else both are named.
                if (!(try { v.exists(path) } catch (_: IOException) { false })) throw IOException(App.str(R.string.sync_kept_temporary, Paths.name(path), Paths.name(tmp)) + "\n" + e.message, e)
                false
            }
            if (!done) {
                try { overwrite(v, path, bytes) } catch (e: IOException) {
                    throw IOException(e.message + "\n" + App.str(R.string.sync_kept_temporary, Paths.name(path), Paths.name(tmp)), e)
                }
                clear(v, tmp)
            }
        } finally { part.release() }
    }

    private fun holds(v: Vfs, path: String, bytes: ByteArray): Boolean = try { v.openRead(path).use { it.readBytes() }.contentEquals(bytes) } catch (_: IOException) { false }

    private fun overwrite(v: Vfs, path: String, bytes: ByteArray) {
        try {
            v.openWrite(path).use { it.write(bytes) }
            val stored = try { v.fileSize(path) } catch (_: IOException) { null }
            if (stored != null && stored < bytes.size) throw IOException(App.str(R.string.copy_incomplete, Paths.name(path), stored, bytes.size.toLong()))
        } catch (e: IOException) {
            // The old text on the server may already be overwritten in part. What's on the screen is all there is.
            throw if (v.isRemote) IOException(App.str(R.string.save_incomplete, e.message ?: App.str(R.string.save_failed)), e) else e
        }
    }

    // ---------- One-way sync ----------

    /** Brings [e] to [target]. An existing file there is only replaced by a complete new one; false when unsure. */
    suspend fun syncFile(from: Vfs, e: FileEntry, dst: Vfs, target: String): Boolean {
        replacing = true
        return copyFile(from, e, dst, target, move = false, TransferState(), fresh = false, quiet = false)
    }

    /** Puts [target] aside under a temporary name, and returns that. */
    fun putAside(dst: Vfs, target: String): String {
        val aside = Paths.join(Paths.parent(target), tempName(Paths.name(target)))
        renameOrLook(dst, target, aside)
        return aside
    }

    companion object {
        private const val ArchivePrefix = com.vknxworks.filesctrl.fs.ArchiveVfs.PREFIX

        /** A name nothing has yet. It says where it came from, in case it's ever left behind. Not ".part": Nextcloud refuses that. */
        fun tempName(name: String): String =
            ".filesctrl-" + UUID.randomUUID().toString().take(8) + (if (name.isEmpty()) "" else "-" + name.take(40).trimEnd { it.isHighSurrogate() }) + ".tmp"
    }
}
