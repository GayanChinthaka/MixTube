package com.pokerlanka.mixtube.ui.screens.player

import androidx.lifecycle.ViewModel
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.player.cast.CastController
import com.pokerlanka.mixtube.player.cast.CastFollower
import com.pokerlanka.mixtube.player.cast.CastPlayback
import com.pokerlanka.mixtube.player.cast.CastTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** The player's view of Google Cast: the devices to pick from, what plays on the one cast to, and the actions on them. */
@HiltViewModel
class CastViewModel
    @Inject
    constructor(
        private val controller: CastController,
        private val follower: CastFollower,
    ) : ViewModel() {
        val devices: StateFlow<List<CastTarget>> = controller.devices
        val searching: StateFlow<Boolean> = controller.searching
        val castingTo: StateFlow<String?> = controller.castingTo
        val playback: StateFlow<CastPlayback?> = controller.playback

        init {
            follower.install()
        }

        fun startSearch() = controller.startSearch()

        fun stopSearch() = controller.stopSearch()

        /** Where the device is in its video now. */
        fun positionMs(): Long = controller.positionMs()

        fun cast(
            target: CastTarget,
            video: Video,
        ): Boolean = follower.cast(target, video)

        fun stop() = controller.stop()
    }
