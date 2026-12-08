package com.pokerlanka.mixtube.ui.components.shared

import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.data.local.dao.SubscriptionGroupDao
import com.pokerlanka.mixtube.data.local.entity.SubscriptionGroupEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChannelOrganizeViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val groupDao: SubscriptionGroupDao = mockk(relaxed = true)
    private val target = ChannelOrganizeTarget(channelId = "UC2", title = "Alan Becker", avatarUrl = "https://a", handle = "@alanbecker")

    private lateinit var viewModel: ChannelOrganizeViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        every { groupDao.getAllGroups() } returns flowOf(emptyList())
        viewModel = ChannelOrganizeViewModel(groupDao)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    @Test
    fun `manageGroups opens the group sheet for the channel`() {
        viewModel.manageGroups(target)

        assertThat(viewModel.request.value).isEqualTo(ChannelOrganizeRequest(target, ChannelOrganizeKind.Groups))
    }

    @Test
    fun `a channel without an id opens nothing`() {
        viewModel.manageGroups(ChannelOrganizeTarget(channelId = ""))

        assertThat(viewModel.request.value).isNull()
    }

    @Test
    fun `startNewGroup keeps the channel and dismiss clears it`() {
        viewModel.manageGroups(target)
        viewModel.startNewGroup()
        assertThat(viewModel.request.value?.kind).isEqualTo(ChannelOrganizeKind.NewGroup)
        assertThat(viewModel.request.value?.target).isEqualTo(target)

        viewModel.dismiss()
        assertThat(viewModel.request.value).isNull()
    }

    @Test
    fun `setInGroup adds the channel to the stored member list`() {
        coEvery { groupDao.getAllGroupsOnce() } returns listOf(SubscriptionGroupEntity(name = "Music", channelIds = "UC1", sortOrder = 0))
        viewModel.manageGroups(target)

        viewModel.setInGroup("Music", inGroup = true)

        coVerify(timeout = WRITE_TIMEOUT_MS) {
            groupDao.updateGroup(SubscriptionGroupEntity(name = "Music", channelIds = "UC1,UC2", sortOrder = 0))
        }
    }

    @Test
    fun `setInGroup removes the channel when it is already a member`() {
        coEvery { groupDao.getAllGroupsOnce() } returns
            listOf(SubscriptionGroupEntity(name = "Music", channelIds = "UC1,UC2", sortOrder = 0))
        viewModel.manageGroups(target)

        viewModel.setInGroup("Music", inGroup = false)

        coVerify(timeout = WRITE_TIMEOUT_MS) {
            groupDao.updateGroup(SubscriptionGroupEntity(name = "Music", channelIds = "UC1", sortOrder = 0))
        }
    }

    @Test
    fun `setInGroup ignores a group that no longer exists`() {
        coEvery { groupDao.getAllGroupsOnce() } returns emptyList()
        viewModel.manageGroups(target)

        viewModel.setInGroup("Gone", inGroup = true)

        coVerify(timeout = WRITE_TIMEOUT_MS) { groupDao.getAllGroupsOnce() }
        coVerify(exactly = 0) { groupDao.updateGroup(any()) }
    }

    @Test
    fun `createGroup refuses a name that already exists`() {
        coEvery { groupDao.exists("Music") } returns true
        viewModel.manageGroups(target)

        viewModel.createGroup("Music")

        coVerify(timeout = WRITE_TIMEOUT_MS) { groupDao.exists("Music") }
        coVerify(exactly = 0) { groupDao.insertGroup(any()) }
    }

    @Test
    fun `createGroup stores the trimmed name with the channel as its first member`() {
        coEvery { groupDao.exists(any()) } returns false
        coEvery { groupDao.getAllGroupsOnce() } returns emptyList()
        viewModel.manageGroups(target)

        viewModel.createGroup("  Podcasts  ")

        coVerify(timeout = WRITE_TIMEOUT_MS) {
            groupDao.insertGroup(SubscriptionGroupEntity(name = "Podcasts", channelIds = "UC2", sortOrder = 0))
        }
    }

    private companion object {
        /** Writes run on PerformanceDispatcher.diskIO, which the test scheduler cannot advance. */
        const val WRITE_TIMEOUT_MS = 2_000L
    }
}
