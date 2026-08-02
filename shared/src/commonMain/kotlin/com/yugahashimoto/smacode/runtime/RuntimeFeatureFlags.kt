package com.yugahashimoto.smacode.runtime

/** Runtime capabilities exposed to shared UI and domain code. */
data class RuntimeFeatureFlags(
    val remoteRuntimeEnabled: Boolean,
    val localRuntimeEnabled: Boolean,
    val iosVmRuntimeEnabled: Boolean,
)

expect val platformRuntimeFeatureFlags: RuntimeFeatureFlags
