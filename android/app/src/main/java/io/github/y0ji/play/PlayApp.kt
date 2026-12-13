package io.github.y0ji.play

import android.app.Application
import android.os.Build
import android.os.Environment
import android.util.Log
import io.github.y0ji.play.data.CoreRepository
import io.github.y0ji.play.data.SettingsStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PlayApp : Application() {
    private val breadcrumbs = ArrayDeque<String>()

    val repository: CoreRepository by lazy {
        CoreRepository(this)
    }

    val settingsStore: SettingsStore by lazy {
        SettingsStore(repository)
    }

    override fun onCreate() {
        super.onCreate()
        installCrashLogger()
    }

    /** Keeps the last steps in memory so a crash report shows where it died. */
    fun breadcrumb(message: String) {
        synchronized(breadcrumbs) {
            if (breadcrumbs.size >= 40) breadcrumbs.removeFirst()
            breadcrumbs.addLast("$message")
        }
    }

    /**
     * Writes the stack trace of an uncaught exception to Download/Play so the
     * user can send it. Local only: no network, no third-party service.
     */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { writeCrashLog(throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun writeCrashLog(throwable: Throwable) {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val report = buildString {
            appendLine("Play crash $stamp")
            appendLine(
                "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} " +
                    "(SDK ${Build.VERSION.SDK_INT})"
            )
            appendLine(Log.getStackTraceString(throwable))
            appendLine("--- langkah terakhir ---")
            synchronized(breadcrumbs) {
                breadcrumbs.forEach { appendLine(it) }
            }
        }
        val downloads =
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val target = File(File(downloads, "Play"), "crash-$stamp.txt")
        val written = runCatching {
            target.parentFile?.mkdirs()
            target.writeText(report)
            true
        }.getOrDefault(false)
        if (!written) {
            runCatching { File(filesDir, "crash-$stamp.txt").writeText(report) }
        }
    }
}
