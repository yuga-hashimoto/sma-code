package com.yugahashimoto.andcode.core.api

import com.yugahashimoto.andcode.data.connection.ConnectionProfile
import com.yugahashimoto.andcode.runtime.remote.RemoteOpenCodeBackend
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

/**
 * The exact five-method Ktor routing table must stay observable as an immutable, secret-free
 * snapshot: default legacy, global Ktor, per-profile debug override and the exact method set.
 */
class TransportRoutingSnapshotTest {
    @Before
    fun setUp() {
        OpenCodeTransportFeature.mode = OpenCodeTransportFeature.Mode.LEGACY_OKHTTP
        OpenCodeTransportFeature.clearDebugOverrides()
    }

    @After
    fun tearDown() {
        OpenCodeTransportFeature.mode = OpenCodeTransportFeature.Mode.LEGACY_OKHTTP
        OpenCodeTransportFeature.clearDebugOverrides()
    }

    @Test
    fun defaultSnapshotKeepsLegacyForGlobalAndProfile() {
        val snapshot = OpenCodeTransportFeature.routingSnapshot("p1", debugBuild = true)

        assertEquals(OpenCodeTransportFeature.Mode.LEGACY_OKHTTP, snapshot.globalMode)
        assertEquals(OpenCodeTransportFeature.Mode.LEGACY_OKHTTP, snapshot.profileMode)
    }

    @Test
    fun globalKtorModeIsVisibleForEveryProfile() {
        OpenCodeTransportFeature.mode = OpenCodeTransportFeature.Mode.KTOR

        val snapshot = OpenCodeTransportFeature.routingSnapshot("any-profile", debugBuild = false)

        assertEquals(OpenCodeTransportFeature.Mode.KTOR, snapshot.globalMode)
        assertEquals(OpenCodeTransportFeature.Mode.KTOR, snapshot.profileMode)
    }

    @Test
    fun perProfileOverrideIsVisibleInDebugAndIgnoredInRelease() {
        OpenCodeTransportFeature.setDebugOverride("p1", OpenCodeTransportFeature.Mode.KTOR)

        val debug = OpenCodeTransportFeature.routingSnapshot("p1", debugBuild = true)
        val release = OpenCodeTransportFeature.routingSnapshot("p1", debugBuild = false)
        val other = OpenCodeTransportFeature.routingSnapshot("p2", debugBuild = true)

        assertEquals(OpenCodeTransportFeature.Mode.LEGACY_OKHTTP, debug.globalMode)
        assertEquals(OpenCodeTransportFeature.Mode.KTOR, debug.profileMode)
        assertEquals(OpenCodeTransportFeature.Mode.LEGACY_OKHTTP, release.profileMode)
        assertEquals(OpenCodeTransportFeature.Mode.LEGACY_OKHTTP, other.profileMode)
    }

    @Test
    fun snapshotCarriesTheExactFiveRoutedMethods() {
        val snapshot = OpenCodeTransportFeature.routingSnapshot("p1", debugBuild = true)

        assertEquals(
            setOf("health", "sessions", "session", "createSession", "events"),
            snapshot.routedOperations,
        )
        assertEquals(5, snapshot.routedOperations.size)
    }

    @Test
    fun snapshotIsImmutableAndCarriesNoProfileSecrets() {
        val profile =
            ConnectionProfile(
                id = "secret-profile",
                name = "Secret",
                baseUrl = "https://opencode.example:4096/",
                username = "opencode",
                password = "hunter2-secret",
                allowInsecureLan = true,
                pinSha256 = "pin-secret",
            )
        val backend = RemoteOpenCodeBackend(profile)

        val snapshot = backend.routingSnapshot
        val rendered = snapshot.toString()

        assertEquals(OpenCodeTransportFeature.Mode.LEGACY_OKHTTP, snapshot.profileMode)
        assertFalse("password leaked: $rendered", "hunter2-secret" in rendered)
        assertFalse("pin leaked: $rendered", "pin-secret" in rendered)
        assertFalse("credential header leaked: $rendered", "Authorization" in rendered)
        // The routed set is the immutable table itself, not a mutable copy a caller can rewrite.
        assertEquals(OpenCodeTransportFeature.firstSliceOperations, snapshot.routedOperations)
    }

    @Test
    fun backendSnapshotReflectsItsOwnProfileOverride() {
        OpenCodeTransportFeature.setDebugOverride("secret-profile", OpenCodeTransportFeature.Mode.KTOR)
        val profile =
            ConnectionProfile(
                id = "secret-profile",
                name = "Secret",
                baseUrl = "https://opencode.example:4096/",
                username = "opencode",
                password = "pw",
                allowInsecureLan = true,
            )
        val backend = RemoteOpenCodeBackend(profile)

        val snapshot = backend.routingSnapshot

        assertEquals(OpenCodeTransportFeature.Mode.KTOR, snapshot.profileMode)
        assertEquals(OpenCodeTransportFeature.Mode.LEGACY_OKHTTP, snapshot.globalMode)
    }
}
