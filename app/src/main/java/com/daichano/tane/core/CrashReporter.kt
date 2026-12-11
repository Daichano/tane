package com.daichano.tane.core

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import com.daichano.tane.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 次回起動時に報告するクラッシュ1件分。 */
data class CrashReport(
    val kind: String,       // "kotlin" / "native" / "anr"
    val title: String,
    val body: String,
    val timestamp: Long,
)

/**
 * クラッシュを記録し、次回起動時に取り出す。
 * - Kotlin側: UncaughtExceptionHandler でファイルに保存
 * - ネイティブ側・ANR: ApplicationExitInfo から前回の終了理由を取得
 */
object CrashReporter {
    private const val TAG = "CrashReporter"
    private const val PREFS = "crash_reporter"
    private const val KEY_LAST_EXIT_TS = "last_handled_exit_ts"

    private fun crashFile(context: Context) = File(context.filesDir, "crash/last_crash.txt")

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val file = crashFile(appContext)
                file.parentFile?.mkdirs()
                file.writeText(
                    buildString {
                        appendLine("time: ${formatTime(System.currentTimeMillis())}")
                        appendLine("thread: ${thread.name}")
                        appendLine()
                        appendLine("```")
                        appendLine(Log.getStackTraceString(throwable))
                        appendLine("```")
                        appendLine()
                        appendLine("### 直近のログ")
                        appendLine("```")
                        appendLine(AppLog.tail(200))
                        appendLine("```")
                    }
                )
            } catch (_: Throwable) {
                // 記録に失敗しても、元のハンドラには必ず渡す
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    /** 未報告のクラッシュを集める。 */
    fun pending(context: Context): List<CrashReport> {
        val reports = mutableListOf<CrashReport>()

        val file = crashFile(context)
        if (file.exists()) {
            val text = file.readText()
            val firstLine = text.lineSequence()
                .dropWhile { !it.startsWith("```") }.drop(1).firstOrNull()?.take(80) ?: "unknown"
            reports += CrashReport("kotlin", "[crash] $firstLine", text, file.lastModified())
        }

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastHandled = prefs.getLong(KEY_LAST_EXIT_TS, 0L)
        val am = context.getSystemService(ActivityManager::class.java)
        val exits = try {
            am.getHistoricalProcessExitReasons(context.packageName, 0, 5)
        } catch (t: Throwable) {
            AppLog.w(TAG, "exit reasons unavailable", t)
            emptyList()
        }
        for (info in exits) {
            if (info.timestamp <= lastHandled) continue
            when (info.reason) {
                ApplicationExitInfo.REASON_CRASH_NATIVE -> reports += CrashReport(
                    "native",
                    "[crash-native] ${info.description ?: "native crash"}".take(120),
                    exitBody(info, includeTrace = false),
                    info.timestamp,
                )
                ApplicationExitInfo.REASON_LOW_MEMORY -> reports += CrashReport(
                    "lowmem",
                    "[low-memory] メモリ不足で終了しました",
                    exitBody(info, includeTrace = false),
                    info.timestamp,
                )
                ApplicationExitInfo.REASON_ANR -> reports += CrashReport(
                    "anr",
                    "[anr] ${info.description ?: "ANR"}".take(120),
                    exitBody(info, includeTrace = true),
                    info.timestamp,
                )
            }
        }
        return reports
    }

    /** 報告済み・破棄したものを片付ける。 */
    fun markHandled(context: Context, reports: List<CrashReport>) {
        if (reports.any { it.kind == "kotlin" }) crashFile(context).delete()
        val maxTs = reports.filter { it.kind != "kotlin" }.maxOfOrNull { it.timestamp } ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (maxTs > prefs.getLong(KEY_LAST_EXIT_TS, 0L)) {
            prefs.edit().putLong(KEY_LAST_EXIT_TS, maxTs).apply()
        }
    }

    /** 初回起動時に、過去の終了理由を「報告済み」扱いにする(古いものを報告しないため)。 */
    fun baselineIfFirstRun(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_LAST_EXIT_TS)) {
            prefs.edit().putLong(KEY_LAST_EXIT_TS, System.currentTimeMillis()).apply()
        }
    }

    private fun exitBody(info: ApplicationExitInfo, includeTrace: Boolean): String = buildString {
        appendLine("time: ${formatTime(info.timestamp)}")
        appendLine("reason: ${info.reason} / status: ${info.status}")
        appendLine("description: ${info.description}")
        appendLine("pss: ${info.pss} KB / rss: ${info.rss} KB")
        if (includeTrace) {
            val trace = try {
                info.traceInputStream?.bufferedReader()?.use { it.readText() }
            } catch (_: Throwable) {
                null
            }
            if (trace != null) {
                appendLine()
                appendLine("```")
                appendLine(trace.take(20_000))
                appendLine("```")
            }
        }
    }

    fun deviceInfo(): String = buildString {
        appendLine("app: ${BuildConfig.VERSION_NAME} (${BuildConfig.GIT_SHA})")
        appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    }

    private fun formatTime(ts: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.JAPAN).format(Date(ts))
}
