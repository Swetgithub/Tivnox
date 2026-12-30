package com.tivnox.control.diag

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

object CrashStore {
    private const val FILE = "last-crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                save(app, error)
            } catch (_: Exception) {
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun save(context: Context, error: Throwable) {
        val writer = StringWriter()
        error.printStackTrace(PrintWriter(writer))
        file(context).writeText(writer.toString())
    }

    fun read(context: Context): String? {
        val stored = file(context)
        if (!stored.exists()) {
            return null
        }
        return stored.readText().ifBlank { null }
    }

    private fun file(context: Context): File = context.filesDir.resolve(FILE)
}
