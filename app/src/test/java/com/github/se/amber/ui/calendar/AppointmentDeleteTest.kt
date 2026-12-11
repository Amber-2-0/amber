// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import android.content.res.Configuration
import android.content.res.Resources
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.se.amber.R
import com.github.se.amber.ui.calendar.AppointmentDeleteTestTags.BODY
import com.github.se.amber.ui.calendar.AppointmentDeleteTestTags.CANCEL_BUTTON
import com.github.se.amber.ui.calendar.AppointmentDeleteTestTags.CONFIRM_BUTTON
import com.github.se.amber.ui.calendar.AppointmentDeleteTestTags.DIALOG
import com.github.se.amber.ui.calendar.AppointmentDeleteTestTags.ERROR
import com.github.se.amber.ui.calendar.AppointmentDeleteTestTags.ONLY_THIS_ONE_BUTTON
import com.github.se.amber.ui.calendar.AppointmentDeleteTestTags.WHOLE_SERIES_BUTTON
import com.github.se.amber.ui.theme.AmberAppTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests [AppointmentDeletePopup]: the choices offered for a series and for a one-off appointment,
 * the clicks it reports, the disabled state while deleting, and the error.
 */
@RunWith(RobolectricTestRunner::class)
class AppointmentDeleteTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val resources: Resources
    get() = composeTestRule.activity.resources

  private fun tag(tag: String) = composeTestRule.onNodeWithTag(tag)

  private val rhythm = "every 2 weeks"
  private val occurrence = "Only this one"

  /** Calls made by the popup, by name. */
  private val calls = mutableListOf<String>()

  private fun setPopup(
      repeatRhythm: String? = rhythm,
      occurrence: String? = this.occurrence,
      isDeleting: Boolean = false,
      errorMsgRes: Int? = null,
  ) {
    composeTestRule.setContent {
      AmberAppTheme {
        AppointmentDeletePopup(
            title = TITLE,
            repeatRhythm = repeatRhythm,
            occurrence = occurrence,
            isDeleting = isDeleting,
            errorMsgRes = errorMsgRes,
            onCancelOccurrence = { calls += "occurrence" },
            onDeleteAll = { calls += "all" },
            onDismiss = { calls += "dismiss" },
        )
      }
    }
  }

  // ---------- Series ----------

  @Test
  fun aSeriesOffersTheOccurrenceAndTheWholeSeries() {
    setPopup()
    tag(DIALOG).assertIsDisplayed()
    tag(BODY)
        .assertTextEquals(
            resources.getString(R.string.appointmentDeleteBodyRepeating, TITLE, rhythm)
        )
    tag(ONLY_THIS_ONE_BUTTON).assertTextEquals(occurrence)
    tag(WHOLE_SERIES_BUTTON)
        .assertTextEquals(resources.getString(R.string.appointmentDeleteWholeSeries))
    tag(CONFIRM_BUTTON).assertDoesNotExist()
    tag(ERROR).assertDoesNotExist()
  }

  @Test
  fun eachChoiceOfASeriesIsReported() {
    setPopup()
    tag(ONLY_THIS_ONE_BUTTON).performClick()
    tag(WHOLE_SERIES_BUTTON).performClick()
    assertEquals(listOf("occurrence", "all"), calls)
  }

  // ---------- One-off ----------

  @Test
  fun aOneOffOnlyAsksToConfirm() {
    setPopup(repeatRhythm = null)
    tag(BODY).assertTextEquals(resources.getString(R.string.appointmentDeleteBodyOnce, TITLE))
    tag(ONLY_THIS_ONE_BUTTON).assertDoesNotExist()
    tag(WHOLE_SERIES_BUTTON).assertDoesNotExist()
    tag(CONFIRM_BUTTON).assertTextEquals(resources.getString(R.string.appointmentDetailsDelete))
    tag(CONFIRM_BUTTON).performClick()
    assertEquals(listOf("all"), calls)
  }

  // ---------- Leaving, deleting and errors ----------

  @Test
  fun cancelAndTheCloseIconDismissWithoutDeleting() {
    setPopup()
    tag(CANCEL_BUTTON).performClick()
    composeTestRule
        .onNodeWithContentDescription(resources.getString(R.string.popupDialogClose))
        .performClick()
    assertEquals(listOf("dismiss", "dismiss"), calls)
  }

  @Test
  fun whileDeletingThePopupCannotBeLeft() {
    setPopup(isDeleting = true)
    tag(ONLY_THIS_ONE_BUTTON).assertIsNotEnabled().performClick()
    tag(WHOLE_SERIES_BUTTON).assertIsNotEnabled().performClick()
    tag(CANCEL_BUTTON).assertIsNotEnabled().performClick()
    composeTestRule
        .onNodeWithContentDescription(resources.getString(R.string.popupDialogClose))
        .performClick()
    assertEquals(emptyList<String>(), calls)
    tag(DIALOG).assertIsDisplayed()
  }

  @Test
  fun whileDeletingAOneOffItsButtonIsDisabled() {
    setPopup(repeatRhythm = null, isDeleting = true)
    tag(CONFIRM_BUTTON).assertIsNotEnabled().performClick()
    assertEquals(emptyList<String>(), calls)
  }

  @Test
  fun theErrorIsShownUnderTheButtons() {
    setPopup(errorMsgRes = R.string.appointmentDetailsErrorDelete)
    tag(ERROR).assertTextEquals(resources.getString(R.string.appointmentDetailsErrorDelete))
  }

  // ---------- Defaults, preview and French ----------

  @Test
  fun popupWithoutParametersAsksToConfirm() {
    composeTestRule.setContent { AmberAppTheme { AppointmentDeletePopup() } }
    tag(BODY).assertTextEquals(resources.getString(R.string.appointmentDeleteBodyOnce, ""))
    // The default callbacks do nothing: the popup stays shown.
    tag(CONFIRM_BUTTON).assertIsEnabled().performClick()
    tag(CANCEL_BUTTON).performClick()
    tag(DIALOG).assertIsDisplayed()
  }

  @Test
  fun previewShowsASeries() {
    composeTestRule.setContent { AppointmentDeletePopupPreview() }
    tag(ONLY_THIS_ONE_BUTTON).assertIsDisplayed()
    tag(WHOLE_SERIES_BUTTON).assertIsDisplayed()
    // The default callbacks do nothing: the popup stays shown.
    tag(ONLY_THIS_ONE_BUTTON).performClick()
    tag(WHOLE_SERIES_BUTTON).performClick()
    tag(DIALOG).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun thePopupIsInFrench() {
    setPopup(repeatRhythm = null)
    assertEquals("fr", resources.configuration.locales[0].language)
    tag(BODY).assertTextEquals(resources.getString(R.string.appointmentDeleteBodyOnce, TITLE))
    tag(CANCEL_BUTTON).assertTextEquals(resources.getString(R.string.navigationCancel))
    // The texts shown differ from the English ones, so they are really translated.
    val english = englishResources()
    assertNotEquals(
        english.getString(R.string.appointmentDeleteBodyOnce, TITLE),
        resources.getString(R.string.appointmentDeleteBodyOnce, TITLE),
    )
    assertNotEquals(
        english.getString(R.string.navigationCancel),
        resources.getString(R.string.navigationCancel),
    )
  }

  /** The resources of the app in English, whatever the language of the test. */
  private fun englishResources(): Resources {
    val english = Configuration(resources.configuration).apply { setLocale(Locale.ENGLISH) }
    return composeTestRule.activity.createConfigurationContext(english).resources
  }

  private companion object {
    const val TITLE = "Physio"
  }
}
