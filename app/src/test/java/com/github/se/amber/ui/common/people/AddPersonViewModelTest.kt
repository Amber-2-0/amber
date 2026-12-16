// Written by Alaabrine, with assistance from Cursor.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.people

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.github.se.amber.R
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.FakeCapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.PickedImage
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.caregiver.upload.media.MediaViewModelErrorMessage
import com.github.se.amber.ui.utils.UiText
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Unit tests for [AddPersonViewModel]. */
@OptIn(ExperimentalCoroutinesApi::class)
class AddPersonViewModelTest {
  @get:Rule val folder = TemporaryFolder()

  private val testDispatcher = UnconfinedTestDispatcher()
  private lateinit var circleRepo: CareCircleRepository
  private var circle: CareCircle = CareCircle(id = "circle1")

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    circleRepo = mockk(relaxed = true)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    unmockkAll()
  }

  private fun createViewModel(
      photoRepository: PersonPhotoRepository = FakePersonPhotoRepository(),
      pictureReader: SelectedPictureReader = SelectedPictureReader {
        error("No gallery picture in AddPersonViewModelTest")
      },
      capturedPictureSource: CapturedPictureSource = FakeCapturedPictureSource(),
      cleanupScope: CoroutineScope = CoroutineScope(SupervisorJob() + testDispatcher),
      ioDispatcher: CoroutineDispatcher = testDispatcher,
      connectivityMonitor: ConnectivityMonitor? = FakeConnectivityMonitor(),
  ) =
      AddPersonViewModel(
          circleRepo = circleRepo,
          photoRepository = photoRepository,
          pictureReader = pictureReader,
          capturedPictureSource = capturedPictureSource,
          connectivityMonitor = connectivityMonitor,
          cleanupScope = cleanupScope,
          ioDispatcher = ioDispatcher,
      )

  private fun pickedImage(file: File) = PickedImage(file, width = 4, height = 6)

  private fun loadCircle(loaded: CareCircle = CareCircle(id = "circle1")) {
    circle = loaded
  }

  /** Opens the add-person dialog and delivers a gallery URI as the local draft. */
  private fun AddPersonViewModel.choosePersonPhoto(uri: String) {
    onAddPerson()
    assertTrue(onOpenPersonGallery())
    onPersonGalleryResult(uri)
    testDispatcher.scheduler.advanceUntilIdle()
  }

  /** Opens the dialog, takes a photo, and delivers the camera result. */
  private fun AddPersonViewModel.capturePersonPhoto(
      camera: FakeCapturedPictureSource,
      saved: Boolean,
  ) {
    onAddPerson()
    onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    val uri = "content://capture/${camera.kept.size}"
    if (saved) onPersonPictureCaptured(uri) else onPersonCaptureCancelled(uri)
    testDispatcher.scheduler.advanceUntilIdle()
  }

  // ---------- add person ----------

  @Test
  fun onAddPersonOpensDialog() {
    val vm = createViewModel()

    vm.onAddPerson()

    assertTrue(vm.uiState.value.isAddPersonOpen)
  }

  @Test
  fun dismissAddPersonClosesDialogAndClearsDraft() {
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    vm.setPersonLastName("Dupont")
    vm.setPersonNickname("Nana")

    vm.dismissAddPerson()

    assertFalse(vm.uiState.value.isAddPersonOpen)
    assertEquals("", vm.uiState.value.personFirstName)
    assertEquals("", vm.uiState.value.personLastName)
    assertEquals("", vm.uiState.value.personNickname)
  }

  @Test
  fun addPersonSavesInCircleAndSelectsNewPerson() = runTest {
    val saved = Person(id = "person1", firstName = "Anne", lastName = "Dupont")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    vm.setPersonLastName("Dupont")

    vm.addPerson(circle)

    coVerify(exactly = 1) {
      circleRepo.addPerson("circle1", match { it.firstName == "Anne" && it.lastName == "Dupont" })
    }
    assertEquals(saved, vm.personAdded.first())
    assertFalse(vm.uiState.value.isAddPersonOpen)
    assertFalse(vm.uiState.value.isAddingPerson)
  }

  @Test
  fun blankPersonNameDoesNotCallRepository() {
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("  ")

    vm.addPerson(circle)

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertEquals(
        MediaViewModelErrorMessage.FIRST_NAME_REQUIRED.messageRes,
        vm.uiState.value.errorMsgRes,
    )
    assertTrue(vm.uiState.value.isAddPersonOpen)
  }

  @Test
  fun personNameWithDigitsIsRefusedWithErrorUnderTheFieldAndNotSaved() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    vm.setPersonNickname("Nana2")

    val addPerson = vm.uiState.value
    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), addPerson.personNicknameError)
    assertNull(addPerson.personFirstNameError)
    assertFalse(addPerson.canAddPerson)

    vm.addPerson(circle)

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertEquals(
        MediaViewModelErrorMessage.INVALID_PERSON_NAME.messageRes,
        vm.uiState.value.errorMsgRes,
    )
  }

  @Test
  fun lastNameWithDigitsIsRefusedWithErrorUnderTheFieldAndNotSaved() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    vm.setPersonLastName("Smith2")

    val addPerson = vm.uiState.value
    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), addPerson.personLastNameError)
    assertFalse(addPerson.canAddPerson)
    assertFalse(addPerson.arePersonNamesValid)

    vm.addPerson(circle)

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
  }

  @Test
  fun unfinishedPersonNameShowsItsErrorOnlyOnceAddIsTapped() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne-")

    assertNull(vm.uiState.value.personFirstNameError)
    assertTrue(vm.uiState.value.canAddPerson)

    vm.addPerson(circle)

    val addPerson = vm.uiState.value
    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), addPerson.personFirstNameError)
    assertFalse(addPerson.canAddPerson)
    assertTrue(addPerson.isAddPersonOpen)

    vm.dismissAddPerson()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne-")

    assertNull(vm.uiState.value.personFirstNameError)
  }

  @Test
  fun failedAddPersonKeepsDraftAndReportsError() {
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.failure(IOException("offline"))
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")

    vm.addPerson(circle)

    assertEquals(
        MediaViewModelErrorMessage.COULD_NOT_ADD_PERSON.messageRes,
        vm.uiState.value.errorMsgRes,
    )
    assertEquals("Anne", vm.uiState.value.personFirstName)
    assertTrue(vm.uiState.value.isAddPersonOpen)
    assertFalse(vm.uiState.value.isAddingPerson)
  }

  @Test
  fun addPersonWithoutLoadedCircleReportsRetryError() {
    val vm = createViewModel()
    vm.setPersonFirstName("Anne")

    vm.addPerson(null)

    assertEquals(
        MediaViewModelErrorMessage.STILL_LOADING.messageRes,
        vm.uiState.value.errorMsgRes,
    )
    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
  }

  @Test
  fun successfulAddPersonSendsAndClearsAllDraftFields() {
    loadCircle(CareCircle(id = "circle1"))
    val saved = Person(id = "person1", firstName = "Anne", lastName = "Dupont", nickname = "Nana")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    vm.setPersonLastName("Dupont")
    vm.setPersonNickname("Nana")

    vm.addPerson(circle)

    coVerify(exactly = 1) {
      circleRepo.addPerson(
          "circle1",
          match { it.firstName == "Anne" && it.lastName == "Dupont" && it.nickname == "Nana" },
      )
    }
    assertEquals("", vm.uiState.value.personFirstName)
    assertEquals("", vm.uiState.value.personLastName)
    assertEquals("", vm.uiState.value.personNickname)
  }

  @Test
  fun addPersonInProgressKeepsDialogOpenAndIgnoresSecondSubmission() {
    loadCircle(CareCircle(id = "circle1"))
    val personReply = CompletableDeferred<Result<Person>>()
    coEvery { circleRepo.addPerson(any(), any()) } coAnswers { personReply.await() }
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")

    vm.addPerson(circle)
    assertTrue(vm.uiState.value.isAddingPerson)
    assertFalse(vm.uiState.value.canAddPerson)
    vm.dismissAddPerson()
    assertTrue(vm.uiState.value.isAddPersonOpen)
    assertEquals("Anne", vm.uiState.value.personFirstName)
    vm.addPerson(circle)
    coVerify(exactly = 1) { circleRepo.addPerson(any(), any()) }

    personReply.complete(Result.success(Person(id = "person1", firstName = "Anne")))
    assertFalse(vm.uiState.value.isAddingPerson)
    assertFalse(vm.uiState.value.isAddPersonOpen)
  }

  @Test
  fun addPersonFailureWithoutMessageUsesFallbackError() {
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.failure(IOException())
    val vm = createViewModel()
    vm.setPersonFirstName("Anne")

    vm.addPerson(circle)

    assertEquals(
        MediaViewModelErrorMessage.COULD_NOT_ADD_PERSON.messageRes,
        vm.uiState.value.errorMsgRes,
    )
    assertFalse(vm.uiState.value.isAddingPerson)
  }

  @Test
  fun thrownAddPersonFailureClearsSavingStateAndKeepsDraft() {
    coEvery { circleRepo.addPerson(any(), any()) } throws IOException("broken")
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")

    vm.addPerson(circle)

    assertEquals(
        MediaViewModelErrorMessage.COULD_NOT_ADD_PERSON.messageRes,
        vm.uiState.value.errorMsgRes,
    )
    assertEquals("Anne", vm.uiState.value.personFirstName)
    assertTrue(vm.uiState.value.isAddPersonOpen)
    assertFalse(vm.uiState.value.isAddingPerson)
  }

  // ---------- add-person optional photo draft ----------

  @Test
  fun galleryDraftShowsPreviewAndClearsBusy() {
    val file = folder.newFile("gallery-draft.jpg")
    val vm = createViewModel(pictureReader = SelectedPictureReader { pickedImage(file) })
    vm.onAddPerson()

    assertTrue(vm.onOpenPersonGallery())
    assertTrue(vm.uiState.value.isPersonPhotoBusy)
    vm.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(file.path, vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertNull(vm.uiState.value.personPhotoErrorMsgRes)
  }

  @Test
  fun cameraDraftShowsPreviewAndClearsBusy() {
    val file = folder.newFile("camera-draft.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = file
    val requests = mutableListOf<String>()
    val vm = createViewModel(capturedPictureSource = camera)
    val collectJob =
        CoroutineScope(testDispatcher).launch {
          vm.personCaptureRequests.collect { requests += it }
        }
    vm.capturePersonPhoto(camera, saved = true)
    collectJob.cancel()

    assertEquals(listOf("content://capture/1"), requests)
    assertEquals(file.path, vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertNull(vm.uiState.value.personPhotoErrorMsgRes)
  }

  @Test
  fun secondGalleryDraftReplacesPreviewAndDeletesTheFirstFile() {
    val first = folder.newFile("first-draft.jpg")
    val second = folder.newFile("second-draft.jpg")
    val vm =
        createViewModel(
            pictureReader =
                SelectedPictureReader { uri ->
                  pickedImage(if (uri.endsWith("1")) first else second)
                },
        )
    vm.choosePersonPhoto("content://gallery/1")
    assertTrue(vm.onOpenPersonGallery())
    vm.onPersonGalleryResult("content://gallery/2")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(second.path, vm.uiState.value.personPhotoPreviewPath)
    assertFalse(first.exists())
    assertTrue(second.exists())
  }

  @Test
  fun dismissAddPersonClearsPhotoDraftPreviewAndDeletesDraftFile() {
    val file = folder.newFile("dismiss-draft.jpg")
    val vm = createViewModel(pictureReader = SelectedPictureReader { pickedImage(file) })
    vm.choosePersonPhoto("content://gallery/1")
    assertEquals(file.path, vm.uiState.value.personPhotoPreviewPath)

    vm.dismissAddPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    assertFalse(vm.uiState.value.isAddPersonOpen)
    assertNull(vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertNull(vm.uiState.value.personPhotoErrorMsgRes)
    assertFalse(file.exists())
  }

  @Test
  fun addPersonWithDraftCallsSetPhotoForTheNewPerson() {
    loadCircle(CareCircle(id = "circle1"))
    val file = folder.newFile("upload-draft.jpg")
    val photos = FakePersonPhotoRepository()
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm =
        createViewModel(
            photoRepository = photos,
            pictureReader = SelectedPictureReader { pickedImage(file) },
        )
    vm.choosePersonPhoto("content://gallery/1")
    vm.setPersonFirstName("Anne")

    vm.addPerson(circle)
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(listOf("setPhoto circle1:person1"), photos.calls)
    assertSame(file, photos.files.values.single())
    assertFalse(vm.uiState.value.isAddPersonOpen)
    assertNull(vm.uiState.value.personPhotoPreviewPath)
    assertNull(vm.uiState.value.personPhotoErrorMsgRes)
    assertFalse(file.exists())
  }

  @Test
  fun setPhotoThrowingStillClosesDialogTagsPersonAndSurfacesPhotoError() {
    loadCircle(CareCircle(id = "circle1"))
    val file = folder.newFile("throw-upload.jpg")
    val photos = mockk<PersonPhotoRepository>()
    coEvery { photos.setPhoto(any(), any(), any()) } throws IllegalStateException("boom")
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm =
        createViewModel(
            photoRepository = photos,
            pictureReader = SelectedPictureReader { pickedImage(file) },
        )
    vm.choosePersonPhoto("content://gallery/1")
    vm.setPersonFirstName("Anne")

    vm.addPerson(circle)
    testDispatcher.scheduler.advanceUntilIdle()

    assertFalse(vm.uiState.value.isAddPersonOpen)
    assertFalse(vm.uiState.value.isAddingPerson)
    assertEquals(R.string.photoErrorKeep, vm.uiState.value.personPhotoErrorMsgRes)
    assertNull(vm.uiState.value.errorMsgRes)
  }

  @Test
  fun offlineAPersonWithAPhotoWaitsUntilBackOnline() {
    loadCircle(CareCircle(id = "circle1"))
    val file = folder.newFile("offline-draft.jpg")
    val photos = FakePersonPhotoRepository()
    val connectivity = FakeConnectivityMonitor(online = false)
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm =
        createViewModel(
            photoRepository = photos,
            pictureReader = SelectedPictureReader { pickedImage(file) },
            connectivityMonitor = connectivity,
        )
    vm.choosePersonPhoto("content://gallery/1")
    vm.setPersonFirstName("Anne")

    vm.addPerson(circle)
    testDispatcher.scheduler.advanceUntilIdle()

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertTrue(photos.calls.isEmpty())
    assertEquals(
        MediaViewModelErrorMessage.PERSON_PHOTO_OFFLINE.messageRes,
        vm.uiState.value.errorMsgRes,
    )
    val offline = vm.uiState.value
    assertTrue(offline.isAddPersonOpen)
    assertFalse(offline.isAddingPerson)
    assertEquals(file.path, offline.personPhotoPreviewPath)
    assertTrue(file.exists())

    connectivity.isOnline.value = true
    vm.addPerson(circle)
    testDispatcher.scheduler.advanceUntilIdle()

    coVerify(exactly = 1) {
      circleRepo.addPerson("circle1", Person(firstName = saved.firstName, nickname = ""))
    }
    assertEquals(listOf("setPhoto circle1:person1"), photos.calls)
    // The photo sent is the one chosen before going offline
    assertSame(file, photos.files.values.single())
    assertFalse(vm.uiState.value.isAddPersonOpen)
  }

  @Test
  fun withoutAMonitorTheAppsOneTellsAPhotoCantBeSent() {
    mockkObject(ConnectivityMonitorProvider)
    every { ConnectivityMonitorProvider.default.monitor } returns
        FakeConnectivityMonitor(online = false)
    loadCircle(CareCircle(id = "circle1"))
    val file = folder.newFile("default-monitor-draft.jpg")
    val vm =
        createViewModel(
            pictureReader = SelectedPictureReader { pickedImage(file) },
            connectivityMonitor = null,
        )
    vm.choosePersonPhoto("content://gallery/1")
    vm.setPersonFirstName("Anne")

    vm.addPerson(circle)
    testDispatcher.scheduler.advanceUntilIdle()

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertEquals(
        MediaViewModelErrorMessage.PERSON_PHOTO_OFFLINE.messageRes,
        vm.uiState.value.errorMsgRes,
    )
  }

  @Test
  fun offlineAPersonWithoutAPhotoIsStillAdded() {
    loadCircle(CareCircle(id = "circle1"))
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm = createViewModel(connectivityMonitor = FakeConnectivityMonitor(online = false))
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")

    vm.addPerson(circle)
    testDispatcher.scheduler.advanceUntilIdle()

    assertFalse(vm.uiState.value.isAddPersonOpen)
    assertNull(vm.uiState.value.errorMsgRes)
  }

  @Test
  fun addPersonWithoutDraftNeverCallsSetPhoto() {
    loadCircle(CareCircle(id = "circle1"))
    val photos = FakePersonPhotoRepository()
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm = createViewModel(photoRepository = photos)
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")

    vm.addPerson(circle)
    testDispatcher.scheduler.advanceUntilIdle()

    assertTrue(photos.calls.isEmpty())
    assertFalse(vm.uiState.value.isAddPersonOpen)
  }

  @Test
  fun setPhotoFailureStillClosesDialogTagsPersonAndSurfacesPhotoError() {
    loadCircle(CareCircle(id = "circle1"))
    val file = folder.newFile("fail-upload.jpg")
    val photos = FakePersonPhotoRepository().apply { error = PersonPhotoError.Network }
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm =
        createViewModel(
            photoRepository = photos,
            pictureReader = SelectedPictureReader { pickedImage(file) },
        )
    vm.choosePersonPhoto("content://gallery/1")
    vm.setPersonFirstName("Anne")

    vm.addPerson(circle)
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(listOf("setPhoto circle1:person1"), photos.calls)
    assertFalse(vm.uiState.value.isAddPersonOpen)
    assertFalse(vm.uiState.value.isAddingPerson)
    assertNull(vm.uiState.value.personPhotoPreviewPath)
    assertEquals(R.string.photoErrorKeep, vm.uiState.value.personPhotoErrorMsgRes)
    assertNull(vm.uiState.value.errorMsgRes)
  }

  @Test
  fun personPhotoBusyGuardsIgnoreGalleryAndCameraWhileBusyOrClosed() {
    val gate = CompletableDeferred<PickedImage>()
    val file = folder.newFile("busy-guard.jpg")
    val camera = FakeCapturedPictureSource()
    var reads = 0
    val vm =
        createViewModel(
            pictureReader =
                SelectedPictureReader {
                  reads++
                  gate.await()
                },
            capturedPictureSource = camera,
        )

    assertFalse(vm.onOpenPersonGallery())
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    assertTrue(camera.kept.isEmpty())

    vm.onAddPerson()
    assertTrue(vm.onOpenPersonGallery())
    vm.onPersonGalleryResult("content://gallery/1")
    assertTrue(vm.uiState.value.isPersonPhotoBusy)
    assertFalse(vm.onOpenPersonGallery())
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    assertTrue(camera.kept.isEmpty())

    gate.complete(pickedImage(file))
    testDispatcher.scheduler.advanceUntilIdle()
    assertEquals(1, reads)
    assertEquals(file.path, vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
  }

  @Test
  fun personPhotoGuardsIgnoreResultsWhileAddingPerson() {
    loadCircle(CareCircle(id = "circle1"))
    val personReply = CompletableDeferred<Result<Person>>()
    coEvery { circleRepo.addPerson(any(), any()) } coAnswers { personReply.await() }
    val file = folder.newFile("while-adding.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = file
    val vm =
        createViewModel(
            pictureReader = SelectedPictureReader { pickedImage(file) },
            capturedPictureSource = camera,
        )
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    vm.addPerson(circle)
    assertTrue(vm.uiState.value.isAddingPerson)

    assertFalse(vm.onOpenPersonGallery())
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    assertTrue(camera.kept.isEmpty())
    vm.onPersonGalleryResult("content://gallery/ignored")
    vm.onPersonPictureCaptured("content://capture/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertNull(vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertTrue(camera.discarded.isEmpty())

    personReply.complete(Result.success(Person(id = "person1", firstName = "Anne")))
    testDispatcher.scheduler.advanceUntilIdle()
  }

  @Test
  fun dismissedGalleryClearsBusyWithoutAPreview() {
    val vm = createViewModel()
    vm.onAddPerson()
    assertTrue(vm.onOpenPersonGallery())
    assertTrue(vm.uiState.value.isPersonPhotoBusy)

    vm.onPersonGalleryResult(null)

    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertNull(vm.uiState.value.personPhotoPreviewPath)
  }

  @Test
  fun unavailableGalleryClearsBusyWithoutAMessage() {
    val vm = createViewModel()
    vm.onAddPerson()
    assertTrue(vm.onOpenPersonGallery())

    vm.onPersonGalleryUnavailable()

    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertNull(vm.uiState.value.personPhotoErrorMsgRes)
    assertNull(vm.uiState.value.personPhotoPreviewPath)
  }

  @Test
  fun galleryReadFailureExposesAnErrorThatCanBeCleared() {
    val vm = createViewModel(pictureReader = SelectedPictureReader { throw IOException("bad") })
    vm.onAddPerson()
    assertTrue(vm.onOpenPersonGallery())
    vm.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(R.string.photoErrorKeep, vm.uiState.value.personPhotoErrorMsgRes)
    assertNull(vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)

    vm.clearPersonPhotoErrorMsg()

    assertNull(vm.uiState.value.personPhotoErrorMsgRes)
  }

  @Test
  fun cancelledGalleryReadClearsBusyWithoutAMessage() {
    val vm =
        createViewModel(
            pictureReader = SelectedPictureReader { throw CancellationException("stop") }
        )
    vm.onAddPerson()
    assertTrue(vm.onOpenPersonGallery())
    vm.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertNull(vm.uiState.value.personPhotoErrorMsgRes)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertNull(vm.uiState.value.personPhotoPreviewPath)
  }

  @Test
  fun takePersonPhotoFailureSetsPhotoErrorAndClearsBusy() {
    val camera = FakeCapturedPictureSource().apply { failCreate = IOException("no file") }
    val vm = createViewModel(capturedPictureSource = camera)
    vm.onAddPerson()

    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(R.string.photoErrorKeep, vm.uiState.value.personPhotoErrorMsgRes)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertTrue(camera.kept.isNotEmpty())
  }

  @Test
  fun cancelledCameraCaptureClearsBusyAndKeepsNoPreview() {
    val camera = FakeCapturedPictureSource()
    val vm = createViewModel(capturedPictureSource = camera)
    vm.capturePersonPhoto(camera, saved = false)

    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertNull(vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
  }

  @Test
  fun unavailableCameraSetsCameraErrorAndDiscardsCapture() {
    val camera = FakeCapturedPictureSource()
    val vm = createViewModel(capturedPictureSource = camera)
    vm.onAddPerson()
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()

    vm.onPersonCameraUnavailable("content://capture/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(R.string.photoErrorCamera, vm.uiState.value.personPhotoErrorMsgRes)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
  }

  @Test
  fun unreadableCameraCaptureIsDiscardedWithPhotoError() {
    val camera = FakeCapturedPictureSource().apply { failRead = true }
    val vm = createViewModel(capturedPictureSource = camera)
    vm.capturePersonPhoto(camera, saved = true)

    assertEquals(R.string.photoErrorKeep, vm.uiState.value.personPhotoErrorMsgRes)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertNull(vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
  }

  @Test
  fun secondCameraDraftReplacesPreviewAndDiscardsTheFirstCapture() {
    val first = folder.newFile("cam-first.jpg")
    val second = folder.newFile("cam-second.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = first
    camera.files["content://capture/2"] = second
    val vm = createViewModel(capturedPictureSource = camera)
    vm.capturePersonPhoto(camera, saved = true)
    assertEquals(first.path, vm.uiState.value.personPhotoPreviewPath)

    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    vm.onPersonPictureCaptured("content://capture/2")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(second.path, vm.uiState.value.personPhotoPreviewPath)
    assertEquals(listOf("content://capture/1"), camera.discarded)
  }

  @Test
  fun setPhotoCannotPrepareStillClosesDialogAndSurfacesPrepareError() {
    loadCircle(CareCircle(id = "circle1"))
    val file = folder.newFile("cannot-prepare.jpg")
    val photos = FakePersonPhotoRepository().apply { error = PersonPhotoError.CannotPreparePhoto }
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm =
        createViewModel(
            photoRepository = photos,
            pictureReader = SelectedPictureReader { pickedImage(file) },
        )
    vm.choosePersonPhoto("content://gallery/1")
    vm.setPersonFirstName("Anne")

    vm.addPerson(circle)
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(listOf("setPhoto circle1:person1"), photos.calls)
    assertFalse(vm.uiState.value.isAddPersonOpen)
    assertEquals(
        R.string.createProfileErrorCannotPreparePhoto,
        vm.uiState.value.personPhotoErrorMsgRes,
    )
    assertNull(vm.uiState.value.errorMsgRes)
  }

  @Test
  fun leavingTheScreenDiscardsAnOpenPersonPhotoDraft() {
    val file = folder.newFile("cleared-draft.jpg")
    val vm = createViewModel(pictureReader = SelectedPictureReader { pickedImage(file) })
    vm.choosePersonPhoto("content://gallery/1")
    assertEquals(file.path, vm.uiState.value.personPhotoPreviewPath)

    val store = ViewModelStore()
    ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
              @Suppress("UNCHECKED_CAST")
              override fun <T : ViewModel> create(modelClass: Class<T>): T = vm as T
            },
        )
        .get(AddPersonViewModel::class.java)
    store.clear()
    testDispatcher.scheduler.advanceUntilIdle()

    assertFalse(file.exists())
  }

  @Test
  fun dismissWhileCameraCaptureIsInFlightDiscardsThePreparedFile() {
    val draft = folder.newFile("draft-before-second-shot.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = draft
    val vm = createViewModel(capturedPictureSource = camera)
    vm.capturePersonPhoto(camera, saved = true)
    assertEquals(draft.path, vm.uiState.value.personPhotoPreviewPath)

    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    assertEquals(listOf(null, "content://capture/1"), camera.kept)

    vm.dismissAddPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(listOf("content://capture/2", "content://capture/1"), camera.discarded)
    assertNull(vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
  }

  @Test
  fun galleryResultAfterDialogClosedDoesNotSetAPreview() {
    val file = folder.newFile("closed-dialog.jpg")
    val vm = createViewModel(pictureReader = SelectedPictureReader { pickedImage(file) })
    vm.onAddPerson()
    vm.dismissAddPerson()

    vm.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertNull(vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
  }

  @Test
  fun dismissWhileCameraReadIsInFlightDiscardsTheCaptureWithoutAPreview() {
    val file = folder.newFile("read-after-dismiss.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = file
    camera.readGate = CompletableDeferred()
    val vm = createViewModel(capturedPictureSource = camera)
    vm.onAddPerson()
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    vm.onPersonPictureCaptured("content://capture/1")
    testDispatcher.scheduler.advanceUntilIdle()

    vm.dismissAddPerson()
    camera.readGate?.complete(Unit)
    testDispatcher.scheduler.advanceUntilIdle()

    assertNull(vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertEquals(listOf("content://capture/1"), camera.discarded)
  }

  @Test
  fun galleryResultWithoutOpeningThePickerStillSetsAPreview() {
    val file = folder.newFile("unrequested-gallery.jpg")
    val gate = CompletableDeferred<PickedImage>()
    val vm = createViewModel(pictureReader = SelectedPictureReader { gate.await() })
    vm.onAddPerson()
    assertFalse(vm.uiState.value.isPersonPhotoBusy)

    vm.onPersonGalleryResult("content://gallery/1")
    assertTrue(vm.uiState.value.isPersonPhotoBusy)
    gate.complete(pickedImage(file))
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(file.path, vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
  }

  @Test
  fun choosingTheSameGalleryFileAgainKeepsIt() {
    val file = folder.newFile("same-draft.jpg")
    val vm = createViewModel(pictureReader = SelectedPictureReader { pickedImage(file) })
    vm.choosePersonPhoto("content://gallery/1")
    assertTrue(vm.onOpenPersonGallery())
    vm.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(file.path, vm.uiState.value.personPhotoPreviewPath)
    assertTrue(file.exists())
  }

  @Test
  fun captureResultAfterTheDialogClosedIsDiscarded() {
    val file = folder.newFile("closed-capture.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = file
    val vm = createViewModel(capturedPictureSource = camera)
    vm.onAddPerson()
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()

    // dismissAddPerson clears the in-flight capture; a late camera result is then ignored.
    vm.dismissAddPerson()
    testDispatcher.scheduler.advanceUntilIdle()
    vm.onPersonPictureCaptured("content://capture/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertNull(vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertFalse(vm.uiState.value.isAddPersonOpen)
  }

  @Test
  fun cancellingMismatchedCaptureKeepsActiveCaptureBusy() {
    val camera = FakeCapturedPictureSource()
    val vm = createViewModel(capturedPictureSource = camera)
    vm.onAddPerson()
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()

    vm.onPersonCaptureCancelled("content://capture/other")
    vm.onPersonCameraUnavailable("content://capture/other")
    testDispatcher.scheduler.advanceUntilIdle()

    assertTrue(vm.uiState.value.isPersonPhotoBusy)
    assertNull(vm.uiState.value.personPhotoErrorMsgRes)
    assertTrue(camera.discarded.isEmpty())
    assertFalse(vm.onOpenPersonGallery())

    vm.onPersonCaptureCancelled("content://capture/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertTrue(vm.onOpenPersonGallery())
  }

  @Test
  fun unrequestedCaptureResultIsIgnored() {
    val file = folder.newFile("late-capture.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = file
    val vm = createViewModel(capturedPictureSource = camera)
    vm.onAddPerson()

    vm.onPersonPictureCaptured("content://capture/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertNull(vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
  }

  @Test
  fun galleryReadFinishingAfterDismissDeletesTheFileAndKeepsNoPreview() {
    val gate = CompletableDeferred<PickedImage>()
    val file = folder.newFile("late-gallery.jpg")
    val vm = createViewModel(pictureReader = SelectedPictureReader { gate.await() })
    vm.onAddPerson()
    assertTrue(vm.onOpenPersonGallery())
    vm.onPersonGalleryResult("content://gallery/1")

    vm.dismissAddPerson()
    gate.complete(pickedImage(file))
    testDispatcher.scheduler.advanceUntilIdle()
    vm.onAddPerson()

    assertNull(vm.uiState.value.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertFalse(file.exists())
  }

  @Test
  fun capturePreparedAfterDismissIsDiscardedAndNotRequested() {
    val gate = CompletableDeferred<Unit>()
    val camera = FakeCapturedPictureSource().apply { createGate = gate }
    val requests = mutableListOf<String>()
    val vm = createViewModel(capturedPictureSource = camera)
    val collectJob =
        CoroutineScope(testDispatcher).launch {
          vm.personCaptureRequests.collect { requests += it }
        }
    vm.onAddPerson()
    vm.onTakePersonPhoto()

    vm.dismissAddPerson()
    gate.complete(Unit)
    testDispatcher.scheduler.advanceUntilIdle()
    collectJob.cancel()

    assertTrue(requests.isEmpty())
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
  }

  @Test
  fun addPersonIsIgnoredWhileThePhotoIsBusy() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    assertTrue(vm.onOpenPersonGallery())

    vm.addPerson(circle)
    testDispatcher.scheduler.advanceUntilIdle()

    assertFalse(vm.uiState.value.isAddingPerson)
    assertTrue(vm.uiState.value.isAddPersonOpen)
    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
  }

  @Test
  fun personPhotoCancelAndDiscardFailuresStayQuiet() {
    val camera = FakeCapturedPictureSource()
    val vm = createViewModel(capturedPictureSource = camera)
    vm.capturePersonPhoto(camera, saved = true)
    vm.dismissAddPerson()
    testDispatcher.scheduler.advanceUntilIdle()
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertNull(vm.uiState.value.personPhotoErrorMsgRes)

    vm.onAddPerson()
    camera.failCreate = CancellationException("stop")
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertNull(vm.uiState.value.personPhotoErrorMsgRes)
    assertNull(vm.uiState.value.personPhotoPreviewPath)

    camera.failCreate = null
    camera.failReadWith = CancellationException("stop")
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    vm.onPersonPictureCaptured("content://capture/2")
    testDispatcher.scheduler.advanceUntilIdle()
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertNull(vm.uiState.value.personPhotoErrorMsgRes)
    assertNull(vm.uiState.value.personPhotoPreviewPath)

    camera.failReadWith = null
    camera.failDiscard = CancellationException("stop")
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    vm.onPersonCaptureCancelled("content://capture/3")
    testDispatcher.scheduler.advanceUntilIdle()
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertNull(vm.uiState.value.personPhotoErrorMsgRes)
    assertTrue(camera.discarded.contains("content://capture/3"))

    camera.failDiscard = IOException("busy")
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    vm.onPersonCaptureCancelled("content://capture/4")
    testDispatcher.scheduler.advanceUntilIdle()
    assertFalse(vm.uiState.value.isPersonPhotoBusy)
    assertNull(vm.uiState.value.personPhotoErrorMsgRes)
    assertTrue(camera.discarded.contains("content://capture/4"))
  }

  @Test
  fun typedTextStopsAtEachFieldsMaxLength() {
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("c".repeat(InputValidation.NAME_MAX_LENGTH + 1))
    assertEquals(InputValidation.NAME_MAX_LENGTH, vm.uiState.value.personFirstName.length)
  }

  @Test
  fun successfulAddPersonEmitsOnPersonAdded() = runTest {
    loadCircle(CareCircle(id = "circle1"))
    val saved = Person(id = "person1", firstName = "Anne", lastName = "Dupont")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    vm.setPersonLastName("Dupont")

    vm.addPerson(circle)
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(saved, vm.personAdded.first())
  }

  @Test
  fun failedAddPersonDoesNotEmitOnPersonAdded() = runTest {
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.failure(IOException("offline"))
    val vm = createViewModel()
    vm.setPersonFirstName("Anne")

    vm.addPerson(circle)
    testDispatcher.scheduler.advanceUntilIdle()

    assertNull(withTimeoutOrNull(100.milliseconds) { vm.personAdded.first() })
  }
}
