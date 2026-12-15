// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.people

import com.github.se.amber.R
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.github.se.amber.data.media.picture.FakeCapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PickedImage
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.utils.UiText
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Unit tests for [PeopleField] and [PeopleUIState]: selection, add-person open/dismiss/save, and
 * the validation that drives the shared dialog. No Firebase; repositories are mocked or faked.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PeopleFieldTest {
  @get:Rule val folder = TemporaryFolder()

  private val testDispatcher = UnconfinedTestDispatcher()
  private lateinit var circleRepo: CareCircleRepository
  private lateinit var circle: CareCircle
  private val errors = mutableListOf<Int>()
  private val savedPeople = mutableListOf<Person>()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    circleRepo = mockk()
    circle = CareCircle(id = "circle1")
    errors.clear()
    savedPeople.clear()
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createField(
      getCircle: () -> CareCircle? = { circle },
      photoRepository: FakePersonPhotoRepository = FakePersonPhotoRepository(),
      pictureReader: SelectedPictureReader = SelectedPictureReader {
        error("No gallery picture in PeopleFieldTest")
      },
      capturedPictureSource: FakeCapturedPictureSource = FakeCapturedPictureSource(),
      connectivityOnline: Boolean = true,
      initial: PeopleUIState = PeopleUIState(),
      stillLoadingErrorRes: Int = R.string.uploadMediaErrorStillLoading,
  ): PeopleField {
    val scope = CoroutineScope(SupervisorJob() + testDispatcher)
    return PeopleField(
        circleRepo = circleRepo,
        scope = scope,
        getCircle = getCircle,
        onPersonSaved = { savedPeople += it },
        onError = { errors += it },
        photoRepository = photoRepository,
        pictureReader = pictureReader,
        capturedPictureSource = capturedPictureSource,
        cleanupScope = CoroutineScope(SupervisorJob() + testDispatcher),
        ioDispatcher = testDispatcher,
        connectivityMonitor = FakeConnectivityMonitor(online = connectivityOnline),
        initial = initial,
        stillLoadingErrorRes = stillLoadingErrorRes,
    )
  }

  // ---------- PeopleUIState ----------

  @Test
  fun blankFirstNameKeepsAddDisabledWithoutShowingAFormatError() {
    val state = PeopleUIState(personFirstName = "  ")
    assertNull(state.personFirstNameError)
    assertFalse(state.canAddPerson)
    assertFalse(state.arePersonNamesValid)
  }

  @Test
  fun unfinishedFirstNameStaysAddableUntilSubmitted() {
    val typing = PeopleUIState(personFirstName = "Anne-")
    assertNull(typing.personFirstNameError)
    assertTrue(typing.canAddPerson)
    assertFalse(typing.arePersonNamesValid)

    val submitted = typing.copy(isAddPersonSubmitted = true)
    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), submitted.personFirstNameError)
    assertFalse(submitted.canAddPerson)
  }

  @Test
  fun invalidOptionalNamesDisableAddImmediately() {
    val state = PeopleUIState(personFirstName = "Anne", personLastName = "Smith2")
    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), state.personLastNameError)
    assertFalse(state.canAddPerson)
  }

  // ---------- selection ----------

  @Test
  fun toggleAddsThenRemovesAnId() {
    val field = createField()
    field.toggle("p1")
    assertEquals(setOf("p1"), field.state.value.selectedIds)
    field.toggle("p1")
    assertTrue(field.state.value.selectedIds.isEmpty())
  }

  @Test
  fun selectEnsuresIdIsSelected() {
    val field = createField(initial = PeopleUIState(selectedIds = setOf("p1")))
    field.select("p1")
    field.select("p2")
    assertEquals(setOf("p1", "p2"), field.state.value.selectedIds)
  }

  // ---------- open / dismiss ----------

  @Test
  fun openAddPersonShowsTheDialog() {
    val field = createField()
    field.openAddPerson()
    assertTrue(field.state.value.isAddPersonOpen)
  }

  @Test
  fun dismissAddPersonClosesDialogAndClearsDraftFields() {
    val field = createField()
    field.openAddPerson()
    field.setPersonFirstName("Anne")
    field.setPersonLastName("Dupont")
    field.setPersonNickname("Nana")

    field.dismissAddPerson()

    val state = field.state.value
    assertFalse(state.isAddPersonOpen)
    assertEquals("", state.personFirstName)
    assertEquals("", state.personLastName)
    assertEquals("", state.personNickname)
    assertFalse(state.isAddPersonSubmitted)
  }

  @Test
  fun dismissIsIgnoredWhileAPersonIsBeingSaved() = runTest {
    val reply = CompletableDeferred<Result<Person>>()
    coEvery { circleRepo.addPerson(any(), any()) } coAnswers { reply.await() }
    val field = createField()
    field.openAddPerson()
    field.setPersonFirstName("Anne")

    field.addPerson()
    assertTrue(field.state.value.isAddingPerson)

    field.dismissAddPerson()
    assertTrue(field.state.value.isAddPersonOpen)
    assertEquals("Anne", field.state.value.personFirstName)

    reply.complete(Result.success(Person(id = "person1", firstName = "Anne")))
    assertFalse(field.state.value.isAddPersonOpen)
  }

  @Test
  fun nameSettersTruncateAtTheSharedNameLimit() {
    val field = createField()
    field.setPersonFirstName("c".repeat(InputValidation.NAME_MAX_LENGTH + 1))
    field.setPersonLastName("d".repeat(InputValidation.NAME_MAX_LENGTH + 1))
    field.setPersonNickname("e".repeat(InputValidation.NAME_MAX_LENGTH + 1))

    val state = field.state.value
    assertEquals(InputValidation.NAME_MAX_LENGTH, state.personFirstName.length)
    assertEquals(InputValidation.NAME_MAX_LENGTH, state.personLastName.length)
    assertEquals(InputValidation.NAME_MAX_LENGTH, state.personNickname.length)
  }

  // ---------- addPerson ----------

  @Test
  fun addPersonSavesSelectsAndCloses() {
    val saved = Person(id = "person1", firstName = "Anne", lastName = "Dupont", nickname = "Nana")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val field = createField()
    field.openAddPerson()
    field.setPersonFirstName("  Anne  ")
    field.setPersonLastName("  Dupont  ")
    field.setPersonNickname("  Nana  ")

    field.addPerson()

    coVerify(exactly = 1) {
      circleRepo.addPerson(
          "circle1",
          match { it.firstName == "Anne" && it.lastName == "Dupont" && it.nickname == "Nana" },
      )
    }
    assertEquals(listOf(saved), savedPeople)
    assertTrue("person1" in field.state.value.selectedIds)
    assertFalse(field.state.value.isAddPersonOpen)
    assertEquals("", field.state.value.personFirstName)
    assertTrue(errors.isEmpty())
  }

  @Test
  fun blankFirstNameReportsErrorAndDoesNotCallRepository() {
    val field = createField()
    field.openAddPerson()
    field.setPersonFirstName("  ")

    field.addPerson()

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertEquals(listOf(R.string.uploadMediaErrorFirstNameRequired), errors)
    assertTrue(field.state.value.isAddPersonOpen)
  }

  @Test
  fun invalidNameMarksSubmittedAndReportsError() {
    val field = createField()
    field.openAddPerson()
    field.setPersonFirstName("Anne-")

    field.addPerson()

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertTrue(field.state.value.isAddPersonSubmitted)
    assertEquals(listOf(R.string.uploadMediaErrorInvalidPersonName), errors)
    assertEquals(
        UiText.Resource(R.string.inputErrorNameFormat),
        field.state.value.personFirstNameError,
    )
  }

  @Test
  fun addPersonWithoutCircleUsesStillLoadingError() {
    val field =
        createField(
            getCircle = { null },
            stillLoadingErrorRes = R.string.uploadMediaErrorStillLoading,
        )
    field.setPersonFirstName("Anne")

    field.addPerson()

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertEquals(listOf(R.string.uploadMediaErrorStillLoading), errors)
  }

  @Test
  fun failedAddKeepsDraftAndReportsError() {
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.failure(IOException("offline"))
    val field = createField()
    field.openAddPerson()
    field.setPersonFirstName("Anne")

    field.addPerson()

    assertEquals(listOf(R.string.uploadMediaErrorAddPerson), errors)
    assertEquals("Anne", field.state.value.personFirstName)
    assertTrue(field.state.value.isAddPersonOpen)
    assertFalse(field.state.value.isAddingPerson)
    assertTrue(savedPeople.isEmpty())
  }

  @Test
  fun secondAddWhileSavingIsIgnored() {
    val reply = CompletableDeferred<Result<Person>>()
    coEvery { circleRepo.addPerson(any(), any()) } coAnswers { reply.await() }
    val field = createField()
    field.openAddPerson()
    field.setPersonFirstName("Anne")

    field.addPerson()
    field.addPerson()
    coVerify(exactly = 1) { circleRepo.addPerson(any(), any()) }

    reply.complete(Result.success(Person(id = "person1", firstName = "Anne")))
  }

  @Test
  fun offlinePersonWithPhotoIsNotSavedAndKeepsDraft() {
    val photos = FakePersonPhotoRepository()
    val file = folder.newFile("offline-draft.jpg")
    val reader = SelectedPictureReader { PickedImage(file, 4, 6) }
    val field =
        createField(
            photoRepository = photos,
            pictureReader = reader,
            connectivityOnline = false,
        )
    field.openAddPerson()
    field.setPersonFirstName("Anne")
    assertTrue(field.onOpenPersonGallery())
    field.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    field.addPerson()

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertEquals(listOf(R.string.uploadMediaErrorPersonPhotoOffline), errors)
    assertTrue(field.state.value.isAddPersonOpen)
    assertEquals(file.path, field.state.value.personPhotoPreviewPath)
  }

  @Test
  fun offlinePersonWithoutPhotoIsStillSaved() {
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val field = createField(connectivityOnline = false)
    field.openAddPerson()
    field.setPersonFirstName("Anne")

    field.addPerson()

    assertTrue("person1" in field.state.value.selectedIds)
    assertFalse(field.state.value.isAddPersonOpen)
  }

  // ---------- photo draft (shared paths) ----------

  @Test
  fun galleryDraftShowsPreviewAndClearsBusy() {
    val file = folder.newFile("gallery-draft.jpg")
    val reader = SelectedPictureReader { PickedImage(file, 4, 6) }
    val field = createField(pictureReader = reader)
    field.openAddPerson()

    assertTrue(field.onOpenPersonGallery())
    assertTrue(field.state.value.isPersonPhotoBusy)
    field.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(file.path, field.state.value.personPhotoPreviewPath)
    assertFalse(field.state.value.isPersonPhotoBusy)
  }

  @Test
  fun dismissedGalleryClearsBusyWithoutAPreview() {
    val field = createField()
    field.openAddPerson()
    assertTrue(field.onOpenPersonGallery())

    field.onPersonGalleryResult(null)

    assertFalse(field.state.value.isPersonPhotoBusy)
    assertNull(field.state.value.personPhotoPreviewPath)
  }

  @Test
  fun dismissAddPersonClearsPhotoDraftPreview() {
    val file = folder.newFile("dismiss-draft.jpg")
    val reader = SelectedPictureReader { PickedImage(file, 4, 6) }
    val field = createField(pictureReader = reader)
    field.openAddPerson()
    assertTrue(field.onOpenPersonGallery())
    field.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    field.dismissAddPerson()

    assertNull(field.state.value.personPhotoPreviewPath)
    assertFalse(field.state.value.isAddPersonOpen)
  }

  @Test
  fun addPersonWithDraftUploadsPhotoThenClearsPreview() {
    val photos = FakePersonPhotoRepository()
    val file = folder.newFile("upload-draft.jpg")
    val reader = SelectedPictureReader { PickedImage(file, 4, 6) }
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val field = createField(photoRepository = photos, pictureReader = reader)
    field.openAddPerson()
    field.setPersonFirstName("Anne")
    assertTrue(field.onOpenPersonGallery())
    field.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    field.addPerson()

    assertTrue(photos.calls.any { it.startsWith("setPhoto circle1:person1") })
    assertNull(field.state.value.personPhotoPreviewPath)
    assertTrue("person1" in field.state.value.selectedIds)
  }

  @Test
  fun photoBusyGuardsIgnoreGalleryWhileClosed() {
    val field = createField()
    assertFalse(field.onOpenPersonGallery())
    assertFalse(field.state.value.isPersonPhotoBusy)
  }

  @Test
  fun clearPersonPhotoErrorMsgClearsTheToastResource() {
    val field =
        createField(
            initial = PeopleUIState(personPhotoErrorMsgRes = R.string.createProfileErrorPhoto),
        )
    field.clearPersonPhotoErrorMsg()
    assertNull(field.state.value.personPhotoErrorMsgRes)
  }
}
