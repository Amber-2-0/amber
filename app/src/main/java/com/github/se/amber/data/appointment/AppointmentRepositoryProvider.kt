// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.appointment

import com.github.se.amber.data.appointment.reminder.ReminderCheckingAppointmentRepository
import com.github.se.amber.data.appointment.reminder.checkRemindersNow
import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.data.authentication.asSignedInUser
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore

/**
 * Holds a single [AppointmentRepository], built lazily by `factory` on first access.
 *
 * ViewModels should receive the repository as a constructor parameter (their factory reads it from
 * [default]), so tests can pass a fake instead. With the default factory, the default Firebase app
 * must be initialized before [repository] is first accessed; if building fails, the next access
 * tries again.
 *
 * There must be one repository for the app. Its [AppointmentRepository.writeFailures] only reports
 * the writes made through it. The default one also runs the reminder check after each save.
 */
class AppointmentRepositoryProvider(
    factory: () -> AppointmentRepository = {
      ReminderCheckingAppointmentRepository(
          FirebaseAppointmentRepository(
              connectivityMonitor = ConnectivityMonitorProvider.default.monitor,
              firestore = Firebase.firestore,
              signedInUser = AuthRepositoryProvider.default.repository.asSignedInUser(),
          )
      ) {
        checkRemindersNow()
      }
    },
) {
  val repository: AppointmentRepository by lazy(factory)

  companion object {
    /** The app-wide instance. Don't use it in tests. */
    val default = AppointmentRepositoryProvider()
  }
}
