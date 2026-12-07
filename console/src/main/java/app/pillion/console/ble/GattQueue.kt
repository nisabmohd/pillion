package app.pillion.console.ble

import android.os.Handler

/**
 * Android allows one GATT operation in flight. This runs them one at a time: an op starts, and the
 * next one waits until [done] is called from the matching callback (or the op times out).
 * Everything runs on [handler]'s thread.
 *
 * Ops with a [key] replace a not-yet-started op with the same key, so a backed-up queue never
 * sends stale nav frames.
 *
 * [done] only finishes the op whose [Kind] matches. Some phones (OPPO / OnePlus) answer the MTU
 * request late; after a timeout that late answer must not finish the next op (BUGS.md B1).
 * An op Android refuses (stack still busy) is tried again a few times before it's dropped.
 */
internal class GattQueue(
    private val handler: Handler,
    private val log: (String) -> Unit,
    private val timeoutMs: Long = 3_000,
) {
    enum class Kind { MTU, DESCRIPTOR, WRITE }

    private class Op(val name: String, val key: String?, val kind: Kind, val run: () -> Boolean) {
        var tries = 0
    }

    private val ops = ArrayDeque<Op>()
    private var current: Op? = null
    private val timeout = Runnable {
        log("timeout: ${current?.name}")
        current = null
        next()
    }
    private val retry = Runnable { next() }

    /** [run] starts the op and returns false if Android refused it. */
    fun enqueue(name: String, kind: Kind, key: String? = null, run: () -> Boolean) {
        handler.post {
            if (key != null) ops.removeAll { it.key == key }
            ops.addLast(Op(name, key, kind, run))
            next()
        }
    }

    /** Call from the GATT callback that finishes an op of [kind]. */
    fun done(kind: Kind) {
        handler.post {
            val op = current ?: return@post
            if (op.kind != kind) {
                log("late ${kind.name.lowercase()} callback ignored (waiting on ${op.name})")
                return@post
            }
            handler.removeCallbacks(timeout)
            current = null
            next()
        }
    }

    fun clear() {
        handler.post {
            handler.removeCallbacks(timeout)
            handler.removeCallbacks(retry)
            ops.clear()
            current = null
        }
    }

    private fun next() {
        while (current == null && ops.isNotEmpty()) {
            val op = ops.first()
            current = op
            val started = runCatching(op.run).getOrElse { log("${op.name}: ${it.message}"); false }
            if (started) {
                ops.removeFirst()
                handler.postDelayed(timeout, timeoutMs)
                return
            }
            current = null
            if (++op.tries < MAX_TRIES && op.key == null) {
                // Keyed ops (nav frames) are resent anyway by the 800 ms ticker; others matter once.
                log("refused: ${op.name}, retry")
                handler.removeCallbacks(retry)
                handler.postDelayed(retry, RETRY_MS)
                return
            }
            log("refused: ${op.name}")
            ops.removeFirst()
        }
    }

    private companion object {
        const val MAX_TRIES = 4
        const val RETRY_MS = 250L
    }
}
