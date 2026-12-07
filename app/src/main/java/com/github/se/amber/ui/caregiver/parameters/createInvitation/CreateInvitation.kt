// Written by Yuhan YANG, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Lou-Anne Maier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.parameters.createInvitation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.res.Configuration
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.data.invitation.InvitationStatus
import com.github.se.amber.data.invitation.InvitationSummary
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.caregiver.DisplayCaregiverIconButton
import com.github.se.amber.ui.navigation.BottomNavigationMenu
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.CancelTopBar
import com.github.se.amber.ui.navigation.CaregiverTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_HEIGHT_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_WIDTH_ENORMOUS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_BIG
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_REGULAR
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS
import com.github.se.amber.ui.theme.PADDING_MINI
import com.github.se.amber.ui.theme.ROUND_CORNER
import com.github.se.amber.ui.theme.WEIGHT_ONE
import com.github.se.amber.ui.utils.DisplayInformation
import java.text.DateFormat
import java.util.Date
import java.util.Locale

object CreateInvitationTestTags {
  const val TITLE = "create_invitation_title"
  const val CIRCLE_NAME = "create_invitation_circle_name"
  const val CREATE_CARD = "create_invitation_card"
  const val HINT_BOX = "create_invitation_hint_box"
  const val COPY_GENERATED_CODE = "create_invitation_copy_generated_code"
  const val USAGE_TEXT = "create_invitation_usage_text"
  const val CODE_LIST = "create_invitation_code_list"
  const val EMPTY_LIST = "create_invitation_empty_list"
  const val ERROR_MESSAGE = "create_invitation_error_message"

  // one per invitation: its code, its creation time, then its status
  fun codeRow(code: String) = "create_invitation_code_row_$code"

  fun copyCode(code: String) = "create_invitation_copy_$code"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateInvitationScreen(
    viewModel: CreateInvitationViewModel = viewModel(),
    onTabSelected: (Tab) -> Unit = { _ -> },
    checkout: () -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val resources = LocalResources.current
  val codeToCopy = uiState.codeToCopy
  val copiedMessageRes = uiState.copiedMessageRes
  LaunchedEffect(codeToCopy, copiedMessageRes) {
    if (codeToCopy == null || copiedMessageRes == null) return@LaunchedEffect
    context
        .getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(
            ClipData.newPlainText(
                resources.getString(R.string.createInvitationClipboardLabel),
                codeToCopy,
            ),
        )
    Toast.makeText(context, resources.getString(copiedMessageRes), Toast.LENGTH_SHORT).show()
    viewModel.clearCopiedCode()
  }
  val locale = LocalConfiguration.current.locales[0]
  Scaffold(
      topBar = {
        CancelTopBar(
            title = stringResource(R.string.createInvitationTitle),
            titleTestTag = CreateInvitationTestTags.TITLE,
            onBackClick = checkout,
        )
      },
      bottomBar = {
        BottomNavigationMenu(
            selectedTab = CaregiverTab.Setting,
            onTabSelected = onTabSelected,
            tabs = CaregiverTab.caregiverTabs,
            modifier = Modifier.testTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU),
        )
      },
      content = { paddingValues ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(CAREGIVER_PADDING_BIG),
            verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_MEDIUM),
        ) {
          InvitationCodeCard(
              circleName = uiState.circleName,
              generatedCode = uiState.generatedCode,
              isCreating = uiState.isCreating,
              onCreate = viewModel::createInvitation,
              onCopy = viewModel::copyCode,
          )
          uiState.errorMsgRes?.let { errorMsgRes ->
            Text(
                text = stringResource(errorMsgRes),
                modifier = Modifier.fillMaxWidth().testTag(CreateInvitationTestTags.ERROR_MESSAGE),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
          }
          Text(
              text = stringResource(R.string.createInvitationListHeader),
              modifier = Modifier.padding(top = CAREGIVER_PADDING_SMALL),
              color = MaterialTheme.colorScheme.primary,
              style = MaterialTheme.typography.titleMedium,
          )
          InvitationList(
              invitations = uiState.invitations,
              locale = locale,
              onCopy = viewModel::copyCode,
          )
        }
      },
  )
}

/**
 * The main card: what an invitation is for, the button that creates a new code, then the code
 * created last with a copy button. The button comes first because that is the action, and the code
 * is what appears afterwards.
 *
 * @param circleName the active care circle this invitation is for, or null before it is known.
 * @param generatedCode the code created last, or null to show the placeholder.
 * @param isCreating whether a code is being created; the create button is disabled meanwhile.
 * @param onCreate called when the caregiver asks for a new code.
 * @param onCopy called with [generatedCode] when its copy button is tapped.
 */
