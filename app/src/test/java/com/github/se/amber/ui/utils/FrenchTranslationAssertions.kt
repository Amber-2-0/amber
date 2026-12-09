// Written by MeiliV, with assistance from OpenAI Codex.

package com.github.se.amber.ui.utils

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import java.util.Locale
import org.junit.Assert.assertNotEquals

/** Checks that French resources differ from their English fallback in locale-specific tests. */
class FrenchTranslationAssertions(private val context: Context) {
  val englishContext: Context
    get() =
        context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        )

  /** Uses the same formatting arguments in both languages to catch missing translations. */
  fun assertTranslated(@StringRes id: Int, vararg args: Any) {
    assertNotEquals(englishContext.getString(id, *args), context.getString(id, *args))
  }
}
