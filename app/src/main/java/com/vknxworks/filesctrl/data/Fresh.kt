package com.vknxworks.filesctrl.data

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import java.util.concurrent.TimeUnit

/**
 * Connections for requests that go out once ([Once], or any other one-shot body).
 *
 * A server ends a kept connection after some idle time, often a few seconds, and OkHttp only looks whether it is still
 * there after ten. A change sent on such a connection never arrives. OkHttp would send it again on a new one, but not a
 * one-shot body: the change would fail although the server is there and never got it.
 *
 * The client made here is a copy of the app's own: the same certificate checks, redirect rules, interceptors, names and
 * timeouts, only with other connections. It is made once for every client and again only when nothing used it for a while.
 */
private object Fresh {
    private val none = ConnectionPool(0, 1, TimeUnit.SECONDS)
    private val short = ConnectionPool(5, 2, TimeUnit.SECONDS)
    private val changes = WeakHashMap<OkHttpClient, WeakReference<OkHttpClient>>()
    private val uploads = WeakHashMap<OkHttpClient, WeakReference<OkHttpClient>>()

    fun changes(client: OkHttpClient) = copy(client, none, changes)
    fun uploads(client: OkHttpClient) = copy(client, short, uploads)

    private fun copy(client: OkHttpClient, pool: ConnectionPool, made: WeakHashMap<OkHttpClient, WeakReference<OkHttpClient>>): OkHttpClient =
        synchronized(made) {
            made[client]?.get() ?: client.newBuilder().connectionPool(pool).build().also { made[client] = WeakReference(it) }
        }
}

/** For a change: every request gets a new connection. */
internal fun OkHttpClient.forChanges(): OkHttpClient = Fresh.changes(this)

/** For many files one after another: they share a connection, which is given up after two idle seconds. */
internal fun OkHttpClient.forUploads(): OkHttpClient = Fresh.uploads(this)
