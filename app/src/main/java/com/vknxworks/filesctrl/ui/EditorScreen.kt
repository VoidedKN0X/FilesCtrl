package com.vknxworks.filesctrl.ui

import com.vknxworks.filesctrl.data.ChosenFile
import androidx.compose.runtime.saveable.rememberSaveable
import com.vknxworks.filesctrl.ui.theme.pulseBackground
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vknxworks.filesctrl.App
import com.vknxworks.filesctrl.fs.Location
import com.vknxworks.filesctrl.fs.Paths
import com.vknxworks.filesctrl.fs.RemoteVfs
import com.vknxworks.filesctrl.ops.Ops
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import androidx.compose.ui.res.stringResource
import com.vknxworks.filesctrl.R
import com.vknxworks.filesctrl.ui.components.CtrlDropdownMenu
import com.vknxworks.filesctrl.ui.components.CtrlDropdownMenuItem
import androidx.compose.foundation.layout.size
import com.vknxworks.filesctrl.ui.components.CtrlBackBar
import com.vknxworks.filesctrl.ui.theme.CtrlColors
import com.vknxworks.filesctrl.ui.theme.CtrlFonts
import com.vknxworks.filesctrl.ui.components.CtrlAlertDialog

const val MAX_EDIT_BYTES = 4L * 1024 * 1024

/** Something the editor can load and save: a file in FilesCtrl, or a file handed over by another app. */
interface TextSource {
    val name: String
    val subtitle: String
    val readOnly: Boolean
    /** From a vault, or it may be: its text never leaves the app unencrypted by itself. */
    val secret: Boolean
    fun read(): ByteArray
    fun write(bytes: ByteArray)
    /** Called when the editor closes. */
    fun closed() {}
}

class VfsTextSource(private val loc: Location) : TextSource {
    override val name = Paths.name(loc.path)
    override val subtitle: String get() = runCatching { App.vfs.find(loc.vfsId)?.title }.getOrNull() ?: ""
    override val readOnly: Boolean = loc.vfsId.startsWith(com.vknxworks.filesctrl.fs.ArchiveVfs.PREFIX) ||
        App.servers.get(loc.vfsId.removePrefix(RemoteVfs.PREFIX))?.readOnly == true

    override val secret: Boolean = com.vknxworks.filesctrl.fs.CryptoVfs.fromVault(loc.vfsId)

    override fun read(): ByteArray {
        val vfs = App.vfs.get(loc.vfsId)
        val size = vfs.stat(loc.path).size
        if (size > MAX_EDIT_BYTES) throw IOException(App.str(R.string.this_file_is_too_large_to_edit_here))
        val bytes = vfs.openRead(loc.path).use { it.readBytes() }
        // Saving half a file would throw the other half away.
        if (vfs.isRemote && bytes.size < size) throw IOException(App.str(R.string.read_ended_early, name))
        return bytes
    }

    override fun write(bytes: ByteArray) {
        val vfs = App.vfs.get(loc.vfsId)
        try {
            vfs.openWrite(loc.path).use { it.write(bytes) }
            val stored = try { vfs.fileSize(loc.path) } catch (_: IOException) { null }
            if (stored != null && stored < bytes.size) throw IOException(App.str(R.string.copy_incomplete, name, stored, bytes.size.toLong()))
        } catch (e: IOException) {
            // The old text on the server may already be overwritten in part. What's on the screen is all there is.
            throw if (vfs.isRemote) IOException(App.str(R.string.save_incomplete, e.message ?: App.str(R.string.save_failed)), e) else e
        }
    }

    // The browser refreshes the folder when the editor closes.
    override fun closed() = Ops.notifyChanged(Location(loc.vfsId, Paths.parent(loc.path)))
}

/** A file another app asked us to open ("Open with" / "Edit with"). */
class UriTextSource(private val ctx: Context, private val uri: Uri, writable: Boolean, from: String?, override val secret: Boolean) : TextSource {
    override val name: String = displayName() ?: uri.lastPathSegment?.substringAfterLast('/') ?: App.str(R.string.text_file)
    override val subtitle: String = listOfNotNull(from?.let { App.str(R.string.from, it) }, if (writable) null else App.str(R.string.read_only_lower)).joinToString(App.str(R.string.list_separator))
    override val readOnly: Boolean = !writable

    private fun displayName(): String? = try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: Exception) { null }

    override fun read(): ByteArray {
        val input = ctx.contentResolver.openInputStream(uri) ?: throw IOException(App.str(R.string.the_other_app_didn_t_hand_over_the))
        input.use { s ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > MAX_EDIT_BYTES) throw IOException(App.str(R.string.this_file_is_too_large_to_edit_here))
            }
            return out.toByteArray()
        }
    }

    override fun write(bytes: ByteArray) {
        // "wt" truncates; a few providers only know "w".
        val out = try { ctx.contentResolver.openOutputStream(uri, "wt") } catch (_: Exception) { null }
            ?: ctx.contentResolver.openOutputStream(uri, "w")
            ?: throw IOException(App.str(R.string.the_other_app_doesn_t_allow_saving))
        out.use { it.write(bytes) }
    }
}

