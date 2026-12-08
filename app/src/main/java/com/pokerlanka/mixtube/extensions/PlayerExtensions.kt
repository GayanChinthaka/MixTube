package com.pokerlanka.mixtube.extensions

import androidx.media3.common.Player

fun Player.togglePlayPause() {
    if (!playWhenReady && playbackState == Player.STATE_IDLE) {
        prepare()
    }
    playWhenReady = !playWhenReady
}

val Player.isPlayable: Boolean
    get() = playbackState != Player.STATE_IDLE && playbackState != Player.STATE_ENDED
