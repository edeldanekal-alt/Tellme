package com.example.ui.components

import java.util.concurrent.ConcurrentHashMap

/**
 * Ensures only ONE audio/video player plays at a time across chat bubbles.
 * Calling [claim] pauses whichever player was previously active.
 */
object TellmeMediaPlaybackCoordinator {
    @Volatile
    private var activeId: String? = null
    private val pauseCallbacks = ConcurrentHashMap<String, () -> Unit>()

    fun register(id: String, onPause: () -> Unit) {
        pauseCallbacks[id] = onPause
    }

    fun unregister(id: String) {
        pauseCallbacks.remove(id)
        if (activeId == id) activeId = null
    }

    fun claim(id: String) {
        val prev = activeId
        if (prev != null && prev != id) {
            runCatching { pauseCallbacks[prev]?.invoke() }
        }
        activeId = id
    }

    fun release(id: String) {
        if (activeId == id) activeId = null
    }

    fun pauseAll() {
        val prev = activeId
        activeId = null
        if (prev != null) {
            runCatching { pauseCallbacks[prev]?.invoke() }
        }
        pauseCallbacks.values.forEach { cb -> runCatching { cb.invoke() } }
    }
}
