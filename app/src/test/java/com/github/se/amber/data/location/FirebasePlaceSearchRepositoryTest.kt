// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.location

import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.TestPlaces.LAUSANNE
import com.github.se.amber.model.validation.InputValidation
import com.google.android.gms.tasks.Tasks
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.FirebaseFunctionsException.Code
import com.google.firebase.functions.HttpsCallableReference
import com.google.firebase.functions.HttpsCallableResult
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Robolectric gives the test Android's org.json, to read the function's answer from its file. */
@RunWith(RobolectricTestRunner::class)
class FirebasePlaceSearchRepositoryTest {

  private val callable = mockk<HttpsCallableReference>(relaxed = true)
  private val sent = slot<Any>()
  private lateinit var repository: FirebasePlaceSearchRepository

  /** The function's answer, as Firebase decodes it: maps, lists, numbers and nulls. */
  @Suppress("UNCHECKED_CAST")
  private val answer = JSONObject(FUNCTION_ANSWER.readText()).decoded() as Map<String, Any?>

  @Suppress("UNCHECKED_CAST")
  private val answerPlaces = answer.getValue("places") as List<Map<String, Any?>>

  /** Where the user stands. */
  private val here = LAUSANNE.copy(placeName = null)

  private fun Any?.decoded(): Any? =
      when (this) {
        is JSONObject -> keys().asSequence().associateWith { get(it).decoded() }
        is JSONArray -> (0 until length()).map { get(it).decoded() }
        JSONObject.NULL -> null
        else -> this
      }

  @Before
  fun setUp() {
    val functions = mockk<FirebaseFunctions>()
    every { functions.getHttpsCallable("searchPlaces") } returns callable
    // the app in French
    RuntimeEnvironment.setQualifiers("fr")
    repository =
        FirebasePlaceSearchRepository(functions, ApplicationProvider.getApplicationContext())
  }

  private fun respondWith(data: Any?) {
    val result = HttpsCallableResult::class.java.getConstructor(Any::class.java).newInstance(data)
    every { callable.call(capture(sent)) } returns Tasks.forResult(result)
  }

  private fun failWith(exception: Exception) {
    every { callable.call(any()) } returns Tasks.forException(exception)
  }

  private fun search(query: String, near: GeoLocation? = null) = runBlocking {
    repository.searchNear(query, near)
  }

  @Test
  fun sendsTheTrimmedQueryThePointAndTheLanguage_andReadsTheFunctionsPlaces() {
    respondWith(answer)

    val places = search("  Migros ", near = here).getOrThrow()

    // only what the function accepts, and nothing about the user
    assertEquals(
        mapOf(
            "query" to "Migros",
            "language" to "fr",
            "near" to mapOf("lat" to here.lat, "lng" to here.lng),
        ),
        sent.captured,
    )
    // The function's own test checks it returns this file: both sides read the format the same way
    assertEquals(
        answerPlaces.map {
          FoundPlace(
              GeoLocation(
                  lat = (it.getValue("lat") as Number).toDouble(),
                  lng = (it.getValue("lng") as Number).toDouble(),
                  placeName = it.getValue("name") as String,
              ),
              address = it["address"] as String?,
          )
        },
        places,
    )
    // a place the search gave no address for has none, rather than an empty line
    assertTrue(places.any { it.address == null })
  }

  @Test
  fun theOneLineSearch_namesEachPlaceByItsAddress_orByItsNameWithoutOne_andSearchesAroundNothing() {
    respondWith(answer)

    val places = runBlocking { repository.search("Migros") }.getOrThrow()

    assertFalse((sent.captured as Map<*, *>).containsKey("near"))
    assertEquals(
        answerPlaces.map {
          GeoLocation(
              lat = (it.getValue("lat") as Number).toDouble(),
              lng = (it.getValue("lng") as Number).toDouble(),
              placeName = (it["address"] ?: it.getValue("name")) as String,
          )
        },
        places,
    )
  }

  @Test
  fun waitsLongerThanTheFunctionWaitsForGoogle_soItsUnavailableAnswerArrivesInTime() {
    respondWith(answer)

    search("Migros")

    verify { callable.setTimeout(PLACE_SEARCH_TIMEOUT.inWholeMilliseconds, TimeUnit.MILLISECONDS) }
    assertTrue(
        "app $PLACE_SEARCH_TIMEOUT, function $FUNCTION_TIMEOUT",
        PLACE_SEARCH_TIMEOUT > FUNCTION_TIMEOUT,
    )
  }

