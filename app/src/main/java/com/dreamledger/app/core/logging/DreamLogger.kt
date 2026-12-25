package com.dreamledger.app.core.logging

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean

enum class DreamLogLevel(val code: String, val label: String) {
    DEBUG("D", "调试"),
    INFO("I", "信息"),
    WARN("W", "警告"),
    ERROR("E", "错误")
}

@Immutable
data class DreamLogEntry(
    val id: Long,
    val timestamp: String,
    val level: DreamLogLevel,
    val tag: String,
    val message: String,
    val stackTrace: String? = null
) {
    fun formatLine(): String = buildString {
        append(timestamp).append(' ')
        append('[').append(level.code).append('/').append(tag).append("] ")
        append(message)
        if (!stackTrace.isNullOrBlank()) {
            append('\n').append(stackTrace.trimEnd())
        }
    }
}

/**
 * Lightweight, privacy-safe circular diagnostic logger and crash recorder.
 *
 * - Runs all disk writes asynchronously on a dedicated single-threaded IO dispatcher (0ms UI block).
 * - Automatically rotates between two 512 KB files so storage stays bounded (< 1 MB).
 * - Hooks `Thread.setDefaultUncaughtExceptionHandler` to flush uncaught crash traces synchronously
 *   before handing off to Android's default crash handler.
 * - Sanitizes auth headers / passwords automatically.
 */
object DreamLogger {

    private const val LOG_DIR_NAME = "logs"
    private const val ACTIVE_LOG_FILE = "dreamledger.log"
    private const val ARCHIVE_LOG_FILE = "dreamledger.log.1"
    private const val MAX_FILE_BYTES = 512L * 1024L
    private const val MAX_MEMORY_ENTRIES = 350

    private val formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
    private val initialized = AtomicBoolean(false)
    @Volatile
    private var verboseEnabled: Boolean = false
    @Volatile
    private var logDir: File? = null
    @Volatile
    private var deviceHeader: String = "DreamLedger Diagnostic Log"

    private var seq = 0L

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val _entries = MutableStateFlow<List<DreamLogEntry>>(emptyList())
    val entries: StateFlow<List<DreamLogEntry>> = _entries.asStateFlow()

    private val SENSITIVE_PATTERNS = listOf(
        Regex("""(?i)(authorization\s*[:=]\s*)(?:basic|bearer)?\s*[^\s,;]+""") to "$1***",
        Regex("""(?i)(password|passwd|pwd|token|secret)(\s*[:=]\s*)[^\s,&;]+""") to "$1$2***"
    )

    fun init(context: Context, versionName: String = "1.0.0") {
        if (!initialized.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val dir = File(appContext.filesDir, LOG_DIR_NAME).apply { mkdirs() }
        logDir = dir
        deviceHeader = buildString {
            append("=== DreamLedger v").append(versionName).append(" Diagnostic Log ===\n")
            append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" | Android ").append(Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
        }

        // Load tail of previous session logs asynchronously so crashes from the last run show immediately
        scope.launch {
            val restored = readRecentLinesFromDisk(dir)
            if (restored.isNotEmpty()) {
                _entries.update { current ->
                    (restored + current).takeLast(MAX_MEMORY_ENTRIES)
                }
            }
        }

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val entry = buildEntry(
                    level = DreamLogLevel.ERROR,
                    tag = "CRASH",
                    message = "Uncaught exception on thread '${thread.name}'",
                    throwable = throwable
                )
                appendSynchronously(dir, entry.formatLine())
            }
            previousHandler?.uncaughtException(thread, throwable)
        }

