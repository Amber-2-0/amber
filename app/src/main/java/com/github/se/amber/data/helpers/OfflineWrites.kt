// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.helpers

import com.google.android.gms.tasks.Task
import java.util.concurrent.Executor
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Firestore writes started without waiting for the server: the phone saves each at once, shows it
 * in the live lists, and sends it once online. A refusal from the server comes later, in
 * [refusals].
 *
 * @param F what a refusal is reported as.
 */
class OfflineWrites<F : Any> {

  // No replay: a refusal nobody collects is dropped. The buffer keeps a slow collector from losing
  // a burst of refusals, up to REFUSAL_BUFFER of them.
  private val failures =
      MutableSharedFlow<F>(
          extraBufferCapacity = REFUSAL_BUFFER,
          onBufferOverflow = BufferOverflow.DROP_OLDEST,
      )

  /** The writes the server refused, as [start] reported them. */
  val refusals: Flow<F> = failures.asSharedFlow()

  /**
   * Starts a write and returns at once. An exception thrown while starting it reaches the caller.
   *
   * @param write starts the write and returns its task.
   * @param refusal what to report in [refusals] if the server refuses it.
   */
  fun start(write: () -> Task<Void>, refusal: (Exception) -> F) {
    startWithoutWaiting(write) { error -> failures.tryEmit(refusal(error)) }
  }

  private companion object {
    /** How many refusals wait for a slow collector before the oldest is dropped. */
    const val REFUSAL_BUFFER = 16
  }
}

/**
 * Starts a Firestore write and returns at once, for a write whose refusal only needs [onRefused]
 * (e.g. a log), not a flow the screens collect. An exception thrown while starting it reaches the
 * caller.
 *
 * @param write starts the write and returns its task.
 * @param onRefused called with the server's refusal, on the thread that completes the task.
 */
fun startWithoutWaiting(write: () -> Task<Void>, onRefused: (Exception) -> Unit) {
  write().addOnFailureListener(DIRECT_EXECUTOR, onRefused)
}

/**
 * Runs the failure listener on the thread that completes the task, not on the main thread.
 * `tryEmit` is safe from any thread, and tests then need no Android looper.
 */
private val DIRECT_EXECUTOR = Executor(Runnable::run)
