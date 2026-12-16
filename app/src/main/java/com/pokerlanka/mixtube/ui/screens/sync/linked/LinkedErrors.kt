package com.pokerlanka.mixtube.ui.screens.sync.linked

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.sync2.service.LinkedError

@Composable
internal fun LinkedError.message(): String =
    stringResource(
        when (this) {
            LinkedError.PROTOCOL -> R.string.linked_error_protocol
            LinkedError.LOCAL -> R.string.linked_error_local
            LinkedError.NOT_LINKED -> R.string.linked_error_not_linked
            LinkedError.REMOVED -> R.string.linked_error_removed
            LinkedError.REMOVAL_UNCONFIRMED -> R.string.linked_error_removal_unconfirmed
            LinkedError.CONTESTED -> R.string.linked_error_contested
            LinkedError.TIMED_OUT -> R.string.linked_error_timed_out
            LinkedError.WRONG_CODE -> R.string.linked_error_wrong_code
            LinkedError.TOO_MANY_TRIES -> R.string.linked_error_too_many_tries
            LinkedError.ALREADY_TOGETHER -> R.string.linked_error_already_together
            LinkedError.LINKED_ELSEWHERE -> R.string.linked_error_linked_elsewhere
            LinkedError.GROUP_FULL -> R.string.linked_error_group_full
            LinkedError.LAN_UNREACHABLE -> R.string.linked_error_lan_unreachable
            LinkedError.UNEXPECTED -> R.string.linked_error_unexpected
            LinkedError.STOPPED -> R.string.linked_error_stopped
        },
    )
