package com.pokerlanka.mixtube.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Scrims laid over artwork and video stills. Artwork is arbitrary imagery rather than a themed surface, so
 * these stay fixed in both themes exactly like [PlayerScrim] — the point is legible text over an
 * unknown photograph, not a tonal relationship with the page.
 */
val ArtworkScrim = Color.Black

/** Text and icons resting on [ArtworkScrim]. */
val ArtworkScrimContent = Color.White

val ArtworkLiveBadge = Color(0xFFCC0000)

/** Stops for the bottom-up gradient that keeps a card's caption legible over its artwork. */
fun artworkScrim(alpha: Float): Color = ArtworkScrim.copy(alpha = alpha)
