package com.vknxworks.filesctrl.fs

import android.webkit.MimeTypeMap
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream
import com.vknxworks.filesctrl.App
import com.vknxworks.filesctrl.R

/** A place in one of the file systems. */
data class Location(val vfsId: String, val path: String) {
    val key: String get() = "$vfsId|$path"

    companion object {
        fun fromKey(key: String): Location? {
            val i = key.indexOf('|')
            if (i <= 0) return null
            // Saved by older versions, when only NFS existed.
            val vfs = key.substring(0, i).let { if (it.startsWith("nfs:")) "net:" + it.removePrefix("nfs:") else it }
            return Location(vfs, key.substring(i + 1))
        }
    }
}

data class FileEntry(
    val vfsId: String,
    val path: String,
    val name: String,
    val isDir: Boolean,
    val size: Long,
    /** Milliseconds since the epoch. */
    val modified: Long,
    /** Unix mode bits (type + permissions), or 0 if unknown. */
    val mode: Int = 0,
    val uid: Int = -1,
    val gid: Int = -1,
    val isLink: Boolean = false,
) {
    val hidden: Boolean get() = name.startsWith(".")
    val ext: String get() = if (isDir) "" else name.substringAfterLast('.', "").lowercase()
    val mime: String get() = Mime.of(this)
    val location: Location get() = Location(vfsId, path)
    val parentLocation: Location get() = Location(vfsId, Paths.parent(path))
    val perms: Int get() = mode and 0x1FF
}

data class Space(val total: Long, val free: Long)

/**
 * A file system FilesCtrl can browse. Calls block, so run them off the main thread. Failures are IOExceptions
 * with a message fit to show; a missing path is a FileNotFoundException.
 */
interface Vfs {
    val id: String
    /** Name shown for the file system. */
    val title: String
    val isRemote: Boolean
    val canChmod: Boolean

    /** The topmost path of the volume/share that contains [path], and the label for it in the breadcrumbs. */
    fun rootOf(path: String): Pair<String, String>

    fun list(dir: String): List<FileEntry>
    fun stat(path: String): FileEntry
    fun openRead(path: String): InputStream
    /** Creates or truncates. */
    fun openWrite(path: String): OutputStream
    fun mkdir(path: String)
    fun createFile(path: String)
    /** Deletes one file or one empty folder. */
    fun delete(path: String, isDir: Boolean)
    /** Renames/moves within this file system. */
    fun rename(from: String, to: String)
    /**
     * The same for what is known to be a file: some have to ask that first. [free]: the folder was made just now and nothing with
     * the new name was put in it, so nobody has to look for it once more. That is one answer to wait for less, for every file.
     * Only SFTP makes use of it. FTP servers often write over a file on a rename without a word, so there it is always asked.
     */
    fun renameFile(from: String, to: String, free: Boolean = false) = rename(from, to)
    /** Goes up with every new connection: what was known about the folders there may have changed in between. */
    val connection: Int get() = 0
    /** Puts the file [from] in the place of the file [to], in one step. False where that can't be done; then nothing was changed. */
    fun replace(from: String, to: String): Boolean = false
    /** An upload that is refused is only told at its end, when all of it was sent. */
    val refusesLate: Boolean get() = false
    fun setModified(path: String, time: Long) {}
    fun chmod(path: String, mode: Int) { throw UnsupportedOperationException(App.str(R.string.not_supported_here)) }
    fun space(path: String): Space?

    /** The size of a file as it is stored now, or null when this file system can't say. */
    fun fileSize(path: String): Long? = stat(path).let { if (it.isDir) null else it.size }

    /** Only "not found" is a no. When the question itself fails, that's thrown: it doesn't mean nothing is there. */
    fun exists(path: String): Boolean = try { stat(path); true } catch (_: FileNotFoundException) { false }
}

