package com.yugahashimoto.andcode.core.api

object SystemEpochClock : Clock {
    override fun nowEpochMillis(): Long = System.currentTimeMillis()
}
