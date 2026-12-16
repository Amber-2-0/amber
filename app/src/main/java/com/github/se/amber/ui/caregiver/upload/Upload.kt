// Written by Lou-Anne Maier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver.upload

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayBoxWithIconText
import com.github.se.amber.ui.caregiver.DisplayCaregiverSection
import com.github.se.amber.ui.caregiver.DisplayCaregiverTitle
import com.github.se.amber.ui.caregiver.upload.UploadTestTags.UPLOAD_AUDIO_BUTTON
import com.github.se.amber.ui.caregiver.upload.UploadTestTags.UPLOAD_PICTURE_BUTTON
import com.github.se.amber.ui.navigation.AmberTopBar
import com.github.se.amber.ui.navigation.BottomNavigationMenu
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.CaregiverTab
import com.github.se.amber.ui.navigation.CaregiverTab.Companion.caregiverTabs
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_BIG
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.utils.PopupDialogForErrors

object UploadTestTags {
  const val TITLE = "upload_title"
  const val ADD_SECTION = "upload_add_section"
  const val SEE_SECTION = "upload_see_section"
  const val UPLOAD_PICTURE_BUTTON = "upload_picture_button"
  const val UPLOAD_AUDIO_BUTTON = "upload_audio_button"
  const val UPLOAD_TEXT_BUTTON = "upload_text_button"
  const val SEE_PICTURE_BUTTON = "upload_see_picture_button"
  const val SEE_AUDIO_BUTTON = "upload_see_audio_button"
  const val SEE_TEXT_BUTTON = "upload_see_text_button"
}

/**
 * Displays the caregiver upload menu for picture, audio and text stories along with bottom
 * navigation.
 *
 * @param viewModel view model that stores the upload screen state.
 * @param onUploadPictureClick callback invoked when picture upload is selected.
 * @param onUploadAudioClick callback invoked when audio upload is selected.
 * @param onUploadTextClick callback invoked when text upload is selected.
 * @param onSeePictureClick callback invoked when viewing uploaded pictures is selected.
 * @param onSeeAudioClick callback invoked when viewing uploaded audios is selected.
 * @param onSeeTextClick callback invoked when viewing uploaded texts is selected.
 * @param onTabSelected callback invoked when a bottom navigation tab is selected.
 */
