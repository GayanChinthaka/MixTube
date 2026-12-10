package com.pokerlanka.mixtube.innertube.pages.account

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AccountMenuPageTest {
    @Test
    fun `the active account header names the account`() {
        val info = AccountFixture(AccountFixture.ACCOUNT_MENU).toAccountInfo()

        assertThat(info).isEqualTo(
            AccountInfo(
                name = "MixTube Tester",
                email = "mixtube.tester@example.com",
                channelHandle = "@flowtester",
                avatarUrl = "https://yt3.ggpht.com/avatar=s176-c-k-c0x00ffffff-no-rj",
            ),
        )
    }

    @Test
    fun `a menu without an account header is not signed in`() {
        assertThat(AccountFixture(AccountFixture.ACCOUNT_MENU_SIGNED_OUT).toAccountInfo()).isNull()
    }
}
