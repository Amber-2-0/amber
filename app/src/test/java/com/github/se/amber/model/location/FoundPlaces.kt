// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.model.location

/** An address the place search could give for a place in Lausanne, to show under its name. */
const val LAUSANNE_ADDRESS = "Place de la Gare, 1003 Lausanne"

/** These places as the place search finds them, without an address: for fake searches in tests. */
fun List<GeoLocation>.found(): List<FoundPlace> = map { FoundPlace(it) }
