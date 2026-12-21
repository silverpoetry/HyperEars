package dev.hyperears.runtime

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Each outbound batch supersedes the last wait. Never retry a control write here. */
internal class ReplyTimer(private val scope: CoroutineScope, private val transactions: Mutex) {
    private var job: Job? = null

    fun arm(timeoutMs: Long, stillWaiting: () -> Boolean, retire: () -> Unit): Job {
        job?.cancel()
        return scope.launch {
            delay(timeoutMs)
            transactions.withLock {
                currentCoroutineContext().ensureActive()
                if (stillWaiting()) retire()
            }
        }.also { job = it }
    }
}
