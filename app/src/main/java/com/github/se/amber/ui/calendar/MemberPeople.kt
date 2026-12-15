// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.calendar

import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.user.Person
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Reads each uid's profile [Person], skipping those that can't be read. Used to label appointment
 * attendees and circle-member chips.
 */
internal suspend fun loadMemberPeople(
    profileRepo: ProfileRepository,
    uids: List<String>,
): Map<String, Person> = coroutineScope {
  uids
      .map { uid -> async { profileRepo.getProfile(uid).getOrNull()?.let { uid to it.person } } }
      .awaitAll()
      .filterNotNull()
      .toMap()
}