/** How a file's bytes were decoded, so saving writes them back the same way. */
private data class Encoding(val charset: Charset, val bom: Boolean) {
    val label: String get() = if (charset == Charsets.UTF_8) (if (bom) App.str(R.string.utf_8_bom) else "UTF-8") else charset.displayName()

    fun encode(text: String): ByteArray {
        val body = text.toByteArray(charset)
        return if (bom) byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + body else body
    }

    companion object {
        /** UTF-8 (with or without BOM) when the bytes are valid UTF-8, otherwise Windows-1252 (Latin-1 superset). */
        fun decode(bytes: ByteArray): Pair<String, Encoding> {
            val bom = bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
            val body = if (bom) bytes.copyOfRange(3, bytes.size) else bytes
            return try {
                val dec = Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                dec.decode(ByteBuffer.wrap(body)).toString() to Encoding(Charsets.UTF_8, bom)
            } catch (_: CharacterCodingException) {
                val cs = try { Charset.forName("windows-1252") } catch (_: Exception) { Charsets.ISO_8859_1 }
                String(body, cs) to Encoding(cs, false)
            }
        }
    }
}

/** A changed text up to this length is kept by Android while its file page is open; a longer one doesn't fit there. One from a vault never is. */
private const val MAX_KEPT_CHARS = 100_000

