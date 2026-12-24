package com.clashprojects.acoustiq

import android.content.Context
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight local ring buffer + last-crash saver for tester diagnostics.
 * Never uploads anything; only copied when the user taps Copy Diagnostics.
 */
object DebugLogBuffer {
    private const val MAX_LINES = 120
    private const val CRASH_FILE_NAME = "last_crash.txt"

    private val lock = Any()
    private val lines = ArrayDeque<String>(MAX_LINES)
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    @Volatile
    private var installed = false

    @Volatile
    private var crashFile: File? = null

    fun install(context: Context) {
        if (installed) return
        synchronized(lock) {
            if (installed) return
            installed = true
            crashFile = File(context.applicationContext.filesDir, CRASH_FILE_NAME)
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    val sw = StringWriter()
                    throwable.printStackTrace(PrintWriter(sw))
                    val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                    val body = buildString {
                        appendLine("Crash at $stamp on thread ${thread.name}")
                        appendLine(sw.toString())
                        appendLine("--- Recent events ---")
                        lines.forEach { appendLine(it) }
                    }
                    crashFile?.writeText(body)
                }
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun record(tag: String, message: String) {
        synchronized(lock) {
            if (lines.size >= MAX_LINES) lines.removeFirst()
            lines.addLast("${timeFormat.format(Date())} [$tag] $message")
        }
    }

    fun clear() {
        synchronized(lock) {
            lines.clear()
            runCatching { crashFile?.delete() }
        }
    }

    fun formatSection(): String = synchronized(lock) {
        buildString {
            val savedCrash = crashFile?.takeIf { it.exists() }?.runCatching { readText() }?.getOrNull()
            if (!savedCrash.isNullOrBlank()) {
                appendLine()
                appendLine("--- Last Crash ---")
                appendLine(savedCrash.trim().take(4000))
            }
            if (lines.isNotEmpty()) {
                appendLine()
                appendLine("--- Recent Events (${lines.size}) ---")
                lines.forEach { appendLine(it) }
            }
        }
    }

    fun logAndRecord(tag: String, message: String, error: Throwable? = null) {
        if (error != null) Log.e(tag, message, error) else Log.i(tag, message)
        record(tag, if (error != null) "$message (${error.javaClass.simpleName}: ${error.message})" else message)
    }
}
