package com.vknxworks.filesctrl.fs

import com.vknxworks.filesctrl.data.Proto
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

/** The parts of a server address that was typed or pasted as a URL. Empty or 0 = not in it. */
data class TypedAddress(
    val host: String,
    val port: Int = 0,
    val path: String = "",
    val username: String = "",
    /** WebDAV: HTTPS or not. FTP: FTPS. Null = the address doesn't say. */
    val secure: Boolean? = null,
) {
    companion object {
        private val url = Regex("([A-Za-z][A-Za-z0-9+.-]*)://(?:([^/]*)@)?(\\[[^\\]/]+]|[^/:?#]+)(?::(\\d{1,5}))?([/?#].*)?")

        /**
         * Takes [typed] apart for a server of the kind [type]; null when it is a plain name or number. An address of
         * another kind ("https://nas:5001" for a Windows share) gives only its host, as the rest belongs to that service.
         */
        fun of(typed: String, type: Proto): TypedAddress? {
            val raw = typed.trim()
            // \\nas\photos, the way Windows writes it: no port, no "%20".
            if (raw.startsWith("\\\\")) {
                val parts = raw.split('\\', '/').filter { it.isNotEmpty() }
                val host = parts.firstOrNull() ?: return null
                return TypedAddress(host, path = if (type == Proto.SMB) parts.drop(1).joinToString("/") else "")
            }
            val m = url.matchEntire(raw) ?: return null
            val (scheme, login, host, port, rest) = m.destructured
            val (kind, secure) = when (scheme.lowercase()) {
                "http", "dav", "webdav" -> Proto.WEBDAV to false
                "https", "davs", "webdavs" -> Proto.WEBDAV to true
                "ftp" -> Proto.FTP to null
                "ftps" -> Proto.FTP to true
                "sftp", "ssh" -> Proto.SFTP to null
                "smb", "cifs" -> Proto.SMB to null
                "nfs" -> Proto.NFS to null
                else -> null to null
            }
            val name = host.removeSurrounding("[", "]")
            if (kind != type) return TypedAddress(name)
            // Only in a web address do "?" and "#" end the path; elsewhere they can be part of a folder's name.
            val folder = (if (kind == Proto.WEBDAV) rest.substringBefore('?').substringBefore('#') else rest).trimEnd('/')
            val path = decoded(folder)
            return TypedAddress(name, port.toIntOrNull()?.takeIf { it in 1..65535 } ?: 0, if (type == Proto.SMB) path.trimStart('/') else path,
                decoded(login.substringBefore(':')), secure)
        }

        /** "My%20files" as it is on the server. A "%" that isn't part of such a code stays what it is. */
        private fun decoded(s: String): String {
            if ('%' !in s) return s
            val bytes = s.toByteArray()
            val out = java.io.ByteArrayOutputStream(bytes.size)
            var i = 0
            while (i < bytes.size) {
                val code = if (bytes[i] == '%'.code.toByte() && i + 2 < bytes.size) hex(bytes[i + 1]) * 16 + hex(bytes[i + 2]) else -1
                if (code > 0) { out.write(code); i += 3 } else { out.write(bytes[i].toInt()); i++ }
            }
            return try { Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(out.toByteArray())).toString() } catch (_: CharacterCodingException) { s }
        }

        private fun hex(b: Byte): Int = Character.digit(b.toInt().toChar(), 16).let { if (it < 0) -1000 else it }
    }
}
