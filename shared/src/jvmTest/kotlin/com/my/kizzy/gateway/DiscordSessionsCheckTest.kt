package com.my.kizzy.gateway

import com.my.kizzy.gateway.entities.GatewaySession
import com.my.kizzy.gateway.entities.Identify.Companion.toIdentifyPayload
import com.my.kizzy.gateway.entities.Ready
import com.my.kizzy.gateway.entities.presence.Activity
import com.my.kizzy.gateway.entities.presence.Presence
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiscordSessionsCheckTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun readyPayloadParsesSessions() {
        val raw = """
            {
              "resume_gateway_url": "wss://gateway.discord.gg",
              "session_id": "self-session",
              "sessions": [
                {
                  "session_id": "self-session",
                  "status": "invisible",
                  "active": false,
                  "client_info": { "client": "mobile", "os": "android", "version": 0 }
                },
                {
                  "session_id": "desktop-session",
                  "status": "dnd",
                  "active": true,
                  "client_info": { "client": "desktop", "os": "windows", "version": 0 }
                }
              ]
            }
        """.trimIndent()

        val ready = json.decodeFromString<Ready>(raw)
        assertEquals("self-session", ready.sessionId)
        assertEquals(2, ready.sessions.size)
        assertEquals("dnd", DiscordWebSocket.resolveExternalSessionStatus(ready.sessions, ready.sessionId))
    }

    @Test
    fun ignoresOwnOfflineAndInvisibleSessions() {
        val sessions = listOf(
            GatewaySession(sessionId = "self-session", status = "online"),
            GatewaySession(sessionId = "mobile-session", status = "invisible"),
            GatewaySession(sessionId = "web-session", status = "offline"),
        )
        assertNull(DiscordWebSocket.resolveExternalSessionStatus(sessions, "self-session"))
    }

    @Test
    fun prefersOnlineOverDndAndIdle() {
        val dndAndIdle = listOf(
            GatewaySession(sessionId = "self", status = "invisible"),
            GatewaySession(sessionId = "s1", status = "idle"),
            GatewaySession(sessionId = "s2", status = "dnd"),
        )
        assertEquals("dnd", DiscordWebSocket.resolveExternalSessionStatus(dndAndIdle, "self"))

        val withOnline = dndAndIdle + GatewaySession(sessionId = "s3", status = "online")
        assertEquals("online", DiscordWebSocket.resolveExternalSessionStatus(withOnline, "self"))
    }

    @Test
    fun autoModeSuppressesActivityWhenNoExternalSessionIsActive() {
        val desired = Presence(
            activities = listOf(Activity(name = "AllCue", details = "Song", state = "Artist")),
            afk = true,
            since = 1234L,
            status = DiscordWebSocket.STATUS_AUTO,
        )

        val suppressed = DiscordWebSocket.resolvePresenceForSessions(desired, externalStatus = null)
        assertEquals(DiscordWebSocket.STATUS_INVISIBLE, suppressed.status)
        assertTrue(suppressed.activities.orEmpty().isEmpty())

        val mirrored = DiscordWebSocket.resolvePresenceForSessions(desired, externalStatus = "idle")
        assertEquals("idle", mirrored.status)
        assertEquals(1, mirrored.activities?.size)
    }

    @Test
    fun explicitStatusOverridesSessionCheck() {
        val desired = Presence(
            activities = listOf(Activity(name = "AllCue", details = "Song", state = "Artist")),
            afk = true,
            since = 1234L,
            status = "dnd",
        )

        val resolved = DiscordWebSocket.resolvePresenceForSessions(desired, externalStatus = null)
        assertEquals("dnd", resolved.status)
        assertEquals(1, resolved.activities?.size)
    }

    @Test
    fun identifyStartsInvisibleSoSocketAloneDoesNotShowOnline() {
        val identify = "token".toIdentifyPayload()
        assertEquals(DiscordWebSocket.STATUS_INVISIBLE, identify.presence?.status)
        assertEquals(true, identify.presence?.afk)
    }
}
