package org.fweardroid.core

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** One transfer, possibly spanning an HTTPS request and a subsequent local upload. */
class TransferStop {
    private val stopped = AtomicBoolean()
    private val current = AtomicReference<(() -> Unit)?>()
    fun cancel() {
        stopped.set(true)
        current.getAndSet(null)?.let { close -> runCatching(close) }
    }
    fun checkActive() = check(!stopped.get()) { Issue.CANCELLED.name }
    fun attach(close: () -> Unit) {
        current.set(close)
        if (stopped.get()) {
            cancel()
            checkActive()
        }
    }
    fun detach() { current.set(null) }
}
