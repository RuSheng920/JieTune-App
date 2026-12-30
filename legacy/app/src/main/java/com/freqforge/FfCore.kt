package com.freqforge

import java.io.ByteArrayOutputStream
import java.io.InputStream

data class Res(val code: Int, val out: String, val err: String)

data class Mode(val name: String, val prime: Int, val big: Int, val mid: Int, val little: Int, val gpu: Int)

data class CpuRow(
    val pol: String,
    val role: String,
    val hw: Long,
    val tgt: Long,
    val cur: Long,
    val pct: Int,
    val cmax: Long,
)

data class GpuRow(val hw: Long, val tgt: Long, val cur: Long, val pct: Int)

data class Policy(val pkg: String, val mode: String)

data class AppEntry(val label: String, val pkg: String)

data class StatusSnapshot(val kv: Map<String, String>, val cpus: List<CpuRow>, val gpu: GpuRow?)

/** 与 /data/adb/modules/freqforge/bin/freqforge 的全部交互与解析。 */
object Ff {
    const val BIN = "/data/adb/modules/freqforge/bin/freqforge"
    const val CONF = "/data/adb/modules/freqforge/config.conf"

    val MODE_LABEL: Map<String, String> = mapOf(
        "max" to "不限",
        "turbo" to "极速",
        "performance" to "性能",
        "balance" to "均衡",
        "powersave" to "省电",
        "eco" to "极致省电",
        "ai" to "智能",
    )

    val CFG_KEYS = listOf(
        "INTERVAL", "BOOT_GRACE", "GAME_GRACE", "SCREEN_OFF_MODE",
        "GAME_MODE", "GPU_CAP", "WALT_CAP", "FIGHT_EXTERNAL",
        "AI_TRAIN", "AI_PAUSE_ON_GAME",
    )
    val CFG_LABELS = listOf(
        "轮询间隔（秒）", "开机宽限（秒）", "游戏退出宽限（秒）", "息屏策略",
        "游戏模式", "GPU 封顶", "WALT 封顶", "外部改写时压回",
        "在线训练", "游戏时自动暂停训练",
    )

