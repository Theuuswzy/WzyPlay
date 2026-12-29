package com.wzyplay.store.platform

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadQueueGateTest {

    @Test
    fun cancellingWaitingDownloadReleasesItsQueueTicket() = runBlocking {
        val gate = DownloadQueueGate(initialLimit = 1)
        val firstEntered = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()

        val first = launch {
            gate.runQueued {
                firstEntered.complete(Unit)
                releaseFirst.await()
            }
        }
        firstEntered.await()

        val queued = CompletableDeferred<Unit>()
        val cancelled = launch {
            gate.runQueued(onQueued = { queued.complete(Unit) }) {
                error("A tarefa cancelada não deveria executar.")
            }
        }
        queued.await()
        assertEquals(1, gate.waitingCount)

        cancelled.cancelAndJoin()
        assertEquals(0, gate.waitingCount)
        assertEquals(1, gate.activeCount)

        val nextStarted = CompletableDeferred<Unit>()
        val next = launch {
            gate.runQueued { nextStarted.complete(Unit) }
        }

        releaseFirst.complete(Unit)
        first.join()
        nextStarted.await()
        next.join()

        assertEquals(0, gate.activeCount)
        assertEquals(0, gate.waitingCount)
    }

    @Test
    fun queuedDownloadsStartInFifoOrder() = runBlocking {
        val gate = DownloadQueueGate(initialLimit = 1)
        val firstEntered = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val secondQueued = CompletableDeferred<Unit>()
        val thirdQueued = CompletableDeferred<Unit>()
        val releaseSecond = CompletableDeferred<Unit>()
        val order = mutableListOf<Int>()

        val first = launch {
            gate.runQueued {
                firstEntered.complete(Unit)
                releaseFirst.await()
            }
        }
        firstEntered.await()

        val second = launch {
            gate.runQueued(onQueued = { secondQueued.complete(Unit) }) {
                order += 2
                releaseSecond.await()
            }
        }
        secondQueued.await()

        val third = launch {
            gate.runQueued(onQueued = { thirdQueued.complete(Unit) }) {
                order += 3
            }
        }
        thirdQueued.await()

        releaseFirst.complete(Unit)
        secondQueued.await()
        while (gate.activeCount != 1 || order.isEmpty()) kotlinx.coroutines.yield()
        assertEquals(listOf(2), order)

        releaseSecond.complete(Unit)
        first.join()
        second.join()
        third.join()

        assertEquals(listOf(2, 3), order)
        assertEquals(0, gate.activeCount)
    }

    @Test
    fun increasingLimitDrainsWaitingTasksWithoutExceedingLimit() = runBlocking {
        val gate = DownloadQueueGate(initialLimit = 1)
        val firstEntered = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val secondEntered = CompletableDeferred<Unit>()
        val releaseSecond = CompletableDeferred<Unit>()

        val first = launch {
            gate.runQueued {
                firstEntered.complete(Unit)
                releaseFirst.await()
            }
        }
        firstEntered.await()

        val second = launch {
            gate.runQueued(onQueued = {}) {
                secondEntered.complete(Unit)
                releaseSecond.await()
            }
        }
        while (gate.waitingCount != 1) kotlinx.coroutines.yield()

        gate.maxConcurrent = 2
        releaseFirst.complete(Unit)
        secondEntered.await()
        assertEquals(1, gate.activeCount)

        releaseSecond.complete(Unit)
        first.join()
        second.join()
        assertEquals(0, gate.activeCount)
    }
}
