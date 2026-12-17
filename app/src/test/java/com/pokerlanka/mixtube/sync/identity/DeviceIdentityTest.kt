package com.pokerlanka.mixtube.sync.identity

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class DeviceIdentityTest {
    @Test
    fun `an edit stamps now, or just after the newest stamp applied`() {
        assertThat(editStamp(nowMs = 20, seen = 9)).isEqualTo(20)
        assertThat(editStamp(nowMs = 5, seen = 9)).isEqualTo(10)
    }

    @Test
    fun `a stamp applied at the largest time keeps edits there instead of wrapping`() {
        assertThat(editStamp(nowMs = 5, seen = Long.MAX_VALUE)).isEqualTo(Long.MAX_VALUE)
    }

    @Test
    fun `a renamed device links under its new name`() =
        runTest {
            val identity = DeviceIdentity(ApplicationProvider.getApplicationContext())
            identity.setDeviceName("Living room TV")
            assertThat(identity.deviceName()).isEqualTo("Living room TV")
            identity.setDeviceName("Bedroom TV")
            assertThat(identity.deviceName()).isEqualTo("Bedroom TV")
        }
}
