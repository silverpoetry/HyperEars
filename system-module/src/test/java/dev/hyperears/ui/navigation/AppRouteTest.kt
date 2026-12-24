package dev.hyperears.ui.navigation

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import top.yukonga.miuix.kmp.nav.core.navBackStackOf

class AppRouteTest {
    @Test
    fun onlyTopPageCanNavigateAndBackStopsAtHome() {
        val stack = navBackStackOf(AppRoute.Home)
        stack.open(AppRoute.Home, AppRoute.Debug)
        stack.open(AppRoute.Home, AppRoute.Appearance)
        stack.open(AppRoute.Debug, AppRoute.Adapters)
        stack.backFrom(AppRoute.Debug)
        assertEquals(listOf(AppRoute.Home, AppRoute.Debug, AppRoute.Adapters), stack.toList())
        stack.backFrom(AppRoute.Adapters)
        stack.backFrom(AppRoute.Adapters)
        assertEquals(AppRoute.Debug, stack.last())
        stack.backFrom(AppRoute.Debug)
        stack.backFrom(AppRoute.Home)
        assertEquals(AppRoute.Home, stack.single())
    }

    @Test
    fun forcedDeviceSelectionSurvivesRestoreAndReturnsToTheDeviceList() {
        val list = AppRoute.Forced()
        val model = AppRoute.Forced("test-device")
        val routes = listOf(AppRoute.Home, AppRoute.Debug, list, model)
        val restored = Json.decodeFromString<List<AppRoute>>(Json.encodeToString<List<AppRoute>>(routes))
        assertEquals(routes, restored)
        val stack = navBackStackOf(*restored.toTypedArray())
        stack.open(model, list)
        assertEquals(4, stack.size)
        stack.backFrom(model)
        assertEquals(list, stack.last())
    }
}
