package com.vknxworks.filesctrl.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What a connection learned about the host key comes late: the server may have been changed since it was opened. */
class LearnedKeyTest {
    private val opened = NetServer(id = "a", type = Proto.SFTP, host = "files.example.org", username = "alice", password = "old", hostKey = "MD5")
    private val learned = opened.copy(hostKey = "SHA256:new")

    @Test fun onlyTheKeyIsTakenOver() {
        val now = opened.copy(username = "bob", password = "changed", privateKey = "key", name = "My files")
        assertEquals(now.copy(hostKey = "SHA256:new"), now.withLearned(learned, "MD5"))
        assertEquals("", opened.copy(password = "").withLearned(learned, "MD5")?.password)
    }

    @Test fun notForAnotherServerOrAnotherKey() {
        for (now in listOf(opened.copy(host = "other.example.org"), opened.copy(port = 2222), opened.copy(type = Proto.FTP), opened.copy(hostKey = "SHA256:accepted"), opened.copy(hostKey = ""), learned))
            assertNull(now.withLearned(learned, "MD5"))
    }
}
