package com.yugahashimoto.andcode.agent

sealed interface WorkspaceLocation {
    data class Remote(val runtimeWorkspaceId: String) : WorkspaceLocation

    data class AndroidAppStorage(val relativePath: String) : WorkspaceLocation

    data class AndroidSafDocument(val documentId: String) : WorkspaceLocation

    data class AndroidProot(val guestPath: String) : WorkspaceLocation

    data class IosApplicationSupport(val relativePath: String) : WorkspaceLocation

    data class IosSecurityScopedBookmark(val bookmarkId: String) : WorkspaceLocation

    data class VmGuest(val guestId: String, val guestPath: String) : WorkspaceLocation
}

data class WorkspaceRef(
    val id: String,
    val runtimeId: String,
    val displayName: String,
    val location: WorkspaceLocation,
)
