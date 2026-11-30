package com.example.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IceServerConfigTest {

    @Test
    fun defaultOrPlaceholderConfig_providesGoogleStunWithoutTurn() {
        val resolved = IceServerConfig.resolveFromInputs(
            rawTurnUrls = "WEBRTC_TURN_URL_DEFAULT_VALUE",
            rawUsername = "WEBRTC_TURN_USERNAME_DEFAULT_VALUE",
            rawCredential = "WEBRTC_TURN_CREDENTIAL_DEFAULT_VALUE"
        )

        assertFalse(resolved.hasConfiguredTurnRelay)
        assertEquals(0, resolved.turnEndpointCount)
        assertEquals(IceServerConfig.DEFAULT_STUN_URLS.size, resolved.stunEndpointCount)
        assertTrue(resolved.endpoints.all { !it.isTurn })
        assertTrue(resolved.redactedSummary.contains("STUN"))
        assertTrue(resolved.redactedSummary.contains("unconfigured"))
    }

    @Test
    fun validCommaSeparatedTurnUrls_configureRelayAndRedactCredentials() {
        val secretPassword = "super-secret-turn-password-9988"
        val secretUsername = "turn-user-42"
        val resolved = IceServerConfig.resolveFromInputs(
            rawTurnUrls = "turn:relay.sogo.example:3478?transport=udp, turn:relay.sogo.example:3478?transport=tcp, turns:relay.sogo.example:5349?transport=tcp",
            rawUsername = secretUsername,
            rawCredential = secretPassword
        )

        assertTrue(resolved.hasConfiguredTurnRelay)
        assertEquals(3, resolved.turnEndpointCount)
        assertEquals(IceServerConfig.DEFAULT_STUN_URLS.size, resolved.stunEndpointCount)

        val turnSpecs = resolved.endpoints.filter { it.isTurn }
        assertEquals(1, turnSpecs.size)
        assertEquals(
            listOf(
                "turn:relay.sogo.example:3478?transport=udp",
                "turn:relay.sogo.example:3478?transport=tcp",
                "turns:relay.sogo.example:5349?transport=tcp"
            ),
            turnSpecs.first().urls
        )
        assertEquals(secretUsername, turnSpecs.first().username)
        assertEquals(secretPassword, turnSpecs.first().credential)

        assertFalse(resolved.redactedSummary.contains(secretPassword))
        assertFalse(resolved.redactedSummary.contains(secretUsername))
        assertTrue(resolved.redactedSummary.contains("relay.sogo.example:3478"))
    }

    @Test
    fun missingTurnPasswordOrMalformedScheme_fallsBackSafelyToStun() {
        val missingCred = IceServerConfig.resolveFromInputs(
            rawTurnUrls = "turn:relay.sogo.example:3478?transport=udp",
            rawUsername = "user",
            rawCredential = "  "
        )
        assertFalse(missingCred.hasConfiguredTurnRelay)
        assertEquals(0, missingCred.turnEndpointCount)
        assertNotNull(missingCred.diagnosticNote)

        val malformedScheme = IceServerConfig.resolveFromInputs(
            rawTurnUrls = "https://not-a-turn-server.example",
            rawUsername = "user",
            rawCredential = "pass"
        )
        assertFalse(malformedScheme.hasConfiguredTurnRelay)
        assertEquals(0, malformedScheme.turnEndpointCount)
        assertEquals(IceServerConfig.DEFAULT_STUN_URLS.size, malformedScheme.stunEndpointCount)
    }
}
