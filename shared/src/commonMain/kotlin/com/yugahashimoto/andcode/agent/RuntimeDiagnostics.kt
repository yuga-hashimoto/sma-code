package com.yugahashimoto.andcode.agent

data class ProcessDiagnostics(
    val pid: Long?,
    val rssBytes: Long?,
    val uptimeMillis: Long,
    val restartCount: Int,
    val lastExitCode: Int?,
    val lastExitAtMillis: Long?,
)

data class ToolDiagnostic(
    val id: String,
    val label: String,
    val available: Boolean,
    val detail: String,
)

data class RuntimeDiagnostics(
    val state: HostState,
    val version: String?,
    val abi: String?,
    val port: Int?,
    val runtimeBytes: Long?,
    val freeBytes: Long?,
    val process: ProcessDiagnostics?,
    val tools: List<ToolDiagnostic>,
    val logTail: String,
    val collectedAtMillis: Long,
)
