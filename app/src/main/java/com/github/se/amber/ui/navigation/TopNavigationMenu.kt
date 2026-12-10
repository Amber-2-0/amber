// Written by Lou-Anne Maier.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.navigation

//noinspection UsingMaterialAndMaterial3Libraries

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayCaregiverTitle
import com.github.se.amber.ui.patient.DisplayPatientTitle
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS

/** Stable tags for the top bar, its action label, the back control, and the divider. */
object TopNavigationMenuTestTags {
  const val TOP_NAVIGATION_MENU = "TopNavigationMenu_test_tag_menu"
  const val TITLE = "TopNavigationMenu_test_tag_title"
  const val BACK_BUTTON = "TopNavigationMenu_test_tag_back_button"
  const val DIVIDER = "TopNavigationMenu_test_tag_divider"
}

/**
 * Label shown in [TopNavigationMenu]. The click itself is [TopNavigationMenu]'s `onBackClick`; this
 * enum only chooses the words.
 *
 * @property label Text shown in the bar, as a string resource.
 */
enum class TopNavigationAction(@param:StringRes val label: Int) {
  CANCEL(R.string.navigationCancel),
  GO_BACK(R.string.navigationGoBack),
  SIGN_OUT(R.string.navigationSignOut),
}

/**
 * Top bar with a back arrow, an action label, and a divider.
 *
 * The bar background is `background`. The title and back icon use `secondary`. Callers on a
 * top-level destination should not show this bar; the back action there is easy to confuse with
 * leaving the app.
 *
 * @param modifier Modifier applied to the column that holds the bar and the divider.
 * @param action Label displayed in the bar.
 * @param onBackClick Called when the back arrow is tapped.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopNavigationMenu(
    modifier: Modifier = Modifier,
    action: TopNavigationAction = TopNavigationAction.CANCEL,
    onBackClick: () -> Unit = {},
) {
  Column(
      modifier = modifier.fillMaxWidth().testTag(TopNavigationMenuTestTags.TOP_NAVIGATION_MENU)
  ) {
    TopAppBar(
        title = {
          Text(
              text = stringResource(action.label),
              modifier = Modifier.testTag(TopNavigationMenuTestTags.TITLE),
              style = MaterialTheme.typography.titleLarge,
          )
        },
        navigationIcon = {
          IconButton(
              onClick = onBackClick,
              modifier = Modifier.testTag(TopNavigationMenuTestTags.BACK_BUTTON),
          ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.navigationBack),
            )
          }
        },
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = MaterialTheme.colorScheme.secondary,
                navigationIconContentColor = MaterialTheme.colorScheme.secondary,
            ),
    )
    HorizontalDivider(
        modifier = Modifier.testTag(TopNavigationMenuTestTags.DIVIDER),
        thickness = DIVIDER_THICKNESS,
        color = MaterialTheme.colorScheme.outline,
    )
  }
}

/** Stable tags for [CancelTopBar]. */
object CancelTopBarTestTags {
  const val TITLE = "cancel_top_bar_title"
}

/**
 * Top bar of the screens that can be left: the navigation menu, then the centered title. The menu
 * says Cancel by default; screens that only return to the previous screen pass
 * [TopNavigationAction.GO_BACK]. [showCancel] hides the menu (e.g. while an account is being
 * deleted); the status-bar padding keeps the title below the system bar either way. [showTitle]
 * hides the title itself, so its padding does not keep the bar tall (e.g. while the patient is
 * being guided).
 *
 * @param modifier Modifier applied to the outer column.
 * @param title Text shown under the navigation menu.
 * @param titleTestTag Test tag applied to the title.
 * @param isPatient When true, uses the patient title style; otherwise the caregiver title.
 * @param showCancel When false, hides [TopNavigationMenu] (e.g. during account deletion).
 * @param showTitle When false, hides the title (e.g. while the patient is being guided).
 * @param action Label of the navigation menu: [TopNavigationAction.CANCEL] when the user abandons
 *   an upload or a form, [TopNavigationAction.GO_BACK] when the screen only returns.
 * @param onBackClick Called when the back arrow is tapped.
 */
@Composable
fun CancelTopBar(
    modifier: Modifier = Modifier,
    title: String = "",
    titleTestTag: String = CancelTopBarTestTags.TITLE,
    isPatient: Boolean = false,
    showCancel: Boolean = true,
    showTitle: Boolean = true,
    action: TopNavigationAction = TopNavigationAction.CANCEL,
    onBackClick: () -> Unit = {},
) {
  Column(
      modifier = modifier.fillMaxWidth().statusBarsPadding().padding(CAREGIVER_PADDING_SMALL),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    if (showCancel) {
      TopNavigationMenu(action = action, onBackClick = onBackClick)
    }
    if (showTitle) {
      if (isPatient) {
        DisplayPatientTitle(title = title, testTag = titleTestTag)
      } else {
        DisplayCaregiverTitle(modifier = Modifier.testTag(titleTestTag), title = title)
      }
    }
  }
}

/** Preview of [TopNavigationMenu] using the Amber application theme. */
@Preview(showBackground = true)
@Composable
internal fun TopNavigationMenuPreview() {
  // Omit [action] so the default CANCEL branch is exercised by preview/tests.
  AmberAppTheme(dynamicColor = false) { TopNavigationMenu() }
}

/** Preview of [CancelTopBar] using the Amber application theme. */
@Preview
@Composable
internal fun CancelTopBarPreview() {
  AmberAppTheme(dynamicColor = false) { CancelTopBar(title = "Title") }
}
