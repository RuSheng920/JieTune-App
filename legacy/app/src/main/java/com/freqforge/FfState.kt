package com.freqforge

import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
    var log by mutableStateOf("加载中…")
        private set
    var statusErr by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    private fun bg(cmd: String, cb: (Res) -> Unit) {
        scope.launch {
            val r = withContext(Dispatchers.IO) { Ff.sh(cmd) }
            cb(r)
        }
    }

    private fun exec(cmd: String, okMsg: String?, after: (() -> Unit)? = null) {
        busy = true
        bg(cmd) { r ->
            busy = false
            if (r.code == 0) {
                if (okMsg != null) toast(okMsg)
            } else {
                toast("失败: " + Ff.brief(r))
            }
            after?.invoke()
        }
    }

    fun refreshAll() {
        busy = true
        bg(Ff.q(Ff.BIN) + " modes") { r ->
            if (r.code == 0) modes = Ff.parseModes(r.out)
            busy = false
            loadStatus()
            loadCfg()
            loadPolicies()
            loadGames()
            loadLog()
        }
    }

    fun loadStatus() {
        bg(Ff.q(Ff.BIN) + " status") { r ->
            if (r.code != 0) {
                statusErr = Ff.brief(r)
                return@bg
            }
            statusErr = null
            val snap = Ff.parseStatus(r.out)
            st = snap.kv
            cpus = snap.cpus
            gpu = snap.gpu
        }
    }

    fun loadCfg() {
        bg("cat " + Ff.q(Ff.CONF) + " 2>/dev/null") { r ->
            cfgMap = if (r.code == 0) Ff.parseCfg(r.out) else emptyMap()
        }
    }

    fun loadPolicies() {
        bg(Ff.q(Ff.BIN) + " policies") { r ->
            policies = if (r.code == 0) Ff.parsePolicies(r.out) else emptyList()
        }
    }

    fun loadGames() {
        bg(Ff.q(Ff.BIN) + " games") { r ->
            games = if (r.code == 0) Ff.parseGames(r.out) else emptyList()
        }
    }

    fun loadLog() {
        bg(Ff.q(Ff.BIN) + " log 150") { r ->
            log = if (r.code != 0) {
                "读取失败: " + Ff.brief(r)
            } else {
                r.out.trim().ifEmpty { "暂无日志" }
            }
        }
    }

    val debugSupported get() = statusErr == null && (st["debug_enabled"] == "0" || st["debug_enabled"] == "1")
    var debugText by mutableStateOf("")
        private set
    var loadingDebug by mutableStateOf(false)
        private set

    fun setDebug(on: Boolean) {
        if (!debugSupported || busy) return
        exec(Ff.q(Ff.BIN) + if (on) " debug on" else " debug off", null) { loadStatus() }
    }

    fun loadDebug() {
        if (!debugSupported || loadingDebug) return
        loadingDebug = true
        bg(Ff.q(Ff.BIN) + " debug tail 50") { r ->
            debugText = if (r.code == 0) r.out.ifBlank { "暂无采集数据" }
                else "读取失败 · " + Ff.brief(r)
            loadingDebug = false
        }
    }

    fun setEnabled(on: Boolean) {
        exec(
            Ff.q(Ff.BIN) + if (on) " on" else " off",
            if (on) "限频已开启" else "限频已关闭，节点恢复",
        ) { loadStatus() }
    }

    fun selectMode(name: String) {
        exec(Ff.q(Ff.BIN) + " mode " + Ff.q(name), "已切换到 " + Ff.modeLabel(name)) { loadStatus() }
    }

    fun setCfg(key: String, value: String) {
        exec(Ff.q(Ff.BIN) + " set " + key + " " + Ff.q(value), "已保存 $key = $value") {
            loadCfg()
            loadStatus()
        }
    }

    fun addPolicy(pkg: String, mode: String) {
        exec(Ff.q(Ff.BIN) + " policy-set " + Ff.q(pkg) + " " + Ff.q(mode), "策略已保存") { loadPolicies() }
    }

    fun delPolicy(pkg: String) {
        exec(Ff.q(Ff.BIN) + " policy-del " + Ff.q(pkg), "已删除") { loadPolicies() }
    }

    fun addGame(pkg: String) {
        exec(Ff.q(Ff.BIN) + " game-add " + Ff.q(pkg), "已加入白名单") { loadGames() }
    }

    fun delGame(pkg: String) {
        exec(Ff.q(Ff.BIN) + " game-del " + Ff.q(pkg), "已移除 $pkg") { loadGames() }
    }

    fun cfgRaw(key: String): String {
        if (key in Ff.walls || key == "THERMAL_CUSTOM" || key == "AI_TRAIN_THERMAL")
            return st[key.lowercase()].orEmpty()
        return cfgMap[key]?.takeIf { it.isNotEmpty() } ?: Ff.defCfg(key)
    }

    fun loadApps(pm: PackageManager): List<AppEntry> {
        val list = ArrayList<AppEntry>()
        try {
            for (ai in pm.getInstalledApplications(0)) {
                val label = ai.loadLabel(pm)?.toString() ?: ai.packageName
                list.add(AppEntry(label, ai.packageName))
            }
        } catch (_: Exception) {
        }
        return list.sortedWith(compareBy({ it.label.lowercase() }, { it.pkg }))
    }
}
