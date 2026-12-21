package com.vknxworks.filesctrl.fs

import com.hierynomus.mserref.NtStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmbStatusTest {
    @Test fun `the status is read from a pipe error's text`() {
        assertEquals(
            NtStatus.STATUS_ACCESS_DENIED,
            SmbVfs.statusInText("SMB2_CREATE returned 3221225506 (3221225506/3221225506): expected=[STATUS_SUCCESS]"),
        )
        assertEquals(NtStatus.STATUS_BAD_NETWORK_NAME, SmbVfs.statusInText("SMB2_TREE_CONNECT returned 3221225676 (x)"))
    }

    @Test fun `other texts have no status`() {
        assertNull(SmbVfs.statusInText(null))
        assertNull(SmbVfs.statusInText("Connection reset"))
        assertNull(SmbVfs.statusInText("returned 0 (0/0)"))
        assertNull(SmbVfs.statusInText("returned 123456789 (unknown)"))
    }
}
