package app.lawnchair.ui.preferences.navigation

import kotlinx.serialization.Serializable

/** Obrazovky nastavení. */
@Serializable
sealed interface PreferenceRoute

@Serializable
data object Root : PreferenceRoute

@Serializable
data object HomeScreenGrid : PreferenceRoute

@Serializable
data object AboutLicenses : PreferenceRoute
