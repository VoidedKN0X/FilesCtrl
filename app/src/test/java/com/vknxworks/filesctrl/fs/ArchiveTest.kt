package com.vknxworks.filesctrl.fs

import com.vknxworks.filesctrl.ops.ArchiveFormat
import com.vknxworks.filesctrl.ops.ArchiveSink
import com.vknxworks.filesctrl.ops.SevenZSink
import com.vknxworks.filesctrl.ops.TarSink
import com.vknxworks.filesctrl.ops.Zip4jSink
import com.vknxworks.filesctrl.ops.ZipSink
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

/** Builds archives in every supported format and reads them back through [ArchiveVfs]. Runs on the JVM. */
class ArchiveTest {
    private val dir: File = Files.createTempDirectory("arc").toFile()
    private val big = ByteArray(1_500_000).also { Random(3).nextBytes(it) }
    private val text = "héllo wörld\n".repeat(200).toByteArray()

    private class FileSource(private val f: File) : ArchiveSource {
        override val name: String = f.name
        override val size: Long get() = f.length()
        override fun openStream() = f.inputStream()
        override fun localFile() = f
    }

    private fun vfs(f: File, password: String? = null) = ArchiveVfs("arc:test", FileSource(f)).also { v -> password?.let { v.password = it.toCharArray() } }

    /** The same small tree written by one of FilesCtrl's own writers. */
    private fun write(sink: ArchiveSink) = sink.use { s ->
        s.dir("docs/", 1_600_000_000_000)
        s.file("docs/notes ü.txt", text.size.toLong(), 1_600_000_000_000, ByteArrayInputStream(text)) {}
        s.dir("docs/empty/", 0)
        s.file("big.bin", big.size.toLong(), 0, ByteArrayInputStream(big)) {}
    }

    private fun checkTree(v: ArchiveVfs, tag: String) {
        assertEquals("$tag top", setOf("docs", "big.bin"), v.list("/").map { it.name }.toSet())
        assertEquals("$tag docs", setOf("notes ü.txt", "empty"), v.list("/docs").map { it.name }.toSet())
        assertTrue("$tag empty dir", v.stat("/docs/empty").isDir)
        assertEquals("$tag size", big.size.toLong(), v.stat("/big.bin").size)
        assertArrayEquals("$tag big", big, v.openRead("/big.bin").use { it.readBytes() })
        assertArrayEquals("$tag text", text, v.openRead("/docs/notes ü.txt").use { it.readBytes() })
        // Reading from an offset (used when another app seeks in a file).
        assertArrayEquals("$tag offset", big.copyOfRange(1_000_000, big.size), v.openRead("/big.bin", 1_000_000).use { it.readBytes() })
        try { v.stat("/nope"); fail("$tag missing file found") } catch (_: FileNotFoundException) {}
        // One pass over everything, as "Extract here" does.
        val seen = HashMap<String, Int>()
        v.forEachEntry { e, s -> seen[e.path] = s?.readBytes()?.size ?: -1 }
        assertEquals("$tag pass big", big.size, seen["/big.bin"])
        assertEquals("$tag pass text", text.size, seen["/docs/notes ü.txt"])
        assertEquals("$tag pass dir", -1, seen["/docs/empty"])
        try { v.mkdir("/x"); fail("$tag archive writable") } catch (_: java.io.IOException) {}
        println("$tag: ${v.formatLabel} OK")
    }

    @Test fun zip() {
        val f = File(dir, "a.zip"); write(ZipSink(f.outputStream())); checkTree(vfs(f), "zip")
    }

    @Test fun zipAes() {
        val f = File(dir, "aes.zip"); write(Zip4jSink(f.outputStream(), "s3cret".toCharArray()))
        try { vfs(f).list("/"); fail("encrypted zip listed without a password") } catch (e: ArchivePasswordException) { assertFalse(e.wrong) }
        try { vfs(f, "nope").openRead("/big.bin").use { it.readBytes() }; fail("wrong password accepted") } catch (e: ArchivePasswordException) { assertTrue(e.wrong) }
        checkTree(vfs(f, "s3cret"), "zip AES")
    }

