// Written by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.common.seeMedias.texts

import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.media.MediaRepository
import com.github.se.amber.data.media.MediaRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.common.seeMedias.medias.SeeGeneralMediasErrors
import com.github.se.amber.ui.common.seeMedias.medias.SeeGeneralMediasViewModel

/** Error message resources used by the texts ViewModel, passed to [SeeGeneralMediasViewModel]. */
private val textsErrors =
    SeeGeneralMediasErrors(
        loadProfile = R.string.seeTextsErrorLoadProfile,
        noProfile = R.string.seeTextsErrorNoProfile,
        noCircle = R.string.seeTextsErrorNoCircle,
        loadCircle = R.string.seeTextsErrorLoadCircle,
        loadMedia = R.string.seeTextsErrorLoadMedia,
    )

/**
 * Loads the approved text stories of the user's active care circle. All the loading logic is in
 * [SeeGeneralMediasViewModel]: this class only keeps the texts ([filterMedia]) and gives their
 * error messages.
 *
 * @param mediaRepository observes the approved media of the circle.
 * @param circleRepository loads the active care circle.
 * @param profileRepository loads the current user's profile (patient or caregiver).
 * @param activeCircleRepository tells which care circle of the user is currently active.
 */
class SeeTextsViewModel(
    mediaRepository: MediaRepository = MediaRepositoryProvider.default.repository,
    circleRepository: CareCircleRepository = CareCircleRepositoryProvider.default.repository,
    profileRepository: ProfileRepository = ProfileRepositoryProvider.default.repository,
    activeCircleRepository: ActiveCircleRepository =
        ActiveCircleRepositoryProvider.default.repository,
) :
    SeeGeneralMediasViewModel<MediaItem.Text>(
        mediaRepository = mediaRepository,
        circleRepository = circleRepository,
        profileRepository = profileRepository,
        activeCircleRepository = activeCircleRepository,
        errors = textsErrors,
    ) {

  init {
    load()
  }

  /** Keeps only approved [MediaItem.Text] items, in repository order. */
  override fun filterMedia(media: List<MediaItem>): List<MediaItem.Text> =
      media.filterIsInstance<MediaItem.Text>()
}
