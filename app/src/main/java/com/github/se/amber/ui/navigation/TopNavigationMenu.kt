// Written by Lou-Anne Maier.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.navigation

//noinspection UsingMaterialAndMaterial3Libraries

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayCaregiverTitle
import com.github.se.amber.ui.patient.DisplayPatientTitle
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS
import com.github.se.amber.ui.theme.PADDING_MINI

/** Stable tags for the top bar, its action label, the back control, and the divider. */
object TopNavigationMenuTestTags {
  const val TOP_NAVIGATION_MENU = "TopNavigationMenu_test_tag_menu"
  const val TITLE = "TopNavigationMenu_test_tag_title"
  const val BACK_BUTTON = "TopNavigationMenu_test_tag_back_button"
  const val DIVIDER = "TopNavigationMenu_test_tag_divider"
}

/**
 * Label and icon of the back control in [TopNavigationMenu] and [AmberTopBar]. The click itself is
 * the bar's `onBackClick`; this enum only chooses the words and the icon.
 *
 * @property label Text of the action, as a string resource: shown in [TopNavigationMenu], and the
 *   icon's content description in [AmberTopBar].
 * @property icon Icon drawn by [AmberTopBar]. Signing out has its own icon, so it doesn't look like
 *   a plain "go back".
 */
enum class TopNavigationAction(@param:StringRes val label: Int, val icon: ImageVector) {
  CANCEL(R.string.navigationCancel, Icons.AutoMirrored.Outlined.ArrowBack),
  GO_BACK(R.string.navigationGoBack, Icons.AutoMirrored.Outlined.ArrowBack),
  SIGN_OUT(R.string.navigationSignOut, Icons.AutoMirrored.Outlined.Logout),
}

/**
 * Row with a back arrow, an action label, and a divider. Onboarding screens that have not yet moved
 * to [AmberTopBar] still use this composable directly.
 *
 * The row is one button: the label names the action for TalkBack, and the icon is decorative. Both
 * use `primary`. Callers on a top-level destination should not show this row; the back action there
 * is easy to confuse with leaving the app.
 *
 * @param modifier Modifier applied to the column that holds the row and the divider.
 * @param action Label displayed in the row.
 * @param onBackClick Called when the row is tapped.
 */
@Composable
fun TopNavigationMenu(
    modifier: Modifier = Modifier,
    action: TopNavigationAction = TopNavigationAction.CANCEL,
    onBackClick: () -> Unit = {},
) {
  Column(
      modifier = modifier.fillMaxWidth().testTag(TopNavigationMenuTestTags.TOP_NAVIGATION_MENU)
  ) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(PADDING_MINI)
                .clip(MaterialTheme.shapes.small)
                .minimumInteractiveComponentSize()
                .clickable(role = Role.Button, onClick = onBackClick)
                .padding(CAREGIVER_PADDING_SMALL)
                .testTag(TopNavigationMenuTestTags.BACK_BUTTON),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
          imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
      )
      Text(
          text = stringResource(action.label),
          modifier =
              Modifier.padding(start = CAREGIVER_PADDING_SMALL)
                  .testTag(TopNavigationMenuTestTags.TITLE),
          color = MaterialTheme.colorScheme.primary,
          style = MaterialTheme.typography.titleLarge,
      )
    }
    HorizontalDivider(
        modifier = Modifier.testTag(TopNavigationMenuTestTags.DIVIDER),
        thickness = DIVIDER_THICKNESS,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
  }
}

/** Stable tag for [AmberTopBar]. */
object AmberTopBarTestTags {
  const val TOP_BAR = "amber_top_bar"
}

/**
 * Top bar of every screen: a centered title, with an optional back control on the same row at the
 * left. It shows the icon of its [TopNavigationAction] (an arrow, or a sign-out icon) and keeps the
 * action's label as a content description for TalkBack; there is no visible label beside it.
 *
 * It is as tall as its content, so a long or large title is never cut, and it clears the status
 * bar.
 *
 * @param modifier Modifier applied to the bar.
 * @param action When non-null, shows the back control with the action's icon. Null on a top-level
 *   destination.
 * @param onBackClick Called when the back control is tapped.
 * @param title The screen title, usually `DisplayCaregiverTitle` or `DisplayPatientTitle`.
 */
@Composable
fun AmberTopBar(
    modifier: Modifier = Modifier,
    action: TopNavigationAction? = null,
    onBackClick: () -> Unit = {},
    title: @Composable () -> Unit = {},
) {
  Surface(
      modifier = modifier.fillMaxWidth().testTag(AmberTopBarTestTags.TOP_BAR),
      color = MaterialTheme.colorScheme.background,
      contentColor = MaterialTheme.colorScheme.onBackground,
  ) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                .padding(horizontal = CAREGIVER_PADDING_MEDIUM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      if (action != null) {
        Box(modifier = Modifier.testTag(TopNavigationMenuTestTags.TOP_NAVIGATION_MENU)) {
          IconButton(
              onClick = onBackClick,
              modifier = Modifier.testTag(TopNavigationMenuTestTags.BACK_BUTTON),
          ) {
            Icon(
                imageVector = action.icon,
                contentDescription = stringResource(action.label),
                tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
      // The title gets only the space left by the arrow, so a long title wraps instead of
      // running under it.
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { title() }
      // Same width as the arrow on the other side, so the title stays centered on the screen.
      if (action != null) Box(modifier = Modifier.minimumInteractiveComponentSize())
    }
  }
}

/** Stable tags for [CancelTopBar]. */
object CancelTopBarTestTags {
  const val TITLE = "cancel_top_bar_title"
}

/**
 * [AmberTopBar] of the screens that can be left: a centered title with an optional back arrow on
 * the same row. [showCancel] hides the arrow (e.g. while an account is being deleted); the
 * status-bar padding keeps the title below the system bar either way. [showTitle] hides the title
 * itself, so its padding does not keep the bar tall (e.g. while the patient is being guided).
 *
 * @param modifier Modifier applied to the bar.
 * @param title Text shown in the bar.
 * @param titleTestTag Test tag applied to the title.
 * @param isPatient When true, uses the patient title style; otherwise the caregiver title.
 * @param showCancel When false, hides the back arrow (e.g. during account deletion).
 * @param showTitle When false, hides the title (e.g. while the patient is being guided).
 * @param action When [showCancel] is true, passed to [AmberTopBar] so the back arrow is shown.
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
  AmberTopBar(
      modifier = modifier,
      action = if (showCancel) action else null,
      onBackClick = onBackClick,
  ) {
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

/** Preview of [AmberTopBar] with a back arrow and a title, using the Amber application theme. */
@Preview(showBackground = true)
@Composable
internal fun AmberTopBarPreview() {
  AmberAppTheme(dynamicColor = false) {
    AmberTopBar(action = TopNavigationAction.CANCEL) {
      DisplayCaregiverTitle(title = stringResource(R.string.title_activity_main))
    }
  }
}

/** Preview of [CancelTopBar] using the Amber application theme. */
@Preview
@Composable
internal fun CancelTopBarPreview() {
  AmberAppTheme(dynamicColor = false) { CancelTopBar(title = "Title") }
}
