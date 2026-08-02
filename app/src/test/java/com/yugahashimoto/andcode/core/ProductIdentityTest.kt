package com.yugahashimoto.andcode.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ProductIdentityTest {
    @Test
    fun `product identity uses the canonical SmaCode spelling and repository`() {
        assertEquals("SmaCode", ProductIdentity.DISPLAY_NAME)
        assertEquals("yuga-hashimoto/sma-code", ProductIdentity.GITHUB_SLUG)
        assertEquals("https://github.com/yuga-hashimoto/sma-code", ProductIdentity.GITHUB_REPOSITORY)
    }
}
