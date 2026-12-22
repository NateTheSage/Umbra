package com.cosmos.unreddit.smoke

import android.os.Build
import android.os.Looper
import android.util.Log
import android.util.LogPrinter
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.util.concurrent.TimeUnit

/**
 * On a device, fails a test that runs longer than [timeoutMs] instead of letting it hang the
 * whole CI job, and reports where the main thread and the test thread were stuck. The full
 * thread dump goes to logcat (tag HangGuard).
 *
 * Put it outermost, so the other rules run inside it. Under Robolectric it does nothing: there
 * a test must stay on Robolectric's main thread, and the paused clock can't hang this way.
 */
class HangGuard(private val timeoutMs: Long = TimeUnit.MINUTES.toMillis(3)) : TestRule {

    override fun apply(base: Statement, description: Description): Statement {
        if (Build.FINGERPRINT == "robolectric") return base
        return object : Statement() {
            override fun evaluate() {
                var failure: Throwable? = null
                val worker = Thread({
                    try {
                        base.evaluate()
                    } catch (t: Throwable) {
                        failure = t
                    }
                }, "test-${description.methodName}")
                worker.start()
                worker.join(timeoutMs)
                if (worker.isAlive) {
                    val traces = Thread.getAllStackTraces()
                    traces.forEach { (thread, stack) ->
                        Log.e(TAG, "${thread.name} (${thread.state})\n" + stack.joinToString("\n") { "    at $it" })
                    }
                    // What keeps the main thread from going idle: its pending messages, a few times.
                    repeat(3) { sample ->
                        Log.e(TAG, "main looper, sample ${sample + 1}:")
                        Looper.getMainLooper().dump(LogPrinter(Log.ERROR, TAG), "  ")
                        Thread.sleep(200)
                    }
                    val main = Looper.getMainLooper().thread
                    val message = buildString {
                        append("${description.displayName} still running after ${timeoutMs / 1000}s.\n")
                        listOf(main, worker).forEach { thread ->
                            append("\n${thread.name} (${thread.state}):\n")
                            traces[thread].orEmpty().take(40).forEach { append("    at ").append(it).append('\n') }
                        }
                    }
                    worker.interrupt()
                    throw AssertionError(message)
                }
                failure?.let { throw it }
            }
        }
    }

    /**
     * Innermost rule: logs whether the test body itself passed. A hang in a later rule's
     * teardown would otherwise hide the body's own failure.
     */
    class LogOutcome : TestRule {
        override fun apply(base: Statement, description: Description): Statement {
            if (Build.FINGERPRINT == "robolectric") return base
            return object : Statement() {
                override fun evaluate() {
                    try {
                        base.evaluate()
                        Log.i(TAG, "${description.methodName}: body passed")
                    } catch (t: Throwable) {
                        Log.e(TAG, "${description.methodName}: body failed", t)
                        throw t
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "HangGuard"
    }
}
