package com.yugahashimoto.andcode.core.api

import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970

object SystemEpochClock : Clock {
    override fun nowEpochMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()
}
