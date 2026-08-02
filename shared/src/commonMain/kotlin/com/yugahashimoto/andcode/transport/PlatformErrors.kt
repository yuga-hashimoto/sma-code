package com.yugahashimoto.andcode.transport

/**
 * Platform exception adapter. Each engine/OS surfaces network failures as its own throwable
 * types; the adapter maps a single throwable into a stable transport category without touching
 * credentials or raw bodies. Returns null when the throwable is not platform-specific so the
 * shared normalizer can keep walking the cause chain or fall back to name heuristics.
 */
internal expect fun classifyPlatformError(
    error: Throwable,
    operation: String,
): TransportError?
