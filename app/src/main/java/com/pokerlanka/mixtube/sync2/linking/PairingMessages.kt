package com.pokerlanka.mixtube.sync2.linking

import com.pokerlanka.mixtube.sync.protocol.SyncSerialization
import com.pokerlanka.mixtube.sync2.roster.Entry
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Strict, and absent fields omitted, like roster entries. */
internal val pairingJson = Json { explicitNulls = false }

internal fun <T> canonical(
    serializer: KSerializer<T>,
    value: T,
): String = SyncSerialization.canonicalJson(pairingJson.encodeToJsonElement(serializer, value))

/** What the QR code carries: no long-term secret, only a one-time token, a commitment to an ephemeral key, and where to reach the device. */
@Serializable
data class QrCode(
    val v: Int,
    val t: String,
    val c: String,
    val d: String,
    val l: List<LanEndpoint>,
)

@Serializable
data class DeviceMeta(
    val app: String,
    val name: String,
    val platform: String,
)

@Serializable
internal sealed interface Message {
    /** The first message each side sends once the channel is sealed: the group it is in, if any, which decides who joins whom. */
    @Serializable
    @SerialName("hello")
    data class Hello(
        val group: String? = null,
    ) : Message

    @Serializable
    @SerialName("join")
    data class Join(
        val sig: String,
        val kem: String,
        val meta: DeviceMeta,
        /** The port this device's LAN service listens on (spec/protocol.md, Messages). */
        val p: Int? = null,
    ) : Message

    @Serializable
    @SerialName("entry")
    data class EntryMessage(
        val entry: Entry,
    ) : Message

    @Serializable
    @SerialName("accept")
    data class Accept(
        val sig: String,
    ) : Message

    /** The roster up to [head], and the new device's wrap of the current epoch. */
    @Serializable
    @SerialName("welcome")
    data class Welcome(
        val group: String,
        val head: String,
        val seq: Long,
        val link: String,
        val entries: List<Entry>,
        val wrap: String,
        val p: Int? = null,
    ) : Message

    @Serializable
    @SerialName("done")
    data object Done : Message
}