    @Test fun sevenZ() {
        val f = File(dir, "a.7z")
        SevenZOutputFile(f, null).use { z -> z.setContentCompression(SevenZMethod.LZMA2); write(SevenZSink(z)); z.finish() }
        checkTree(vfs(f), "7z")
    }

    @Test fun sevenZPassword() {
        val f = File(dir, "p.7z")
        SevenZOutputFile(f, "s3cret".toCharArray()).use { z -> z.setContentCompression(SevenZMethod.LZMA2); write(SevenZSink(z)); z.finish() }
        try { vfs(f).list("/"); fail("encrypted 7z listed without a password") } catch (e: ArchivePasswordException) { assertFalse(e.wrong) }
        try { vfs(f, "nope").let { it.list("/"); it.openRead("/big.bin").use { s -> s.readBytes() } }; fail("wrong 7z password accepted") } catch (e: ArchivePasswordException) { assertTrue(e.wrong) }
        checkTree(vfs(f, "s3cret"), "7z AES")
    }

    @Test fun tarFormats() {
        for (fmt in listOf(ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_XZ)) {
            val f = File(dir, "a" + fmt.ext)
            write(TarSink(f.outputStream(), fmt))
            checkTree(vfs(f), fmt.label)
        }
        // bzip2 isn't offered when compressing, but is read.
        val f = File(dir, "a.tar.bz2")
        TarArchiveOutputStream(BZip2CompressorOutputStream(f.outputStream())).use { t ->
            t.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            for ((n, d) in listOf("docs/notes ü.txt" to text, "big.bin" to big)) {
                t.putArchiveEntry(TarArchiveEntry(n).apply { size = d.size.toLong() }); t.write(d); t.closeArchiveEntry()
            }
            t.putArchiveEntry(TarArchiveEntry("docs/empty/")); t.closeArchiveEntry()
        }
        checkTree(vfs(f), "tar.bz2")
    }

    @Test fun cpioWithNamesBeyondAscii() {
        val f = File(dir, "names.cpio")
        org.apache.commons.compress.archivers.cpio.CpioArchiveOutputStream(f.outputStream(), "UTF-8").use { o ->
            for ((n, t) in listOf("plain.txt" to "one", "Grüße/日本.txt" to "two")) {
                o.putArchiveEntry(org.apache.commons.compress.archivers.cpio.CpioArchiveEntry(n).also { it.size = t.length.toLong(); it.mode = 0x81A4 })
                o.write(t.toByteArray()); o.closeArchiveEntry()
            }
        }
        assertEquals(mapOf("/plain.txt" to "one", "/Grüße/日本.txt" to "two"), unpacked(vfs(f)).toMap())
    }

    @Test fun misnamedArchiveIsDetectedByContent() {
        val f = File(dir, "really-a-zip.dat"); write(ZipSink(f.outputStream())); checkTree(vfs(f), "misnamed zip")
    }

    @Test fun singleCompressedFile() {
        val f = File(dir, "notes.txt.gz")
        GzipCompressorOutputStream(f.outputStream()).use { it.write(text) }
        val v = vfs(f)
        assertTrue(v.isSingleFile)
        assertEquals(listOf("notes.txt"), v.list("/").map { it.name })
        assertEquals(text.size.toLong(), v.stat("/notes.txt").size)
        assertArrayEquals(text, v.openRead("/notes.txt").use { it.readBytes() })
        assertEquals("notes.txt", v.baseName)
    }

    @Test fun unsafeNamesAreLeftOut() {
        val f = File(dir, "evil.zip")
        ZipOutputStream(f.outputStream()).use { z ->
            for (n in listOf("../escape.txt", "ok/../../up.txt", "/abs.txt", "good.txt", "./also-good.txt")) {
                z.putNextEntry(ZipEntry(n)); z.write("x".toByteArray()); z.closeEntry()
            }
        }
        val v = vfs(f)
        val names = v.list("/").map { it.name }.toSet()
        // "/abs.txt" is cleaned up to "abs.txt"; anything with ".." is refused.
        assertEquals(setOf("good.txt", "also-good.txt", "abs.txt"), names)
        assertEquals(2, v.skippedUnsafe)
        val paths = ArrayList<String>()
        v.forEachEntry { e, _ -> paths += e.path }
        assertTrue("escaping path extracted: $paths", paths.none { it.contains("..") })
    }

