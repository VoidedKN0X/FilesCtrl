package com.vknxworks.filesctrl.fs

import com.vknxworks.filesctrl.data.Proto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TypedAddressTest {
    private fun of(s: String, t: Proto) = TypedAddress.of(s, t)

    @Test fun plainNamesStayAsTheyAre() {
        for (s in listOf("nas.local", "192.168.0.10", "2001:db8::1", "nas:8080", "", "nas/share")) assertNull(s, of(s, Proto.SMB))
    }

    @Test fun webAddresses() {
        assertEquals(TypedAddress("nas.local", 8443, "/dav/My files", "", true), of(" https://nas.local:8443/dav/My%20files/ ", Proto.WEBDAV))
        assertEquals(TypedAddress("nas", 0, "", "", false), of("http://nas/", Proto.WEBDAV))
        assertEquals(TypedAddress("2001:db8::1", 8080, "/x", "", false), of("HTTP://[2001:db8::1]:8080/x?a=b#c", Proto.WEBDAV))
        assertEquals(TypedAddress("nas", 0, "/remote.php/dav/files/alice", "alice", true), of("davs://alice@nas/remote.php/dav/files/alice", Proto.WEBDAV))
    }

    @Test fun otherKinds() {
        assertEquals(TypedAddress("nas", 2222, "/home/alice", "alice"), of("sftp://alice:secret@nas:2222/home/alice", Proto.SFTP))
        assertEquals(TypedAddress("nas", 0, "photos/2026 #1"), of("smb://nas/photos/2026 #1/", Proto.SMB))
        assertEquals(TypedAddress("nas", 0, "photos/50%20off"), of("\\\\nas\\photos\\50%20off\\", Proto.SMB))
        assertEquals(TypedAddress("nas", 0, "/srv/media"), of("nfs://nas/srv/media", Proto.NFS))
        assertEquals(TypedAddress("nas", 21, "/pub", "", true), of("ftps://nas:21/pub", Proto.FTP))
    }

    @Test fun anotherKindGivesOnlyTheHost() {
        assertEquals(TypedAddress("nas"), of("https://nas:5001/web", Proto.SMB))
        assertEquals(TypedAddress("nas"), of("\\\\nas\\photos", Proto.NFS))
        assertEquals(TypedAddress("nas"), of("foo://nas/x", Proto.FTP))
    }

    @Test fun percentSigns() {
        assertEquals("/Gr\u00fc\u00dfe", of("https://nas/Gr%C3%BC%C3%9Fe", Proto.WEBDAV)!!.path)
        assertEquals("/100%", of("sftp://nas/100%", Proto.SFTP)!!.path)
        assertEquals("/a%zz b", of("sftp://nas/a%zz%20b", Proto.SFTP)!!.path)
        assertEquals("/%FF", of("https://nas/%FF", Proto.WEBDAV)!!.path)
        assertEquals("/a%00b", of("https://nas/a%00b", Proto.WEBDAV)!!.path)
    }
}
