package com.yugahashimoto.andcode.core.api

import java.util.UUID

object UuidIdGenerator : IdGenerator {
    override fun newId(): String = UUID.randomUUID().toString()
}
