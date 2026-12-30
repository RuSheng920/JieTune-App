package com.freqforge

import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 界面状态：全部来自 freqforge 模块脚本，所有命令在 IO 线程执行、结果回主线程。 */
class FfState(private val scope: CoroutineScope, private val toast: (String) -> Unit) {

    var modes by mutableStateOf<List<Mode>>(emptyList())
        private set
    var st by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var cpus by mutableStateOf<List<CpuRow>>(emptyList())
        private set
    var gpu by mutableStateOf<GpuRow?>(null)
        private set
    var policies by mutableStateOf<List<Policy>>(emptyList())
        private set
    var games by mutableStateOf<List<String>>(emptyList())
        private set
    var cfgMap by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var model by mutableStateOf<ModelInfo?>(null)
        private set
    var log by mutableStateOf<List<LogEntry>>(emptyList())
        private set
    var logError by mutableStateOf<String?>(null)
        private set
    var statusErr by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    var history by mutableStateOf<List<Pair<Float?, Float?>>>(emptyList())
        private set
    var updatedAt by mutableStateOf("")
        private set
    val ready get() = !busy && statusErr == null && st.isNotEmpty()
    private val bin = Ff.q(Ff.BIN)
    private val separator = "\n===FF_SECTION===\n"
    private val snapshot = listOf("$bin status", "$bin modes", "cat " + Ff.q(Ff.CONF),
        "$bin policies", "$bin games", "($bin ai info 2>/dev/null || true)").joinToString(" && printf " + Ff.q(separator) + " && ")
    private val lock = kotlinx.coroutines.sync.Mutex()

    private suspend fun runIo(command: String) = withContext(Dispatchers.IO) { Ff.sh(command) }

    private fun disconnected(reason: String) {
        statusErr = reason
        model = null
        st = emptyMap()
        cpus = emptyList()
        gpu = null
        updatedAt = ""
        history = emptyList()
    }

    private suspend fun readSnapshot(full: Boolean): Boolean {
        val result = runIo(if (full) snapshot else "$bin status")
        if (result.code != 0) {
            disconnected(Ff.brief(result))
            return false
        }
        val parts = result.out.split(separator)
        val snap = Ff.parseStatus(parts.first())
        if ((full && parts.size != 6) || "alive" !in snap.kv || "enabled" !in snap.kv) {
            disconnected("模块返回的数据不完整，请重新连接")
            return false
        }
        if (full) {
            modes = Ff.parseModes(parts[1])
            cfgMap = Ff.parseCfg(parts[2])
            policies = Ff.parsePolicies(parts[3])
            games = Ff.parseGames(parts[4]).distinct()
            model = ModelInfo.read(parts[5])
        }
        statusErr = null
        st = snap.kv
        cpus = snap.cpus.sortedByDescending { it.hw }
        gpu = snap.gpu
        updatedAt = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date())
        val cpuRatio = cpus.filter { it.cur > 0 && it.hw > 0 }.maxOfOrNull { it.cur.toFloat() / it.hw }
        val gpuRatio = gpu?.takeIf { it.cur > 0 && it.hw > 0 }?.let { it.cur.toFloat() / it.hw }
        history = (history + (cpuRatio to gpuRatio)).takeLast(30)
        return true
    }

    // 用户操作与读取串行执行。周期刷新遇到未完成的请求直接跳过。
    private fun update(command: String? = null, message: String? = null, applied: () -> Boolean = { true }) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                lock.withLock {
                    val result = command?.let { runIo(it) }
                    val synced = readSnapshot(full = true)
                    when {
                        result == null -> Unit
                        result.code != 0 -> toast("操作失败 · " + Ff.brief(result))
                        !synced -> toast("暂时无法确认结果，请重新连接")
                        !applied() -> toast("设置未生效，请重试")
                        message != null -> toast(message)
                    }
                }
            } finally {
                busy = false
            }
        }
    }

    fun refreshAll() = update()

    fun loadStatus() {
        if (busy || lock.isLocked) return
        scope.launch { lock.withLock { readSnapshot(full = false) } }
    }

    fun loadLog() {
        if (loadingLog) return
        loadingLog = true
        scope.launch {
            try {
                val path = Ff.q(Ff.CONF.substringBeforeLast('/') + "/freqforge.log")
                val result = lock.withLock { runIo("if [ -f $path ]; then cat $path; fi") }
                logError = if (result.code != 0) Ff.brief(result) else null
                log = withContext(Dispatchers.Default) { parseLog(result.out) }
            } finally { loadingLog = false }
        }
    }
    var loadingLog by mutableStateOf(false)
        private set

    val debugSupported get() = st["debug_enabled"] == "0" || st["debug_enabled"] == "1"
    var debugText by mutableStateOf("")
        private set
    var loadingDebug by mutableStateOf(false)
        private set

    fun setDebug(on: Boolean) {
        if (!debugSupported) return
        update("$bin debug " + if (on) "on" else "off") { st["debug_enabled"] == flag(on) }
    }

    fun loadDebug() {
        if (!debugSupported || loadingDebug) return
        loadingDebug = true
        scope.launch {
            try {
                val result = lock.withLock { runIo("$bin debug tail 50") }
                debugText = if (result.code == 0) result.out.ifBlank { "暂无采集数据" }
                    else "读取失败 · " + Ff.brief(result)
            } finally { loadingDebug = false }
        }
    }

    private fun flag(on: Boolean) = if (on) "1" else "0"

    fun setEnabled(on: Boolean) = update(
        "$bin " + if (on) "on" else "off", if (on) "调度已开启" else "调度已关闭",
    ) { st["enabled"] == flag(on) && st["alive"] == flag(on) }

    fun setAi(on: Boolean) = update("$bin ai " + if (on) "on" else "off") {
        st["ai_enabled"] == flag(on)
    }

    fun selectMode(name: String) = update("$bin mode " + Ff.q(name), "全局模式 · " + Ff.modeLabel(name)) {
        st["mode"] == name
    }

    fun setCfg(key: String, value: String) = update("$bin set " + Ff.q(key) + " " + Ff.q(value), "设置已保存") {
        cfgMap[key] == value
    }

    fun addPolicy(pkg: String, mode: String) = update(
        "$bin policy-set " + Ff.q(pkg) + " " + Ff.q(mode), "策略已保存",
    ) { policies.any { it.pkg == pkg && it.mode == mode } }

    fun delPolicy(pkg: String) = update("$bin policy-del " + Ff.q(pkg), "策略已删除") {
        policies.none { it.pkg == pkg }
    }

    fun addGame(pkg: String) = update("$bin game-add " + Ff.q(pkg), "已加入白名单") { pkg in games }
    fun delGame(pkg: String) = update("$bin game-del " + Ff.q(pkg), "已移出白名单") { pkg !in games }

    fun cfgRaw(key: String) = cfgMap[key]?.ifEmpty { Ff.defCfg(key) } ?: Ff.defCfg(key)

    fun loadApps(pm: PackageManager): List<AppEntry> =
        pm.getInstalledApplications(0).map { ai ->
            val label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(ai.packageName)
            AppEntry(label.ifBlank { ai.packageName }, ai.packageName)
        }.distinctBy { it.pkg }.sortedWith(compareBy({ it.label.lowercase() }, { it.pkg }))
}
