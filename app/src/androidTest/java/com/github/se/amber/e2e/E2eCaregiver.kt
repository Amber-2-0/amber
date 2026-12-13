// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.e2e

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.data.authentication.SignedInUser
import com.github.se.amber.data.circle.FirebaseCareCircleRepository
import com.github.se.amber.data.connectivity.AlwaysOnlineMonitor
import com.github.se.amber.data.invitation.FirebaseInvitationCreationRepository
import com.github.se.amber.data.invitation.FirebaseInvitationRedemptionRepository
import com.github.se.amber.data.media.MediaRepositoryProvider
import com.github.se.amber.data.onboarding.FirebaseOnboardingRepository
import com.github.se.amber.data.profile.FirebaseProfileRepository
import com.github.se.amber.e2e.FirebaseEmulator.Service
import com.github.se.amber.model.location.EARTH_RADIUS_METERS
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.MAX_LONGITUDE
import com.github.se.amber.model.location.Place
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.firestore
import com.google.firebase.functions.FirebaseFunctions
import java.io.File
import kotlin.math.PI
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * A signed-in caregiver with a care circle, ready for an upload test, on the Firebase emulators.
 * [addPatient] can then add a patient to the circle.
 *
 * [setUp] signs the caregiver in straight through Firebase Auth, with no sign-in screens. It then
 * creates her profile and circle through the app's repositories, as onboarding does. The circle
 * gets Tom, a person without an account, and Grandma's house, a saved place. The emulators can't
 * create the circle's storage bucket, so [EmulatorAdmin] records one, in place of the backend.
 * [cleanUp] deletes all of this, and only this.
 *
 * Call [setUp] from the test's `@Before`, before the app starts, and [cleanUp] from its `@After`.
 *
 * @param runId the test run's id, which makes every name and id of the run unique
 */
class E2eCaregiver(private val runId: String) {
  /** The circle's storage bucket on the Storage emulator. */
  val bucket = "demo-amber-e2e-$runId"

  /** The app's circle repository, built once [setUp] has pointed Firestore at the emulator. */
  val circleRepository by lazy {
    FirebaseCareCircleRepository(AlwaysOnlineMonitor, Firebase.firestore)
  }

  /** The caregiver's uid. */
  lateinit var uid: String
    private set

  /** The id of the caregiver's circle. */
  lateinit var circleId: String
    private set

  /** Tom, a person of the circle without an account. */
  lateinit var tom: Person
    private set

  /** Grandma's house, one of the circle's saved places. */
  lateinit var savedPlace: Place
    private set

  /** The uids of the accounts [setUp] created, for [cleanUp] to delete them. */
  private val uids = mutableListOf<String>()

  /**
   * Checks the Auth, Firestore and Storage emulators, points the app at them, then creates the
   * signed-in caregiver, her circle, Tom, the saved place and the bucket.
   */
  fun setUp() {
    FirebaseEmulator.requireOrSkip(setOf(Service.AUTH, Service.FIRESTORE, Service.STORAGE))
    FirebaseEmulator.useForDefaultApp()
    FirebaseEmulator.useStorageFor(bucket)

    runBlocking {
      uid = signIn("ada-$runId@amber.test", NAME)
      FirebaseProfileRepository(
              AlwaysOnlineMonitor,
              SignedInUser { Firebase.auth.currentUser?.uid },
              Firebase.firestore,
          )
          .createProfile(Person(firstName = NAME, lastName = "Lovelace"), Role.CAREGIVER)
          .getOrThrow()
      circleId =
          FirebaseOnboardingRepository(
                  SignedInUser { Firebase.auth.currentUser?.uid },
                  Firebase.firestore,
              )
              .createInitialCareCircle("E2E family")
              .getOrThrow()
              .id
      tom = circleRepository.addPerson(circleId, Person(firstName = PERSON_NAME)).getOrThrow()
      savedPlace = saveFrequentPlace()
    }
    EmulatorAdmin.setStorageBucket(circleId, bucket)
  }

  /**
   * Deletes what [setUp] created: the bucket's files, the circle and its subcollections, the
   * profile and the account. Each step runs even if an earlier one failed (see [runQuietly]).
   */
  fun cleanUp() {
    if (uids.isEmpty()) return // skipped before anything was created
    runQuietly("the bucket's files") { EmulatorAdmin.deleteBucketFiles(bucket) }
    if (::circleId.isInitialized) runQuietly("the circle") { EmulatorAdmin.deleteCircle(circleId) }
    runQuietly("the profiles") { EmulatorAdmin.deleteProfiles(uids) }
    runQuietly("the accounts") { EmulatorAdmin.deleteAccounts(uids) }
  }

  /**
   * Adds a patient to the circle and leaves her signed in, so the app opens on her home: the
   * caregiver creates an invitation, then the patient signs in, creates her profile and redeems it,
   * as the onboarding screens do. Joining on the screens is [InvitationEndToEndTest]'s journey.
   *
   * Call it after [setUp] and after whatever the caregiver must add while signed in, since it signs
   * her out. [cleanUp] deletes the patient's account and profile too.
   *
   * @param email the patient's email address
   * @param firstName the patient's first name, also her display name
   * @param lastName the patient's last name
   * @return the patient's uid
   */
  fun addPatient(email: String, firstName: String, lastName: String): String = runBlocking {
    val code =
        FirebaseInvitationCreationRepository(
                SignedInUser { Firebase.auth.currentUser?.uid },
                Firebase.firestore,
            )
            .createInvitation(circleId)
            .getOrThrow()
    val patientUid = signIn(email, firstName)
    FirebaseProfileRepository(
            AlwaysOnlineMonitor,
            SignedInUser { Firebase.auth.currentUser?.uid },
            Firebase.firestore,
        )
        .createProfile(Person(firstName = firstName, lastName = lastName), Role.PATIENT)
        .getOrThrow()
    FirebaseInvitationRedemptionRepository(FirebaseFunctions.getInstance())
        .redeemInvitation(code)
        .getOrThrow()
    patientUid
  }