/** A plain text editor for small files from FilesCtrl or from other apps. */
@Composable
fun EditorScreen(source: TextSource, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf<String?>(null) }
    var original by remember { mutableStateOf("") }
    var encoding by remember { mutableStateOf(Encoding(Charsets.UTF_8, false)) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var wrap by remember { mutableStateOf(true) }
    /** In a window, not a toast: those are cut off after two lines and go away by themselves. */
    var saveError by remember { mutableStateOf<String?>(null) }
    var askDiscard by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var afterCopy by remember { mutableStateOf<(() -> Unit)?>(null) }
    // "Save a copy": Android can end FilesCtrl behind its file page. Until that page answers, the changed text is kept.
    var kept by rememberSaveable { mutableStateOf<String?>(null) }
    var keptCharset by rememberSaveable { mutableStateOf(Charsets.UTF_8.name()) }
    var keptBom by rememberSaveable { mutableStateOf(false) }
    /** The changed text couldn't be kept. */
    var notKept by rememberSaveable { mutableStateOf(false) }
    /** The file page was opened since this start. */
    var pageOpened by remember { mutableStateOf(false) }
    /** The changed text from before a new start. */
    val before = remember { kept }

    LaunchedEffect(source) {
        try {
            val bytes = withContext(Dispatchers.IO) { source.read() }
            // NUL bytes near the start mean it isn't text (images, archives, executables).
            if (bytes.take(8000).any { it == 0.toByte() }) {
                error = App.str(R.string.this_looks_like_a_binary_file_not)
            } else {
                val (s, enc) = Encoding.decode(bytes)
                text = before ?: s
                original = s
                encoding = enc
            }
        } catch (e: SecurityException) {
            error = App.str(R.string.the_other_app_didn_t_give_permission)
        } catch (e: Exception) {
            error = e.message ?: App.str(R.string.couldn_t_open_the_file)
        }
    }

    val dirty = text != null && text != original

    /** Saves the text on the screen, or what [made] gives. */
    fun saveTo(write: (ByteArray) -> Unit, then: (() -> Unit)? = null, made: (() -> ByteArray)? = null) {
        val t = text
        if (t == null && made == null) return
        saving = true
        scope.launch {
            val err = withContext(Dispatchers.IO) {
                try { write(made?.invoke() ?: encoding.encode(t!!)); null }
                catch (e: SecurityException) { App.str(R.string.not_allowed_to_save_here_use_save_a) }
                catch (e: Exception) { e.message ?: App.str(R.string.save_failed) }
            }
            saving = false
            if (err != null) saveError = err
            else {
                if (made == null) original = t!! else if (text != null && text == before) original = text!!
                Toast.makeText(ctx, App.str(R.string.saved), Toast.LENGTH_SHORT).show()
                then?.invoke()
            }
        }
    }

    fun save(then: (() -> Unit)? = null) = saveTo({ source.write(it) }, then)

    // "Save a copy": pick a new file anywhere (including FilesCtrl's network locations) and write there.
    val saveCopy = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        val next = afterCopy
        afterCopy = null
        // After a new start the text on the screen is the file's own, or not there yet: what was changed is in [before].
        val made: (() -> ByteArray)? = when {
            pageOpened -> null
            before != null -> Encoding(Charset.forName(keptCharset), keptBom).let { e -> { e.encode(before) } }
            else -> ({
                try {
                    source.read()
                } catch (e: Exception) {
                    if (uri != null) ChosenFile.deleteIfEmpty(ctx.contentResolver, uri)
                    throw e
                }
            })
        }
        val gone = !pageOpened && notKept
        kept = null
        notKept = false
        if (uri == null) return@rememberLauncherForActivityResult
        if (gone) {
            scope.launch {
                withContext(Dispatchers.IO) { ChosenFile.deleteIfEmpty(ctx.contentResolver, uri) }
                saveError = App.str(R.string.copy_text_gone)
            }
            return@rememberLauncherForActivityResult
        }
        saveTo({ bytes ->
            try {
                ChosenFile.write(ctx.contentResolver, uri) { it.write(bytes) }
            } catch (e: IOException) {
                throw if (e.message == "no stream") IOException(App.str(R.string.couldn_t_create_the_copy)) else e
            }
        }, next, made)
    }
    fun askCopy() {
        val t = text
        val changed = t != null && t != original
        notKept = changed && (source.secret || t!!.length > MAX_KEPT_CHARS)
        kept = if (changed && !notKept) t else null
        keptCharset = encoding.charset.name()
        keptBom = encoding.bom
        pageOpened = true
        com.vknxworks.filesctrl.ui.lock.AppLockState.expectReturn()
        saveCopy.launch(source.name)
    }

    BackHandler(enabled = dirty) { askDiscard = true }
    DisposableEffect(source) { onDispose { source.closed() } }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.pulseBackground(),
        topBar = {
            CtrlBackBar(
                title = (if (dirty) "• " else "") + source.name,
                subtitle = listOf(source.subtitle, if (text != null) encoding.label else "").filter { it.isNotBlank() }.joinToString(App.str(R.string.list_separator)),
                onBack = { if (dirty) askDiscard = true else onBack() },
                backDescription = stringResource(R.string.back),
                actions = {
                    IconToggleButton(checked = wrap, onCheckedChange = { wrap = it }) {
                        Icon(Icons.AutoMirrored.Outlined.WrapText, stringResource(R.string.wrap_lines))
                    }
                    if (saving) CircularProgressIndicator(Modifier.padding(12.dp).padding(end = 4.dp).size(20.dp), strokeWidth = 2.dp, color = CtrlColors.AccentText)
                    else if (!source.readOnly) IconButton(onClick = { save() }, enabled = dirty) { Icon(Icons.Outlined.Save, stringResource(R.string.save)) }
                    else IconButton(onClick = { askCopy() }, enabled = text != null) { Icon(Icons.Outlined.SaveAs, stringResource(R.string.save_a_copy)) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more)) }
                        CtrlDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            CtrlDropdownMenuItem(
                                text = { Text(stringResource(R.string.save_a_copy)) },
                                leadingIcon = { Icon(Icons.Outlined.SaveAs, null) },
                                enabled = text != null,
                                onClick = { menu = false; askCopy() },
                            )
                        }
                    }
                },
            )
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().imePadding()) {
            val t = text
            when {
                error != null -> Text(
                    error!!, Modifier.align(Alignment.Center).padding(32.dp),
                    color = CtrlColors.Muted, textAlign = TextAlign.Center,
                )
                t == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = CtrlColors.AccentText)
                else -> {
                    val vScroll = rememberScrollState()
                    val hScroll = rememberScrollState()
                    var mod = Modifier.fillMaxSize().verticalScroll(vScroll)
                    if (!wrap) mod = mod.horizontalScroll(hScroll)
                    BasicTextField(
                        value = t,
                        onValueChange = { text = it },
                        textStyle = TextStyle(
                            fontFamily = CtrlFonts.Mono,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = CtrlColors.Text,
                        ),
                        cursorBrush = SolidColor(CtrlColors.AccentText),
                        modifier = mod.padding(horizontal = 12.dp, vertical = 8.dp).let { if (wrap) it.fillMaxWidth() else it },
                    )
                }
            }
        }
    }

    saveError?.let { why ->
        CtrlAlertDialog(
            onDismissRequest = { saveError = null },
            title = { Text(stringResource(R.string.save_failed)) },
            text = { Text(why) },
            confirmButton = { TextButton(onClick = { saveError = null }) { Text(stringResource(android.R.string.ok)) } },
        )
    }
    if (askDiscard) {
        CtrlAlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { Text(stringResource(R.string.unsaved_changes)) },
            text = {
                Text(
                    if (source.readOnly) stringResource(R.string.can_t_be_changed_in_place_save_your, source.name)
                    else stringResource(R.string.save_your_changes_to, source.name),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askDiscard = false
                    if (source.readOnly) { afterCopy = onBack; askCopy() } else save(onBack)
                }) { Text(if (source.readOnly) stringResource(R.string.save_a_copy) else stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { askDiscard = false; onBack() }) { Text(stringResource(R.string.discard)) }
            },
        )
    }
}
