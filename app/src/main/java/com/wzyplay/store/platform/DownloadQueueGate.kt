package com.wzyplay.store.platform

import kotlinx.coroutines.CompletableDeferred

/**
 * Controls how many APK downloads run concurrently (1..3), queuing extra tasks in FIFO order.
 */
class DownloadQueueGate(initialLimit: Int = 2) {
    private val lock = Any()
    private val queue = ArrayDeque<CompletableDeferred<Unit>>()
    private var active = 0

    var maxConcurrent: Int = initialLimit.coerceIn(1, 3)
        get() = synchronized(lock) { field }
        set(value) {
            synchronized(lock) { field = value.coerceIn(1, 3) }
            drain()
        }

    suspend fun <T> runQueued(onQueued: () -> Unit = {}, block: suspend () -> T): T {
        val ticket = CompletableDeferred<Unit>()
        val mustWait = synchronized(lock) {
            if (active < maxConcurrent && queue.isEmpty()) {
                active++
                ticket.complete(Unit)
                false
            } else {
                queue.addLast(ticket)
                true
            }
        }
        if (mustWait) {
            onQueued()
            ticket.await()
        }
        try {
            return block()
        } finally {
            synchronized(lock) {
                active = (active - 1).coerceAtLeast(0)
            }
            drain()
        }
    }

    private fun drain() {
        synchronized(lock) {
            while (active < maxConcurrent && queue.isNotEmpty()) {
                val next = queue.removeFirst()
                if (next.complete(Unit)) {
                    active++
                }
            }
        }
    }
}
