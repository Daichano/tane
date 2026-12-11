package com.daichano.tane.core

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * アプリ内ログ。PCの logcat の代わりに、直近のログを端末上で見て共有できるようにする。
 * android.util.Log にも同時に出す。
 */
object AppLog {
    private const val CAPACITY = 2000
    private val buffer = ArrayDeque<String>(CAPACITY)
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    private val _revision = MutableStateFlow(0)
    /** ログが追加されるたびに増える。UIの再描画用。 */
    val revision: StateFlow<Int> = _revision

    fun i(tag: String, msg: String) = add("I", tag, msg, null)
    fun w(tag: String, msg: String, t: Throwable? = null) = add("W", tag, msg, t)
    fun e(tag: String, msg: String, t: Throwable? = null) = add("E", tag, msg, t)

    private fun add(level: String, tag: String, msg: String, t: Throwable?) {
        when (level) {
            "E" -> Log.e(tag, msg, t)
            "W" -> Log.w(tag, msg, t)
            else -> Log.i(tag, msg)
        }
        val time = synchronized(timeFormat) { timeFormat.format(Date()) }
        val line = buildString {
            append(time).append(' ').append(level).append('/').append(tag).append(": ").append(msg)
            if (t != null) append('\n').append(Log.getStackTraceString(t))
        }
        synchronized(buffer) {
            if (buffer.size >= CAPACITY) buffer.removeFirst()
            buffer.addLast(line)
        }
        _revision.value = _revision.value + 1
    }

    fun snapshot(): List<String> = synchronized(buffer) { buffer.toList() }

    fun tail(lines: Int): String = snapshot().takeLast(lines).joinToString("\n")

    fun asText(): String = snapshot().joinToString("\n")
}
