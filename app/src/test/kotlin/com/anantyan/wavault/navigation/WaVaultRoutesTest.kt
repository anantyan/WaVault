package com.anantyan.wavault.navigation

import com.anantyan.wavault.core.model.AttachmentViewerKind
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaVaultRoutesTest {

    @Test
    fun chatDetailRoute_roundTripsRoomIdAndOptionalTargetMessageId() {
        val withoutTarget = ChatDetailRoute(roomId = 42L)
        val decodedWithoutTarget = Json.decodeFromString<ChatDetailRoute>(Json.encodeToString(withoutTarget))
        assertEquals(42L, decodedWithoutTarget.roomId)
        assertNull(decodedWithoutTarget.targetMessageId)

        val withTarget = ChatDetailRoute(roomId = 42L, targetMessageId = 9001L)
        val decodedWithTarget = Json.decodeFromString<ChatDetailRoute>(Json.encodeToString(withTarget))
        assertEquals(42L, decodedWithTarget.roomId)
        assertEquals(9001L, decodedWithTarget.targetMessageId)
        assertEquals(withTarget, decodedWithTarget)
    }

    @Test
    fun searchAndSingletonRoutes_roundTripCleanly() {
        val globalSearch = SearchRoute()
        val decodedGlobal = Json.decodeFromString<SearchRoute>(Json.encodeToString(globalSearch))
        assertNull(decodedGlobal.roomId)

        val scopedSearch = SearchRoute(roomId = 15L)
        val decodedScoped = Json.decodeFromString<SearchRoute>(Json.encodeToString(scopedSearch))
        assertEquals(15L, decodedScoped.roomId)

        assertEquals(HomeRoute, Json.decodeFromString<HomeRoute>(Json.encodeToString(HomeRoute)))
        assertEquals(AnalyticsRoute, Json.decodeFromString<AnalyticsRoute>(Json.encodeToString(AnalyticsRoute)))
        assertEquals(SettingsRoute, Json.decodeFromString<SettingsRoute>(Json.encodeToString(SettingsRoute)))
    }

    @Test
    fun attachmentViewerRoute_roundTripsAllKindsAndOptionalSender() {
        AttachmentViewerKind.entries.forEachIndexed { idx, kind ->
            val route = AttachmentViewerRoute(
                kind = kind,
                filePath = "/data/user/0/com.anantyan.wavault/files/chats/1/item_$idx.dat",
                sender = if (idx % 2 == 0) "Honey Bee Dilla" else null,
            )
            val decoded = Json.decodeFromString<AttachmentViewerRoute>(Json.encodeToString(route))
            assertEquals(route, decoded)
        }
    }

    @Test
    fun bottomTabs_exposeFourTopLevelDestinationsWithGlobalSearchScope() {
        val tabs = WaVaultBottomTab.entries
        assertEquals(4, tabs.size)
        assertEquals(listOf("Arsip", "Cari", "Analitik", "Setelan"), tabs.map { it.label })

        val searchTabRoute = tabs.first { it == WaVaultBottomTab.SEARCH }.route as SearchRoute
        assertNull(searchTabRoute.roomId)

        val scopedSearchRoute = SearchRoute(roomId = 15L)
        assertEquals(15L, scopedSearchRoute.roomId)
    }
}