    private fun readAll(input: InputStream): String {
        val buf = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val n = input.read(chunk)
            if (n <= 0) break
            buf.write(chunk, 0, n)
        }
        return String(buf.toByteArray(), Charsets.UTF_8)
    }

    /** 通过 su 执行命令，阻塞直到结束（调用方必须在 IO 线程）。 */
    fun sh(cmd: String): Res = try {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
        val out = readAll(p.inputStream)
        val err = readAll(p.errorStream)
        val code = p.waitFor()
        Res(code, out, err)
    } catch (e: Exception) {
        Res(-1, "", e.message ?: e.toString())
    }

    /** 单引号包裹，供 shell 使用。 */
    fun q(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    fun brief(r: Res): String {
        var s = if (r.err.trim().isNotEmpty()) r.err else r.out
        s = s.trim()
        if (s.isEmpty()) return "退出码 ${r.code}"
        val i = s.indexOf('\n')
        if (i > 0) s = s.substring(0, i)
        return if (s.isEmpty()) "退出码 ${r.code}" else s
    }

    fun parseInt(s: String, d: Int): Int = try {
        s.trim().toInt()
    } catch (_: Exception) {
        d
    }

    fun parseLong(s: String, d: Long): Long = try {
        s.trim().toLong()
    } catch (_: Exception) {
        d
    }

    fun nonEmpty(s: String?, d: String): String = if (s.isNullOrEmpty()) d else s

    fun modeLabel(n: String?): String {
        if (n.isNullOrEmpty()) return "—"
        return MODE_LABEL[n] ?: n
    }

    fun roleLabel(r: String?): String = when (r) {
        "prime" -> "超大核"
        "big" -> "大核"
        "mid" -> "中核"
        "little" -> "小核"
        null -> ""
        else -> r
    }

    fun reasonLabel(r: String?): String = when {
        r.isNullOrEmpty() -> "—"
        r == "global" -> "全局模式"
        r == "idle" -> "空闲"
        r == "boot_grace" -> "开机宽限"
        r == "screen_off" -> "息屏策略"
        r == "screen_off_hold" -> "息屏保持"
        r == "game_grace" -> "游戏退出宽限"
        r.startsWith("app:") -> "应用策略 " + r.substring(4)
        r.startsWith("game:") -> "游戏 " + r.substring(5)
        else -> r
    }

    fun defCfg(key: String): String = when (key) {
        "INTERVAL" -> "3"
        "BOOT_GRACE" -> "45"
        "GAME_GRACE" -> "10"
        "SCREEN_OFF_MODE" -> "eco"
        "GAME_MODE" -> "turbo"
        "AI_TRAIN" -> "1"
        "AI_PAUSE_ON_GAME" -> "0"
        "GPU_CAP" -> "1"
        "WALT_CAP" -> "0"
        "FIGHT_EXTERNAL" -> "1"
        else -> ""
    }

    fun cfgIndex(key: String): Int = CFG_KEYS.indexOf(key).coerceAtLeast(0)

    fun cfgLabel(key: String): String = CFG_LABELS[cfgIndex(key)]

    fun parseModes(out: String): List<Mode> {
        val list = ArrayList<Mode>()
        for (line in out.split('\n')) {
            if (line.trim().isEmpty()) continue
            val p = line.split('|')
            if (p.size < 6) continue
            list.add(
                Mode(
                    name = p[0],
                    prime = parseInt(p[1], 100),
                    big = parseInt(p[2], 100),
                    mid = parseInt(p[3], 100),
                    little = parseInt(p[4], 100),
                    gpu = parseInt(p[5], 100),
                ),
            )
        }
        return list
    }

    fun parseStatus(out: String): StatusSnapshot {
        val kv = HashMap<String, String>()
        val cpus = ArrayList<CpuRow>()
        var gpu: GpuRow? = null
        for (line in out.split('\n')) {
            if (line.startsWith("cpu|")) {
                val p = line.split('|')
                if (p.size >= 8) {
                    cpus.add(
                        CpuRow(
                            pol = p[1],
                            role = p[2],
                            hw = parseLong(p[3], 0),
                            tgt = parseLong(p[4], 0),
                            cur = parseLong(p[5], 0),
                            pct = parseInt(p[6], 100),
                            cmax = parseLong(p[7], 0),
                        ),
                    )
                }
            } else if (line.startsWith("gpu|")) {
                val p = line.split('|')
                if (p.size >= 5) {
                    gpu = GpuRow(
                        hw = parseLong(p[1], 0),
                        tgt = parseLong(p[2], 0),
                        cur = parseLong(p[3], 0),
                        pct = parseInt(p[4], 100),
                    )
                }
            } else {
                val i = line.indexOf('=')
                if (i > 0) kv[line.substring(0, i)] = line.substring(i + 1)
            }
        }
        return StatusSnapshot(kv, cpus, gpu)
    }

    fun parseCfg(out: String): Map<String, String> {
        val map = HashMap<String, String>()
        for (line in out.split('\n')) {
            val l = line.trim()
            if (l.isEmpty() || l.startsWith("#")) continue
            val i = l.indexOf('=')
            if (i < 0) continue
            val k = l.substring(0, i).trim()
            var v = l.substring(i + 1)
            val h = v.indexOf('#')
            if (h >= 0) v = v.substring(0, h)
            v = v.trim()
            if (v.length >= 2 && (v.startsWith("\"") || v.startsWith("'"))) v = v.substring(1, v.length - 1)
            map[k] = v
        }
        return map
    }

    fun parsePolicies(out: String): List<Policy> {
        val list = ArrayList<Policy>()
        for (line in out.split('\n')) {
            val p = line.split('|')
            if (p.size >= 2 && p[0].isNotEmpty()) list.add(Policy(p[0], p[1]))
        }
        return list
    }

    fun parseGames(out: String): List<String> =
        out.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    fun cfgValueLabel(key: String, cfg: Map<String, String>): String {
        var v = cfg[key]
        if (v.isNullOrEmpty()) v = defCfg(key)
        return when (key) {
            "GPU_CAP", "WALT_CAP", "FIGHT_EXTERNAL", "AI_TRAIN", "AI_PAUSE_ON_GAME" -> if (v == "1") "开启" else "关闭"
            "SCREEN_OFF_MODE", "GAME_MODE" -> when (v) {
                "hold" -> "保持现状"
                "none" -> "不干预"
                else -> modeLabel(v)
            }
            else -> v
        }
    }

    /** 某个配置项的可选值（值, 展示名）。 */
    fun cfgOptions(key: String, modes: List<Mode>): List<Pair<String, String>> = when (key) {
        "GPU_CAP", "WALT_CAP", "FIGHT_EXTERNAL", "AI_TRAIN", "AI_PAUSE_ON_GAME" -> listOf("1" to "开启", "0" to "关闭")
        "SCREEN_OFF_MODE", "GAME_MODE" -> {
            val list = ArrayList<Pair<String, String>>()
            modes.forEach { list.add(it.name to modeLabel(it.name)) }
            if (key == "SCREEN_OFF_MODE") {
                list.add("hold" to "保持现状")
                list.add("none" to "不干预")
            }
            if (list.isEmpty()) list.add("balance" to "均衡")
            list
        }
        else -> emptyList()
    }

    fun isNumericCfg(key: String): Boolean =
        key == "INTERVAL" || key == "BOOT_GRACE" || key == "GAME_GRACE"
}
