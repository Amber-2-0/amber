// Written by Alaabrine, with assistance from Cursor
// Modified by Alaabrine, with assistance from Cursor
// Modified by Alaabrine, with assistance from Cursor

package com.github.se.amber.ui.media

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoFetcher
import com.github.se.amber.data.media.picture.PersonPhotoFile
import com.github.se.amber.model.user.Person
import com.github.se.amber.ui.patient.PatientUtilsTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.milliseconds
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Checks [PersonPhoto]: a loaded photo replaces the initial, and a missing or failed one does not
 * claim to be a photo. A blank name shows a person icon. A tappable circle is a button with a click
 * label. Also checks that a related-person button shows the same circle.
 */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
class PersonPhotoTest {
  @get:Rule val composeTestRule = createComposeRule()
  @get:Rule val tempFolder = TemporaryFolder()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val repository = FakePersonPhotoRepository()
  private val requested = CopyOnWriteArrayList<String>()

  @Before
  fun setUp() {
    SingletonImageLoader.setUnsafe(
        ImageLoader.Builder(context)
            .components {
              add(PersonPhotoFetcher.Factory { repository })
              add(
                  Decoder.Factory { result, _, _ ->
                    Decoder {
                      val text = result.source.source().readUtf8()
                      requested += text
                      DecodeResult(
                          image = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).asImage(),
                          isSampled = false,
                      )
                    }
                  }
              )
            }
            .build()
    )
  }

  @After
  fun tearDown() {
    SingletonImageLoader.reset()
  }

  @Test
  fun noPhotoShowsTheInitialAndDoesNotCallItAPhoto() {
    composeTestRule.setContent { AmberAppTheme { PersonPhoto(name = "Alice") } }

    composeTestRule
        .onNodeWithTag(PersonPhotoTestTags.PHOTO)
        .assertIsDisplayed()
        .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Role))
    composeTestRule.onNodeWithText("A", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription(photoOf("Alice")).assertDoesNotExist()
  }

  @Test
  fun aBlankNameShowsAPersonIconAndTheClickLabel() {
    composeTestRule.setContent {
      AmberAppTheme { PersonPhoto(name = " ", onClick = {}, onClickLabel = "Add a photo") }
    }

    composeTestRule
        .onNodeWithTag(PersonPhotoTestTags.PHOTO)
        .assertIsDisplayed()
        .assert(
            SemanticsMatcher("click label is Add a photo") { node ->
              node.config.getOrNull(SemanticsActions.OnClick)?.label == "Add a photo"
            }
        )
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    composeTestRule.onNodeWithText("A", useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun aFailedLoadShowsTheInitial() {
    repository.error = PersonPhotoError.Network
    composeTestRule.setContent {
      AmberAppTheme {
        PersonPhoto(
            model = PersonPhotoFile("c1", "bucket", "careCircles/c1/people/p/missing.jpg"),
            name = "Alice",
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("A", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription(photoOf("Alice")).assertDoesNotExist()
  }

  @Test
  fun aLoadedPhotoShowsTheImageAndNotTheInitial() {
    val file = tempFolder.newFile("photo.jpg").apply { writeText(PHOTO) }
    repository.files[PATH] = file
    composeTestRule.setContent {
      AmberAppTheme { PersonPhoto(model = PersonPhotoFile("c1", "bucket", PATH), name = "Alice") }
    }

    waitFor(photoOf("Alice"))
    composeTestRule.onNodeWithText("A").assertDoesNotExist()
    org.junit.Assert.assertEquals(listOf(PHOTO), requested.toList())
  }

  @Test
  fun aLocalPreviewFileShowsTheImage() {
    val file = tempFolder.newFile("preview.jpg").apply { writeText(PREVIEW) }
    composeTestRule.setContent { AmberAppTheme { PersonPhoto(previewFile = file, name = "Ada") } }

    waitFor(photoOf("Ada"))
    composeTestRule.onNodeWithText("A").assertDoesNotExist()
  }

  @Test
  fun anExplicitlyEmptyPhotoStillShowsTheInitial() {
    composeTestRule.setContent {
      AmberAppTheme { PersonPhoto(previewFile = null, onClickLabel = null, name = "Ada") }
    }

    composeTestRule.onNodeWithText("A", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription(photoOf("Ada")).assertDoesNotExist()
  }

  @Test
  fun previewShowsTheInitial() {
    composeTestRule.setContent { PersonPhotoPreview() }

    composeTestRule.onNodeWithText("A", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun theButtonShowsTheInitialWhenThereIsNoPhoto() {
    composeTestRule.setContent {
      AmberAppTheme { DisplayRelatedPersonButton(person = Person(id = "1", firstName = "Alice")) }
    }

    composeTestRule.onNodeWithTag(PersonPhotoTestTags.PHOTO).assertIsDisplayed()
    composeTestRule.onNodeWithText("A", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertTextEquals("Alice")
    composeTestRule.onNodeWithContentDescription(photoOf("Alice")).assertDoesNotExist()
  }

  @Test
  fun theButtonShowsTheLoadedPhotoAboveTheName() {
    val file = tempFolder.newFile("button.jpg").apply { writeText(PHOTO) }
    repository.files[PATH] = file
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayRelatedPersonButton(
            person = Person(id = "p", firstName = "Alice"),
            photo = PersonPhotoFile("c1", "bucket", PATH),
        )
      }
    }

    waitFor(photoOf("Alice"))
    composeTestRule.onNodeWithText("A").assertDoesNotExist()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertTextEquals("Alice")
  }

  private fun photoOf(name: String) = context.getString(R.string.personPhotoDescription, name)

  private fun waitFor(description: String) {
    composeTestRule.waitUntil(TIMEOUT.inWholeMilliseconds) {
      composeTestRule
          .onAllNodesWithContentDescription(description)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  private companion object {
    val TIMEOUT = 5_000.milliseconds
    const val PATH = "careCircles/c1/people/p/1.jpg"
    const val PHOTO = "photo"
    const val PREVIEW = "preview"
  }
}
