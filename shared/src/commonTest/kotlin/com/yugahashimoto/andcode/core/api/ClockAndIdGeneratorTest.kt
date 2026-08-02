package com.yugahashimoto.andcode.core.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClockAndIdGeneratorTest {
    @Test
    fun `fixed clock reports the configured millis`() {
        val clock =
            object : Clock {
                override fun nowEpochMillis() = 1234567890L
            }
        assertEquals(1234567890L, clock.nowEpochMillis())
    }

    @Test
    fun `fixed id generator reports the configured id`() {
        val ids =
            object : IdGenerator {
                override fun newId() = "fixed-id"
            }
        assertEquals("fixed-id", ids.newId())
    }

    @Test
    fun `clock and id generator are referentially stable as interfaces`() {
        val clock: Clock =
            object : Clock {
                override fun nowEpochMillis() = 0L
            }
        val ids: IdGenerator =
            object : IdGenerator {
                override fun newId() = "x"
            }
        assertTrue(clock is Clock)
        assertTrue(ids is IdGenerator)
    }
}
