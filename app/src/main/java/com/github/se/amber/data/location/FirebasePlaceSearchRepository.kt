// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.location

import android.content.Context
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.pointOrNull
import com.google.firebase.Firebase
import com.google.firebase.app
import com.google.firebase.functions.FirebaseFunctions
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.tasks.await

/**
 * [PlaceSearchRepository] backed by the searchPlaces Cloud Function, which holds the Places API
 * key. Only what the user typed, the point to search around and the app's language are sent; the
 * function doesn't store them.
 *
 * @param functions the Firebase Functions instance.
 * @param context the app's context, whose language names the places: "fr" in French, "en"
 *   otherwise, the only two the function accepts. Read at each search, so a language change applies
 *   to the next one; not [Locale.getDefault], which doesn't follow the app's language. Only its
 *   application context is kept: this repository lives as long as the app, so keeping an Activity
 *   passed by mistake would keep that Activity alive after it closes.
 */
class FirebasePlaceSearchRepository(
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance(),
    context: Context = Firebase.app.applicationContext,
) : PlaceSearchRepository {

  private val context = context.applicationContext

  /**
   * The places found, each named by its address, for the lists that show one line per place.
   *
   * @param query what the user typed.
   * @return the places found, each with its address as its name, or the failure of [searchNear].
   */
  override suspend fun search(query: String): Result<List<GeoLocation>> =
      searchNear(query, near = null).map { places -> places.map(FoundPlace::withAddressAsName) }

  override suspend fun searchNear(query: String, near: GeoLocation?): Result<List<FoundPlace>> {
    if (query.isBlank()) return Result.success(emptyList())
    return try {
      val callable = functions.getHttpsCallable(FUNCTION)
      callable.setTimeout(PLACE_SEARCH_TIMEOUT.inWholeMilliseconds, TimeUnit.MILLISECONDS)
      val request =
          buildMap<String, Any> {
            put(QUERY, query.trim())
            put(LANGUAGE, appLanguage(context.resources.configuration.locales[0]))
            near?.pointOrNull()?.let { (lat, lng) -> put(NEAR, mapOf(LAT to lat, LNG to lng)) }
          }
      val response = callable.call(request).await().data as? Map<*, *>
      val places = response?.get(PLACES) as? List<*>
      places?.let {
        Result.success(it.mapNotNull { place -> (place as? Map<*, *>)?.toFoundPlace() })
      } ?: Result.failure(IOException("The place search gave an answer the app can't read"))
    } catch (exception: CancellationException) {
      throw exception
    } catch (exception: Exception) {
      Result.failure(exception)
    }
  }

  /**
   * A place of the function's answer.
   *
   * @return the place, with its address apart, or null without a name and two numbers.
   * @receiver one place of the answer's [PLACES], as the function sends it.
   */
  private fun Map<*, *>.toFoundPlace(): FoundPlace? {
    val name = (this[NAME] as? String)?.takeIf { it.isNotBlank() } ?: return null
    val lat = (this[LAT] as? Number)?.toDouble() ?: return null
    val lng = (this[LNG] as? Number)?.toDouble() ?: return null
    return FoundPlace(
        location = GeoLocation(lat = lat, lng = lng, placeName = name),
        address = (this[ADDRESS] as? String)?.takeIf { it.isNotBlank() },
    )
  }

  internal companion object {
    /** The name of the Cloud Function that searches the places. */
    const val FUNCTION = "searchPlaces"

    /** The request's key for what the user typed. */
    const val QUERY = "query"

    /** The request's key for the point to search around, left out when there is none. */
    const val NEAR = "near"

    /** The request's key for the language to name the places in. */
    const val LANGUAGE = "language"

    /** The answer's key for its list of places. */
    const val PLACES = "places"

    /** A place's key for its own name ("Migros"). */
    const val NAME = "name"

    /** A place's key for its address, which may be missing. */
    const val ADDRESS = "address"

    /** The key for a latitude, in a place and in the point to search around. */
    const val LAT = "lat"

    /** The key for a longitude, in a place and in the point to search around. */
    const val LNG = "lng"

    /** The app's languages, as the function expects them; any other phone language gets "en". */
    private const val FRENCH = "fr"
    private const val ENGLISH = "en"

    /**
     * The language to ask the names in.
     *
     * @param locale the app's language.
     * @return "fr" for French, "en" for any other language.
     */
    fun appLanguage(locale: Locale): String = if (locale.language == FRENCH) FRENCH else ENGLISH
  }
}

/**
 * How long the app waits for the places. Longer than the function waits for Google
 * (PLACES_TIMEOUT_MS), so it can still answer "unavailable" in time.
 */
internal val PLACE_SEARCH_TIMEOUT = 15.seconds