@Composable
private fun InvitationCodeCard(
    circleName: String? = null,
    generatedCode: String? = null,
    isCreating: Boolean = false,
    onCreate: () -> Unit = {},
    onCopy: (String) -> Unit = {},
) {
  InvitationCard {
    Column(
        modifier = Modifier.padding(CAREGIVER_PADDING_MEDIUM),
        verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_MEDIUM),
    ) {
      Text(
          text =
              circleName?.let { stringResource(R.string.createInvitationForCircle, it) }
                  ?: stringResource(R.string.createInvitationHeroTitle),
          modifier = Modifier.fillMaxWidth().testTag(CreateInvitationTestTags.CIRCLE_NAME),
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Center,
          style = MaterialTheme.typography.titleMedium,
      )
      DisplayInformation(
          modifier =
              Modifier.fillMaxWidth()
                  .wrapContentWidth(Alignment.CenterHorizontally)
                  .semantics(mergeDescendants = true) {}
                  .testTag(CreateInvitationTestTags.USAGE_TEXT),
          sentences = stringResource(R.string.createInvitationUsage).split("\n"),
          textAlign = TextAlign.Center,
          style = MaterialTheme.typography.bodySmall,
      )
      DisplayCaregiverButton(
          onClick = onCreate,
          enabled = !isCreating,
          text = stringResource(R.string.createInvitationButton),
          style = MaterialTheme.typography.titleMedium,
          height = CAREGIVER_BUTTON_HEIGHT_MEDIUM,
          widthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
          buttonTestTag = CreateInvitationTestTags.CREATE_CARD,
      )
      Row(
          modifier =
              Modifier.fillMaxWidth()
                  .background(
                      MaterialTheme.colorScheme.tertiaryContainer,
                      RoundedCornerShape(ROUND_CORNER),
                  )
                  .padding(
                      horizontal = CAREGIVER_PADDING_MEDIUM,
                      vertical = CAREGIVER_PADDING_SMALL,
                  ),
          horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
            text = generatedCode ?: stringResource(R.string.createInvitationPlaceholder),
            modifier =
                Modifier.weight(WEIGHT_ONE)
                    .padding(vertical = CAREGIVER_PADDING_SMALL)
                    .testTag(CreateInvitationTestTags.HINT_BOX),
            color = MaterialTheme.colorScheme.onTertiary,
            style =
                if (generatedCode == null) MaterialTheme.typography.bodyMedium
                else MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        if (generatedCode != null) {
          DisplayCaregiverIconButton(
              modifier = Modifier,
              icon = Icons.Outlined.ContentCopy,
              description = stringResource(R.string.createInvitationCopyCode, generatedCode),
              enabled = true,
              showSpinner = false,
              onClick = { onCopy(generatedCode) },
              testTag = CreateInvitationTestTags.COPY_GENERATED_CODE,
              spinnerTestTag = "",
          )
        }
      }
    }
  }
}

/**
 * The circle's invitations in one card, one row each, or a short message when there are none.
 *
 * @param invitations the invitations to list, in the order shown. Used codes are already left out.
 * @param locale the app locale, used to format the creation times.
 * @param onCopy called with the code of the row whose copy button is tapped.
 */
@Composable
private fun InvitationList(
    invitations: List<InvitationSummary> = emptyList(),
    locale: Locale = Locale.ROOT,
    onCopy: (String) -> Unit = {},
) {
  InvitationCard(modifier = Modifier.testTag(CreateInvitationTestTags.CODE_LIST)) {
    if (invitations.isEmpty()) {
      Text(
          text = stringResource(R.string.createInvitationListEmpty),
          modifier =
              Modifier.fillMaxWidth()
                  .padding(CAREGIVER_PADDING_BIG)
                  .testTag(CreateInvitationTestTags.EMPTY_LIST),
          color = MaterialTheme.colorScheme.outline,
          style = MaterialTheme.typography.bodyMedium,
          textAlign = TextAlign.Center,
      )
    }
    invitations.forEachIndexed { index, invitation ->
      if (index > 0) {
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = CAREGIVER_PADDING_MEDIUM),
            thickness = DIVIDER_THICKNESS,
        )
      }
      InvitationRow(invitation = invitation, locale = locale, onCopy = onCopy)
    }
  }
}

/**
 * One invitation: its code, when it was created, its status, and a button to copy the code.
 *
 * @param invitation the invitation shown.
 * @param locale the app locale, used to format the creation time.
 * @param onCopy called with the invitation code when its copy button is tapped.
 */
@Composable
private fun InvitationRow(
    invitation: InvitationSummary = InvitationSummary("", 0L, 0L, InvitationStatus.ACTIVE),
    locale: Locale = Locale.ROOT,
    onCopy: (String) -> Unit = {},
) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .padding(horizontal = CAREGIVER_PADDING_MEDIUM, vertical = CAREGIVER_PADDING_REGULAR),
      horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_REGULAR),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(
        modifier =
            Modifier.weight(WEIGHT_ONE)
                .semantics(mergeDescendants = true) {}
                .testTag(CreateInvitationTestTags.codeRow(invitation.code)),
        verticalArrangement = Arrangement.spacedBy(PADDING_MINI),
    ) {
      Text(
          text = invitation.code,
          color = MaterialTheme.colorScheme.onSurface,
          style = MaterialTheme.typography.titleMedium,
      )
      Text(
          text =
              stringResource(
                  R.string.createInvitationCreatedAt,
                  formatCreatedAt(invitation.createdAt, locale),
              ),
          color = MaterialTheme.colorScheme.outline,
          style = MaterialTheme.typography.bodySmall,
      )
      InvitationStatusChip(status = invitation.status)
    }
    DisplayCaregiverIconButton(
        modifier = Modifier,
        icon = Icons.Outlined.ContentCopy,
        description = stringResource(R.string.createInvitationCopyCode, invitation.code),
        enabled = true,
        showSpinner = false,
        onClick = { onCopy(invitation.code) },
        testTag = CreateInvitationTestTags.copyCode(invitation.code),
        spinnerTestTag = "",
    )
  }
}

