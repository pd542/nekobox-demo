package io.nekohasekai.sagernet.utils

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.util.Log
import com.jakewharton.processphoenix.ProcessPhoenix
import io.nekohasekai.sagernet.BuildConfig
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.database.preference.PublicDatabase
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.ktx.app
import io.nekohasekai.sagernet.ui.BlankActivity
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.*
import java.util.regex.Pattern

object CrashHandler : Thread.UncaughtExceptionHandler {

    /** Internal dir: files/crashes/ — survives process death, readable via adb / SendLog */
    const val CRASH_DIR_NAME = "crashes"
    const val LATEST_CRASH_NAME = "latest.txt"
    private const val MAX_CRASH_FILES = 10
    private const val MAX_NEKO_TAIL_BYTES = 64 * 1024L
    private const val MAX_LOGCAT_LINES = 400

    @Suppress("UNNECESSARY_SAFE_CALL")
    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        // note: libc / go panic is in android log

        try {
            Log.e(thread.toString(), throwable.stackTraceToString())
        } catch (e: Exception) {
        }

        try {
            Logs.e(thread.toString())
            Logs.e(throwable.stackTraceToString())
        } catch (e: Exception) {
        }

        // Persist crash before rebirth — share sheet may be cancelled / skipped
        try {
            writeCrashLog(thread, throwable)
        } catch (e: Exception) {
            try {
                Log.e("CrashHandler", "writeCrashLog failed", e)
            } catch (_: Exception) {
            }
        }

