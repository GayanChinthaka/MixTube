package com.pokerlanka.mixtube.ui.screens.sync.linked

import android.text.format.DateUtils
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.sync2.linking.MAX_LINKED_DEVICES
import com.pokerlanka.mixtube.sync2.service.LinkedDevice
import com.pokerlanka.mixtube.ui.components.shared.MixTubeChoice
import com.pokerlanka.mixtube.ui.components.shared.MixTubeChoiceDialog
import com.pokerlanka.mixtube.ui.components.shared.MixTubeNavRow
import com.pokerlanka.mixtube.ui.components.shared.deviceKindIcon
import com.pokerlanka.mixtube.ui.screens.sync.SyncRowGroup
import com.pokerlanka.mixtube.ui.screens.sync.SyncSection

private enum class AddWay { SHOW_CODE, ENTER_CODE }

/**
 * The group's devices, each opening its own sheet, and while there is room "Add a device" as the last row, which asks
 * whether to show a code or read the new device's: scanned with the [camera], or typed on a device without one.
 */
@Composable
internal fun LinkedDeviceRows(
    devices: List<LinkedDevice>,
    presence: Map<String, DevicePresence>,
    nearby: Map<String, Long>,
    kinds: Map<String, String>,
    busy: Boolean,
    consent: Map<String, Boolean>,
    camera: Boolean,
    onShowCode: () -> Unit,
    onEnterCode: () -> Unit,
    onRename: (id: String, name: String) -> Unit,
    onConsent: (id: String, allowed: Boolean?) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var choosingAdd by rememberSaveable { mutableStateOf(false) }
    SyncSection(stringResource(R.string.linked_devices)) {
        // Only a device left alone in its group has room for another.
        val canAdd = devices.size < MAX_LINKED_DEVICES
        SyncRowGroup(count = devices.size + if (canAdd) 1 else 0) { index, shape ->
            val device = devices.getOrNull(index)
            if (device != null) {
                MixTubeNavRow(
                    title = device.name,
                    onClick = { open = device.id },
                    supportingText = deviceStatus(device, presence, nearby),
                    leadingIcon = deviceKindIcon(kinds[device.id], device.platform),
                    enabled = !busy,
                    shape = shape,
                )
            } else {
                MixTubeNavRow(
                    title = stringResource(R.string.linked_add_device),
                    onClick = { choosingAdd = true },
                    supportingText = stringResource(if (camera) R.string.linked_add_device_hint else R.string.linked_add_device_hint_tv),
                    leadingIcon = Icons.Outlined.Add,
                    showChevron = false,
                    enabled = !busy,
                    shape = shape,
                )
            }
        }
    }
    if (choosingAdd) {
        MixTubeChoiceDialog(
            title = stringResource(R.string.linked_add_device),
            options =
                listOf(
                    MixTubeChoice(
                        AddWay.SHOW_CODE,
                        stringResource(R.string.linked_show_code),
                        stringResource(R.string.linked_add_show_code_hint),
                    ),
                    MixTubeChoice(
                        AddWay.ENTER_CODE,
                        stringResource(if (camera) R.string.linked_scan_code else R.string.linked_enter_code),
                        stringResource(if (camera) R.string.linked_add_scan_code_hint else R.string.linked_add_enter_code_hint),
                    ),
                ),
            selected = null,
            onSelect = { way ->
                choosingAdd = false
                when (way) {
                    AddWay.SHOW_CODE -> onShowCode()
                    AddWay.ENTER_CODE -> onEnterCode()
                }
            },
            onDismiss = { choosingAdd = false },
        )
    }
    devices.firstOrNull { it.id == open }?.let { device ->
        LinkedDeviceSheet(
            device = device,
            status = deviceStatus(device, presence, nearby),
            icon = deviceKindIcon(kinds[device.id], device.platform),
            consent = consent[device.id],
            onConsent = { onConsent(device.id, it) },
            onRename = { name -> onRename(device.id, name) },
            onDismiss = { open = null },
        )
    }
}

/** One line on what a device is doing, or when it last synced. */
@Composable
internal fun deviceStatus(
    device: LinkedDevice,
    presence: Map<String, DevicePresence>,
    nearby: Map<String, Long>,
): String =
    when (val status = deviceStatusOf(device, presence, nearby)) {
        DeviceStatus.ThisDevice -> {
            stringResource(R.string.linked_this_device)
        }

        is DeviceStatus.Playing -> {
            if (status.title.isBlank()) {
                stringResource(R.string.status_playing)
            } else {
                stringResource(R.string.play_on_status_playing, status.title)
            }
        }

        is DeviceStatus.Online -> {
            stringResource(R.string.linked_device_online, status.platform)
        }

        is DeviceStatus.Nearby -> {
            stringResource(R.string.linked_device_nearby, status.platform, synced(status.at))
        }

        is DeviceStatus.Synced -> {
            stringResource(R.string.linked_device_synced, status.platform, synced(status.at))
        }

        is DeviceStatus.Platform -> {
            status.platform
        }
    }

internal fun synced(atMs: Long): String = DateUtils.getRelativeTimeSpanString(atMs).toString()