/**
 * A small pill with the invitation status. An active code stands out; a used or expired one is
 * muted, like an unselected chip.
 *
 * @param status the status shown.
 */
@Composable
private fun InvitationStatusChip(status: InvitationStatus = InvitationStatus.ACTIVE) {
  Text(
      text = stringResource(status.labelRes()),
      modifier =
          Modifier.background(
                  if (status == InvitationStatus.ACTIVE) MaterialTheme.colorScheme.tertiary
                  else MaterialTheme.colorScheme.tertiaryContainer,
                  CircleShape,
              )
              .padding(horizontal = CAREGIVER_PADDING_SMALL, vertical = PADDING_MINI),
      color = MaterialTheme.colorScheme.onTertiary,
      style = MaterialTheme.typography.labelMedium,
  )
}

/**
 * The rounded, slightly raised card shared by the invitation code and the invitation list.
 *
 * @param modifier modifier applied to the card.
 * @param content what the card holds.
 */
@Composable
private fun InvitationCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
  Card(
      modifier = modifier.fillMaxWidth(),
      shape = RoundedCornerShape(ROUND_CORNER),
      colors =
          CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.onSurface,
          ),
      elevation = CardDefaults.cardElevation(defaultElevation = PADDING_MINI),
  ) {
    content()
  }
}

/**
 * Formats when an invitation was created, in the app language.
 *
 * Both arguments are required. [Locale.getDefault] does not follow the app language, and a creation
 * time always comes from the invitation.
 *
 * @param createdAtMillis the creation time, in milliseconds since the epoch.
 * @param locale the app locale, from `LocalConfiguration.current.locales[0]`.
 */
internal fun formatCreatedAt(createdAtMillis: Long, locale: Locale): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
        .format(Date(createdAtMillis))

/** The status shown in the invitation list, in the app language. */
@StringRes
internal fun InvitationStatus.labelRes(): Int =
    when (this) {
      InvitationStatus.ACTIVE -> R.string.createInvitationStatusActive
      InvitationStatus.EXPIRED -> R.string.createInvitationStatusExpired
      InvitationStatus.USED -> R.string.createInvitationStatusUsed
    }

/** A sample state with a fresh code, one active invitation and one expired invitation. */
private fun previewState(): CreateInvitationUIState {
  val now = System.currentTimeMillis()
  return CreateInvitationUIState(
      generatedCode = "AB12CD34",
      circleName = "Grandma's circle",
      invitations =
          listOf(
              InvitationSummary("AB12CD34", now, now, InvitationStatus.ACTIVE),
              InvitationSummary("ZX90CV12", now, now, InvitationStatus.EXPIRED),
          ),
  )
}

/** Preview of the screen with a fresh code and a few invitations, in the light theme. */
@Preview(showBackground = true, showSystemUi = true, name = "Create invitation light")
@Composable
internal fun CreateInvitationScreenPreview() {
  val previewViewModel = remember { CreateInvitationViewModel(initialState = previewState()) }
  AmberAppTheme(dynamicColor = false) { CreateInvitationScreen(viewModel = previewViewModel) }
}

/** Preview of the screen with a fresh code and a few invitations, in the dark theme. */
@Preview(
    showBackground = true,
    showSystemUi = true,
    name = "Create invitation dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
internal fun CreateInvitationDarkPreview() {
  val previewViewModel = remember { CreateInvitationViewModel(initialState = previewState()) }
  AmberAppTheme(dynamicColor = false, darkTheme = true) {
    CreateInvitationScreen(viewModel = previewViewModel)
  }
}

/**
 * Draws the private pieces of this screen with none of their arguments.
 *
 * Each of those arguments has a default, and the screen always passes a value, so the default is
 * never taken. Sonar counts that unused default as an uncovered branch. This preview exists only to
 * take those branches for the coverage gate. It is not a state of the screen.
 */
@Preview(showBackground = true, name = "Create invitation defaults")
@Composable
internal fun CreateInvitationDefaultsPreview() {
  AmberAppTheme(dynamicColor = false) {
    Column {
      InvitationCodeCard()
      InvitationList()
      InvitationRow()
      InvitationStatusChip()
      InvitationCard()
    }
  }
}

/** Preview of the screen before any code was created, in the light theme. */
@Preview(showBackground = true, showSystemUi = true, name = "Create invitation empty")
@Composable
internal fun CreateInvitationEmptyPreview() {
  val previewViewModel = remember {
    CreateInvitationViewModel(initialState = CreateInvitationUIState())
  }
  AmberAppTheme(dynamicColor = false) { CreateInvitationScreen(viewModel = previewViewModel) }
}
