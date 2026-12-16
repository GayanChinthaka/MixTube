package com.pokerlanka.mixtube.sync2

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pokerlanka.mixtube.sync.transport.BINARY
import com.pokerlanka.mixtube.sync.transport.RawWebSocketPeer
import com.pokerlanka.mixtube.sync.transport.frameHeader
import com.pokerlanka.mixtube.sync2.engine.LinkedException
import com.pokerlanka.mixtube.sync2.lan.MAX_LAN_FRAME
import com.pokerlanka.mixtube.sync2.linking.LanEndpoint
import com.pokerlanka.mixtube.sync2.linking.dial
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class LimitedChannelsTest {
    @Test(expected = LinkedException.Stopped::class)
    fun `a pairing dial stops at a header past the LAN frame limit`() {
        runBlocking {
            RawWebSocketPeer(frames = { it.write(frameHeader(BINARY, MAX_LAN_FRAME + 1)) }).use { peer ->
                val pipe = checkNotNull(withContext(Dispatchers.IO) { dial(listOf(LanEndpoint("127.0.0.1", peer.port))) })
                try {
                    withTimeout(20_000) { pipe.receive() }
                } finally {
                    pipe.close()
                }
            }
        }
    }
}
