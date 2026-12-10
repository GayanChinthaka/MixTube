package com.pokerlanka.mixtube.ui.screens.player

import androidx.lifecycle.ViewModel
import com.pokerlanka.mixtube.player.cast.CastController
import com.pokerlanka.mixtube.player.cast.CastRequest
import com.pokerlanka.mixtube.player.cast.CastTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** The player's view of Google Cast: the devices to pick from, the one a video plays on, and the actions on them. */
@HiltViewModel
class CastViewModel
    @Inject
    constructor(
        private val controller: CastController,
    ) : ViewModel() {
        val devices: StateFlow<List<CastTarget>> = controller.devices
        val searching: StateFlow<Boolean> = controller.searching
        val castingTo: StateFlow<String?> = controller.castingTo

        fun startSearch() = controller.startSearch()

        fun stopSearch() = controller.stopSearch()

        internal fun cast(
            target: CastTarget,
            request: CastRequest,
        ): Boolean = controller.cast(target, request)

        fun stop() = controller.stop()
    }
