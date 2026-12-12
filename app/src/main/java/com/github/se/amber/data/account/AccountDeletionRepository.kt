// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.account

/** Permanently deletes the signed-in user's account. */
interface AccountDeletionRepository {

  /**
   * Asks the backend to delete the current user's account and personal data. Once it confirms,
   * everything kept on this device is cleared, the user is signed out and the app restarts on its
   * first screen, so this doesn't return: tell the user what will happen before calling it. If the
   * backend fails, nothing changes on the device and the user stays signed in, so they can try
   * again: deletion is safe to repeat.
   *
   * The backend needs a sign-in from the last 5 minutes, which most users won't have: call
   * [com.github.se.amber.data.authentication.AuthRepository.reauthenticateWithGoogle] right before
   * this, rather than waiting for [AccountDeletionError.ReauthenticationRequired].
   *
   * @return Only a failure, as an [AccountDeletionError]: on success the app restarts before this
   *   returns.
   */
  suspend fun deleteAccount(): Result<Unit>

  /**
   * Clears this device again, for an account that is already gone: after
   * [AccountDeletionError.LocalDataNotCleared], or if the deletion was interrupted before the
   * device was cleared, which shows as
   * [com.github.se.amber.data.authentication.ReauthenticationError.AccountNotFound].
   *
   * Like [deleteAccount], this restarts the app once the device is cleared.
   *
   * @return Only a failure, as [AccountDeletionError.LocalDataNotCleared]: on success the app
   *   restarts before this returns.
   */
  suspend fun clearLocalData(): Result<Unit>

  /**
   * Clears this device for an account the server no longer accepts, found when the app opens: it
   * may have been deleted from another phone, or by a deletion that stopped before clearing this
   * one. The deletion marker is set first, so if clearing fails, [finishInterruptedDeletion] tries
   * again on the next launch, as after a deletion from this phone.
   *
   * Like [clearLocalData], this restarts the app once the device is cleared.
   *
   * @return Only a failure, as [AccountDeletionError.LocalDataNotCleared]: on success the app
   *   restarts before this returns.
   */
  suspend fun clearGoneAccount(): Result<Unit>

  /**
   * Finishes a deletion the app couldn't: it may have died during the call to the backend, or
   * before the device was cleared. If one was started and the account is gone, the device is
   * cleared and the app restarts. If the account still exists, or that can't be told offline,
   * nothing happens and a later launch checks again: the backend may still be working on it. If
   * clearing the device fails, the marker stays, so the next launch tries again; nothing is
   * reported, as nobody is waiting for the result.
   */
  suspend fun finishInterruptedDeletion()
}
