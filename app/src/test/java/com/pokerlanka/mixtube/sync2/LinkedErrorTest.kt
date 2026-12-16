package com.pokerlanka.mixtube.sync2

import com.pokerlanka.mixtube.sync2.crypto.ProtocolError
import com.pokerlanka.mixtube.sync2.crypto.ProtocolException
import com.pokerlanka.mixtube.sync2.crypto.WrongCodeException
import com.pokerlanka.mixtube.sync2.device.DamagedKeysException
import com.pokerlanka.mixtube.sync2.engine.LinkedException
import com.pokerlanka.mixtube.sync2.service.LinkedError
import com.pokerlanka.mixtube.sync2.service.linkedError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkedErrorTest {
    @Test
    fun failures_map_to_what_the_user_is_told() {
        assertEquals(LinkedError.PROTOCOL, ProtocolException(ProtocolError.SIGNATURE).linkedError())
        assertEquals(LinkedError.REMOVED, LinkedException.Removed().linkedError())
        assertEquals(LinkedError.LOCAL, DamagedKeysException().linkedError())
        assertEquals(LinkedError.STOPPED, LinkedException.Stopped().linkedError())
        assertEquals(LinkedError.WRONG_CODE, WrongCodeException().linkedError())
        assertEquals(LinkedError.WRONG_CODE, LinkedException.WrongCode().linkedError())
        assertEquals(LinkedError.TOO_MANY_TRIES, LinkedException.TooManyTries().linkedError())
        assertEquals(LinkedError.ALREADY_TOGETHER, LinkedException.AlreadyTogether().linkedError())
        assertEquals(LinkedError.LINKED_ELSEWHERE, LinkedException.LinkedElsewhere().linkedError())
        assertEquals(LinkedError.LAN_UNREACHABLE, LinkedException.LanUnreachable().linkedError())
    }

    @Test
    fun only_passing_trouble_is_retried_on_its_own() {
        assertTrue(LinkedError.LOCAL.retryable)
        assertTrue(LinkedError.CONTESTED.retryable)
        assertFalse(LinkedError.REMOVED.retryable)
        assertFalse(LinkedError.WRONG_CODE.retryable)
    }
}
