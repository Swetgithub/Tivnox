package com.tivnox.control.diag

import android.util.Log

/** In-memory ring of the last 20 lines. Never stores tokens, codes, or secrets. */
object DisplayLog {
    const val TAG = "TivnoxDisplay"
    private const val LIMIT = 20
    private val lines = ArrayDeque<String>(LIMIT)

    @Synchronized
    fun i(message: String) {
        remember("I $message")
        Log.i(TAG, message)
    }

    @Synchronized
    fun e(message: String, error: Throwable? = null) {
        val text = if (error == null) message else "$message: ${error.javaClass.simpleName}: ${error.message}"
        remember("E $text")
        if (error == null) {
            Log.e(TAG, message)
        } else {
            Log.e(TAG, message, error)
        }
    }

    @Synchronized
    fun snapshot(): List<String> = lines.toList()

    private fun remember(line: String) {
        if (lines.size == LIMIT) {
            lines.removeFirst()
        }
        lines.addLast(line)
    }
}
