// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.people

import com.github.se.amber.R
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.circle.displayNameOf
import com.github.se.amber.model.circle.taggableIds
import com.github.se.amber.model.user.Person
import com.github.se.amber.ui.utils.UiText
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Label of the [number]-th member (from 1) whose profile could not be read, so that several of them
 * can be told apart: "Unknown member 3" in English, "Membre inconnu 3" in French.
 */
fun unknownMemberLabel(number: Int): UiText =
    UiText.Resource(R.string.unknownMember, listOf(number))

/**
 * Member uids that can be picked as appointment attendees: every member except the patient, who is
 * always linked to the appointment.
 */
fun CareCircle.attendeeCandidateIds(): List<String> = memberIds.filter {
  it.isNotBlank() && it != patientId
}

/**
 * People available for tagging on upload screens: members and people of the circle, keyed by id and
 * labelled for [viewerUid].
 */
fun CareCircle.uploadPeopleOptions(
    members: Map<String, Person>,
    viewerUid: String?,
): Map<String, UiText> = peopleOptions(taggableIds(), members, viewerUid)

/**
 * Labels for [ids] as [viewerUid] should see them, using [members]' profiles for member uids.
 * Members whose profile is missing get [unknownMemberLabel], numbered in [ids] order.
 */
fun CareCircle.peopleOptions(
    ids: Collection<String>,
    members: Map<String, Person>,
    viewerUid: String?,
): Map<String, UiText> {
  var unknownCount = 0
  return ids.associateWith { id ->
    displayNameOf(id, viewerUid, members)?.let { UiText.Dynamic(it) }
        ?: unknownMemberLabel(++unknownCount)
  }
}

/** Reads the profiles of [uids]. A uid whose profile can't be read is left out. */
suspend fun ProfileRepository.peopleOf(uids: Collection<String>): Map<String, Person> =
    coroutineScope {
      uids
          .map { uid -> async { getProfile(uid).getOrNull()?.let { uid to it.person } } }
          .awaitAll()
          .filterNotNull()
          .toMap()
    }
