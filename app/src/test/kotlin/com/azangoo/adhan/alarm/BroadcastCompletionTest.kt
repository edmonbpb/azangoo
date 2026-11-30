package com.azangoo.adhan.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class BroadcastCompletionTest {
    @Test fun onlyFirstCompletionRunsActionAndFinish() {
        val actions = AtomicInteger()
        val finishes = AtomicInteger()
        val completion = BroadcastCompletion { finishes.incrementAndGet() }

        assertTrue(completion.finishOnce { actions.incrementAndGet() })
        assertFalse(completion.finishOnce { actions.incrementAndGet() })

        assertEquals(1, actions.get())
        assertEquals(1, finishes.get())
    }

    @Test fun lateCallbackAfterTimeoutReschedulesTardilyButFinishesOnce() {
        val reschedules = mutableListOf<String>()
        val finishes = AtomicInteger()
        val completion = BroadcastCompletion { finishes.incrementAndGet() }

        // Receiver timeout wins the broadcast finish.
        val timeoutWon = completion.finishOnce { reschedules.add("position-timeout") }
        // Location callback arrives late with a position that may have been persisted.
        val callbackWon = completion.finishOnce { reschedules.add("position-refresh") }
        if (!callbackWon) {
            reschedules.add("position-refresh-tardy")
        }

        assertTrue(timeoutWon)
        assertFalse(callbackWon)
        assertEquals(listOf("position-timeout", "position-refresh-tardy"), reschedules)
        assertEquals(1, finishes.get())
    }

    @Test fun callbackBeforeTimeoutDoesNotLetTimeoutReschedule() {
        val reschedules = mutableListOf<String>()
        val finishes = AtomicInteger()
        val completion = BroadcastCompletion { finishes.incrementAndGet() }

        val callbackWon = completion.finishOnce { reschedules.add("position-refresh") }
        val timeoutWon = completion.finishOnce { reschedules.add("position-timeout") }

        assertTrue(callbackWon)
        assertFalse(timeoutWon)
        assertEquals(listOf("position-refresh"), reschedules)
        assertEquals(1, finishes.get())
    }
}