    @Test fun rar4() {
        val f = File(dir, "rar4.rar")
        javaClass.getResourceAsStream("/archives/rar4.rar")!!.use { i -> f.outputStream().use { i.copyTo(it) } }
        val v = vfs(f)
        assertEquals(setOf("FILE1.TXT", "FILE2.TXT"), v.list("/").map { it.name }.toSet())
        assertEquals(7, v.openRead("/FILE1.TXT").use { it.readBytes() }.size)
        var n = 0
        v.forEachEntry { _, s -> if (s != null) { assertEquals(7, s.readBytes().size); n++ } }
        assertEquals(2, n)
        println("rar4: ${v.formatLabel} OK")
    }

    /** What [v] holds, read the way extracting does it. */
    private fun unpacked(v: ArchiveVfs) = LinkedHashMap<String, String>().also { m -> v.forEachEntry { e, s -> if (s != null) m[e.path] = s.readBytes().decodeToString() } }
    private fun sha(b: ByteArray) = java.security.MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    private fun refused(what: () -> Unit): java.io.IOException = try { what(); throw AssertionError("not refused") } catch (e: java.io.IOException) { e }
    private val nine = (1..9).associate { "/file$it.txt" to "file$it\n" }

    @Test fun rarSolid() {
        for (name in listOf("rar4-solid.rar", "rar5-solid.rar")) {
            val v = vfs(sample(name))
            assertEquals(name, nine, unpacked(v))
            // One file out of the middle, and then an earlier one.
            assertEquals("file7\n", v.openRead("/file7.txt").use { it.readBytes() }.decodeToString())
            assertEquals("file2\n", v.openRead("/file2.txt").use { it.readBytes() }.decodeToString())
        }
    }

    @Test fun rarPasswords() {
        for (name in listOf("rar4-password.rar", "rar5-password.rar", "rar5-hidden-names.rar")) {
            val f = sample(name)
            assertFalse(name, (refused { vfs(f).list("/") } as ArchivePasswordException).wrong)
            val wrong = refused { vfs(f, "wrong").let { v -> v.openRead(v.list("/").single().path).use { it.readBytes() } } }
            assertTrue("$name: $wrong", (wrong as ArchivePasswordException).wrong)
            assertTrue("$name, all", (refused { unpacked(vfs(f, "wrong")) } as ArchivePasswordException).wrong)
            val v = vfs(f, "junrar")
            val data = v.openRead(v.list("/").single().path).use { it.readBytes() }
            if (name.startsWith("rar4")) assertEquals("file1\n", data.decodeToString())
            else assertEquals(name, "ae9df0480568cad2c176c7a0cb228a0676ce927a3fbc7df80ae324edc7bf24b0", sha(data))
        }
    }

    /**
     * Each byte of an archive changed once, and the archive cut off at each length: either everything in it is read, and is
     * right, or there is an error. It never looks complete when it isn't, and no file with other contents is handed over whole.
     */
    @Test fun damagedRarNeverLooksComplete() {
        val quiet = ArrayList<String>()
        for (name in listOf("rar4-solid.rar", "rar5-solid.rar")) {
            val good = sample(name).readBytes()
            val f = File(dir, "damaged-$name")
            fun look(what: String, bytes: ByteArray) {
                f.writeBytes(bytes)
                val got = LinkedHashMap<String, String>()
                val error = try { vfs(f).forEachEntry { e, s -> if (s != null) got[e.path] = s.readBytes().decodeToString() }; null } catch (e: java.io.IOException) { e }
                for ((path, t) in got) if (path in nine && nine[path] != t) quiet += "$name $what: $path is \"$t\""
                if (error == null && got != nine) quiet += "$name $what: no error, ${got.size} files ${got.keys - nine.keys}"
            }
            for (i in good.indices) look("byte $i", good.clone().also { it[i] = (it[i].toInt() xor 0x55).toByte() })
            for (n in good.indices) look("cut at $n", good.copyOf(n))
        }
        // An older RAR cut off exactly between two files is a whole archive with fewer files: nothing in it says more should follow,
        // and unrar calls it good as well.
        val between = quiet.filter { Regex("rar4-solid.rar cut at \\d+: no error, [0-8] files \\[]").matches(it) }
        assertEquals(between.joinToString("\n"), 9, between.size)
        assertEquals((quiet - between.toSet()).joinToString("\n"), 9, quiet.size)
    }

