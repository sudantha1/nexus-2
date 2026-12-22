package com.sudantha1.nexus.media

data class MediaState(
    val tabId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String,
    val host: String,
    val isPlaying: Boolean
)

object MediaController {

    @Volatile
    var currentState: MediaState? = null

    val activeMediaTabId: String?
        get() = currentState?.tabId

    private var commandHandler: ((tabId: String, action: String) -> Unit)? = null
    private var stopListener: ((tabId: String) -> Unit)? = null

    fun attach(
        onCommand: (tabId: String, action: String) -> Unit,
        onStopped: (tabId: String) -> Unit
    ) {
        commandHandler = onCommand
        stopListener = onStopped
    }

    fun detach() {
        commandHandler = null
        stopListener = null
    }

    fun dispatchCommand(tabId: String, action: String) {
        commandHandler?.invoke(tabId, action)
    }

    fun notifyStopped(tabId: String) {
        if (currentState?.tabId == tabId) {
            currentState = null
        }
        stopListener?.invoke(tabId)
    }
}
