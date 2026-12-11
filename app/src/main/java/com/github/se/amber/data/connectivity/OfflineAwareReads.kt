// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.connectivity

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/*
 * One-time Firestore reads that don't make the user wait when the phone is offline.
 *
 * A plain `get()` reads the phone's copy only once Firestore knows it is offline. Firestore forgets
 * that as soon as no screen listens to it any more, so each later `get()` first waits about 10
 * seconds. Screens chain several reads, which made them hang for 20 to 30 seconds.
 *
 * So these reads ask the monitor first:
 * - Online: a plain `get()`, as before.
 * - Offline: the phone's copy only (`Source.CACHE`), which answers right away.
 *
 * Offline, a document and a query don't behave the same:
 * - A document never read on this phone fails right away with `UNAVAILABLE`. The repositories
 *   already report that as a network error.
 * - A query doesn't fail. Its read from the phone's copy gives the documents saved on the phone,
 *   which can be an empty list. Empty can mean there are none, or that they were never loaded on
 *   this phone. A repository that must tell these apart checks for an empty answer from the phone's
 *   copy itself.
 *
 * The monitor is a hint. If it says online while the phone is offline, the plain `get()` still
 * falls back on the phone's copy, only more slowly.
 */

/** Reads this document, from the phone's copy only when [monitor] says offline. */
suspend fun DocumentReference.read(monitor: ConnectivityMonitor): DocumentSnapshot =
    get(sourceFor(monitor)).await()

/** Runs this query, on the phone's copy only when [monitor] says offline. */
suspend fun Query.read(monitor: ConnectivityMonitor): QuerySnapshot =
    get(sourceFor(monitor)).await()

/** [Source.DEFAULT] when [monitor] says online, [Source.CACHE] otherwise. */
internal fun sourceFor(monitor: ConnectivityMonitor): Source =
    if (monitor.isOnline.value) Source.DEFAULT else Source.CACHE
