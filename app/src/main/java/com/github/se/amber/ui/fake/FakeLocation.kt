// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.fake

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.se.amber.data.location.LocationUpdate
import com.github.se.amber.data.location.LocationUpdatesRepository
import com.github.se.amber.data.location.LocationUpdatesRepositoryProvider
import com.github.se.amber.model.location.DevicePosition
import com.github.se.amber.ui.patient.guidance.GuidancePhase
import com.github.se.amber.ui.patient.guidance.GuidanceViewModel
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow

/** Test tag of [FakeArriveButton]. */
const val FAKE_ARRIVE_BUTTON_TAG = "fakeArriveButton"

/**
 * The made-up position of [FakeLocationUpdatesRepository], for the presentation.
 *
 * Priya's home is the saved place the guidance goes to. Save it in the app by searching "SwissTech
 * Hotel": it is a short walk from the start, so the route has a first step to show. Any other place
 * works too: [FakeArriveButton] goes to the exact point stored for the place being guided to.
 */
object FakeLocationValues {
  /**
   * Whether the whole app uses the made-up position instead of the phone's GPS: the guidance, the
   * memories map, and the saved places. False gives the real GPS back.
   */
  const val ENABLED = true

  /**
   * How precise the made-up positions say they are, in meters. Precise enough to guide with, so no
   * position is skipped.
   */
  const val ACCURACY_METERS = 5f

  /** Where the phone is until [FakeArriveButton] is tapped: the SwissTech Convention Center. */
  val START = DevicePosition(lat = 46.52346, lng = 6.56401, accuracyMeters = ACCURACY_METERS)

  /** How often the position is sent again, like a GPS does while the phone stands still. */
  val UPDATE_INTERVAL: Duration = 1.seconds
}

/**
 * A made-up phone position, for the presentation. The location is always allowed and on, and the
 * position is [FakeLocationValues.START] until [moveTo] moves it. It is sent again every
 * [FakeLocationValues.UPDATE_INTERVAL] while collected, so the guidance sees the same position
 * several times in a row, as it needs to count an arrival.
 *
 * @param start where the phone is at first.
 */
class FakeLocationUpdatesRepository(private val start: DevicePosition = FakeLocationValues.START) :
    LocationUpdatesRepository {

  private val position = MutableStateFlow(start)

  /** Where the phone is now. */
  val current: DevicePosition
    get() = position.value

  override fun hasPermission(): Boolean = true

  override fun isLocationEnabled(): Boolean = true

  override fun observeLocation(): Flow<LocationUpdate> = flow {
    while (true) {
      emit(LocationUpdate.Position(position.value))
      delay(FakeLocationValues.UPDATE_INTERVAL)
    }
  }

  /** Moves the phone to [lat], [lng] at once. The next position sent is there. */
  fun moveTo(lat: Double, lng: Double) {
    position.value =
        DevicePosition(lat = lat, lng = lng, accuracyMeters = FakeLocationValues.ACCURACY_METERS)
  }

  /** Moves the phone back to where it started, for the next run of the demo. */
  fun reset() {
    position.value = start
  }
}

/**
 * The made-up position the app uses, or null when [FakeLocationValues.ENABLED] is false, or in
 * tests that pass another one.
 */
internal fun appFakeLocation(): FakeLocationUpdatesRepository? =
    LocationUpdatesRepositoryProvider.default.repository as? FakeLocationUpdatesRepository

/**
 * An invisible square on the guidance screen that makes the patient arrive when tapped, for the
 * presentation. It moves the made-up position to the exact point stored for the place being guided
 * to, so the guidance ends there after two positions, about two seconds. It does nothing when no
 * place is being guided to, or when the app uses the real GPS.
 *
 * Going back to choosing where to go moves the position back to [FakeLocationValues.START], so the
 * demo can be run again.
 *
 * @param viewModel the view model of the guidance screen it sits on.
 * @param modifier places the square. It is 56 dp wide unless the modifier sets a size.
 * @param location the made-up position to move. The app's own by default.
 */
@Composable
fun FakeArriveButton(
    viewModel: GuidanceViewModel,
    modifier: Modifier = Modifier,
    location: FakeLocationUpdatesRepository? = appFakeLocation(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val isChoosing = state.phase == GuidancePhase.Choosing
  LaunchedEffect(isChoosing, location) { if (isChoosing) location?.reset() }
  InvisibleButton(modifier, FAKE_ARRIVE_BUTTON_TAG) {
    val guiding = viewModel.uiState.value.phase as? GuidancePhase.Guiding ?: return@InvisibleButton
    location?.moveTo(guiding.destination.point.lat, guiding.destination.point.lng)
  }
}
