package com.animeflow.tv.core.model

import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * Thread-safe in-memory ring buffer + persistent crash log writer.
 * Accessible from every module and exportable over LAN QR code via LanCompanionServer.
 */
object AppLogBuffer {
    private const val MAX_ENTRIES = 400
    private val entries = ArrayDeque<String>(MAX_ENTRIES)
    private val lock = Any()
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val fullTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    @Volatile
    private var logDir: File? = null

    @Volatile
    private var appMeta: String = "AnimeFlowTV"

    fun installCrashHandler(filesDir: File, metaSummary: String = "AnimeFlowTV") {
        val dir = File(filesDir, "logs").apply { mkdirs() }
        logDir = dir
        appMeta = metaSummary
        log("App", "启动初始化: $metaSummary")

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val crashContent = buildString {
                    appendLine("=== AnimeFlowTV 崩溃报告 ===")
                    appendLine("时间: ${fullTimeFormat.format(Date())}")
                    appendLine("应用: $appMeta")
                    appendLine("线程: ${thread.name} (id=${thread.id})")
                    appendLine()
                    appendLine("--- 异常堆栈 ---")
                    appendLine(sw.toString())
                    appendLine("--- 崩溃前最近运行日志 ---")
                    snapshot().takeLast(80).forEach { appendLine(it) }
                }
                File(dir, "crash_latest.txt").writeText(crashContent, Charsets.UTF_8)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun log(tag: String, message: String, throwable: Throwable? = null) {
        val ts = synchronized(timeFormat) { timeFormat.format(Date()) }
        val line = buildString {
            append('[').append(ts).append("] [").append(tag).append("] ").append(message)
            if (throwable != null) {
                append(" | ").append(throwable::class.java.simpleName)
                throwable.message?.let { append(": ").append(it) }
            }
        }
        synchronized(lock) {
            if (entries.size >= MAX_ENTRIES) {
                entries.removeFirst()
            }
            entries.addLast(line)
        }
    }

    fun snapshot(): List<String> = synchronized(lock) { entries.toList() }

    fun readLatestCrash(): String? {
        val dir = logDir ?: return null
        val file = File(dir, "crash_latest.txt")
        return if (file.exists()) runCatching { file.readText(Charsets.UTF_8) }.getOrNull() else null
    }

    fun exportAllText(): String = buildString {
        appendLine("=== AnimeFlowTV 诊断日志 ===")
        appendLine("导出时间: ${fullTimeFormat.format(Date())}")
        appendLine("应用信息: $appMeta")
        appendLine()
        val crash = readLatestCrash()
        if (!crash.isNullOrBlank()) {
            appendLine(crash)
            appendLine()
        } else {
            appendLine("（暂无历史崩溃记录）")
            appendLine()
        }
        appendLine("=== 运行日志 (${entries.size} 条) ===")
        snapshot().forEach { appendLine(it) }
    }

    fun clear() {
        synchronized(lock) { entries.clear() }
        logDir?.let { dir ->
            runCatching { File(dir, "crash_latest.txt").delete() }
        }
        log("App", "日志已清空")
    }
}
