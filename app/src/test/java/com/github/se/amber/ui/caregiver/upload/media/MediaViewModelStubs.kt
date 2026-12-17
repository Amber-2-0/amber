// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.media

import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.ui.common.people.AddPersonUIState
import com.github.se.amber.ui.common.people.AddPersonViewModel
import com.github.se.amber.ui.utils.UiText
import io.mockk.every
import io.mockk.mockk
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * The date a stubbed upload screen falls back to when its state has none. It isn't the current
 * year, so a test fails if the screen shows the current year instead of this date.
 */
val STUB_DEFAULT_DATE = MemoryDate(1995)

/**
 * 31 December 2026 at 23:30 UTC, which is already 1 January 2027 in Zurich (UTC+1). A ViewModel
 * that reads the year in the clock's zone gets [NEW_YEAR]; one that reads it in UTC gets 2026.
 */
val NEW_YEARS_EVE_CLOCK: Clock =
    Clock.fixed(Instant.parse("2026-12-31T23:30:00Z"), ZoneId.of("Europe/Zurich"))

/** The year [NEW_YEARS_EVE_CLOCK] is in, in its zone. */
val NEW_YEAR = MemoryDate(2027)

/**
 * Stubs what every upload screen reads from its [MediaViewModel], on a relaxed mock.
 *
 * A relaxed mock returns mocked values for what isn't stubbed. The screens can't show those: the
 * date picker fails on a mocked [MemoryDate], for example. The flows are given as parameters, so a
 * test can change them while the screen is shown. What only one kind of screen reads, like the
 * camera requests of the picture screen, is stubbed by its own tests.
 *
 * @param state the state the screen shows.
 * @param careCircle the care circle of the screen. None by default.
 * @param involvedOptions the people that can be shown, by id. None by default.
 * @param placeOptions the saved places that can be picked, by id. None by default.
 * @return this mock, to chain after `mockk(relaxed = true)`.
 */
fun <S : MediaUIState<S>, VM : MediaViewModel<S>> VM.stubScreenState(
    state: StateFlow<S>,
    careCircle: StateFlow<CareCircle?> = MutableStateFlow(null),
    involvedOptions: StateFlow<Map<String, UiText>> = MutableStateFlow(emptyMap()),
    placeOptions: StateFlow<Map<String, String>> = MutableStateFlow(emptyMap()),
): VM {
  val viewModel = this
  every { viewModel.uiState } returns state
  every { viewModel.defaultDate } returns STUB_DEFAULT_DATE
  every { viewModel.careCircle } returns careCircle
  every { viewModel.involvedOptions } returns involvedOptions
  every { viewModel.placeOptions } returns placeOptions
  every { viewModel.isLoadingPeople } returns MutableStateFlow(false)
  every { viewModel.events } returns emptyFlow()
  return viewModel
}

/**
 * Stubs what upload screens read from [AddPersonViewModel], on a relaxed mock.
 *
 * @param state the add-person dialog state. Closed by default.
 */
fun stubAddPersonViewModel(
    state: StateFlow<AddPersonUIState> = MutableStateFlow(AddPersonUIState()),
): AddPersonViewModel {
  val viewModel = mockk<AddPersonViewModel>(relaxed = true)
  every { viewModel.uiState } returns state
  every { viewModel.personCaptureRequests } returns emptyFlow()
  every { viewModel.personAdded } returns emptyFlow()
  return viewModel
}
