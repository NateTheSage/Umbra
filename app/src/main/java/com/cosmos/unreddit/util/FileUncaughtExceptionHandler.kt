package com.cosmos.unreddit.util

import android.content.Context
import com.cosmos.unreddit.BuildConfig
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves a redacted crash log in the app's private storage (the last [MAX_LOGS] are kept),
 * then lets Android's normal crash handling run. Logs can be copied from
 * Settings > Sources & diagnostics.
 */
class FileUncaughtExceptionHandler(
    private val context: Context,
    private val previous: Thread.UncaughtExceptionHandler?
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        try {
            CrashLogs.write(context, throwable)
        } catch (ignored: Throwable) {
            // Never let logging hide the original crash.
        }
        previous?.uncaughtException(thread, throwable)
    }

    companion object {
        const val MAX_LOGS = 5
    }
}

object CrashLogs {

    private const val FOLDER = "crash"

    private fun folder(context: Context) = File(context.filesDir, FOLDER)

    fun write(context: Context, throwable: Throwable) {
        val dir = folder(context).apply { mkdirs() }
        val stack = StringWriter().also { throwable.printStackTrace(PrintWriter(it)) }.toString()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        File(dir, "crash-$stamp.log").writeText(
            "Stealth ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                "Android ${android.os.Build.VERSION.SDK_INT}\n\n" +
                SourceDiagnostics.redact(stack)
        )
        dir.listFiles()
            ?.sortedByDescending { it.name }
            ?.drop(FileUncaughtExceptionHandler.MAX_LOGS)
            ?.forEach { it.delete() }
    }

    fun latest(context: Context): File? =
        folder(context).listFiles()?.maxByOrNull { it.name }

    fun clear(context: Context) {
        folder(context).listFiles()?.forEach { it.delete() }
    }

    /** Logs older versions left on external storage, readable by other apps on Android 7–9. */
    fun removeLegacyLogs(context: Context) {
        File(context.getExternalFilesDir(null), "uncaught").deleteRecursively()
    }
}
