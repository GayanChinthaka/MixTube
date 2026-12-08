package com.pokerlanka.mixtube.sync2

import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.sync.protocol.SyncCollection
import com.pokerlanka.mixtube.sync2.service.catchingUpAfter
import com.pokerlanka.mixtube.sync2.service.sendable
import org.junit.Test

class LeftOutTest {
    @Test
    fun `a device that leaves nothing out sends every collection`() {
        assertThat(sendable(emptySet())).isEqualTo(SyncCollection.ANDROID_SYNCABLE)
    }

    @Test
    fun `a collection left out is never sent`() {
        val sent = sendable(setOf(SyncCollection.SETTINGS, SyncCollection.LIKES))
        assertThat(sent).containsNoneOf(SyncCollection.SETTINGS, SyncCollection.LIKES)
        assertThat(sent).hasSize(SyncCollection.ANDROID_SYNCABLE.size - 2)
    }

    @Test
    fun `a collection taken back catches up until it is read, unless it is left out again`() {
        val settings = setOf(SyncCollection.SETTINGS)
        val likes = setOf(SyncCollection.LIKES)
        assertThat(catchingUpAfter(pending = emptySet(), before = settings, after = emptySet())).isEqualTo(settings)
        assertThat(catchingUpAfter(pending = emptySet(), before = emptySet(), after = settings)).isEmpty()
        assertThat(catchingUpAfter(pending = settings, before = likes, after = emptySet())).isEqualTo(settings + likes)
        assertThat(catchingUpAfter(pending = settings, before = emptySet(), after = settings)).isEmpty()
    }
}
