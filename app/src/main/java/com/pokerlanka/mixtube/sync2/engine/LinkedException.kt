package com.pokerlanka.mixtube.sync2.engine

/** Why a linked-devices action stopped, beyond protocol errors. */
sealed class LinkedException(
    message: String,
) : Exception(message) {
    class NotLinked : LinkedException("This device is not in a sync group")

    class Removed : LinkedException("This device was removed from its sync group")

    class RemovalUnconfirmed : LinkedException("The roster that leaves this device out replaces entries it had applied")

    class Contested : LinkedException("Two sides of the roster removed each other")

    class TimedOut : LinkedException("The other device did not answer in time")

    class Unexpected : LinkedException("The other device sent something unexpected")

    class Stopped : LinkedException("The other device stopped pairing")

    class WrongCode : LinkedException("No device on this network shows this code")

    class TooManyTries : LinkedException("Too many wrong codes were typed for the code this device shows")

    class AlreadyTogether : LinkedException("The two devices are already linked to each other")

    class GroupFull : LinkedException("This device is already linked to another device")

    class LinkedElsewhere : LinkedException("Both devices are already linked, each to other devices")

    class LanUnreachable : LinkedException("The other device can't be reached on this network")
}
