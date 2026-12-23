package cz.foxel.cleanos

import kotlinx.coroutines.delay

/** Sleduje displej při zavírání telefonu, aby bylo jasné, kdo ho ztlumí. */
class FoldCheck(private val shell: Shell) {

    data class Sample(val at: Long, val wakefulness: String, val policy: String, val brightness: String, val state: String, val top: String) {
        fun same(other: Sample?) = other != null && copy(at = 0) == other.copy(at = 0)
    }

    suspend fun record(seconds: Int, onTick: (Int) -> Unit): String {
        shell.run("logcat -c")
        val start = System.currentTimeMillis()
        val samples = mutableListOf<Sample>()
        while (System.currentTimeMillis() - start < seconds * 1000L) {
            val at = System.currentTimeMillis() - start
            onTick(seconds - (at / 1000).toInt())
            val sample = parse(at, shell.run(QUERY).output)
            if (!sample.same(samples.lastOrNull())) samples += sample
            delay(150)
        }
        val log = shell.run(LOG).output.lines().takeLast(260).joinToString("\n")
        val locks = shell.run("dumpsys power | sed -n '/Wake Locks:/,/^\$/p' | head -20").output
        return buildString {
            appendLine("CleanOS: průběh zavření")
            samples.forEach { appendLine("%5.1f s  %s | %s | jas %s | %s | %s".format(it.at / 1000f, it.wakefulness, it.policy, it.brightness, it.state, it.top)) }
            appendLine().appendLine("Zámky:").appendLine(locks).appendLine().appendLine("Systém:").appendLine(log)
        }
    }

    companion object {
        private const val QUERY =
            "dumpsys power | grep -m1 -o 'mWakefulness=[A-Za-z]*'; dumpsys power | grep -m1 -o 'policy=[A-Z]*'; " +
                "dumpsys display | grep -m1 -o 'mActualBacklight=[0-9.]*\\|mCurrentScreenBrightnessSetting=[0-9.]*\\|mBrightnessSetting=[0-9.]*'; " +
                "cmd device_state print-state 2>/dev/null; dumpsys activity activities | grep -m1 -o 'topResumedActivity=.*'"
        private const val LOG =
            "logcat -d -v time | grep -iE 'PowerManagerService|DisplayPowerController|FoldGrace|DeviceState|Folded|goToSleep|userActivity|dim|cover' | grep -viE 'dimen|audio|FastPrintWriter|CleanOS'"

        fun parse(at: Long, output: String): Sample {
            val lines = output.lines().map { it.trim() }
            fun value(key: String) = lines.firstOrNull { it.startsWith(key) }?.substringAfter('=').orEmpty()
            return Sample(
                at,
                value("mWakefulness").ifEmpty { "?" },
                value("policy").ifEmpty { "?" },
                value("mActualBacklight").ifEmpty { value("mCurrentScreenBrightnessSetting") }.ifEmpty { value("mBrightnessSetting") }.ifEmpty { "?" },
                lines.firstOrNull { it.toIntOrNull() != null }?.let { "poloha $it" } ?: "poloha ?",
                Regex("([\\w.]+/[\\w.$]+)").find(value("topResumedActivity"))?.value ?: "?",
            )
        }
    }
}
