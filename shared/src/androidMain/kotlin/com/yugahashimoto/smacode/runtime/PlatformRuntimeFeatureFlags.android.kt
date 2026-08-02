package com.yugahashimoto.smacode.runtime

actual val platformRuntimeFeatureFlags =
    RuntimeFeatureFlags(
        remoteRuntimeEnabled = true,
        localRuntimeEnabled = true,
        iosVmRuntimeEnabled = false,
    )
