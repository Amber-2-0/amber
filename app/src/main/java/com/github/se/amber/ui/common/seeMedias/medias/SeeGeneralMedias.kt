// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.seeMedias.medias

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.media.MediaCard
import com.github.se.amber.ui.navigation.BottomNavigationMenu
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.CancelTopBar
import com.github.se.amber.ui.navigation.CaregiverTab
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.navigation.TopNavigationAction
import com.github.se.amber.ui.patient.DisplayPatientButton
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BORDER_THICKNESS
import com.github.se.amber.ui.theme.PATIENT_BUTTON_WIDTH_BIG
import com.github.se.amber.ui.theme.PATIENT_PADDING_MEDIUM
import com.github.se.amber.ui.theme.PATIENT_PADDING_SMALL
import com.github.se.amber.ui.theme.SURFACE_MEDIUM
import com.github.se.amber.ui.utils.PopupDialogForErrors

/**
 * What differs between two "See medias" screens apart from how one item is drawn: texts and test
 * tags. No parameter has a default value on purpose: each one belongs to a given screen, so a
 * default would let a new screen silently show another screen's text or reuse its test tags. The
 * compiler makes every screen provide all of them.
 *
 * @param titleRes title of the screen.
 * @param retryRes text of the Retry button of the blocking error.
 * @param emptyRes message shown when there is no media of this kind.
 * @param titleTag test tag of the title.
 * @param errorTag test tag of the blocking error message.
 * @param emptyTag test tag of the empty message.
 * @param loadingTag test tag of the loading indicator.
 * @param cardTag test tag of the [MediaCard] below the item with the given media ID.
 */
data class SeeGeneralMediasConfig(
    @param:StringRes val titleRes: Int,
    @param:StringRes val retryRes: Int,
    @param:StringRes val emptyRes: Int,
    val titleTag: String,
    val errorTag: String,
    val emptyTag: String,
    val loadingTag: String,
    val cardTag: (String) -> String,
)

/**
 * Scaffold, loading / blocking error / empty states, error popups and scrollable list shared by the
 * "See medias" screens, for patients and caregivers. Each item is one card: its media
 * ([itemContent]) followed by its [MediaCard].
 *
 * The bottom bar follows the role of the user. The role is only known once the profile is loaded,
 * so the bar is hidden in the Loading state, and in a blocking error that happened before the
 * profile was loaded. Until then the patient layout is used.
 *
 * [uiState], [config] and [itemContent] have no default value on purpose: there is no sensible
 * state to show, no texts that fit every kind of media, and the general screen cannot draw a media
 * by itself. The callbacks do nothing by default, so a caller (or a test) only gives the ones it
 * needs.
 *
 * @param uiState the state to display.
 * @param config texts and test tags of this kind of media.
 * @param onRetry called when the Retry button of the blocking error is pressed.
 * @param onErrorDismissed called when the user closes the popup of the non-blocking error of the
 *   state. The errors of the cards have their own popup state, so they do not call it.
 * @param onBackClick called when the top navigation action is selected.
 * @param onTabSelected called when a bottom navigation tab is selected.
 * @param onPersonClick navigation function called with the id of a related person when its button
 *   is clicked.
 * @param titleArgs format arguments of the title string ([SeeGeneralMediasConfig.titleRes]), for a
 *   title that contains a value such as a name. Empty when the title is a plain text.
 * @param itemContent draws one media; use the given modifier (it carries the common width).
 */
