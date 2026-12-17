// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.people

import com.github.se.amber.R
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.utils.UiText
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for shared people-option helpers used by upload and appointments. */
class PeopleOptionsTest {

  private val circle =
      CareCircle(
          id = "c1",
          patientId = "patient",
          memberIds = listOf("patient", "alice", "bob"),
          people = mapOf("p1" to Person(id = "p1", firstName = "Nana")),
      )

  @Test
  fun attendeeCandidateIdsOmitThePatient() {
    assertEquals(listOf("alice", "bob"), circle.attendeeCandidateIds())
  }

  @Test
  fun attendeeCandidateIdsSkipBlankMemberIds() {
    val withBlank = circle.copy(memberIds = listOf("patient", "", "alice"))
    assertEquals(listOf("alice"), withBlank.attendeeCandidateIds())
  }

  @Test
  fun uploadPeopleOptionsIncludeMembersAndPeople() {
    val members =
        mapOf(
            "alice" to Person(id = "alice", firstName = "Alice"),
            "bob" to Person(id = "bob", firstName = "Bob"),
        )
    val options = circle.uploadPeopleOptions(members, viewerUid = "alice")
    assertEquals(
        mapOf(
            "patient" to unknownMemberLabel(1),
            "alice" to UiText.Dynamic("Alice"),
            "bob" to UiText.Dynamic("Bob"),
            "p1" to UiText.Dynamic("Nana"),
        ),
        options,
    )
  }

  @Test
  fun peopleOptionsLabelUnreadableMembers() {
    val options =
        circle.peopleOptions(listOf("alice", "ghost"), members = emptyMap(), viewerUid = null)
    assertEquals(UiText.Resource(R.string.unknownMember, listOf(1)), options["alice"])
    assertEquals(UiText.Resource(R.string.unknownMember, listOf(2)), options["ghost"])
  }

  @Test
  fun unknownMemberLabelIsAppText() {
    assertEquals(UiText.Resource(R.string.unknownMember, listOf(3)), unknownMemberLabel(3))
  }

  @Test
  fun peopleOfReadsProfilesAndSkipsFailures() = runTest {
    val profileRepo = mockk<ProfileRepository>()
    coEvery { profileRepo.getProfile("alice") } returns
        Result.success(
            UserProfile(
                uid = "alice",
                circleIds = listOf("c1"),
                person = Person(id = "alice", firstName = "Alice"),
            )
        )
    coEvery { profileRepo.getProfile("ghost") } returns Result.failure(RuntimeException("gone"))

    assertEquals(
        mapOf("alice" to Person(id = "alice", firstName = "Alice")),
        profileRepo.peopleOf(listOf("alice", "ghost")),
    )
  }

  @Test
  fun peopleOfWithNoUidsIsEmpty() = runTest {
    val profileRepo = mockk<ProfileRepository>()
    assertTrue(profileRepo.peopleOf(emptyList()).isEmpty())
  }
}