  @Test
  fun sendsNoPointWithoutOne_andTheEnglishNamesOutsideFrench() {
    respondWith(answer)
    // the language changed since the repository was made: a German phone, so English names
    RuntimeEnvironment.setQualifiers("de")

    search("EPFL")
    assertEquals(mapOf("query" to "EPFL", "language" to "en"), sent.captured)

    // a place known only by its name isn't a point to search around
    search("EPFL", near = GeoLocation(placeName = "Grandma's house"))
    assertFalse((sent.captured as Map<*, *>).containsKey("near"))

    // the function only takes the app's two languages
    assertEquals("fr", FirebasePlaceSearchRepository.appLanguage(Locale.FRENCH))
    assertEquals("fr", FirebasePlaceSearchRepository.appLanguage(Locale.CANADA_FRENCH))
    assertEquals("en", FirebasePlaceSearchRepository.appLanguage(Locale.ENGLISH))
    assertEquals("en", FirebasePlaceSearchRepository.appLanguage(Locale.GERMAN))
  }

  @Test
  fun theFunctionTakesTheLongestQueryTheAppLetsTheUserType() {
    // Longer, the function would refuse what the field lets the user type, as a failed search
    assertEquals(
        InputValidation.PLACE_QUERY_MAX_LENGTH.toLong(),
        functionConstant("MAX_QUERY_LENGTH"),
    )
  }

  @Test
  fun aBlankQueryFindsNothing_withoutCallingTheFunction() {
    respondWith(answer)

    assertEquals(emptyList<FoundPlace>(), search("   ").getOrThrow())

    verify(exactly = 0) { callable.call(any()) }
  }

  @Test
  fun leavesOutThePlacesItCantRead_andABlankAddressIsNone() {
    val good = answerPlaces.first()
    respondWith(
        mapOf(
            "places" to
                listOf(
                    good,
                    good - "name",
                    good + ("name" to " "),
                    good + ("lat" to "46.5"),
                    good - "lng",
                    "not a place",
                    good + ("address" to " "),
                )
        )
    )

    val places = search("Migros").getOrThrow()

    assertEquals(2, places.size)
    assertEquals(good["address"], places[0].address)
    assertEquals(null, places[1].address)
    assertEquals(places[0].location, places[1].location)
  }

  @Test
  fun anAnswerItCantReadOrAFailedCallFails_butACancelledOneIsRethrown() {
    respondWith(mapOf("routes" to emptyList<Any>()))
    assertTrue(search("Migros").isFailure)

    respondWith(listOf(answer))
    assertTrue(search("Migros").isFailure)

    val unavailable =
        FirebaseFunctionsException::class
            .java
            .getConstructor(String::class.java, Code::class.java, Any::class.java)
            .newInstance("UNAVAILABLE", Code.UNAVAILABLE, null)
    failWith(unavailable)
    // Each failed call says so, not only the first
    repeat(2) { assertSame(unavailable, search("Migros").exceptionOrNull()) }

    val cancelled = CancellationException("The screen closed")
    every { callable.call(any()) } throws cancelled
    assertSame(cancelled, assertThrows(CancellationException::class.java) { search("Migros") })
  }

  private companion object {
    /**
     * The function's answer, shared with its own test in functions/, so the function and the app
     * agree on the format. The unit tests run from the app folder.
     */
    val FUNCTION_ANSWER = File("../functions/test/fixtures/placeSearch.json")

    /**
     * The number constant [name] of the function, read from its source so this test follows it when
     * it changes.
     */
    fun functionConstant(name: String): Long {
      val source = File("../functions/src/placeSearch.js").readText()
      return checkNotNull(Regex("""const $name = ([\d_]+);""").find(source)) {
            "$name is no longer in placeSearch.js"
          }
          .groupValues[1]
          .replace("_", "")
          .toLong()
    }

    /** How long the function waits for the Places API, in seconds: its PLACES_TIMEOUT_MS. */
    val FUNCTION_TIMEOUT: Duration by lazy { functionConstant("PLACES_TIMEOUT_MS").milliseconds }
  }
}
