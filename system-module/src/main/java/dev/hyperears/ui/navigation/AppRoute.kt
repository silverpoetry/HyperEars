package dev.hyperears.ui.navigation

import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavBackStack
import top.yukonga.miuix.kmp.nav.core.NavKey

@Serializable
internal sealed interface AppRoute : NavKey {
    @Serializable data object Home : AppRoute
    @Serializable data object Appearance : AppRoute
    @Serializable data object HeadsetPreview : AppRoute
    @Serializable data object Debug : AppRoute
    @Serializable data object Adapters : AppRoute
    @Serializable data class Forced(val address: String? = null) : AppRoute
    @Serializable data object Compatibility : AppRoute
    @Serializable data class Model(val id: String) : AppRoute
    @Serializable data object Contributors : AppRoute
    @Serializable data object Licenses : AppRoute
    @Serializable data class LegalText(val document: String) : AppRoute
}

// A tap delivered by an outgoing page must not change the new top entry.
internal fun NavBackStack.open(from: AppRoute, to: AppRoute) {
    if (lastOrNull() == from && to !in this) add(to)
}

internal fun NavBackStack.backFrom(from: AppRoute) {
    if (size > 1 && last() == from) removeAt(lastIndex)
}
