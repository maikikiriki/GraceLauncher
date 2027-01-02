package com.galaxyrio.gracelauncher.data

import java.net.HttpURLConnection
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Bridge for existing synchronous HTTP code. A consumer's cancellation
 * interrupts the worker AND requests disconnection of the live socket.
 * The worker is a structured child, so it cannot silently outlive its
 * caller. Platform DNS/TLS/native calls may still take time to unwind.
 */
internal object ForegroundNetwork {
    private class Control {
        val cancelled = AtomicBoolean(false)
        val active = AtomicReference<HttpURLConnection?>(null)

        fun cancel() {
            cancelled.set(true)
            val connection = active.get() ?: return
            // Disconnect may itself block; never do it on the UI thread.
            Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                runCatching { connection.disconnect() }
            })
        }
    }

    private val current = ThreadLocal<Control>()

    fun attach(connection: HttpURLConnection) {
        val control = current.get() ?: return
        control.active.set(connection)
        if (control.cancelled.get()) {
            control.active.compareAndSet(connection, null)
            connection.disconnect()
            throw CancellationException("Network consumer left")
        }
    }

    fun detach(connection: HttpURLConnection) {
        current.get()?.active?.compareAndSet(connection, null)
    }

    suspend fun <T> run(block: () -> T): T = coroutineScope {
        suspendCancellableCoroutine { continuation ->
            val control = Control()
            val worker = launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
                try {
                    val result = runInterruptible {
                        current.set(control)
                        try {
                            if (control.cancelled.get()) throw CancellationException("Network consumer left")
                            block()
                        } finally {
                            current.remove()
                        }
                    }
                    if (continuation.isActive) continuation.resume(result)
                } catch (cancelled: CancellationException) {
                    continuation.cancel(cancelled)
                } catch (failure: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(failure)
                }
            }
            continuation.invokeOnCancellation {
                control.cancel()
                worker.cancel()
            }
            worker.start()
        }
    }
}
