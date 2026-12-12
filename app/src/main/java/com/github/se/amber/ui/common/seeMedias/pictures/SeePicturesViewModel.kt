// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.common.seeMedias.pictures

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

/** Error message resources used by the picture ViewModel, passed to [SeeGeneralMediasViewModel]. */
private val picturesErrors =
    SeeGeneralMediasErrors(
        loadProfile = R.string.seePicturesErrorLoadProfile,
        noProfile = R.string.seePicturesErrorNoProfile,
        noCircle = R.string.seePicturesErrorNoCircle,
        loadCircle = R.string.seePicturesErrorLoadCircle,
        loadMedia = R.string.seePicturesErrorLoadMedia,
    )

/**
 * Loads the approved pictures of the user's active care circle. All the loading logic is in
 * [SeeGeneralMediasViewModel]: this class only keeps the pictures ([filterMedia]) and gives their
 * error messages.
 *
 * @param mediaRepository observes the approved media of the circle.
 * @param circleRepository loads the active care circle.
 * @param profileRepository loads the current user's profile (patient or caregiver).
 * @param activeCircleRepository tells which care circle of the user is currently active.
 */
class SeePicturesViewModel(
    mediaRepository: MediaRepository = MediaRepositoryProvider.default.repository,
    circleRepository: CareCircleRepository = CareCircleRepositoryProvider.default.repository,
    profileRepository: ProfileRepository = ProfileRepositoryProvider.default.repository,
    activeCircleRepository: ActiveCircleRepository =
        ActiveCircleRepositoryProvider.default.repository,
) :
    SeeGeneralMediasViewModel<MediaItem.Picture>(
        mediaRepository = mediaRepository,
        circleRepository = circleRepository,
        profileRepository = profileRepository,
        activeCircleRepository = activeCircleRepository,
        errors = picturesErrors,
    ) {

  init {
    load()
  }

  override fun filterMedia(media: List<MediaItem>): List<MediaItem.Picture> =
      media.filterIsInstance<MediaItem.Picture>()
}
