package com.pokerlanka.mixtube.sync2.linking

import com.pokerlanka.mixtube.sync.crypto.SyncBytes
import com.pokerlanka.mixtube.sync.crypto.SyncCrypto
import com.pokerlanka.mixtube.sync2.crypto.MemberSecrets
import com.pokerlanka.mixtube.sync2.crypto.groupId
import com.pokerlanka.mixtube.sync2.crypto.wrapEpochKey
import com.pokerlanka.mixtube.sync2.data.GroupRecord
import com.pokerlanka.mixtube.sync2.data.LOCAL_PROFILE
import com.pokerlanka.mixtube.sync2.data.LinkedDatabase
import com.pokerlanka.mixtube.sync2.data.addEntries
import com.pokerlanka.mixtube.sync2.roster.Draft
import com.pokerlanka.mixtube.sync2.roster.Op
import com.pokerlanka.mixtube.sync2.roster.buildEntry
import com.pokerlanka.mixtube.sync2.roster.epochDraft
import com.pokerlanka.mixtube.sync2.roster.memberSubject
import com.pokerlanka.mixtube.sync2.roster.sealDeviceMeta
import com.pokerlanka.mixtube.sync2.store.LocalStore

/**
 * Starts a group with this device alone, which lives on its devices and syncs over the LAN (spec/live.md, LAN groups).
 * It happens when a device that isn't linked links to another that isn't either.
 */
suspend fun createGroup(
    db: LinkedDatabase,
    local: LocalStore,
    device: MemberSecrets,
    meta: DeviceMeta,
    link: String,
) {
    val did = SyncBytes.toHex(device.did)
    val group = groupId(device.sigPublic, device.kemPublic)
    val epochKey = SyncCrypto.randomBytes(32)
    val sealedMeta = sealDeviceMeta(epochKey, group, 0, 0, device.did, metaJson(meta))
    val draft =
        Draft(
            op = Op.GENESIS,
            signer = did,
            add = listOf(memberSubject(device.sigPublic, device.kemPublic)),
            epoch = epochDraft(epochKey, group, 0, listOf(did)),
            meta = mapOf(did to SyncBytes.b64urlEncode(sealedMeta)),
        )
    val entry = buildEntry(group, null, draft, listOf(device))
    val wrap = wrapEpochKey(device.kemPublic, group, 0, device.did, epochKey)
    epochKey.fill(0)
    local.hold(entry, emptyList(), mapOf(did to wrap), null)
    db.groups().addEntries(listOf(entry))
    db.profiles().saveGroup(GroupRecord(SyncBytes.toHex(group), link), profile = LOCAL_PROFILE)
}
