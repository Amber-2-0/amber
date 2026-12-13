// Written by MeiliV, with assistance from OpenAI Codex
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.amber.data.authentication.SignedInUser
import com.github.se.amber.data.connectivity.AlwaysOnlineMonitor
import com.github.se.amber.data.onboarding.FirebaseOnboardingRepository
import com.github.se.amber.data.profile.FirebaseProfileRepository
import com.github.se.amber.e2e.FirebaseEmulator
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises [FirebaseCareCircleRepository.addPerson] against the Auth and Firestore emulators. */
@RunWith(AndroidJUnit4::class)
class FirebaseCareCircleRepositoryInstrumentedTest {
  @Before
  fun connectToEmulators() {
    FirebaseEmulator.requireOrSkip()
    FirebaseEmulator.useForDefaultApp()
  }

  @Test
  fun addPerson_createsPersonAndStoresItInCircle() = runBlocking {
    val circle = createCaregiverCircle("Ada")
    val circleDocument = Firebase.firestore.collection("careCircles").document(circle.id)
    val before =
        checkNotNull(circleDocument.get(Source.SERVER).await().toObject(CareCircle::class.java))
    val person = Person(firstName = "  Anne  ", lastName = "  Dupont  ", nickname = "  Nana  ")
    assertTrue(before.people.isEmpty())
    assertTrue(person.id.isBlank())

    val saved =
        FirebaseCareCircleRepository(AlwaysOnlineMonitor, Firebase.firestore)
            .addPerson(circle.id, person)
            .getOrThrow()
    // addPerson returns before the server has the write
    Firebase.firestore.waitForPendingWrites().await()
    val after =
        checkNotNull(circleDocument.get(Source.SERVER).await().toObject(CareCircle::class.java))

    assertTrue(saved.id.isNotBlank())
    assertEquals("Anne", saved.firstName)
    assertEquals("Dupont", saved.lastName)
    assertEquals("Nana", saved.nickname)
    assertEquals(1, after.people.size)
    assertEquals(saved, after.people[saved.id])
    assertEquals(circle.memberIds, after.memberIds)
  }

  @Test
  fun addPerson_preservesPeopleAlreadyInCircle() = runBlocking {
    val circle = createCaregiverCircle("Ada")
    val repository = FirebaseCareCircleRepository(AlwaysOnlineMonitor, Firebase.firestore)

    val first = repository.addPerson(circle.id, Person(firstName = "Anne")).getOrThrow()
    val second = repository.addPerson(circle.id, Person(firstName = "Bob")).getOrThrow()
    Firebase.firestore.waitForPendingWrites().await()
    val circleDocument = Firebase.firestore.collection("careCircles").document(circle.id)
    val stored =
        checkNotNull(circleDocument.get(Source.SERVER).await().toObject(CareCircle::class.java))

    assertNotEquals(first.id, second.id)
    assertEquals(2, stored.people.size)
    assertEquals(first, stored.people[first.id])
    assertEquals(second, stored.people[second.id])
  }

  // Creates the circle as a member, switches to a different signed-in user, and attempts the write.
  // addPerson doesn't wait for the server, so the refusal only shows in what the server keeps.
  @Test
  fun addPerson_signedInNonMemberIsNotKeptByServer() = runBlocking {
    val ownerEmail = "person-${UUID.randomUUID()}@amber.test"
    val circle = createCaregiverCircle("Ada", ownerEmail)

    // Creating another Auth user signs the test in as that user.
    val email = "outsider-${UUID.randomUUID()}@amber.test"
    Firebase.auth.createUserWithEmailAndPassword(email, PASSWORD).await()
    val outsiderId = checkNotNull(Firebase.auth.currentUser).uid
    assertTrue(outsiderId !in circle.memberIds)

    val result =
        FirebaseCareCircleRepository(AlwaysOnlineMonitor, Firebase.firestore)
            .addPerson(circle.id, Person(firstName = "Anne"))
    // Resolves once the server has refused the write
    Firebase.firestore.waitForPendingWrites().await()

    Firebase.auth.signInWithEmailAndPassword(ownerEmail, PASSWORD).await()
    val circleDocument = Firebase.firestore.collection("careCircles").document(circle.id)
    val stored =
        checkNotNull(circleDocument.get(Source.SERVER).await().toObject(CareCircle::class.java))
    assertTrue(result.isSuccess)
    assertTrue(stored.people.isEmpty())
  }

  private suspend fun createCaregiverCircle(
      firstName: String,
      email: String = "person-${UUID.randomUUID()}@amber.test",
  ): CareCircle {
    val uniqueId = UUID.randomUUID().toString()
    Firebase.auth.createUserWithEmailAndPassword(email, PASSWORD).await()
    FirebaseProfileRepository(
            AlwaysOnlineMonitor,
            SignedInUser { Firebase.auth.currentUser?.uid },
            Firebase.firestore,
        )
        .createProfile(Person(firstName = firstName), Role.CAREGIVER)
        .getOrThrow()
    return FirebaseOnboardingRepository(
            SignedInUser { Firebase.auth.currentUser?.uid },
            Firebase.firestore,
        )
        .createInitialCareCircle("Family $uniqueId")
        .getOrThrow()
  }

  private companion object {
    const val PASSWORD = "Password123!"
  }
}
