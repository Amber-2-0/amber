// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.fake

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.data.appointment.reminder.hasNotificationPermission
import com.github.se.amber.ui.calendar.AddAppointmentViewModel
import com.github.se.amber.ui.caregiver.upload.audios.UploadAudioViewModel
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureViewModel
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM

/** Test tag of [FakeNotificationButton]. */
const val FAKE_NOTIFICATION_BUTTON_TAG = "fakeNotificationButton"

/** Test tag of [FakePrefillAppointmentButton]. */
const val FAKE_PREFILL_APPOINTMENT_BUTTON_TAG = "fakePrefillAppointmentButton"

/** Test tag of [FakePrefillPictureButton]. */
const val FAKE_PREFILL_PICTURE_BUTTON_TAG = "fakePrefillPictureButton"

/** Test tag of [FakePrefillAudioButton]. */
const val FAKE_PREFILL_AUDIO_BUTTON_TAG = "fakePrefillAudioButton"

/**
 * An invisible square that shows a made-up appointment reminder when tapped, for the presentation.
 *
 * Without the notification permission, the first tap asks for it and shows the reminder once it is
 * granted.
 *
 * @param modifier places the square. It is [DEFAULT_SIZE] wide unless the modifier sets a size.
 * @param viewModel sends the reminder.
 */
@Composable
fun FakeNotificationButton(
    modifier: Modifier = Modifier,
    viewModel: FakeViewModel = viewModel(factory = FakeViewModel.Factory),
) {
  val context = LocalContext.current
  val send = { viewModel.sendFakeReminder() }
  val launcher =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) send()
      }
  InvisibleButton(modifier, FAKE_NOTIFICATION_BUTTON_TAG) {
    if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission(context)
    ) {
      launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
      send()
    }
  }
}

/**
 * An invisible square that fills the add appointment form with the demo lunch when tapped, for the
 * presentation. See [prefillFakeAppointment] for what it fills.
 *
 * @param viewModel the view model of the add appointment screen it sits on.
 * @param modifier places the square. It is [DEFAULT_SIZE] wide unless the modifier sets a size.
 */
@Composable
fun FakePrefillAppointmentButton(
    viewModel: AddAppointmentViewModel,
    modifier: Modifier = Modifier,
) {
  InvisibleButton(modifier, FAKE_PREFILL_APPOINTMENT_BUTTON_TAG) {
    prefillFakeAppointment(viewModel)
  }
}

/**
 * An invisible square that fills the photo form with the demo values when tapped, for the
 * presentation. See [prefillFakePicture] for what it fills. The photo itself is still taken by
 * hand.
 *
 * @param viewModel the view model of the picture upload screen it sits on.
 * @param modifier places the square. It is [DEFAULT_SIZE] wide unless the modifier sets a size.
 */
@Composable
fun FakePrefillPictureButton(
    viewModel: UploadPictureViewModel,
    modifier: Modifier = Modifier,
) {
  InvisibleButton(modifier, FAKE_PREFILL_PICTURE_BUTTON_TAG) { prefillFakePicture(viewModel) }
}

/**
 * An invisible square that fills the voice form with the demo values when tapped, for the
 * presentation. See [prefillFakeAudio] for what it fills. The recording itself is still made by
 * hand.
 *
 * @param viewModel the view model of the audio upload screen it sits on.
 * @param modifier places the square. It is [DEFAULT_SIZE] wide unless the modifier sets a size.
 */
@Composable
fun FakePrefillAudioButton(
    viewModel: UploadAudioViewModel,
    modifier: Modifier = Modifier,
) {
  InvisibleButton(modifier, FAKE_PREFILL_AUDIO_BUTTON_TAG) { prefillFakeAudio(viewModel) }
}

/**
 * Draws [topBar] with a fake button over its end side, the corner opposite the back arrow.
 *
 * The button is as big as the arrow and as far from the edge, on the same row. It covers the empty
 * space that keeps the title centered, so it never takes a tap meant for the arrow or the title.
 *
 * @param fakeButton the fake button, placed by the modifier it is given.
 * @param topBar the screen's own top bar, which fills the width.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WithFakeButton(fakeButton: @Composable (Modifier) -> Unit, topBar: @Composable () -> Unit) {
  Box {
    topBar()
    fakeButton(
        Modifier.align(Alignment.CenterEnd)
            // Below the status bar, like the bar's own row, so it lines up with the arrow
            .windowInsetsPadding(TopAppBarDefaults.windowInsets)
            .padding(end = CAREGIVER_PADDING_MEDIUM)
            .size(TOP_BAR_SPOT_SIZE)
    )
  }
}

/**
 * A square that draws nothing and has no ripple, so the audience does not see it. Place it over a
 * spot the presenter can find again, for example a corner of a screen.
 *
 * @param modifier places the square. It is [DEFAULT_SIZE] wide unless the modifier sets a size.
 * @param testTag finds the square in tests.
 * @param onClick runs on each tap.
 */
@Composable
internal fun InvisibleButton(modifier: Modifier, testTag: String, onClick: () -> Unit) {
  Box(
      modifier =
          // The first size wins, so a size set by the caller replaces the default
          modifier
              .size(DEFAULT_SIZE)
              .testTag(testTag)
              .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null,
                  onClick = onClick,
              )
  )
}

/** Big enough to hit without looking, small enough to stay out of the way. */
private val DEFAULT_SIZE = 56.dp

/** The size of the top bar's back arrow, so [WithFakeButton] fits the space beside the title. */
private val TOP_BAR_SPOT_SIZE = 48.dp