object Paths {
    fun join(dir: String, name: String) = if (dir.endsWith("/")) dir + name else "$dir/$name"
    fun parent(path: String): String {
        val t = path.trimEnd('/')
        val i = t.lastIndexOf('/')
        return if (i <= 0) "/" else t.substring(0, i)
    }
    fun name(path: String): String = path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }

    /**
     * True if [child] is [dir] itself or somewhere below it. Compares whole path segments after normalising, and
     * says no for any path with "." or ".." segments (which could climb out of [dir]).
     */
    fun isWithin(child: String, dir: String): Boolean {
        val c = normalize(child) ?: return false
        val d = normalize(dir) ?: return false
        if (d == "/") return true
        return c == d || c.startsWith("$d/")
    }

    /**
     * An absolute path with repeated and trailing slashes removed ("/a//b/" -> "/a/b"), or null if it has a "."
     * or ".." segment or a NUL character. Used wherever a path comes from outside the app.
     */
    fun normalize(path: String): String? {
        if (path.contains('\u0000')) return null
        val parts = path.split('/').filter { it.isNotEmpty() }
        if (parts.any { it == "." || it == ".." }) return null
        return "/" + parts.joinToString("/")
    }

    /**
     * True if a name read from a server or archive is safe to use as one path segment: not empty, not "." or
     * "..", and without "/" or NUL. (Unlike [validName] it allows long names, which some servers have.)
     */
    fun isSafeName(name: String): Boolean =
        name.isNotEmpty() && name != "." && name != ".." && !name.contains('/') && !name.contains('\u0000')

    fun validName(name: String): String? = when {
        name.isBlank() -> App.str(R.string.enter_a_name)
        name == "." || name == ".." -> App.str(R.string.that_name_isn_t_allowed)
        name.contains('/') -> App.str(R.string.names_can_t_contain)
        name.contains('\u0000') -> App.str(R.string.invalid_character)
        name.toByteArray().size > 255 -> App.str(R.string.name_is_too_long)
        else -> null
    }

    /** "name.ext" -> "name (1).ext", "name (2).ext", ... until [exists] says no. */
    fun unique(dir: String, name: String, exists: (String) -> Boolean): String {
        if (!exists(join(dir, name))) return name
        val dot = name.lastIndexOf('.')
        val (base, ext) = if (dot > 0) name.substring(0, dot) to name.substring(dot) else name to ""
        var i = 1
        while (true) {
            val n = "$base ($i)$ext"
            if (!exists(join(dir, n))) return n
            i++
        }
    }
}

object Mime {
    private val extra = mapOf(
        "kt" to "text/x-kotlin", "kts" to "text/x-kotlin", "md" to "text/markdown", "log" to "text/plain",
        "conf" to "text/plain", "cfg" to "text/plain", "ini" to "text/plain", "yaml" to "text/yaml", "yml" to "text/yaml",
        "toml" to "text/plain", "sh" to "text/x-shellscript", "py" to "text/x-python", "rs" to "text/plain",
        "go" to "text/plain", "ts" to "text/plain", "properties" to "text/plain", "gradle" to "text/plain",
        "env" to "text/plain", "nfo" to "text/plain", "srt" to "application/x-subrip", "mkv" to "video/x-matroska",
        "flac" to "audio/flac", "opus" to "audio/ogg", "heic" to "image/heic", "avif" to "image/avif",
        "7z" to "application/x-7z-compressed", "rar" to "application/vnd.rar", "tgz" to "application/gzip",
        "tbz2" to "application/x-bzip2", "txz" to "application/x-xz", "zst" to "application/zstd", "tzst" to "application/zstd",
        "lz4" to "application/x-lz4", "br" to "application/x-brotli", "cpio" to "application/x-cpio", "apk" to "application/vnd.android.package-archive",
    )

    fun of(e: FileEntry): String = if (e.isDir) "inode/directory" else ofName(e.name)

