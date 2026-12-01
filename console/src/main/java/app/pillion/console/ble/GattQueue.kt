package app.pillion.console.ble

import android.os.Handler

/**
 * Android allows one GATT operation in flight. This runs them one at a time: an op starts, and the
 * next one waits until [done] is called from the matching callback (or the op times out).
 * Everything runs on [handler]'s thread.
 *
 * Ops with a [key] replace a not-yet-started op with the same key, so a backed-up queue never
 * sends stale nav frames.
 */
internal class GattQueue(
    private val handler: Handler,
    private val log: (String) -> Unit,
    private val timeoutMs: Long = 3_000,
) {
    private class Op(val name: String, val key: String?, val run: () -> Boolean)

    private val ops = ArrayDeque<Op>()
    private var current: Op? = null
    private val timeout = Runnable {
        log("timeout: ${current?.name}")
        current = null
        next()
    }

    /** [run] starts the op and returns false if Android refused it. */
    fun enqueue(name: String, key: String? = null, run: () -> Boolean) {
        handler.post {
            if (key != null) ops.removeAll { it.key == key }
            ops.addLast(Op(name, key, run))
            next()
        }
    }

    /** Call from the GATT callback that finishes the current op. */
    fun done() {
        handler.post {
            if (current == null) return@post
            handler.removeCallbacks(timeout)
            current = null
            next()
        }
    }

    fun clear() {
        handler.post {
            handler.removeCallbacks(timeout)
            ops.clear()
            current = null
        }
    }

    private fun next() {
        while (current == null && ops.isNotEmpty()) {
            val op = ops.removeFirst()
            current = op
            val started = runCatching(op.run).getOrElse { log("${op.name}: ${it.message}"); false }
            if (started) {
                handler.postDelayed(timeout, timeoutMs)
            } else {
                log("refused: ${op.name}")
                current = null
            }
        }
    }
}
