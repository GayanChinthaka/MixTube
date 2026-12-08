package com.pokerlanka.mixtube.ui.tv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixtube.data.local.PlayerPreferences
import com.pokerlanka.mixtube.ui.components.layout.navigation.NavigationVisibility
import com.pokerlanka.mixtube.ui.tv.navigation.TvNavigation
import com.pokerlanka.mixtube.ui.tv.navigation.tvNavigation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** The TV shell's tabs, read from the same navigation settings the phone's bar uses. */
@HiltViewModel
class TvShellViewModel
    @Inject
    constructor(
        preferences: PlayerPreferences,
    ) : ViewModel() {
        val navigation: StateFlow<TvNavigation?> =
            combine(
                preferences.navTabOrder,
                preferences.defaultNavTabIndex,
                preferences.homeNavigationEnabled,
            ) { order, defaultTabId, home ->
                tvNavigation(order, defaultTabId, NavigationVisibility(home = home))
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    }
