package com.yugahashimoto.andcode.core.api

/**
 * Immutable, secret-free view of the Ktor routing decision for one profile. It exposes the exact
 * routed method table and the resolved modes without any endpoint, credential or pin material, so
 * it can be rendered into diagnostics and logs safely.
 */
data class TransportRoutingSnapshot(
    val globalMode: OpenCodeTransportFeature.Mode,
    val profileMode: OpenCodeTransportFeature.Mode,
    val routedOperations: Set<String>,
)

/** Rollback switch for the first Ktor slice. Legacy OkHttp is intentionally the default. */
object OpenCodeTransportFeature {
    enum class Mode { LEGACY_OKHTTP, KTOR }

    @Volatile
    var mode: Mode = Mode.LEGACY_OKHTTP

    /**
     * The first vertical slice routes exactly these five operations through Ktor when the flag
     * is enabled; every other endpoint stays on the legacy OkHttp client. Keeping the table in
     * one place makes rollback a configuration change and keeps the routing visible in tests and
     * diagnostics.
     */
    val firstSliceOperations: Set<String> =
        setOf("health", "sessions", "session", "createSession", "events")

    @Volatile
    private var debugOverrides: Map<String, Mode> = emptyMap()

    /**
     * Per-profile override honored only in debug/internal builds; release builds always use the
     * global [mode] so rollback stays a single configuration flip.
     */
    fun resolveMode(
        profileId: String,
        debugBuild: Boolean,
    ): Mode = if (debugBuild) debugOverrides[profileId] ?: mode else mode

    /**
     * The exact routing decision for [profileId] as an immutable snapshot: the global mode, the
     * resolved per-profile mode and the five routable operations. Carries no secrets.
     */
    fun routingSnapshot(
        profileId: String,
        debugBuild: Boolean,
    ): TransportRoutingSnapshot =
        TransportRoutingSnapshot(
            globalMode = mode,
            profileMode = resolveMode(profileId, debugBuild),
            routedOperations = firstSliceOperations,
        )

    fun setDebugOverride(
        profileId: String,
        override: Mode?,
    ) {
        debugOverrides =
            if (override == null) {
                debugOverrides - profileId
            } else {
                debugOverrides + (profileId to override)
            }
    }

    fun clearDebugOverrides() {
        debugOverrides = emptyMap()
    }
}
