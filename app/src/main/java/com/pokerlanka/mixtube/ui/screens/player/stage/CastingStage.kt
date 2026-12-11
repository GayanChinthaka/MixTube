package com.pokerlanka.mixtube.ui.screens.player.stage

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.player.cast.CastPlayback
import com.pokerlanka.mixtube.player.state.EnhancedPlayerState
import com.pokerlanka.mixtube.ui.theme.PlayerScrimContent
import com.pokerlanka.mixtube.ui.theme.PlayerScrimPanel

/** The player state the controls show: while [cast] is open, whether the Cast device plays, not the paused phone. */
internal fun EnhancedPlayerState.shownWhileCasting(cast: CastPlayback?): EnhancedPlayerState =
    if (cast == null) {
        this
    } else {
        copy(isPlaying = cast.playing, playWhenReady = cast.playing, isBuffering = cast.buffering, hasEnded = false)
    }

/** Names the Cast device the video plays on, over the phone's paused picture. */
@Composable
internal fun CastingLabel(
    deviceName: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = PlayerScrimPanel,
        shape = CircleShape,
        modifier = modifier,
    ) {
        Text(
            text = stringResource(R.string.play_on_playing_on, deviceName),
            style = MaterialTheme.typography.labelLarge,
            color = PlayerScrimContent,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
