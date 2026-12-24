package com.vknxworks.filesctrl.data

/** A saved password or key that isn't in memory, in the form it is saved in. */
sealed interface Kept {
    /** Encrypted with the key of an app lock: this one while FilesCtrl is locked, or one that was set aside. */
    data class Sealed(val text: String) : Kept

    /** Exactly as stored: the phone's secure storage doesn't give its key. */
    data class Stuck(val stored: String) : Kept
}

/** What is kept of one server. The password and the key each stand on their own. */
data class KeptSecrets(val password: Kept?, val privateKey: Kept?) {
    val none: Boolean get() = password == null && privateKey == null
    val stuck: Boolean get() = password is Kept.Stuck || privateKey is Kept.Stuck
    val sealed: Boolean get() = password is Kept.Sealed || privateKey is Kept.Sealed

    /** What is left of it once [s] is saved: a password or key you typed takes the place of the old one, only that one. */
    fun after(s: NetServer) =
        KeptSecrets(password.takeIf { s.password.isEmpty() }, privateKey.takeIf { s.privateKey.isEmpty() })

    /** Opened with another lock's key ([open]); null when nothing of it opens. What was typed since ([s]) stays. */
    fun openInto(s: NetServer, open: (String) -> String?): Pair<NetServer, KeptSecrets>? {
        val pw = (password as? Kept.Sealed)?.let { open(it.text) }
        val key = (privateKey as? Kept.Sealed)?.let { open(it.text) }
        if (pw == null && key == null) return null
        return s.copy(password = s.password.ifEmpty { pw.orEmpty() }, privateKey = s.privateKey.ifEmpty { key.orEmpty() }) to
            KeptSecrets(password.takeIf { pw == null }, privateKey.takeIf { key == null })
    }

    companion object {
        /** A password or key as it goes in the saved list: what was typed ([value]) always wins from what is kept. */
        fun stored(value: String, kept: Kept?, seal: (String) -> String, encrypt: (String) -> String): String = when {
            value.isNotEmpty() -> encrypt(seal(value))
            kept is Kept.Sealed -> encrypt(kept.text)
            kept is Kept.Stuck -> kept.stored
            else -> ""
        }
    }
}
