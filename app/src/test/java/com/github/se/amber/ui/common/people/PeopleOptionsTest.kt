// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.people

import com.github.se.amber.R
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.ui.utils.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    assertTrue("alice" in options)
    assertTrue("bob" in options)
    assertTrue("patient" in options)
    assertTrue("p1" in options)
    assertEquals(UiText.Dynamic("Alice"), options["alice"])
    assertEquals(UiText.Dynamic("Nana"), options["p1"])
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
    assertFalse(unknownMemberLabel(1) is UiText.Dynamic)
  }
}