        recordInternal(
            level = DreamLogLevel.INFO,
            tag = "Lifecycle",
            message = "App initialized (API ${Build.VERSION.SDK_INT}, ${Build.MANUFACTURER} ${Build.MODEL})",
            throwable = null,
            forcePersist = true
        )
    }

    fun setVerboseEnabled(enabled: Boolean) {
        verboseEnabled = enabled
    }

    fun isVerboseEnabled(): Boolean = verboseEnabled

    fun d(tag: String, message: String) {
        if (!verboseEnabled) return
        recordInternal(DreamLogLevel.DEBUG, tag, message, null, forcePersist = false)
    }

    fun i(tag: String, message: String, alwaysRecord: Boolean = false) {
        if (!verboseEnabled && !alwaysRecord) return
        recordInternal(DreamLogLevel.INFO, tag, message, null, forcePersist = alwaysRecord)
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        recordInternal(DreamLogLevel.WARN, tag, message, throwable, forcePersist = true)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        recordInternal(DreamLogLevel.ERROR, tag, message, throwable, forcePersist = true)
    }

    suspend fun exportLogsText(): String = withContext(ioDispatcher) {
        val dir = logDir
        buildString {
            append(deviceHeader)
            append("Exported: ").append(formatNow()).append('\n')
            append("==================================================\n")
            if (dir != null) {
                val archive = File(dir, ARCHIVE_LOG_FILE)
                if (archive.exists()) {
                    append(archive.readText(Charsets.UTF_8))
                    if (!endsWith("\n")) append('\n')
                }
                val active = File(dir, ACTIVE_LOG_FILE)
                if (active.exists()) {
                    append(active.readText(Charsets.UTF_8))
                }
            } else {
                _entries.value.forEach { append(it.formatLine()).append('\n') }
            }
        }
    }

    suspend fun clearLogs() = withContext(ioDispatcher) {
        val dir = logDir
        if (dir != null) {
            runCatching { File(dir, ACTIVE_LOG_FILE).delete() }
            runCatching { File(dir, ARCHIVE_LOG_FILE).delete() }
        }
        _entries.value = emptyList()
    }

    internal fun sanitizeMessage(raw: String): String {
        var out = raw
        for ((regex, replacement) in SENSITIVE_PATTERNS) {
            out = regex.replace(out, replacement)
        }
        return out
    }

    private fun recordInternal(
        level: DreamLogLevel,
        tag: String,
        message: String,
        throwable: Throwable?,
        forcePersist: Boolean
    ) {
        val entry = buildEntry(level, tag, message, throwable)
        runCatching {
            when (level) {
                DreamLogLevel.DEBUG -> Log.d("Dream/$tag", entry.message)
                DreamLogLevel.INFO -> Log.i("Dream/$tag", entry.message)
                DreamLogLevel.WARN -> Log.w("Dream/$tag", entry.message, throwable)
                DreamLogLevel.ERROR -> Log.e("Dream/$tag", entry.message, throwable)
            }
        }
        _entries.update { list -> (list + entry).takeLast(MAX_MEMORY_ENTRIES) }

        val dir = logDir
        if (dir != null && (forcePersist || verboseEnabled)) {
            val line = entry.formatLine()
            scope.launch {
                appendSynchronously(dir, line)
            }
        }
    }

    private fun buildEntry(
        level: DreamLogLevel,
        tag: String,
        message: String,
        throwable: Throwable?
    ): DreamLogEntry {
        val stack = throwable?.let {
            val sw = StringWriter()
            it.printStackTrace(PrintWriter(sw))
            sanitizeMessage(sw.toString())
        }
        val id = synchronized(this) { ++seq }
        return DreamLogEntry(
            id = id,
            timestamp = formatNow(),
            level = level,
            tag = tag,
            message = sanitizeMessage(message),
            stackTrace = stack
        )
    }

    private fun formatNow(): String =
        Instant.now().atZone(ZoneId.systemDefault()).format(formatter)

    @Synchronized
    private fun appendSynchronously(dir: File, formattedBlock: String) {
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val active = File(dir, ACTIVE_LOG_FILE)
            if (active.exists() && active.length() >= MAX_FILE_BYTES) {
                val archive = File(dir, ARCHIVE_LOG_FILE)
                if (archive.exists()) archive.delete()
                active.renameTo(archive)
            }
            active.appendText(formattedBlock + "\n", Charsets.UTF_8)
        }
    }

    private fun readRecentLinesFromDisk(dir: File): List<DreamLogEntry> {
        val active = File(dir, ACTIVE_LOG_FILE)
        if (!active.exists()) return emptyList()
        val lines = runCatching { active.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
        val parsed = ArrayList<DreamLogEntry>()
        val headerRegex = Regex("""^(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3}) \[([DIWE])/([^\]]+)] (.*)$""")
        var current: DreamLogEntry? = null
        val stackBuf = StringBuilder()

        fun flush() {
            current?.let { entry ->
                parsed.add(
                    if (stackBuf.isNotEmpty()) entry.copy(stackTrace = stackBuf.toString().trimEnd())
                    else entry
                )
            }
            current = null
            stackBuf.clear()
        }

        for (line in lines.takeLast(800)) {
            val m = headerRegex.matchEntire(line)
            if (m != null) {
                flush()
                val level = DreamLogLevel.entries.firstOrNull { it.code == m.groupValues[2] }
                    ?: DreamLogLevel.INFO
                val id = synchronized(this) { ++seq }
                current = DreamLogEntry(
                    id = id,
                    timestamp = m.groupValues[1],
                    level = level,
                    tag = m.groupValues[3],
                    message = m.groupValues[4]
                )
            } else if (current != null) {
                stackBuf.append(line).append('\n')
            }
        }
        flush()
        return parsed.takeLast(160)
    }
}
