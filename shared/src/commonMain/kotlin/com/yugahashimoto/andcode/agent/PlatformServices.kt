package com.yugahashimoto.andcode.agent

import kotlinx.coroutines.flow.Flow

interface SecretStore {
    suspend fun read(reference: String): String?

    suspend fun write(
        reference: String,
        value: String,
    )

    suspend fun delete(reference: String)
}

interface Preferences {
    fun get(key: String): String?

    fun put(
        key: String,
        value: String?,
    )
}

interface WorkspacePicker {
    suspend fun pick(): WorkspaceLocation?
}

interface FolderBookmarkStore {
    suspend fun save(location: WorkspaceLocation): String

    suspend fun resolve(bookmarkId: String): WorkspaceLocation?

    suspend fun remove(bookmarkId: String)
}

interface ClipboardShare {
    suspend fun copy(text: String)

    suspend fun share(
        text: String,
        title: String? = null,
    )
}

interface NotificationSink {
    fun show(
        id: String,
        title: String,
        body: String,
        ongoing: Boolean = false,
    )

    fun dismiss(id: String)
}

interface SpeechServices {
    suspend fun recognize(): String?

    suspend fun speak(text: String)
}

interface ApplicationLifecycle {
    val foreground: Flow<Boolean>
}

interface BackgroundExecution {
    fun request(
        tag: String,
        block: suspend () -> Unit,
    )

    fun cancel(tag: String)
}

interface DeepLinksAndQr {
    fun observe(): Flow<String>

    suspend fun scanQr(): String?
}

interface LocalNetworkDiscovery {
    fun discover(): Flow<String>
}

interface SecureDeviceInfo {
    fun randomBytes(size: Int): ByteArray

    fun value(name: String): String?
}

data class PlatformServices(
    val secrets: SecretStore,
    val preferences: Preferences,
    val workspacePicker: WorkspacePicker,
    val bookmarks: FolderBookmarkStore,
    val clipboardShare: ClipboardShare,
    val notifications: NotificationSink,
    val speech: SpeechServices,
    val lifecycle: ApplicationLifecycle,
    val background: BackgroundExecution,
    val deepLinksAndQr: DeepLinksAndQr,
    val localNetwork: LocalNetworkDiscovery,
    val device: SecureDeviceInfo,
)
