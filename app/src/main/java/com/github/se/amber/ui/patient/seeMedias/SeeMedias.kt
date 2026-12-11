// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.patient.seeMedias

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayBoxWithIconText
import com.github.se.amber.ui.navigation.AmberTopBar
import com.github.se.amber.ui.navigation.BottomNavigationMenu
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.navigation.PatientTab.Companion.patientTabs
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.patient.DisplayPatientTitle
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.PATIENT_PADDING_MEDIUM

object SeeMediasTestTags {
  const val TITLE = "see_medias_title"
  const val PICTURES_BUTTON = "see_medias_pictures_button"
  const val AUDIOS_BUTTON = "see_medias_audios_button"
  const val TEXTS_BUTTON = "see_medias_texts_button"
}

/**
 * Displays the See Medias menu for picture, audio and text stories.
 *
 * @param viewModel view model that stores the see medias screen state.
 * @param onSeePictureClick callback invoked when see pictures is selected.
 * @param onSeeAudioClick callback invoked when see audio is selected.
 * @param onSeeTextClick callback invoked when see texts is selected.
 * @param onTabSelected callback invoked when one of the tab in the bottomBarMenu is selected
 */
@Composable
fun SeeMediasScreen(
    viewModel: SeeMediasViewModel = viewModel(),
    onSeePictureClick: () -> Unit = {},
    onSeeAudioClick: () -> Unit = {},
    onSeeTextClick: () -> Unit = {},
    onTabSelected: (Tab) -> Unit = {},
) {

  Scaffold(
      topBar = {
        AmberTopBar {
          DisplayPatientTitle(
              title = stringResource(R.string.seeMediasTitle),
              testTag = SeeMediasTestTags.TITLE,
          )
        }
      },
      bottomBar = {
        BottomNavigationMenu(
            Modifier.testTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU),
            selectedTab = PatientTab.SeeMedias,
            onTabSelected = onTabSelected,
            tabs = patientTabs,
        )
      },
      content = { paddingValues ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(PATIENT_PADDING_MEDIUM),
            verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_MEDIUM),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          // The same rows as the caregiver upload menu: an icon in a circle, then the name.
          DisplayBoxWithIconText(
              modifier = Modifier.testTag(SeeMediasTestTags.PICTURES_BUTTON),
              icon = Icons.Outlined.PhotoCamera,
              text = stringResource(R.string.seeMediasPictures),
              style = MaterialTheme.typography.titleLarge,
              onClick = onSeePictureClick,
          )
          DisplayBoxWithIconText(
              modifier = Modifier.testTag(SeeMediasTestTags.AUDIOS_BUTTON),
              icon = Icons.Outlined.Mic,
              text = stringResource(R.string.seeMediasAudios),
              style = MaterialTheme.typography.titleLarge,
              onClick = onSeeAudioClick,
          )
          DisplayBoxWithIconText(
              modifier = Modifier.testTag(SeeMediasTestTags.TEXTS_BUTTON),
              icon = Icons.Outlined.Description,
              text = stringResource(R.string.seeMediasTexts),
              style = MaterialTheme.typography.titleLarge,
              onClick = onSeeTextClick,
          )
        }
      },
  )
}

/** Preview of [SeeMediasScreen] using the Amber application theme. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun SeeMediasScreenPreview() {
  AmberAppTheme(dynamicColor = false) { SeeMediasScreen() }
}
