package com.yugahashimoto.andcode.core.api

import platform.Foundation.NSUUID

object UuidIdGenerator : IdGenerator {
    override fun newId(): String = NSUUID().UUIDString
}
