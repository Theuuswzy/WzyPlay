package com.wzyplay.store.platform

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * FIFO concurrency gate for downloads.
 *
 * Queue tickets are removed or their reserved slot is released when a caller is cancelled.
 * The active count therefore always represents a running or already-granted coroutine.
 */
class DownloadQueueGate(initialLimit: Int = 2) {
    private enum class TicketState { WAITING, GRANTED, RUNNING, CANCELLED }

    private class Ticket {
        val ready = CompletableDeferred<Unit>()
        var state = TicketState.WAITING
    }

    private val lock = Any()
    private val queue = ArrayDeque<Ticket>()
    private var active = 0

    var maxConcurrent: Int = initialLimit.coerceIn(1, 3)
        get() = synchronized(lock) { field }
        set(value) {
            synchronized(lock) { field = value.coerceIn(1, 3) }
            drain()
        }

    /** Exposed for diagnostics and deterministic unit tests. */
    val activeCount: Int
        get() = synchronized(lock) { active }

    val waitingCount: Int
        get() = synchronized(lock) { queue.count { it.state == TicketState.WAITING } }

    suspend fun <T> runQueued(onQueued: () -> Unit = {}, block: suspend () -> T): T {
        val ticket = Ticket()
        val mustWait = synchronized(lock) {
            if (active < maxConcurrent && queue.isEmpty()) {
                active++
                ticket.state = TicketState.RUNNING
                false
            } else {
                queue.addLast(ticket)
                true
            }
        }

        try {
            if (mustWait) {
                onQueued()
                ticket.ready.await()
                synchronized(lock) {
                    check(ticket.state == TicketState.GRANTED) {
                        "A vaga de download foi cancelada antes do início."
                    }
                    ticket.state = TicketState.RUNNING
                }
            }

            currentCoroutineContext().ensureActive()
            return block()
        } finally {
            withContext(NonCancellable) {
                synchronized(lock) {
                    when (ticket.state) {
                        TicketState.WAITING -> {
                            queue.remove(ticket)
                            ticket.state = TicketState.CANCELLED
                        }
                        TicketState.GRANTED, TicketState.RUNNING -> {
                            active = (active - 1).coerceAtLeast(0)
                            ticket.state = TicketState.CANCELLED
                        }
                        TicketState.CANCELLED -> Unit
                    }
                    drainLocked()
                }
            }
        }
    }

    private fun drain() {
        synchronized(lock) { drainLocked() }
    }

    private fun drainLocked() {
        while (active < maxConcurrent && queue.isNotEmpty()) {
            val next = queue.removeFirst()
            if (next.state == TicketState.WAITING) {
                next.state = TicketState.GRANTED
                active++
                next.ready.complete(Unit)
            }
        }
    }
}
