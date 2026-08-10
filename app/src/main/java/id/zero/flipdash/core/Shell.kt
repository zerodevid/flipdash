package id.zero.flipdash.core

import java.io.File
import java.util.concurrent.TimeUnit

object Shell {

    /** True once a `su` call has succeeded, so we stop paying for probes that always fail. */
    @Volatile var rootAvailable: Boolean? = null
        private set

    fun run(cmd: String, root: Boolean, timeoutSec: Long = 15): String {
        val argv = if (root) arrayOf("su", "-c", cmd) else arrayOf("sh", "-c", cmd)
        val p = ProcessBuilder(*argv).redirectErrorStream(true).start()
        val done = p.waitFor(timeoutSec, TimeUnit.SECONDS)
        if (!done) { p.destroyForcibly(); throw IllegalStateException("timeout after ${timeoutSec}s") }
        val out = p.inputStream.bufferedReader().use { it.readText() }
        if (root) rootAvailable = p.exitValue() == 0 || rootAvailable == true
        if (p.exitValue() != 0) throw IllegalStateException("exit ${p.exitValue()}: ${out.take(200).trim()}")
        return out
    }

    fun hasRoot(): Boolean {
        rootAvailable?.let { return it }
        val ok = runCatching { run("id -u", root = true, timeoutSec = 8).trim().endsWith("0") }.getOrDefault(false)
        rootAvailable = ok
        return ok
    }

    /**
     * Reads a sysfs/proc file directly, falling back to root when SELinux blocks the app.
     * Most of /proc is readable, most of /sys/class/thermal is not.
     */
    fun readFile(path: String): String? {
        runCatching { File(path).readText() }.getOrNull()?.let { return it }
        if (!hasRoot()) return null
        return runCatching { run("cat $path", root = true, timeoutSec = 5) }.getOrNull()
    }
}