@Composable
fun UploadScreen(
    viewModel: UploadViewModel = viewModel(),
    onUploadPictureClick: () -> Unit = {},
    onUploadAudioClick: () -> Unit = {},
    onUploadTextClick: () -> Unit = {},
    onSeePictureClick: () -> Unit = {},
    onSeeAudioClick: () -> Unit = {},
    onSeeTextClick: () -> Unit = {},
    onTabSelected: (Tab) -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  uiState.errorMsgRes?.let { errorMsgRes ->
    PopupDialogForErrors(
        errorMsgRes = errorMsgRes,
        onDismiss = viewModel::clearErrorMsg,
        isPatient = false,
    )
  }

  Scaffold(
      topBar = {
        AmberTopBar {
          DisplayCaregiverTitle(
              modifier = Modifier.testTag(UploadTestTags.TITLE),
              title = stringResource(R.string.uploadTitle),
          )
        }
      },
      bottomBar = {
        BottomNavigationMenu(
            selectedTab = CaregiverTab.Upload,
            onTabSelected = onTabSelected,
            tabs = caregiverTabs,
            modifier = Modifier.testTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU),
        )
      },
      content = { paddingValues ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(CAREGIVER_PADDING_MEDIUM),
            verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_BIG),
        ) {
          DisplayCaregiverSection(
              title = stringResource(R.string.uploadSectionAdd),
              titleTestTag = UploadTestTags.ADD_SECTION,
          ) {
            DisplayBoxWithIconText(
                modifier = Modifier.testTag(UPLOAD_PICTURE_BUTTON),
                icon = Icons.Outlined.PhotoCamera,
                text = stringResource(R.string.uploadChoosePicture),
                contentDescription = stringResource(R.string.uploadChoosePictureIcon),
                style = MaterialTheme.typography.labelLarge,
                onClick = { onUploadPictureClick() },
            )
            DisplayBoxWithIconText(
                modifier = Modifier.testTag(UPLOAD_AUDIO_BUTTON),
                icon = Icons.Outlined.Mic,
                text = stringResource(R.string.uploadChooseAudio),
                contentDescription = stringResource(R.string.uploadChooseAudioIcon),
                style = MaterialTheme.typography.labelLarge,
                onClick = { onUploadAudioClick() },
            )
            DisplayBoxWithIconText(
                modifier = Modifier.testTag(UploadTestTags.UPLOAD_TEXT_BUTTON),
                icon = Icons.Outlined.Description,
                text = stringResource(R.string.uploadChooseText),
                contentDescription = stringResource(R.string.uploadChooseTextIcon),
                style = MaterialTheme.typography.labelLarge,
                onClick = { onUploadTextClick() },
            )
          }
          DisplayCaregiverSection(
              title = stringResource(R.string.uploadSectionSee),
              titleTestTag = UploadTestTags.SEE_SECTION,
          ) {
            DisplayBoxWithIconText(
                modifier = Modifier.testTag(UploadTestTags.SEE_PICTURE_BUTTON),
                icon = Icons.Outlined.PhotoLibrary,
                text = stringResource(R.string.uploadSeePictures),
                contentDescription = stringResource(R.string.uploadSeePicturesIcon),
                style = MaterialTheme.typography.labelLarge,
                onClick = { onSeePictureClick() },
            )
            DisplayBoxWithIconText(
                modifier = Modifier.testTag(UploadTestTags.SEE_AUDIO_BUTTON),
                icon = Icons.Outlined.PlayArrow,
                text = stringResource(R.string.uploadSeeAudios),
                contentDescription = stringResource(R.string.uploadSeeAudiosIcon),
                style = MaterialTheme.typography.labelLarge,
                onClick = { onSeeAudioClick() },
            )
            DisplayBoxWithIconText(
                modifier = Modifier.testTag(UploadTestTags.SEE_TEXT_BUTTON),
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                text = stringResource(R.string.uploadSeeTexts),
                contentDescription = stringResource(R.string.uploadSeeTextsIcon),
                style = MaterialTheme.typography.labelLarge,
                onClick = { onSeeTextClick() },
            )
          }
        }
      },
  )
}

/**
 * Compatibility wrapper for screens that still call [DisplayButton]. Navigation rows should use
 * [DisplayBoxWithIconText] (icon in a circle, trailing chevron). Decision buttons should use
 * [com.github.se.amber.ui.caregiver.DisplayCaregiverButton] with no icon. To be removed when no
 * more screens use it.
 *
 * @param modifier modifier applied to the button.
 * @param icon icon displayed in the leading circle.
 * @param text button label.
 * @param description accessibility description for [icon].
 * @param onClick callback invoked when the button is pressed.
 */
@Composable
fun DisplayButton(
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Description,
    text: String = "",
    description: String = stringResource(R.string.caregiverButtonDefaultText),
    onClick: () -> Unit = {},
) {
  DisplayBoxWithIconText(
      modifier = modifier,
      onClick = onClick,
      icon = icon,
      contentDescription = description,
      text = text,
      style = MaterialTheme.typography.labelLarge,
  )
}

/** Preview of [UploadScreen] using the Amber application theme. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun UploadScreenPreview() {
  AmberAppTheme(dynamicColor = false) { UploadScreen() }
}

/** Preview of [UploadScreen] in dark mode. */
@Preview(
    showBackground = true,
    showSystemUi = true,
    name = "Upload menu dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
internal fun UploadScreenDarkPreview() {
  AmberAppTheme(dynamicColor = false, darkTheme = true) { UploadScreen() }
}
