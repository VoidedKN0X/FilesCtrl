package com.vknxworks.filesctrl.data

import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink

/**
 * The body of a request that changes something, sent once. When a server takes a request and the connection ends before
 * it answers, OkHttp sends the request again by itself, up to once for every address and kept connection. A command would
 * then be carried out several times. With this body only a connection that couldn't be made is tried again.
 * Requests without content need it too: without [body] it is an empty one.
 */
internal class Once(private val body: RequestBody = ByteArray(0).toRequestBody()) : RequestBody() {
    /** The request went out. When no answer comes after that, it isn't known whether it was carried out. */
    @Volatile var sent = false
        private set

    override fun contentType() = body.contentType()
    override fun contentLength() = body.contentLength()
    override fun writeTo(sink: BufferedSink) {
        sent = true
        body.writeTo(sink)
    }
    override fun isOneShot() = true
}
