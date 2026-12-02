package com.rickroll.watchdog

import android.util.Log
import java.io.InputStream

/**
 * Minimal `su` bridge. Every privileged action in the watchdog goes through here.
 */
object Root {

    private const val TAG = "RickWareWatchdog"

    fun available(): Boolean = run("id")?.contains("uid=0") == true

    fun run(command: String): String? {
        return try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText()
            process.waitFor()
            output
        } catch (e: Exception) {
            Log.w(TAG, "root command failed: $command", e)
            null
        }
    }

    /** Streams [data] into [path] as root (avoids app-data SELinux read issues). */
    fun write(path: String, data: InputStream, mode: String = "644"): Boolean {
        return try {
            val process = ProcessBuilder("su", "-c", "cat > '$path'")
                .redirectErrorStream(true)
                .start()
            data.use { it.copyTo(process.outputStream) }
            process.outputStream.close()
            val code = process.waitFor()
            if (code == 0) {
                run("chmod $mode '$path'; restorecon '$path'")
                true
            } else {
                Log.w(TAG, "failed writing $path (exit $code)")
                false
            }
        } catch (e: Exception) {
            Log.w(TAG, "failed writing $path", e)
            false
        }
    }

    fun fileExists(path: String): Boolean = run("[ -f '$path' ] && echo yes")?.contains("yes") == true

    fun dirExists(path: String): Boolean = run("[ -d '$path' ] && echo yes")?.contains("yes") == true
}
