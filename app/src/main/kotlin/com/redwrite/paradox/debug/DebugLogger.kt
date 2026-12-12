package com.redwrite.paradox.debug

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ফাইলে ও Logcat-এ একসাথে লগ লেখে।
 *
 * প্রোডাকশন মোড: ENABLED = false → কোনো লগ কোথাও যাবে না।
 * ডিবাগ মোড:     ENABLED = true  → ফাইল ও Logcat-এ লগ যাবে।
 */
object DebugLogger {

    private const val TAG = "ParadoxLogger"
    private const val LOG_FILE_NAME = "paradox_debug.log"
    private const val MAX_FILE_SIZE = 512 * 1024L  // ৫০০ KB

    // ⭐ মাস্টার সুইচ — false দিলে কোনো লগ কোথাও যাবে না
    private const val ENABLED = false

    @Volatile
    private var logFile: File? = null

    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val lock = Any()

    fun init(context: Context) {
        if (!ENABLED) return
        synchronized(lock) {
            if (logFile == null) {
                logFile = File(context.applicationContext.filesDir, LOG_FILE_NAME)
                Log.i(TAG, "DebugLogger চালু: ${logFile?.absolutePath}")
            }
        }
    }

    fun d(tag: String, message: String) = write("D", tag, message)
    fun i(tag: String, message: String) = write("I", tag, message)
    fun w(tag: String, message: String) = write("W", tag, message)
    fun e(tag: String, message: String) = write("E", tag, message)

    private fun write(level: String, tag: String, message: String) {
        if (!ENABLED) return

        when (level) {
            "D" -> Log.d(tag, message)
            "I" -> Log.i(tag, message)
            "W" -> Log.w(tag, message)
            "E" -> Log.e(tag, message)
        }

        val file = logFile ?: return
        synchronized(lock) {
            try {
                rotateIfNeeded(file)
                val line = "${timeFormat.format(Date())} [$level] $tag: $message\n"
                file.appendText(line)
            } catch (t: Throwable) {
                Log.e(TAG, "লগ লিখতে ব্যর্থ", t)
            }
        }
    }

    private fun rotateIfNeeded(file: File) {
        if (file.exists() && file.length() > MAX_FILE_SIZE) {
            val backup = File(file.parentFile, "$LOG_FILE_NAME.old")
            if (backup.exists()) backup.delete()
            file.renameTo(backup)
        }
    }

    /**
     * Thread-safe read। ENABLED = false হলে একটি স্ট্যাটিক মেসেজ রিটার্ন করে।
     */
    fun readAll(): String {
        if (!ENABLED) return "(Debugging বন্ধ আছে)"
        val file = logFile ?: return "(DebugLogger ইনিশিয়ালাইজ হয়নি)"
        return synchronized(lock) {
            try {
                if (file.exists()) file.readText() else "(এখনো কোনো লগ নেই)"
            } catch (t: Throwable) {
                "(লগ পড়তে ব্যর্থ: ${t.message})"
            }
        }
    }

    fun clear() {
        if (!ENABLED) return
        val file = logFile ?: return
        synchronized(lock) {
            try {
                if (file.exists()) file.writeText("")
                i("Logger", "লগ পরিষ্কার করা হয়েছে")
            } catch (t: Throwable) {
                Log.e(TAG, "লগ মুছতে ব্যর্থ", t)
            }
        }
    }
}