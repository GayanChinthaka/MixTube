package com.pokerlanka.flow.discord

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DiscordFossIsolationTest {
    @Test
    fun `foss classpath excludes functional Discord implementation`() {
        val forbiddenClasses = listOf(
            "com.pokerlanka.flow.discord.DiscordTokenStore",
            "com.pokerlanka.flow.discord.DiscordAuthTokens",
            "com.pokerlanka.flow.discord.DiscordPlaybackSource",
            "com.pokerlanka.flow.discord.DiscordPresenceCoordinator",
            "com.pokerlanka.flow.discord.KizzyDiscordPresenceTransport",
            "com.pokerlanka.flow.discord.KizzyGatewayProtocol",
        )

        forbiddenClasses.forEach { className ->
            assertThat(runCatching { Class.forName(className) }.isFailure).isTrue()
        }
    }

    @Test
    fun `foss runtime reports Discord unavailable`() {
        assertThat(DiscordPresenceRuntime.settingsState.value.isAvailable).isFalse()
        assertThat(DiscordPresenceRuntime.settingsState.value.isEnabled).isFalse()
        assertThat(DiscordPresenceRuntime.settingsState.value.summary)
            .isEqualTo(DiscordSettingsSummary.UNAVAILABLE)
    }
}