    fun ofName(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return "application/octet-stream"
        return extra[ext] ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    enum class Kind { Folder, Image, Video, Audio, Text, Code, Pdf, Archive, Apk, Document, Sheet, Slides, Other }

    private val codeExt = setOf("kt", "kts", "java", "c", "h", "cpp", "hpp", "py", "js", "ts", "sh", "rs", "go", "json", "xml", "html", "css", "yaml", "yml", "toml", "gradle", "sql")
    private val archiveExt = setOf(
        "zip", "7z", "rar", "tar", "tgz", "tbz", "tbz2", "txz", "tzst", "tlz", "taz", "cpio", "ar", "deb",
        "gz", "gzip", "bz2", "bzip2", "xz", "lzma", "zst", "zstd", "lz4", "br", "sz", "z",
    )
    /** Files that are zips inside but have their own app (installers, e-books, office files): browsable from the menu. */
    private val zipFamily = setOf("apk", "apks", "xapk", "aab", "jar", "aar", "war", "cbz", "epub", "docx", "xlsx", "pptx",
        "odt", "ods", "odp", "xpi", "crx", "kmz", "ipa", "nupkg", "whl", "mrpack", "mcpack", "mcworld")

    /** An archive or compressed file that tapping opens as a folder. */
    fun isArchive(e: FileEntry): Boolean = !e.isDir && (e.ext in archiveExt || e.name.lowercase().let { n ->
        n.endsWith(".tar.gz") || n.endsWith(".tar.bz2") || n.endsWith(".tar.xz") || n.endsWith(".tar.zst") || n.endsWith(".tar.lz4")
    })

    /** Can be browsed like an archive (including zip-based formats that normally open in their own app). */
    fun canBrowseAsArchive(e: FileEntry): Boolean = isArchive(e) || (!e.isDir && e.ext in zipFamily)

    fun kind(e: FileEntry): Kind {
        if (e.isDir) return Kind.Folder
        val m = e.mime
        val x = e.ext
        return when {
            m.startsWith("image/") -> Kind.Image
            m.startsWith("video/") -> Kind.Video
            m.startsWith("audio/") -> Kind.Audio
            x == "pdf" -> Kind.Pdf
            x == "apk" -> Kind.Apk
            x in archiveExt -> Kind.Archive
            x in codeExt -> Kind.Code
            m.startsWith("text/") -> Kind.Text
            x in setOf("doc", "docx", "odt", "rtf") -> Kind.Document
            x in setOf("xls", "xlsx", "ods", "csv") -> Kind.Sheet
            x in setOf("ppt", "pptx", "odp") -> Kind.Slides
            else -> Kind.Other
        }
    }

    private val textExt = setOf(
        "txt", "text", "md", "markdown", "rst", "log", "csv", "tsv", "conf", "cfg", "config", "ini", "env", "properties",
        "prop", "toml", "yaml", "yml", "json", "jsonc", "json5", "ndjson", "xml", "plist", "html", "htm", "css", "scss",
        "less", "js", "mjs", "cjs", "ts", "tsx", "jsx", "vue", "svelte", "kt", "kts", "java", "gradle", "groovy", "scala",
        "c", "h", "cc", "cpp", "cxx", "hpp", "cs", "go", "rs", "swift", "dart", "py", "pyw", "rb", "php", "pl", "pm", "lua",
        "r", "sql", "sh", "bash", "zsh", "fish", "ksh", "ps1", "psm1", "bat", "cmd", "service", "timer", "socket", "mount",
        "rules", "desktop", "srt", "vtt", "ass", "ssa", "sub", "nfo", "cue", "m3u", "m3u8", "pls", "tex", "bib", "diff",
        "patch", "gitignore", "gitattributes", "editorconfig", "dockerignore", "lock", "pem", "crt", "key", "pub", "asc",
        "gpx", "kml", "svg", "ics", "vcf", "reg", "inf", "nix", "tf", "hcl", "proto", "graphql", "cmake", "mk", "gemspec",
    )
    private val textNames = setOf(
        "dockerfile", "makefile", "readme", "license", "changelog", "authors", "hosts", "fstab", "crontab", "exports",
        "passwd", "group", "shadow", "procfile", "gemfile", "rakefile", "vagrantfile", "jenkinsfile", "caddyfile",
    )

    /** Text files that usually have a better app (viewer, browser, calendar); tapping them opens that app. */
    private val viewerFirst = setOf("svg", "html", "htm", "csv", "tsv", "ics", "vcf", "gpx", "kml", "m3u", "m3u8", "pls", "srt", "vtt", "ass", "ssa", "sub", "cue", "pem", "crt", "asc")

    /** Tapping opens the built-in editor (other text files go to their usual app, with "Edit as text" in the menu). */
    fun opensInEditor(e: FileEntry): Boolean = isTextLike(e) && e.ext !in viewerFirst

    /** Files the built-in editor can open: anything that's usually text, by type, extension or well-known name. */
    fun isTextLike(e: FileEntry): Boolean {
        if (e.isDir) return false
        val k = kind(e)
        if (k == Kind.Text || k == Kind.Code) return true
        val m = e.mime
        if (m.startsWith("text/") || m.endsWith("+xml") || m.endsWith("+json") || m in setOf(
                "application/json", "application/xml", "application/javascript", "application/x-sh", "application/yaml",
                "application/x-yaml", "application/toml", "application/sql", "application/x-subrip",
            )
        ) return true
        val lower = e.name.lowercase()
        // Dotfiles like .bashrc and .env, and extensionless names like Dockerfile.
        return e.ext in textExt || lower in textNames || (lower.startsWith(".") && !lower.substring(1).contains('.'))
    }
}
