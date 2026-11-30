package com.azangoo.adhan.alarm

import java.util.concurrent.atomic.AtomicBoolean

/** Lets a timeout and a late callback race without finishing one broadcast twice. */
class BroadcastCompletion(private val finish: () -> Unit) {
    private val finished = AtomicBoolean(false)

    /** Returns true when this caller won the finish race. */
    fun finishOnce(action: () -> Unit = {}): Boolean {
        if (!finished.compareAndSet(false, true)) return false
        try {
            action()
        } finally {
            finish()
        }
        return true
    }
}
