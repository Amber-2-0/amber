// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.helpers

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class FirestorePathsTest {
  private val firestore = mockk<FirebaseFirestore>()
  private val circles = mockk<CollectionReference>()
  private val circle = mockk<DocumentReference>()

  @Test
  fun theCollectionsOfACircleAreUnderItsDocument() {
    every { firestore.collection("careCircles") } returns circles
    every { circles.document(CIRCLE_ID) } returns circle
    val media = mockk<CollectionReference>()
    val appointments = mockk<CollectionReference>()
    every { circle.collection("media") } returns media
    every { circle.collection("appointments") } returns appointments

    assertSame(circle, firestore.careCircle(CIRCLE_ID))
    assertSame(media, firestore.circleMedia(CIRCLE_ID))
    assertSame(appointments, firestore.circleAppointments(CIRCLE_ID))
  }

  @Test
  fun usersAndInvitationsHaveTheirOwnCollections() {
    val users = mockk<CollectionReference>()
    val user = mockk<DocumentReference>()
    val invitations = mockk<CollectionReference>()
    every { firestore.collection("users") } returns users
    every { users.document(UID) } returns user
    every { firestore.collection("invitations") } returns invitations

    assertSame(user, firestore.user(UID))
    assertSame(invitations, firestore.invitations())
  }

  @Test
  fun aNewIdIsMadeOnThePhone() {
    every { firestore.collection("careCircles") } returns circles
    every { circles.document() } returns mockk { every { id } returns NEW_ID }

    assertEquals(NEW_ID, firestore.newId())
  }

  private companion object {
    const val CIRCLE_ID = "circle-1"
    const val UID = "caregiver-1"
    const val NEW_ID = "generated-id"
  }
}
