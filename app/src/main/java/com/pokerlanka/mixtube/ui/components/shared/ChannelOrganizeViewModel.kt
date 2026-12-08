package com.pokerlanka.mixtube.ui.components.shared

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixtube.data.local.dao.SubscriptionGroupDao
import com.pokerlanka.mixtube.data.local.entity.SubscriptionGroupEntity
import com.pokerlanka.mixtube.data.model.Channel
import com.pokerlanka.mixtube.data.model.SubscriptionGroup
import com.pokerlanka.mixtube.data.model.toUiModel
import com.pokerlanka.mixtube.data.model.withMember
import com.pokerlanka.mixtube.utils.PerformanceDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val ORGANIZE_SUBSCRIPTION_TIMEOUT_MS = 5_000L

/** The channel a group action is about. */
@Immutable
data class ChannelOrganizeTarget(
    val channelId: String,
    val title: String = "",
    val avatarUrl: String = "",
    val handle: String = "",
    val subscriberCountText: String = "",
)

fun Channel.toOrganizeTarget(): ChannelOrganizeTarget =
    ChannelOrganizeTarget(channelId = id, title = name, avatarUrl = thumbnailUrl, handle = handle)

internal enum class ChannelOrganizeKind { Groups, NewGroup }

@Immutable
internal data class ChannelOrganizeRequest(
    val target: ChannelOrganizeTarget,
    val kind: ChannelOrganizeKind,
)

/** Subscription groups for any channel menu, drawn once by [ChannelOrganizeHost]. */
@HiltViewModel
class ChannelOrganizeViewModel
    @Inject
    constructor(
        private val subscriptionGroupDao: SubscriptionGroupDao,
    ) : ViewModel() {
        private val pending = MutableStateFlow<ChannelOrganizeRequest?>(null)
        internal val request: StateFlow<ChannelOrganizeRequest?> = pending.asStateFlow()

        val groups: StateFlow<List<SubscriptionGroup>> =
            subscriptionGroupDao
                .getAllGroups()
                .map { entities -> entities.map { it.toUiModel() } }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(ORGANIZE_SUBSCRIPTION_TIMEOUT_MS), emptyList())

        fun manageGroups(target: ChannelOrganizeTarget) {
            if (target.channelId.isBlank()) return
            pending.value = ChannelOrganizeRequest(target, ChannelOrganizeKind.Groups)
        }

        internal fun startNewGroup() {
            pending.value = pending.value?.copy(kind = ChannelOrganizeKind.NewGroup)
        }

        internal fun dismiss() {
            pending.value = null
        }

        internal fun setInGroup(
            groupName: String,
            inGroup: Boolean,
        ) {
            val channelId = pending.value?.target?.channelId ?: return
            viewModelScope.launch(PerformanceDispatcher.diskIO) {
                val group = subscriptionGroupDao.getAllGroupsOnce().firstOrNull { it.name == groupName } ?: return@launch
                subscriptionGroupDao.updateGroup(group.withMember(channelId, inGroup))
            }
        }

        internal fun createGroup(groupName: String) {
            val channelId = pending.value?.target?.channelId ?: return
            viewModelScope.launch(PerformanceDispatcher.diskIO) {
                val name = groupName.trim()
                if (name.isEmpty() || subscriptionGroupDao.exists(name)) return@launch
                val order = subscriptionGroupDao.getAllGroupsOnce().size
                subscriptionGroupDao.insertGroup(
                    SubscriptionGroupEntity(name = name, channelIds = channelId, sortOrder = order),
                )
            }
        }
    }

/** The activity's [ChannelOrganizeViewModel], so every menu and the one host share it. */
@Composable
fun sharedChannelOrganizer(): ChannelOrganizeViewModel {
    val activity = LocalContext.current as? ComponentActivity
    return if (activity != null) hiltViewModel(activity) else hiltViewModel()
}
