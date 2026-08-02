package com.yugahashimoto.andcode.core.api

/** Platform-neutral wall-clock used by stream parsers to timestamp message info. */
interface Clock {
    fun nowEpochMillis(): Long
}

/** Platform-neutral unique id generator used by stream parsers for synthetic message/part ids. */
interface IdGenerator {
    fun newId(): String
}
