package com.yugahashimoto.andcode.core.api

/** Rollback switch for the first Ktor slice. Legacy OkHttp is intentionally the default. */
object OpenCodeTransportFeature {
    enum class Mode { LEGACY_OKHTTP, KTOR }

    @Volatile
    var mode: Mode = Mode.LEGACY_OKHTTP
}
