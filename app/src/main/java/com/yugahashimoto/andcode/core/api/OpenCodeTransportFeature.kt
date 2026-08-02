package com.yugahashimoto.andcode.core.api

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