    @Test fun rarLinksAreLeftOut() {
        val v = vfs(sample("rar5-links.rar"))
        val got = unpacked(v)
        assertEquals(setOf("/file.txt", "/sub/inner.txt", "/copy-a.bin"), got.keys)
        assertTrue("${v.skippedLinks}", v.skippedLinks >= 3)
        assertTrue(v.stat("/link-flat").isLink)
    }

    @Test fun rarInParts() {
        val one = sample("parts.part1.rar")
        // Only the first part is there: what goes on in the next one isn't handed over as if it were whole.
        val got = ArrayList<String>()
        val e1 = refused { vfs(one).forEachEntry { e, s -> if (s != null) { s.readBytes(); got += e.name } } }
        assertFalse("$got: $e1", e1 is ArchivePasswordException)
        sample("parts.part2.rar"); sample("parts.part3.rar")
        got.clear()
        val v = vfs(one)
        val e2 = refused { v.forEachEntry { e, s -> if (s != null) { assertEquals(e.name, e.size, s.readBytes().size.toLong()); got += e.name } } }
        assertEquals(v.list("/").map { it.name }.toSet(), got.toSet())
        assertTrue("$got: $e2", got.size >= 4)
    }

    @Test fun rarThatWantsTooMuchMemory() {
        val v = vfs(sample("rar5-1gb-claim.rar"))
        val e = refused { v.openRead(v.list("/").single().path).use { it.readBytes() } }
        assertTrue("$e / ${e.cause?.cause}", generateSequence<Throwable>(e) { it.cause }.any { it is com.github.junrar.exception.UnsupportedDictionarySizeException })
    }

    private fun sample(name: String) = File(dir, name).also { f -> javaClass.getResourceAsStream("/archives/$name")!!.use { i -> f.outputStream().use { i.copyTo(it) } } }

    @Test fun brotli() {
        val line = "This is a made-up text about the weather in the mountains, with common words from the English language.\n"
        val v = vfs(sample("small.tar.br"))
        assertEquals(setOf("docs", "a.txt"), v.list("/").map { it.name }.toSet())
        assertEquals(line, v.openRead("/docs/notes.txt").use { it.readBytes() }.decodeToString())
        assertEquals("small", v.baseName)
        val single = vfs(sample("notes.txt.br"))
        assertTrue(single.isSingleFile)
        assertEquals(listOf("notes.txt"), single.list("/").map { it.name })
        assertEquals(line, single.openRead("/notes.txt").use { it.readBytes() }.decodeToString())
    }

    /** A few hundred bytes that unpack to 1 GB: opened without unpacking it all, and its size isn't counted. */
    @Test(timeout = 20_000) fun brotliThatUnpacksToAnEnormousAmount() {
        val v = vfs(sample("zeros.bin.br"))
        val e = v.list("/").single()
        assertEquals("zeros.bin", e.name)
        assertEquals(0L, e.size)
        assertEquals(0, v.openRead("/zeros.bin").use { it.read() })
    }

    @Test fun onlyNamedBrotliIsRefused() {
        val cut = File(dir, "cut.txt.br").also { it.writeBytes(sample("notes.txt.br").readBytes().dropLast(20).toByteArray()) }
        val other = File(dir, "text.br").also { it.writeBytes(text) }
        for (f in listOf(cut, other)) try { vfs(f).list("/"); fail("${f.name} opened as an archive") } catch (e: java.io.IOException) {
            assertTrue(e.message, e.message.orEmpty().contains("isn't an archive"))
        }
        // An archive with a wrong name still opens by its content.
        val zip = File(dir, "really-a-zip.br"); write(ZipSink(zip.outputStream())); checkTree(vfs(zip), "zip named br")
    }

    @Test fun notAnArchive() {
        val f = File(dir, "plain.txt"); f.writeBytes(text)
        try { vfs(f).list("/"); fail("plain text opened as an archive") } catch (e: java.io.IOException) {
            assertTrue(e.message, e.message.orEmpty().contains("isn't an archive"))
        }
    }
}
