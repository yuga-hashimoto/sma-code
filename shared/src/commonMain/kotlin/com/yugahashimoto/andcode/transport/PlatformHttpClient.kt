package com.yugahashimoto.andcode.transport

import com.yugahashimoto.andcode.core.api.SharedOpenCodeApi
import io.ktor.client.HttpClient

expect fun platformHttpClient(config: TransportConfig): HttpClient

expect fun platformTransport(config: TransportConfig): KtorOpenCodeTransport

expect fun platformSharedOpenCodeApi(config: TransportConfig): SharedOpenCodeApi
