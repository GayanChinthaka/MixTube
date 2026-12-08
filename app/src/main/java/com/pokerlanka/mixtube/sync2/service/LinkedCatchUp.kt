package com.pokerlanka.mixtube.sync2.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull

private const val WAIT_MS = 30_000L

/**
 * The first sync on opening while this device still has data to merge from its link (spec/protocol.md, Profiles). The
 * start destination waits for it, up to [WAIT_MS], so the app opens with its data instead of on onboarding.
 */
object LinkedCatchUp {
    @Volatile
    private var catching: Deferred<Unit>? = null

    fun start(
        scope: CoroutineScope,
        catchUp: suspend () -> Unit,
    ) {
        catching = scope.async { catchUp() }
    }

    /** Returns once the catch-up, if one started, is done or failed, or after [WAIT_MS]. */
    suspend fun await() {
        withTimeoutOrNull(WAIT_MS) { runCatching { catching?.await() } }
    }
}
