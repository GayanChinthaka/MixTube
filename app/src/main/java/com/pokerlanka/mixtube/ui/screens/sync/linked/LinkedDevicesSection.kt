package com.pokerlanka.mixtube.ui.screens.sync.linked

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.sync2.service.LinkPhase
import com.pokerlanka.mixtube.ui.components.shared.dpadFocusOnEnter

private enum class Page { START, ENTER, LINK, OVERVIEW, LEAVE_FAILED }

/**
 * Linked devices: how to link this device while it isn't, and its group once it is. [camera] is false on a device
 * without one, such as a TV, which types the other device's code instead of scanning it.
 */
@Composable
internal fun LinkedDevicesSection(
    camera: Boolean,
    viewModel: LinkedDevicesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val link by viewModel.link.collectAsStateWithLifecycle()
    val leaveFailed by viewModel.leaveFailed.collectAsStateWithLifecycle()
    val consent by viewModel.consent.collectAsStateWithLifecycle()
    val leftOut by viewModel.leftOutCollections.collectAsStateWithLifecycle()
    // Each finished sync may have changed the devices and when each last synced.
    LaunchedEffect(state.linked, state.lastSync?.atMs) { if (state.linked) viewModel.refreshDevices() }

    val context = LocalContext.current
    LaunchedEffect(link) {
        if (link == LinkPhase.Done) {
            Toast.makeText(context, R.string.linked_done_title, Toast.LENGTH_SHORT).show()
            viewModel.closeLink()
        }
    }

    var entering by rememberSaveable { mutableStateOf(false) }
    val page =
        when {
            link != LinkPhase.Idle && link != LinkPhase.Done -> Page.LINK
            entering -> Page.ENTER
            leaveFailed != null -> Page.LEAVE_FAILED
            state.linked -> Page.OVERVIEW
            else -> Page.START
        }
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    // Keyed on the page, not the state: the state changes on every sync and would fade the page each time.
    AnimatedContent(
        targetState = page,
        transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
        label = "linkedPage",
        contentAlignment = Alignment.TopCenter,
    ) { _ ->
        Column(
            modifier = Modifier.fillMaxWidth().then(dpadFocusOnEnter()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (page) {
                Page.LINK -> {
                    LinkedLinkPanel(link, viewModel::closeLink)
                }

                Page.ENTER -> {
                    LinkedEnterCode(
                        camera = camera,
                        onScanned = {
                            entering = false
                            viewModel.enterQr(it)
                        },
                        onTyped = {
                            entering = false
                            viewModel.enterCode(it)
                        },
                        onBack = { entering = false },
                    )
                }

                Page.LEAVE_FAILED -> {
                    LeaveAnyway(checkNotNull(leaveFailed), state.busy, viewModel::forget, viewModel::keepGroup)
                }

                Page.OVERVIEW -> {
                    LinkedOverview(
                        state = state,
                        camera = camera,
                        onShowCode = viewModel::showCode,
                        onEnterCode = { entering = true },
                        onRename = viewModel::rename,
                        onLeave = viewModel::leave,
                        onForget = viewModel::forget,
                        onLoadContest = viewModel::loadContest,
                        onKeepSide = viewModel::keepSide,
                        consent = consent,
                        onConsent = viewModel::setConsent,
                        thisDevice = { LinkedThisDeviceRows(leftOut, state.busy, viewModel::setLeftOut) },
                    )
                }

                Page.START -> {
                    LinkedStart(camera = camera, onShowCode = viewModel::showCode, onEnterCode = { entering = true })
                }
            }
        }
    }
}
