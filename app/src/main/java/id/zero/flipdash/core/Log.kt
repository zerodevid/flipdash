package id.zero.flipdash.core

import android.util.Log as ALog

/** Tiny wrapper so every log lands under one greppable tag, plus an in-memory tail for /log. */
object Log {
    const val TAG = "FlipDash"
    private val ring = ArrayDeque<String>()

    fun d(msg: String) { ALog.d(TAG, msg); push("D $msg") }
    fun w(msg: String) { ALog.w(TAG, msg); push("W $msg") }
    fun e(msg: String, t: Throwable? = null) { ALog.e(TAG, msg, t); push("E $msg${t?.let { ": $it" } ?: ""}") }

    private fun push(line: String) = synchronized(ring) {
        ring.addLast("${System.currentTimeMillis() / 1000}  $line")
        while (ring.size > 200) ring.removeFirst()
    }

    fun tail(): String = synchronized(ring) { ring.joinToString("\n") }
}