        ProcessPhoenix.triggerRebirth(app, Intent(app, BlankActivity::class.java).apply {
            putExtra("sendLog", "NB4A Crash")
            putExtra("hasCrashLog", true)
        })
    }

    /**
     * Write a full crash dump under [filesDir]/crashes}/ and a copy under external files
     * when available. Returns the primary crash file, or null on total failure.
     */
    fun writeCrashLog(thread: Thread, throwable: Throwable): File? {
        val stamp = crashFileStamp()
        val body = buildString {
            append(buildReportHeader())
            append("=== Uncaught exception ===\n")
            append("Thread: ").append(thread.name)
            append(" (id=").append(thread.id).append(", state=").append(thread.state).append(")\n")
            append("Process: ").append(SagerNet.application.process).append("\n\n")
            append(formatThrowable(throwable))
            append("\n\n=== neko.log (tail) ===\n")
            append(readNekoLogTail(MAX_NEKO_TAIL_BYTES))
            append("\n\n=== logcat (tail) ===\n")
            append(readLogcatTail(MAX_LOGCAT_LINES))
        }

        var primary: File? = null
        val dirs = linkedSetOf<File>()
        dirs.add(File(SagerNet.application.filesDir, CRASH_DIR_NAME))
        try {
            dirs.add(File(SagerNet.application.externalAssets, CRASH_DIR_NAME))
        } catch (_: Exception) {
        }

        for (dir in dirs) {
            try {
                dir.mkdirs()
                val file = File(dir, "crash-$stamp.txt")
                file.writeText(body)
                File(dir, LATEST_CRASH_NAME).writeText(body)
                if (primary == null) primary = file
                pruneOldCrashes(dir)
            } catch (e: Exception) {
                try {
                    Log.e("CrashHandler", "failed writing crash to $dir", e)
                } catch (_: Exception) {
                }
            }
        }
        return primary
    }

    fun crashDir(): File {
        return File(SagerNet.application.filesDir, CRASH_DIR_NAME).also { it.mkdirs() }
    }

    fun latestCrashFile(): File? {
        val candidates = listOf(
            File(crashDir(), LATEST_CRASH_NAME),
            try {
                File(SagerNet.application.externalAssets, "$CRASH_DIR_NAME/$LATEST_CRASH_NAME")
            } catch (_: Exception) {
                null
            },
        )
        return candidates.filterNotNull().firstOrNull { it.isFile && it.length() > 0 }
    }

    fun listCrashFiles(): List<File> {
        val out = linkedMapOf<String, File>()
        val dirs = listOfNotNull(
            crashDir(),
            try {
                File(SagerNet.application.externalAssets, CRASH_DIR_NAME)
            } catch (_: Exception) {
                null
            },
        )
        for (dir in dirs) {
            dir.listFiles()
                ?.filter { it.isFile && it.name.startsWith("crash-") && it.name.endsWith(".txt") }
                ?.forEach { out.putIfAbsent(it.name, it) }
        }
        return out.values.sortedByDescending { it.lastModified() }
    }

    private fun pruneOldCrashes(dir: File) {
        val files = dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("crash-") && it.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        files.drop(MAX_CRASH_FILES).forEach { runCatching { it.delete() } }
    }

    private fun readNekoLogTail(max: Long): String {
        return try {
            val file = File(SagerNet.application.cacheDir, "neko.log")
            if (!file.isFile) return "(neko.log missing)"
            val len = file.length()
            FileInputStream(file).use { stream ->
                if (max in 1 until len) stream.skip(len - max)
                stream.readBytes().toString(Charsets.UTF_8)
            }
        } catch (e: Exception) {
            "(failed to read neko.log: ${e.message})"
        }
    }

    private fun readLogcatTail(maxLines: Int): String {
        return try {
            val process = Runtime.getRuntime().exec(
                arrayOf("logcat", "-d", "-t", maxLines.toString(), "-v", "threadtime")
            )
            process.inputStream.bufferedReader().use { it.readText() }
                .ifBlank { "(empty logcat)" }
        } catch (e: Exception) {
            "(failed to read logcat: ${e.message})"
        }
    }

    @SuppressLint("SimpleDateFormat")
    private fun crashFileStamp(): String {
        val df = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US)
        df.timeZone = TimeZone.getTimeZone("UTC")
        return df.format(Date())
    }

    fun formatThrowable(throwable: Throwable): String {
        var format = throwable.javaClass.name
        val message = throwable.message
        if (!message.isNullOrBlank()) {
            format += ": $message"
        }
        format += "\n"

        format += throwable.stackTrace.joinToString("\n") {
            "    at ${it.className}.${it.methodName}(${it.fileName}:${if (it.isNativeMethod) "native" else it.lineNumber})"
        }

        val cause = throwable.cause
        if (cause != null) {
            format += "\n\nCaused by: " + formatThrowable(cause)
        }

        return format
    }

    fun buildReportHeader(): String {
        var report = ""
        report += "NekoBox for Android ${SagerNet.appVersionNameForDisplay} (${BuildConfig.VERSION_CODE})\n"
        report += "Date: ${getCurrentMilliSecondUTCTimeStamp()}\n\n"
        report += "OS_VERSION: ${getSystemPropertyWithAndroidAPI("os.version")}\n"
        report += "SDK_INT: ${Build.VERSION.SDK_INT}\n"
        report += if ("REL" == Build.VERSION.CODENAME) {
            "RELEASE: ${Build.VERSION.RELEASE}"
        } else {
            "CODENAME: ${Build.VERSION.CODENAME}"
        } + "\n"
        report += "ID: ${Build.ID}\n"
        report += "DISPLAY: ${Build.DISPLAY}\n"
        report += "INCREMENTAL: ${Build.VERSION.INCREMENTAL}\n"

        val systemProperties = getSystemProperties()

        report += "SECURITY_PATCH: ${systemProperties.getProperty("ro.build.version.security_patch")}\n"
        report += "IS_DEBUGGABLE: ${systemProperties.getProperty("ro.debuggable")}\n"
        report += "IS_EMULATOR: ${systemProperties.getProperty("ro.boot.qemu")}\n"
        report += "IS_TREBLE_ENABLED: ${systemProperties.getProperty("ro.treble.enabled")}\n"

        report += "TYPE: ${Build.TYPE}\n"
        report += "TAGS: ${Build.TAGS}\n\n"

        report += "MANUFACTURER: ${Build.MANUFACTURER}\n"
        report += "BRAND: ${Build.BRAND}\n"
        report += "MODEL: ${Build.MODEL}\n"
        report += "PRODUCT: ${Build.PRODUCT}\n"
        report += "BOARD: ${Build.BOARD}\n"
        report += "HARDWARE: ${Build.HARDWARE}\n"
        report += "DEVICE: ${Build.DEVICE}\n"
        report += "SUPPORTED_ABIS: ${
            Build.SUPPORTED_ABIS.filter { it.isNotBlank() }.joinToString(", ")
        }\n\n"


        try {
            report += "Settings: \n"
            for (pair in PublicDatabase.kvPairDao.all()) {
                report += "\n"
                report += pair.key + ": " + pair.toString()
            }
        } catch (e: Exception) {
            report += "Export settings failed: " + formatThrowable(e)
        }

        report += "\n\n"

        return report
    }

    private fun getSystemProperties(): Properties {
        val systemProperties = Properties()

        // getprop commands returns values in the format `[key]: [value]`
        // Regex matches string starting with a literal `[`,
        // followed by one or more characters that do not match a closing square bracket as the key,
        // followed by a literal `]: [`,
        // followed by one or more characters as the value,
        // followed by string ending with literal `]`
        // multiline values will be ignored
        val propertiesPattern = Pattern.compile("^\\[([^]]+)]: \\[(.+)]$")
        try {
            val process = ProcessBuilder().command("/system/bin/getprop")
                .redirectErrorStream(true)
                .start()
            val inputStream = process.inputStream
            val bufferedReader = BufferedReader(InputStreamReader(inputStream))
            var line: String?
            var key: String
            var value: String
            while (bufferedReader.readLine().also { line = it } != null) {
                val matcher = propertiesPattern.matcher(line)
                if (matcher.matches()) {
                    key = matcher.group(1)
                    value = matcher.group(2)
                    if (key != null && value != null && !key.isEmpty() && !value.isEmpty()) systemProperties[key] =
                        value
                }
            }
            bufferedReader.close()
            process.destroy()
        } catch (e: IOException) {
            Logs.e(
                "Failed to get run \"/system/bin/getprop\" to get system properties.", e
            )
        }

        //for (String key : systemProperties.stringPropertyNames()) {
        //    Logger.logVerbose(key + ": " +  systemProperties.get(key));
        //}
        return systemProperties
    }

    private fun getSystemPropertyWithAndroidAPI(property: String): String? {
        return try {
            System.getProperty(property)
        } catch (e: Exception) {
            Logs.e("Failed to get system property \"" + property + "\":" + e.message)
            null
        }
    }

    @SuppressLint("SimpleDateFormat")
    private fun getCurrentMilliSecondUTCTimeStamp(): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS z")
        df.timeZone = TimeZone.getTimeZone("UTC")
        return df.format(Date())
    }

}