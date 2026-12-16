package com.pokerlanka.mixtube.sync2

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pokerlanka.mixtube.sync.crypto.SyncBytes
import com.pokerlanka.mixtube.sync2.crypto.groupId
import com.pokerlanka.mixtube.sync2.engine.Session
import com.pokerlanka.mixtube.sync2.linking.DeviceMeta
import com.pokerlanka.mixtube.sync2.linking.createGroup
import com.pokerlanka.mixtube.sync2.linking.deviceNames
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class GroupSetupTest {
    @Test
    fun a_new_group_is_held_by_its_creator_alone_and_the_engine_opens_it() =
        runTest {
            val db = emptyDb()
            val local = heldStore(db)
            val device = newMember()
            createGroup(db, local, device, DeviceMeta("app-a", "Pixel", "android"), LINK)

            val session = Session.open(db, local, device)
            val me = SyncBytes.toHex(device.did)
            assertEquals(setOf(me), session.state.members.keys)
            assertEquals(0, session.state.epoch)
            assertEquals(SyncBytes.toHex(groupId(device.sigPublic, device.kemPublic)), db.groups().group()?.groupId)
            assertEquals(LINK, db.groups().group()?.link)
            assertEquals("Pixel", deviceNames(session).getValue(me).name)
        }
}
