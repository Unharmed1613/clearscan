package eu.clearscan.app.cloud

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Android stops a running job when it is scheduled anew. */
class TurnsTest {
    private val turns = Turns()
    private val job = Any()

    @Test fun idleJobIsScheduled() = assertTrue(turns.maySchedule())

    @Test fun aWishDuringARunBecomesAnotherTurnOfIt() {
        turns.begin(job)
        assertFalse(turns.maySchedule())
        assertTrue(turns.another(job, RunResult.DONE))
        assertFalse(turns.another(job, RunResult.DONE))
        assertTrue(turns.maySchedule())
    }

    /** Without a network another turn would fail as well; Android tries again. */
    @Test fun noOtherTurnWithoutANetwork() {
        turns.begin(job); turns.maySchedule()
        assertFalse(turns.another(job, RunResult.LATER))
        assertTrue(turns.maySchedule())
    }

    @Test fun aStoppedJobDoesNotEndTheNextOne() {
        turns.begin(job); turns.end(job)
        val next = Any()
        turns.begin(next)
        assertFalse(turns.another(job, RunResult.DONE)); turns.end(job)
        assertFalse(turns.maySchedule())
    }
}
