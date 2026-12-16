package com.pokerlanka.mixtube.sync2.crypto

/** A device's key pairs for its current membership. */
class MemberSecrets(
    val sigSeed: ByteArray,
    val kemSecret: ByteArray,
) {
    val sigPublic: ByteArray = signingPublicKey(sigSeed)
    val kemPublic: ByteArray = agreementPublicKey(kemSecret)
    val did: ByteArray = memberId(sigPublic, kemPublic)

    fun wipe() {
        sigSeed.fill(0)
        kemSecret.fill(0)
    }
}

/** The id of a group commits to the keys of the device that started it (spec/crypto.md, Group id). */
fun groupId(
    sigPublic: ByteArray,
    kemPublic: ByteArray,
): ByteArray = labeledId("group", sigPublic + kemPublic, 16)

fun memberId(
    sigPublic: ByteArray,
    kemPublic: ByteArray,
): ByteArray = labeledId("device", sigPublic + kemPublic, 16)
