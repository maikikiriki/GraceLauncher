package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.ForegroundNetwork
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundNetworkTest {
    @Test fun ordinaryResultIsReturned() = runBlocking {
        assertEquals(42, ForegroundNetwork.run { 42 })
    }

    @Test fun cancellationDisconnectsARegisteredConnection() = runBlocking {
        val attached = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val workerFinished = AtomicBoolean(false)
        val connection = object : HttpURLConnection(URL("https://example.invalid")) {
            override fun connect() = Unit
            override fun usingProxy() = false
            override fun disconnect() { closed.countDown() }
        }
        val worker = launch {
            ForegroundNetwork.run {
                ForegroundNetwork.attach(connection)
                try {
                    attached.countDown()
                    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                    // Simulate native I/O that ignores thread interruption.
                    while (closed.count > 0 && System.nanoTime() < deadline) {
                        try {
                            closed.await(50, TimeUnit.MILLISECONDS)
                        } catch (_: InterruptedException) {
                            // Only disconnect releases this simulated socket.
                        }
                    }
                } finally {
                    ForegroundNetwork.detach(connection)
                    workerFinished.set(true)
                }
            }
        }
        assertTrue(withContext(Dispatchers.IO) { attached.await(5, TimeUnit.SECONDS) })
        withTimeout(3_000) { worker.cancelAndJoin() }
        assertEquals(0L, closed.count)
        assertTrue(workerFinished.get())
    }
}
