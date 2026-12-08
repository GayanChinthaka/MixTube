package com.pokerlanka.mixtube.data.localmedia

/** The sidecar lyrics file of [audioFileName] among [siblings]: `Song.lrc` or `Song.mp3.lrc`, any case. */
internal fun matchingLyricsFile(
    audioFileName: String,
    siblings: List<String>,
): String? {
    val wanted = listOf("${audioFileName.substringBeforeLast('.')}.lrc", "$audioFileName.lrc")
    return wanted.firstNotNullOfOrNull { name -> siblings.firstOrNull { it.equals(name, ignoreCase = true) } }
}
