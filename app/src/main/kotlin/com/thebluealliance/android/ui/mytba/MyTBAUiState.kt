package com.thebluealliance.android.ui.mytba

import com.thebluealliance.android.domain.model.Favorite
import com.thebluealliance.android.domain.model.Subscription

data class MyTBAUiState(
    val isSignedIn: Boolean = false,
    val userName: String? = null,
    val userEmail: String? = null,
    val userPhotoUrl: String? = null,
    val favorites: List<Favorite> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val displayNames: Map<String, String> = emptyMap(),
    // Favorited teams' avatars (base64 PNG) by team key; teams without one are left out.
    val teamAvatars: Map<String, String> = emptyMap(),
    val canPinShortcuts: Boolean = false,
    // Set when the list is empty because its last refresh failed, not because it is empty.
    val favoritesError: String? = null,
    val subscriptionsError: String? = null,
)
