// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.appointment.AppointmentError
import com.github.se.amber.data.appointment.AppointmentRepository
import com.github.se.amber.data.appointment.AppointmentRepositoryProvider
import com.github.se.amber.data.appointment.FakeAppointmentRepository
import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.MAX_CANCELLED_STARTS
import com.github.se.amber.model.appointment.Recurrence
import com.github.se.amber.model.calendar.toEpochMillis
import com.github.se.amber.ui.calendar.SignedInCircle.Companion.CIRCLE
import com.github.se.amber.ui.calendar.SignedInCircle.Companion.UID
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Checks how [AppointmentDetailsViewModel] cancels one occurrence of a series and deletes an
 * appointment: what is written, the event sent, the state while it runs, and each failure.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppointmentDetailsDeleteViewModelTest {
  private val dispatcher = UnconfinedTestDispatcher()
  private val viewModels = mutableListOf<AppointmentDetailsViewModel>()
  private val signedIn = SignedInCircle()
  private val appointments = FakeAppointmentRepository()
  private val connectivity = FakeConnectivityMonitor()

  /** How many times the view model asked for its appointment repository. */
  private var repoBuilt = 0

  private val firstStart = LocalDateTime.of(2026, 12, 7, 10, 0).toEpochMillis(ZoneOffset.UTC)
  private val week = 7L * 24 * 60 * 60 * 1000

  private val series =
      Appointment(id = SERIES, title = "Physio", startAt = firstStart, recurrence = Recurrence())

  /** The second occurrence of [series], as picked on the calendar. */
  private val secondOccurrence = series.copy(startAt = firstStart + week)

  private val oneOff = Appointment(id = ONE_OFF, title = "Dentist", startAt = firstStart)

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    runBlocking {
      appointments.addAppointment(signedIn.circle, series)
      appointments.addAppointment(signedIn.circle, oneOff)
    }
  }

  @After
  fun tearDown() {
    viewModels.forEach { it.viewModelScope.cancel() }
    Dispatchers.resetMain()
    unmockkAll()
  }

  // ---------- Cancelling one occurrence ----------

  @Test
  fun cancelOccurrenceCancelsOnlyTheOccurrenceShown() {
    val viewModel = showing(secondOccurrence)
    viewModel.cancelOccurrence()
    assertEquals(listOf(firstStart + week), stored(SERIES)?.recurrence?.cancelledStarts)
    assertFalse(viewModel.uiState.value.isDeleting)
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun cancelOccurrenceSendsTheDeletedEvent() =
      runTest(dispatcher) {
        val viewModel = showing(secondOccurrence)
        viewModel.cancelOccurrence()
        assertEquals(AppointmentDetailsEvent.Deleted, viewModel.events.first())
      }

  @Test
  fun aOneOffCannotHaveAnOccurrenceCancelled() {
    val viewModel = showing(oneOff)
    viewModel.cancelOccurrence()
    assertEquals(oneOff, stored(ONE_OFF))
    assertEquals(0, repoBuilt)
  }

  @Test
  fun nothingIsCancelledBeforeAnAppointmentIsShown() {
    viewModel().cancelOccurrence()
    assertEquals(0, repoBuilt)
  }

  // ---------- Deleting ----------

  @Test
  fun deleteAppointmentDeletesTheWholeSeriesFromAnOccurrence() {
    val viewModel = showing(secondOccurrence)
    viewModel.deleteAppointment()
    assertNull(stored(SERIES))
    assertEquals(oneOff, stored(ONE_OFF))
    assertFalse(viewModel.uiState.value.isDeleting)
  }

  @Test
  fun deleteAppointmentSendsTheDeletedEvent() =
      runTest(dispatcher) {
        val viewModel = showing(oneOff)
        viewModel.deleteAppointment()
        assertNull(stored(ONE_OFF))
        assertEquals(AppointmentDetailsEvent.Deleted, viewModel.events.first())
      }

  @Test
  fun deleteGoesToTheCircleTheAppointmentWasShownIn() {
    val viewModel = showing(oneOff)
    // The user switches to another circle before confirming.
    every { signedIn.activeCircleRepo.activeCircleId(UID, listOf(CIRCLE)) } returns
        flowOf("circle2")
    viewModel.deleteAppointment()
    assertNull(stored(ONE_OFF))
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun showingAnotherAppointmentReadsTheCircleAgain() {
    signedIn.leaveCircle()
    val viewModel = showing(series)
    every { signedIn.activeCircleRepo.activeCircleId(UID, listOf(CIRCLE)) } returns flowOf(CIRCLE)
    viewModel.showAppointment(oneOff, ZoneOffset.UTC)
    viewModel.deleteAppointment()
    assertNull(stored(ONE_OFF))
    assertEquals(series, stored(SERIES))
  }

  @Test
  fun nothingIsDeletedBeforeAnAppointmentIsShown() {
    viewModel().deleteAppointment()
    assertEquals(0, repoBuilt)
  }

  @Test
  fun showingAnAppointmentBuildsNoRepository() {
    showing(series)
    assertEquals(0, repoBuilt)
  }

  // ---------- While writing ----------

  @Test
  fun aSecondWriteWhileOneRunsIsIgnored() {
    val answer = CompletableDeferred<Unit>()
    val repo = mockk<AppointmentRepository>()
    coEvery { repo.deleteAppointment(CIRCLE, SERIES) } coAnswers
        {
          answer.await()
          Result.success(Unit)
        }
    val viewModel = viewModel(repo).also { it.showAppointment(secondOccurrence, ZoneOffset.UTC) }
    viewModel.deleteAppointment()
    assertTrue(viewModel.uiState.value.isDeleting)
    viewModel.deleteAppointment()
    viewModel.cancelOccurrence()
    coVerify(exactly = 1) { repo.deleteAppointment(CIRCLE, SERIES) }
    coVerify(exactly = 0) { repo.cancelOccurrence(any(), any()) }
    answer.complete(Unit)
    assertFalse(viewModel.uiState.value.isDeleting)
  }

  @Test
  fun aWriteThatFailsAfterAnotherAppointmentIsShownLeavesItAlone() {
    val answer = CompletableDeferred<Result<Unit>>()
    val repo = mockk<AppointmentRepository>()
    coEvery { repo.deleteAppointment(CIRCLE, SERIES) } coAnswers { answer.await() }
    val viewModel = viewModel(repo).also { it.showAppointment(series, ZoneOffset.UTC) }
    viewModel.deleteAppointment()
    viewModel.showAppointment(oneOff, ZoneOffset.UTC)
    answer.complete(Result.failure(AppointmentError.PermissionDenied()))
    assertEquals("Dentist", viewModel.uiState.value.title)
    assertFalse(viewModel.uiState.value.isDeleting)
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun aWriteThatSucceedsAfterAnotherAppointmentIsShownDoesNotCloseIt() =
      runTest(dispatcher) {
        val answer = CompletableDeferred<Result<Unit>>()
        val repo = mockk<AppointmentRepository>()
        coEvery { repo.deleteAppointment(CIRCLE, SERIES) } coAnswers { answer.await() }
        val viewModel = viewModel(repo).also { it.showAppointment(series, ZoneOffset.UTC) }
        val events = mutableListOf<AppointmentDetailsEvent>()
        backgroundScope.launch { viewModel.events.toList(events) }
        viewModel.deleteAppointment()
        viewModel.showAppointment(oneOff, ZoneOffset.UTC)
        answer.complete(Result.success(Unit))
        assertTrue(events.isEmpty())
        coEvery { repo.deleteAppointment(CIRCLE, ONE_OFF) } returns Result.success(Unit)
        viewModel.deleteAppointment()
        assertEquals(listOf(AppointmentDetailsEvent.Deleted), events)
      }

  @Test
  fun aSuccessThatIgnoresTheCancelDoesNotCloseTheNewAppointment() =
      runTest(dispatcher) {
        val (repo, answer) = deleteAnsweredLater()
        val viewModel = viewModel(repo).also { it.showAppointment(series, ZoneOffset.UTC) }
        val events = mutableListOf<AppointmentDetailsEvent>()
        backgroundScope.launch { viewModel.events.toList(events) }
        viewModel.deleteAppointment()
        viewModel.showAppointment(oneOff, ZoneOffset.UTC)
        answer().resume(Result.success(Unit))
        assertTrue(events.isEmpty())
        assertEquals("Dentist", viewModel.uiState.value.title)
        assertFalse(viewModel.uiState.value.isDeleting)
      }

  @Test
  fun aFailureThatIgnoresTheCancelShowsNoErrorOnTheNewAppointment() {
    val (repo, answer) = deleteAnsweredLater()
    val viewModel = viewModel(repo).also { it.showAppointment(series, ZoneOffset.UTC) }
    viewModel.deleteAppointment()
    viewModel.showAppointment(oneOff, ZoneOffset.UTC)
    answer().resume(Result.failure(AppointmentError.Unknown(RuntimeException("offline"))))
    assertNull(viewModel.uiState.value.errorMsgRes)
    assertFalse(viewModel.uiState.value.isDeleting)
  }

  @Test
  fun aNewWriteClearsThePreviousError() {
    val viewModel = showing(oneOff)
    appointments.failWith = AppointmentError.Unknown(RuntimeException("offline"))
    viewModel.deleteAppointment()
    assertEquals(R.string.appointmentDetailsErrorDelete, viewModel.uiState.value.errorMsgRes)
    appointments.failWith = null
    viewModel.deleteAppointment()
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun clearErrorMsgRemovesTheError() {
    val viewModel = showing(oneOff)
    appointments.failWith = AppointmentError.PermissionDenied()
    viewModel.deleteAppointment()
    viewModel.clearErrorMsg()
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  // ---------- Failures ----------

  @Test
  fun aFailedCancellationShowsTheCancelMessageAndKeepsTheSeries() {
    val viewModel = showing(secondOccurrence)
    appointments.failWith = AppointmentError.Unknown(RuntimeException("offline"))
    viewModel.cancelOccurrence()
    assertEquals(R.string.appointmentDetailsErrorCancel, viewModel.uiState.value.errorMsgRes)
    assertFalse(viewModel.uiState.value.isDeleting)
    assertEquals(emptyList<Long>(), stored(SERIES)?.recurrence?.cancelledStarts)
  }

  @Test
  fun cancellingInASeriesWithTheMostCancelledStartsSaysToDeleteIt() {
    // Past starts, so that the occurrence shown is not among them.
    val cancelled = (1..MAX_CANCELLED_STARTS).map { firstStart - it * week }
    val full = series.copy(recurrence = Recurrence(cancelledStarts = cancelled))
    runBlocking { appointments.addAppointment(signedIn.circle, full) }
    val viewModel = showing(full.copy(startAt = firstStart + week))
    viewModel.cancelOccurrence()
    assertEquals(
        R.string.appointmentDetailsErrorTooManyCancelled,
        viewModel.uiState.value.errorMsgRes,
    )
    assertEquals(cancelled, stored(SERIES)?.recurrence?.cancelledStarts)
  }

  @Test
  fun aSignedOutWriteSaysToSignIn() {
    val viewModel = showing(secondOccurrence)
    appointments.failWith = AppointmentError.NotAuthenticated()
    viewModel.cancelOccurrence()
    assertEquals(R.string.appointmentErrorNotSignedIn, viewModel.uiState.value.errorMsgRes)
    viewModel.deleteAppointment()
    assertEquals(R.string.appointmentErrorNotSignedIn, viewModel.uiState.value.errorMsgRes)
    assertEquals(series, stored(SERIES))
  }

  @Test
  fun aRefusedWriteSaysThePermissionIsMissing() {
    val viewModel = showing(secondOccurrence)
    appointments.failWith = AppointmentError.PermissionDenied()
    viewModel.cancelOccurrence()
    assertEquals(
        R.string.appointmentErrorPermissionDenied,
        viewModel.uiState.value.errorMsgRes,
    )
    viewModel.deleteAppointment()
    assertEquals(
        R.string.appointmentErrorPermissionDenied,
        viewModel.uiState.value.errorMsgRes,
    )
  }

  @Test
  fun anInvalidIdShowsTheMessageOfTheWrite() {
    val viewModel = showing(secondOccurrence)
    appointments.failWith = AppointmentError.InvalidAppointmentId()
    viewModel.cancelOccurrence()
    assertEquals(R.string.appointmentDetailsErrorCancel, viewModel.uiState.value.errorMsgRes)
    viewModel.deleteAppointment()
    assertEquals(R.string.appointmentDetailsErrorDelete, viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun aFailedDeletionShowsTheDeleteMessageAndKeepsTheAppointment() {
    val viewModel = showing(oneOff)
    appointments.failWith = AppointmentError.Unknown(RuntimeException("offline"))
    viewModel.deleteAppointment()
    assertEquals(R.string.appointmentDetailsErrorDelete, viewModel.uiState.value.errorMsgRes)
    assertEquals(oneOff, stored(ONE_OFF))
  }

  @Test
  fun anUnreadableProfileShowsTheMessageOfTheWrite() {
    signedIn.failProfile()
    val viewModel = showing(secondOccurrence)
    viewModel.cancelOccurrence()
    assertEquals(R.string.appointmentDetailsErrorCancel, viewModel.uiState.value.errorMsgRes)
    viewModel.deleteAppointment()
    assertEquals(R.string.appointmentDetailsErrorDelete, viewModel.uiState.value.errorMsgRes)
    assertFalse(viewModel.uiState.value.isDeleting)
  }

  @Test
  fun anUnreachableProfileSaysOfflineOnlyWhileThePhoneIs() {
    signedIn.loseConnection()
    connectivity.isOnline.value = false
    val viewModel = showing(secondOccurrence)
    viewModel.cancelOccurrence()
    assertEquals(R.string.errorOffline, viewModel.uiState.value.errorMsgRes)
    assertFalse(viewModel.uiState.value.isDeleting)
    assertEquals(series, stored(SERIES))

    connectivity.isOnline.value = true
    viewModel.deleteAppointment()
    assertEquals(R.string.errorServerUnreachable, viewModel.uiState.value.errorMsgRes)
    assertFalse(viewModel.uiState.value.isDeleting)
    assertEquals(series, stored(SERIES))
  }

  @Test
  fun noCircleShowsTheNoCircleMessage() {
    signedIn.signOut()
    val viewModel = showing(oneOff)
    viewModel.deleteAppointment()
    assertEquals(R.string.appointmentErrorNoCircle, viewModel.uiState.value.errorMsgRes)
    assertEquals(oneOff, stored(ONE_OFF))
  }

  @Test
  fun anUnexpectedExceptionShowsTheMessageOfTheWrite() {
    signedIn.throwOnProfile(IllegalStateException("boom"))
    val viewModel = showing(oneOff)
    viewModel.deleteAppointment()
    assertEquals(R.string.appointmentDetailsErrorDelete, viewModel.uiState.value.errorMsgRes)
    assertFalse(viewModel.uiState.value.isDeleting)
  }

  @Test
  fun aWriteThatThrowsShowsTheMessageOfTheWrite() {
    val repo = mockk<AppointmentRepository>()
    coEvery { repo.cancelOccurrence(CIRCLE, any()) } throws IllegalStateException("boom")
    val viewModel = viewModel(repo).also { it.showAppointment(secondOccurrence, ZoneOffset.UTC) }
    viewModel.cancelOccurrence()
    assertEquals(R.string.appointmentDetailsErrorCancel, viewModel.uiState.value.errorMsgRes)
    assertFalse(viewModel.uiState.value.isDeleting)
  }

  @Test
  fun aCancelledWriteShowsNoError() {
    signedIn.throwOnProfile(CancellationException("cancelled"))
    val viewModel = showing(oneOff)
    viewModel.deleteAppointment()
    assertNull(viewModel.uiState.value.errorMsgRes)
    assertFalse(viewModel.uiState.value.isDeleting)
  }

  // ---------- Trying again ----------

  @Test
  fun afterACancelledLookupTheNextWriteReadsTheCircleAgain() {
    signedIn.throwOnProfile(CancellationException("cancelled"))
    val viewModel = showing(oneOff)
    viewModel.deleteAppointment()
    signedIn.readProfile()
    viewModel.deleteAppointment()
    assertNull(stored(ONE_OFF))
  }

  @Test
  fun afterAnUnreadableProfileTheNextWriteReadsTheCircleAgain() {
    signedIn.failProfile()
    val viewModel = showing(secondOccurrence)
    viewModel.cancelOccurrence()
    signedIn.readProfile()
    viewModel.cancelOccurrence()
    assertEquals(listOf(secondOccurrence.startAt), stored(SERIES)?.recurrence?.cancelledStarts)
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun afterNoCircleTheNextWriteReadsTheCircleAgain() {
    signedIn.signOut()
    val viewModel = showing(oneOff)
    viewModel.deleteAppointment()
    signedIn.signIn()
    viewModel.deleteAppointment()
    assertNull(stored(ONE_OFF))
  }

  @Test
  fun aCircleFoundIsKeptForTheNextWrite() {
    val viewModel = showing(oneOff)
    appointments.failWith = AppointmentError.PermissionDenied()
    viewModel.deleteAppointment()
    appointments.failWith = null
    viewModel.deleteAppointment()
    assertNull(stored(ONE_OFF))
    coVerify(exactly = 1) { signedIn.profileRepo.getProfile(UID) }
  }

  // ---------- Default repositories ----------

  @Test
  fun byDefaultTheAppsRepositoriesAreUsed() {
    useAppProviders()

    val viewModel = AppointmentDetailsViewModel().also { viewModels += it }
    viewModel.showAppointment(oneOff, ZoneOffset.UTC)
    viewModel.deleteAppointment()

    assertNull(stored(ONE_OFF))
  }

  @Test
  fun byDefaultTheAppsConnectivityMonitorSaysOffline() {
    useAppProviders()
    mockkObject(ConnectivityMonitorProvider)
    every { ConnectivityMonitorProvider.default.monitor } returns
        FakeConnectivityMonitor(online = false)
    signedIn.loseConnection()

    val viewModel = AppointmentDetailsViewModel().also { viewModels += it }
    viewModel.showAppointment(oneOff, ZoneOffset.UTC)
    viewModel.deleteAppointment()

    assertEquals(R.string.errorOffline, viewModel.uiState.value.errorMsgRes)
    assertEquals(oneOff, stored(ONE_OFF))
  }

  // ---------- Helpers ----------

  /** Replaces the app-wide providers with this test's fakes, so nothing here opens Firebase. */
  private fun useAppProviders() {
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.default.repository } returns signedIn.authRepo
    mockkObject(ProfileRepositoryProvider.Companion)
    every { ProfileRepositoryProvider.default } returns
        ProfileRepositoryProvider { signedIn.profileRepo }
    mockkObject(ActiveCircleRepositoryProvider.Companion)
    every { ActiveCircleRepositoryProvider.default } returns
        ActiveCircleRepositoryProvider { signedIn.activeCircleRepo }
    mockkObject(AppointmentRepositoryProvider.Companion)
    every { AppointmentRepositoryProvider.default } returns
        AppointmentRepositoryProvider { appointments }
  }

  private fun stored(id: String): Appointment? =
      appointments.appointmentsOf(CIRCLE).firstOrNull { it.id == id }?.copy(patientId = "")

  /**
   * A repository whose deletion of [SERIES] waits until the returned function's continuation is
   * resumed. The wait doesn't notice a cancel, so the answer can come after the write was stopped,
   * as a repository that has already started its write would do.
   */
  private fun deleteAnsweredLater(): Pair<AppointmentRepository, () -> Continuation<Result<Unit>>> {
    var pending: Continuation<Result<Unit>>? = null
    val repo = mockk<AppointmentRepository>()
    coEvery { repo.deleteAppointment(CIRCLE, SERIES) } coAnswers
        {
          suspendCoroutine { pending = it }
        }
    return repo to { requireNotNull(pending) { "The deletion hasn't started" } }
  }

  /** A view model showing [appointment]. */
  private fun showing(appointment: Appointment) =
      viewModel().also { it.showAppointment(appointment, ZoneOffset.UTC) }

  private fun viewModel(
      appointmentRepo: AppointmentRepository = appointments
  ): AppointmentDetailsViewModel =
      AppointmentDetailsViewModel(
              appointmentRepo = {
                repoBuilt++
                appointmentRepo
              },
              authRepo = { signedIn.authRepo },
              profileRepo = { signedIn.profileRepo },
              activeCircleRepo = { signedIn.activeCircleRepo },
              careCircleRepo = { signedIn.careCircleRepo },
              connectivityMonitor = { connectivity },
          )
          .also { viewModels += it }

  private companion object {
    const val SERIES = "series"
    const val ONE_OFF = "one-off"
  }
}
