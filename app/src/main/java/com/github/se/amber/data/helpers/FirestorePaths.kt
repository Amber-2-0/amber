// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.helpers

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore

/**
 * The names of the app's Firestore collections, the same as in the security rules. Storage paths
 * start with the same folder, `careCircles/{circleId}/`: the data layer builds and checks them with
 * [CARE_CIRCLES], while the upload screens and `MediaItem` still write it out.
 */
object FirestorePaths {
  const val CARE_CIRCLES = "careCircles"
  const val USERS = "users"
  const val INVITATIONS = "invitations"

  /** Under a care circle. */
  const val MEDIA = "media"

  /** Under a care circle. */
  const val APPOINTMENTS = "appointments"
}

/** Every care circle. */
fun FirebaseFirestore.careCircles(): CollectionReference = collection(FirestorePaths.CARE_CIRCLES)

/** The care circle [circleId]. */
fun FirebaseFirestore.careCircle(circleId: String): DocumentReference =
    careCircles().document(circleId)

/** The profile of the user [uid]. */
fun FirebaseFirestore.user(uid: String): DocumentReference =
    collection(FirestorePaths.USERS).document(uid)

/** Every invitation. */
fun FirebaseFirestore.invitations(): CollectionReference = collection(FirestorePaths.INVITATIONS)

/** The media of the care circle [circleId]. */
fun FirebaseFirestore.circleMedia(circleId: String): CollectionReference =
    careCircle(circleId).collection(FirestorePaths.MEDIA)

/** The appointments of the care circle [circleId]. */
fun FirebaseFirestore.circleAppointments(circleId: String): CollectionReference =
    careCircle(circleId).collection(FirestorePaths.APPOINTMENTS)

/**
 * A new random id, for a document or an entry of a map field. Made on the phone, with no network
 * call, so it works offline. Unique across every collection, not only the one it is made in.
 */
fun FirebaseFirestore.newId(): String = careCircles().document().id
