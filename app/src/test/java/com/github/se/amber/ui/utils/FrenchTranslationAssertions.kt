// Written by MeiliV, with assistance from OpenAI Codex.

package com.github.se.amber.ui.utils

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import java.util.Locale
import org.junit.Assert.assertNotEquals

/**
 * Checks that a resource used by a French UI test has a distinct French translation. A UI assertion
 * against [context] alone can pass when Android falls back to the default English resource.
 *
 * @param context the French-configured context used by the UI test, such as one with French
 *   qualifiers set by Robolectric.
 */
class FrenchTranslationAssertions(private val context: Context) {
  /** The same resource configuration as [context], but with English selected for comparison. */
  val englishContext: Context
    get() =
        context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        )

  /**
   * Fails when [id] resolves to the same text in French and English, which catches a missing French
   * resource that silently falls back to English.
   *
   * @param id the resource asserted by the French UI test.
   * @param args formatting values used in both language versions of the resource.
   */
  fun assertTranslated(@StringRes id: Int, vararg args: Any) {
    assertNotEquals(englishContext.getString(id, *args), context.getString(id, *args))
  }
}
