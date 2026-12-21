package dev.hyperears.runtime

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyTimerTest {
    @Test fun renewedDeadlineCannotRetireTheReplacement() = runBlocking {
        val lock = Mutex(locked = true)
        val timer = ReplyTimer(this, lock)
        var retired = 0
        val old = timer.arm(0, { true }) { retired += 100 }
        yield()
        val current = timer.arm(0, { true }) { retired++ }
        lock.unlock()
        old.join()
        current.join()
        assertTrue(old.isCancelled)
        assertEquals(1, retired)
    }

    @Test fun completedOrYieldedTransactionSurvivesExpiry() = runBlocking {
        val timer = ReplyTimer(this, Mutex())
        var waiting = true
        var retired = false
        val job = timer.arm(0, { waiting }) { retired = true }
        waiting = false
        job.join()
        assertTrue(!retired)
    }
}