@Composable
fun <T : MediaItem> SeeGeneralMedias(
    uiState: SeeGeneralMediasUIState<T>,
    config: SeeGeneralMediasConfig,
    onRetry: () -> Unit = {},
    onErrorDismissed: () -> Unit = {},
    onBackClick: () -> Unit = {},
    onTabSelected: (Tab) -> Unit = {},
    onPersonClick: (String) -> Unit = {},
    titleArgs: List<Any> = emptyList(),
    itemContent: @Composable (item: T, circle: CareCircle, modifier: Modifier) -> Unit,
) {

  // Non-blocking error message: only Empty and Content can carry one
  val errorMsgRes =
      when (uiState) {
        is SeeGeneralMediasUIState.Content -> uiState.errorMsgRes
        is SeeGeneralMediasUIState.Empty -> uiState.errorMsgRes
        is SeeGeneralMediasUIState.Loading,
        is SeeGeneralMediasUIState.BlockingError -> null
      }

  // Error forwarded by a MediaCard: one popup for the whole list, the first error is kept
  var cardErrorRes by rememberSaveable { mutableStateOf<Int?>(null) }

  // The role is known once the profile is loaded, in every state but Loading, and in a blocking
  // error that happened after it. Until then the patient layout is shown.
  val roleFromState: Boolean? =
      when (uiState) {
        is SeeGeneralMediasUIState.Content -> uiState.isPatient
        is SeeGeneralMediasUIState.Empty -> uiState.isPatient
        is SeeGeneralMediasUIState.BlockingError -> uiState.isPatient
        is SeeGeneralMediasUIState.Loading -> null
      }
  val isRoleKnown = roleFromState != null
  val isPatient = roleFromState ?: true

  // The error of the state has priority, so there is never more than one popup
  (errorMsgRes ?: cardErrorRes)?.let { shownErrorRes ->
    PopupDialogForErrors(
        errorMsgRes = shownErrorRes,
        onDismiss = { if (errorMsgRes != null) onErrorDismissed() else cardErrorRes = null },
        isPatient = isPatient,
    )
  }

  Scaffold(
      topBar = {
        CancelTopBar(
            title = stringResource(config.titleRes, *titleArgs.toTypedArray()),
            titleTestTag = config.titleTag,
            isPatient = isPatient,
            showTitle = isRoleKnown,
            action = TopNavigationAction.GO_BACK,
            onBackClick = onBackClick,
        )
      },
      bottomBar = {
        if (isRoleKnown) {
          BottomNavigationMenu(
              selectedTab = if (isPatient) PatientTab.SeeMedias else CaregiverTab.Upload,
              onTabSelected = onTabSelected,
              tabs = if (isPatient) PatientTab.patientTabs else CaregiverTab.caregiverTabs,
              modifier = Modifier.testTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU),
          )
        }
      },
      content = { paddingValues ->
        when (uiState) {
          is SeeGeneralMediasUIState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize().padding(paddingValues),
                contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator(modifier = Modifier.testTag(config.loadingTag))
            }
          }

          is SeeGeneralMediasUIState.BlockingError -> {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .padding(paddingValues)
                        .padding(PATIENT_PADDING_MEDIUM)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement =
                    Arrangement.spacedBy(PATIENT_PADDING_SMALL, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              DisplayMediaMessage(
                  text = stringResource(uiState.errorMsgRes),
                  textTag = config.errorTag,
                  isError = true,
              )
              if (isPatient) {
                DisplayPatientButton(text = stringResource(config.retryRes), onClick = onRetry)
              } else {
                DisplayCaregiverButton(text = stringResource(config.retryRes), onClick = onRetry)
              }
            }
          }

          is SeeGeneralMediasUIState.Empty -> {
            Box(
                modifier =
                    Modifier.fillMaxSize().padding(paddingValues).padding(PATIENT_PADDING_MEDIUM),
                contentAlignment = Alignment.Center,
            ) {
              DisplayMediaMessage(
                  text = stringResource(config.emptyRes, *titleArgs.toTypedArray()),
                  textTag = config.emptyTag,
              )
            }
          }

          is SeeGeneralMediasUIState.Content -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(paddingValues),
                contentPadding = PaddingValues(PATIENT_PADDING_SMALL),
                verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_MEDIUM),
            ) {
              items(uiState.items, key = { it.id }) { item ->
                // One card per memory, so the media and its date, place and details read as one
                // Gray panel with a black edge (not red), so the infos stay readable
                Surface(
                    modifier = Modifier.testTag(config.cardTag(item.id) + "_panel"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(BORDER_THICKNESS, MaterialTheme.colorScheme.onSurface),
                ) {
                  Column(
                      modifier = Modifier.padding(PATIENT_PADDING_SMALL),
                      verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
                  ) {
                    itemContent(
                        item,
                        uiState.careCircle,
                        Modifier.fillMaxWidth(PATIENT_BUTTON_WIDTH_BIG)
                            .clip(MaterialTheme.shapes.medium),
                    )
                    MediaCard(
                        modifier = Modifier.fillMaxWidth(PATIENT_BUTTON_WIDTH_BIG),
                        media = item,
                        testTag = config.cardTag(item.id),
                        onPersonClick = onPersonClick,
                        onError = { res -> if (cardErrorRes == null) cardErrorRes = res },
                    )
                  }
                }
              }
            }
          }
        }
      },
  )
}

/**
 * A message that replaces the list: an icon above [text], in a tinted card. An error has its own
 * icon and its own tint, so that it is not told from the empty message by its color alone.
 *
 * @param modifier modifier applied to the card.
 * @param text the message.
 * @param textTag test tag of the message.
 * @param isError whether the message is an error.
 */
@Composable
private fun DisplayMediaMessage(
    modifier: Modifier = Modifier,
    text: String = "",
    textTag: String = "",
    isError: Boolean = false,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
      modifier = modifier.fillMaxWidth(),
      shape = MaterialTheme.shapes.large,
      color = if (isError) colorScheme.errorContainer else colorScheme.surfaceContainer,
      contentColor = if (isError) colorScheme.onErrorContainer else colorScheme.onSurface,
  ) {
    Column(
        modifier = Modifier.padding(PATIENT_PADDING_MEDIUM),
        verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Decorative: the text below says the same thing
      Icon(
          imageVector = if (isError) Icons.Outlined.ErrorOutline else Icons.Outlined.Info,
          contentDescription = null,
          modifier = Modifier.size(SURFACE_MEDIUM),
      )
      Text(
          modifier = Modifier.testTag(textTag),
          text = text,
          textAlign = TextAlign.Center,
          style = MaterialTheme.typography.titleLarge,
      )
    }
  }
}

/** Preview of the empty and error messages of [SeeGeneralMedias]. */
@Preview(showBackground = true)
@Composable
internal fun DisplayMediaMessagePreview() {
  AmberAppTheme(dynamicColor = false) {
    Column(
        modifier = Modifier.padding(PATIENT_PADDING_SMALL),
        verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
    ) {
      DisplayMediaMessage(text = "There are no pictures yet.")
      DisplayMediaMessage(text = "Failed to load the media.", isError = true)
    }
  }
}
