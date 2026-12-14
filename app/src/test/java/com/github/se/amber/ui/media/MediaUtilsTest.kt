// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.media

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.github.se.amber.model.user.Person
import com.github.se.amber.ui.patient.PatientUtilsTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.RELATED_PERSON_BUTTON_MAX_WIDTH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaUtilsTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val testTag = "related_person_test_tag"

  private fun setContent(
      person: Person,
      onClick: (String) -> Unit = {},
      tag: String? = testTag,
      modifier: Modifier = Modifier,
  ) {
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayRelatedPersonButton(
            modifier = modifier,
            person = person,
            onClick = onClick,
            testTag = tag,
        )
      }
    }
  }

  // ---------- DisplayRelatedPersonButton ----------

  @Test
  fun displaysNickname_whenNicknameIsSet() {
    setContent(Person(id = "1", firstName = "Alice", nickname = "Mamie"))

    composeTestRule.onNodeWithTag(testTag).assertTextEquals("Mamie")
  }

  @Test
  fun displaysFirstName_whenNicknameIsNull() {
    setContent(Person(id = "1", firstName = "Alice", nickname = null))

    composeTestRule.onNodeWithTag(testTag).assertTextEquals("Alice")
  }

  @Test
  fun displaysFirstName_whenNicknameIsBlank() {
    setContent(Person(id = "1", firstName = "Alice", nickname = "   "))

    composeTestRule.onNodeWithTag(testTag).assertTextEquals("Alice")
  }

  @Test
  fun click_callsOnClickWithPersonId() {
    var clickedId: String? = null
    setContent(Person(id = "person-42", firstName = "Alice"), onClick = { clickedId = it })

    composeTestRule.onNodeWithTag(testTag).performClick()

    assertEquals("person-42", clickedId)
  }

  @Test
  fun usesDefaultButtonTestTag_whenNoTestTagIsGiven() {
    setContent(Person(id = "1", firstName = "Alice"), tag = null)

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertTextEquals("Alice")
  }

  @Test
  fun person_withCustomModifier_appliesItToTheWholeCell() {
    setContent(
        Person(id = "1", firstName = "Alice"),
        modifier = Modifier.width(150.dp).testTag("cell"),
    )

    composeTestRule.onNodeWithTag("cell").assertWidthIsEqualTo(150.dp)
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun longName_wrapsWithinMaxWidth_andMakesTheButtonTaller() {
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          DisplayRelatedPersonButton(
              person = Person(id = "1", firstName = "Tom"),
              testTag = "short",
          )
          DisplayRelatedPersonButton(
              person = Person(id = "2", firstName = "Jean Baptiste Emmanuel Durand"),
              testTag = "long",
          )
        }
      }
    }

    val short = composeTestRule.onNodeWithTag("short").getUnclippedBoundsInRoot()
    val long = composeTestRule.onNodeWithTag("long").getUnclippedBoundsInRoot()
    assertTrue(long.width <= RELATED_PERSON_BUTTON_MAX_WIDTH)
    assertTrue(long.height > short.height)
  }

  @Test
  fun button_withAllDefaults_usesDefaultTagAndClickDoesNothing() {
    composeTestRule.setContent { AmberAppTheme { DisplayRelatedPersonButton() } }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertExists().performClick()
  }

  @Test
  fun preview_showsTheButton() {
    composeTestRule.setContent { DisplayRelatedPersonButtonPreview() }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertExists()
  }

  @Test
  fun relatedPerson_uses_white_fill_and_outline() {
    var expectedFill: Color = Color.Unspecified
    var expectedOutline: Color = Color.Unspecified
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        expectedFill = MaterialTheme.colorScheme.surfaceContainerLowest
        expectedOutline = MaterialTheme.colorScheme.outline
        DisplayRelatedPersonButton(
            person = Person(id = "1", firstName = "Alice"),
            testTag = testTag,
        )
      }
    }

    val pixels = composeTestRule.onNodeWithTag(testTag).captureToImage().toPixelMap()
    assertEquals(expectedOutline, pixels[1, pixels.height / 2])
    // Past the border and avatar, in the white chip body.
    assertEquals(expectedFill, pixels[pixels.width - 8, pixels.height / 2])
  }

  // ---------- DisplayBox ----------

  @Test
  fun displayBox_displaysContent_andAppliesCustomModifier() {
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayBox(modifier = Modifier.testTag("box")) {
          Text("Content", modifier = Modifier.testTag("content"))
        }
      }
    }

    composeTestRule.onNodeWithTag("box").assertIsDisplayed()
    composeTestRule.onNodeWithTag("content").assertTextEquals("Content")
  }

  @Test
  fun displayBox_uses_surfaceContainerHigh_on_a_gray_card() {
    var expected: Color = Color.Unspecified
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        expected = MaterialTheme.colorScheme.surfaceContainerHigh
        DisplayBox(modifier = Modifier.testTag("box")) {
          Text("Content", modifier = Modifier.testTag("content"))
        }
      }
    }

    val pixels = composeTestRule.onNodeWithTag("box").captureToImage().toPixelMap()
    assertEquals(expected, pixels[pixels.width / 2, pixels.height / 2])
  }
}