  /**
   * Adds a small picture, as the caregiver, and waits until the background send has stored it in
   * the emulators. Each picture is newer than the ones added before.
   *
   * Call it after [setUp] and before [addPatient], which signs her out.
   *
   * @param location where the picture was taken
   * @return the stored picture
   */
  fun addPicture(location: GeoLocation): MediaItem.Picture = runBlocking {
    val repository = MediaRepositoryProvider.default.repository
    val circle = circleRepository.getCircle(circleId).getOrThrow()
    val id = repository.newMediaId(circleId)
    val item =
        MediaItem.Picture(
            id = id,
            authorId = uid,
            storagePath = "careCircles/$circleId/media/$id.jpg",
            createdAt = System.currentTimeMillis(),
            location = location,
            width = PICTURE_SIZE,
            height = PICTURE_SIZE,
        )
    repository.addMedia(circle, item, pictureFile(id))
    withTimeout(SEND_TIMEOUT_MILLIS.milliseconds) {
      // the approved media are those in Firestore: the send is over once this one shows
      repository.observeApprovedMedia(circleId).first { media -> media.any { it.id == id } }
    }
    item
  }

  /**
   * Runs one cleanup step, logging instead of throwing if it fails, so a cleanup failure can't hide
   * the test's own result.
   *
   * @param what what the step deletes, for the log
   * @param step the cleanup step
   */
  fun runQuietly(what: String, step: () -> Unit) {
    try {
      step()
    } catch (e: Exception) {
      Log.w(TAG, "Couldn't delete $what of run $runId", e)
    }
  }

  /**
   * Signs a user in straight through Firebase Auth, creating them on first sign-in. The token is
   * the one [FakeGoogleAccount] gives the app, so signing in again from the app gives the same
   * user.
   *
   * @param email the user's email address
   * @param name the user's display name
   * @return the user's uid
   */
  private suspend fun signIn(email: String, name: String): String {
    val credential = GoogleAuthProvider.getCredential(unsignedGoogleIdToken(email, name), null)
    val signedIn = checkNotNull(Firebase.auth.signInWithCredential(credential).await().user).uid
    uids += signedIn
    return signedIn
  }

  /**
   * Saves a place the patient often goes to in the circle. The app has no repository call for it
   * yet, so it is written the way the rules expect a caregiver to: one entry of `places`, by its
   * id, as `FirebaseCareCircleRepository.addPerson` writes one person.
   *
   * @return the saved place
   */
  private suspend fun saveFrequentPlace(): Place {
    val place =
        Place(
            id = circleRepository.newId(),
            name = PLACE_NAME,
            location = GeoLocation(lat = PLACE_LAT, lng = PLACE_LNG),
        )
    Firebase.firestore
        .collection("careCircles")
        .document(circleId)
        .update(FieldPath.of("places", place.id), place)
        .await()
    return place
  }

  /**
   * A small one-colour JPEG in the app's cache, for [addPicture] to move.
   *
   * @param id the picture's media id, which names the file
   */
  private fun pictureFile(id: String): File {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val file = File(context.cacheDir, "e2e-picture-$id.jpg")
    val bitmap = Bitmap.createBitmap(PICTURE_SIZE, PICTURE_SIZE, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(Color.rgb(PICTURE_RED, PICTURE_GREEN, PICTURE_BLUE))
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
    bitmap.recycle()
    return file
  }

  /** Holds [movedNorth] and the names of what [setUp] creates. */
  companion object {
    /**
     * This place moved [meters] north, with no place name, as a search might give.
     *
     * @param meters how far north
     */
    fun GeoLocation.movedNorth(meters: Double): GeoLocation =
        GeoLocation(lat = checkNotNull(lat) + meters / METERS_PER_DEGREE_OF_LATITUDE, lng = lng)

    private const val TAG = "E2eCaregiver"
    /** The caregiver's first name. */
    const val NAME = "Ada"
    /** Tom's first name. */
    const val PERSON_NAME = "Tom"
    /** The saved place's name. */
    const val PLACE_NAME = "Grandma's house"
    private const val PLACE_LAT = 46.5191
    private const val PLACE_LNG = 6.5668
    private const val PICTURE_SIZE = 64
    // a warm orange, like a sunset at Grandma's
    private const val PICTURE_RED = 230
    private const val PICTURE_GREEN = 140
    private const val PICTURE_BLUE = 60
    private const val JPEG_QUALITY = 90
    // the send is a WorkManager job: it uploads the file, then creates the document
    private const val SEND_TIMEOUT_MILLIS = 60_000L
    // the same everywhere on a sphere: half the Earth's circumference over half a turn
    private const val METERS_PER_DEGREE_OF_LATITUDE = PI * EARTH_RADIUS_METERS / MAX_LONGITUDE
  }
}
