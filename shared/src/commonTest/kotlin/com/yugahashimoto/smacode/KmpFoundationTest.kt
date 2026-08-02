package com.yugahashimoto.smacode

import com.yugahashimoto.andcode.core.ProductIdentity
import com.yugahashimoto.smacode.runtime.RuntimeFeatureFlags
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KmpFoundationTest {
    @Test
    fun `product identity is available from common code`() {
        assertEquals("SmaCode", ProductIdentity.DISPLAY_NAME)
        assertEquals("yuga-hashimoto/sma-code", ProductIdentity.GITHUB_SLUG)
    }

    @Test
    fun `runtime feature flags describe capabilities rather than platform names`() {
        val flags =
            RuntimeFeatureFlags(
                remoteRuntimeEnabled = true,
                localRuntimeEnabled = false,
                iosVmRuntimeEnabled = false,
            )

        assertTrue(flags.remoteRuntimeEnabled)
        assertFalse(flags.localRuntimeEnabled)
        assertFalse(flags.iosVmRuntimeEnabled)
    }
}
