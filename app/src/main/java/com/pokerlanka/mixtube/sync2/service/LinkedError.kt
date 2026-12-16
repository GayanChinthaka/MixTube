package com.pokerlanka.mixtube.sync2.service

import com.pokerlanka.mixtube.sync2.crypto.ProtocolException
import com.pokerlanka.mixtube.sync2.crypto.WrongCodeException
import com.pokerlanka.mixtube.sync2.engine.LinkedException

/** Why a linked-devices action failed, as the UI tells the user. */
enum class LinkedError(
    /** Worth trying again later on its own, without the user changing anything. */
    val retryable: Boolean = false,
) {
    PROTOCOL,
    LOCAL(retryable = true),
    NOT_LINKED,
    REMOVED,
    REMOVAL_UNCONFIRMED,
    CONTESTED(retryable = true),
    TIMED_OUT,
    WRONG_CODE,
    TOO_MANY_TRIES,
    ALREADY_TOGETHER,
    LINKED_ELSEWHERE,
    GROUP_FULL,
    LAN_UNREACHABLE,
    UNEXPECTED,
    STOPPED,
}

fun Throwable.linkedError(): LinkedError =
    when (this) {
        is ProtocolException -> LinkedError.PROTOCOL

        is WrongCodeException, is LinkedException.WrongCode -> LinkedError.WRONG_CODE

        is LinkedException.NotLinked -> LinkedError.NOT_LINKED

        is LinkedException.Removed -> LinkedError.REMOVED

        is LinkedException.RemovalUnconfirmed -> LinkedError.REMOVAL_UNCONFIRMED

        is LinkedException.Contested -> LinkedError.CONTESTED

        is LinkedException.TimedOut -> LinkedError.TIMED_OUT

        is LinkedException.TooManyTries -> LinkedError.TOO_MANY_TRIES

        is LinkedException.AlreadyTogether -> LinkedError.ALREADY_TOGETHER

        is LinkedException.LinkedElsewhere -> LinkedError.LINKED_ELSEWHERE

        is LinkedException.GroupFull -> LinkedError.GROUP_FULL

        is LinkedException.LanUnreachable -> LinkedError.LAN_UNREACHABLE

        is LinkedException.Unexpected -> LinkedError.UNEXPECTED

        is LinkedException.Stopped -> LinkedError.STOPPED

        // Damaged device keys, a failed merge, the database.
        else -> LinkedError.LOCAL
    }
