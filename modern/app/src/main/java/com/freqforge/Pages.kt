package com.freqforge

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.*
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind as Kind
import com.itos.coui.text.Text

private const val GITHUB = "https://github.com/RuSheng920"

@Composable
private fun Mark(icon: ImageVector, tint: Color, size: Int = 38) {
    Box(Modifier.size(size.dp).background(tint.copy(alpha = .12f), CircleShape), Alignment.Center) {
        Icon(Modifier.size((size * .56f).dp), imageVector = icon, contentDescription = null, tint = tint)
    }
}

@Composable
internal fun DataRow(label: String, value: String, colors: CouiPageColors) {
    Row(Modifier.fillMaxWidth().padding(18.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(Modifier.weight(.36f), text = label, kind = Kind.ItemSummary, color = colors.summary)
        Text(Modifier.weight(.64f), text = value, kind = Kind.ItemTitle, color = colors.title,
            textAlign = TextAlign.End)
    }
}

@Composable
private fun Shortcut(modifier: Modifier, icon: ImageVector, title: String, value: String,
                     colors: CouiPageColors, action: () -> Unit) {
    Column(modifier.clip(CouiPageDefaults.shape).background(colors.card).clickable(onClick = action)
        .padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Mark(icon, colors.accent, 34)
            Icon(Modifier.size(16.dp), imageVector = CouiIcons.Filled.Next, contentDescription = null, tint = colors.summary)
        }
        Text(text = title, kind = Kind.ItemTitle, color = colors.title)
        Text(text = value, kind = Kind.ItemSummary, color = colors.summary)
    }
}

@Composable
private fun Detail(label: String, value: String, action: (() -> Unit)? = null) {
    Item(title = { Text(text = label, kind = Kind.ItemTitle) },
        summary = { Text(text = value, kind = Kind.ItemSummary) }, onClick = action)
}

internal fun FfState.training(): String = when {
    statusErr != null || st["ai_train"] == null -> "无法读取训练状态"
    st["ai_train"] == "0" -> "已暂停 · 已保留权重"
    st["policy_ok"] != "1" -> "模型未就绪"
    st["ai_enabled"] != "1" -> "等待开启智能调频"
    st["alive"] != "1" || st["enabled"] != "1" -> "等待开启调度"
    st["ai_pause_on_game"] == "1" && st["ai_game_paused"] == "1" -> "游戏期间已自动暂停训练"
    st["effective"] != "ai" -> "等待智能模式生效"
    st.learningReason() != null -> st.learningReason().orEmpty()
    (st["replay"]?.toIntOrNull() ?: 0) < (st["batch"]?.toIntOrNull() ?: 8) ->
        "采集样本中 · 满 ${st["batch"]} 条后更新权重"
    st["learn_every"] != null -> "正在训练 · 每新增 ${st["learn_every"]} 条样本更新一次"
    else -> "正在训练"
}

@Composable
internal fun Overview(state: FfState, colors: CouiPageColors, dark: Boolean, edit: (Int) -> Unit) {
    val s = state.st
    val active = s["alive"] == "1" && s["enabled"] == "1"
    val failed = state.statusErr != null
    val fallback = active && s["reason"] == "ai_fallback"
    val shade = when {
        failed || fallback -> if (dark) Color(0xFFFFBD92) else Color(0xFF97430B)
        active -> if (dark) Color(0xFF79DED1) else Color(0xFF006B60)
        else -> colors.summary
    }
    val title = when {
        failed -> "无法连接模块"
        s.isEmpty() -> "正在连接"
        s["enabled"] != "1" -> "调度已关闭"
        !active -> "调度未启动"
        fallback -> "已切换至备用模式"
        else -> "调度运行中"
    }
    val detail = when {
        failed -> "检查 Root 授权后，点此重试"
        s.isEmpty() -> "正在读取设备信息"
        !active -> "点此管理调度服务"
        else -> Ff.modeLabel(s["effective"]) + "  ·  " + Ff.reasonLabel(s["reason"])
    }
    val surface = androidx.compose.ui.graphics.lerp(colors.card, shade, if (dark) .17f else .12f)
    Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp).clip(CouiPageDefaults.shape)
        .background(Brush.linearGradient(listOf(surface, androidx.compose.ui.graphics.lerp(surface, shade, .09f)))).clickable(enabled = failed || s.isNotEmpty()) {
            if (failed) state.refreshAll() else edit(0)
        }.padding(20.dp, 22.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Mark(if (active && !fallback) CouiIcons.Filled.ShieldCheck else CouiIcons.Filled.Info, shade, 50)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(text = title, kind = Kind.TopBar, color = shade)
            Text(text = detail, kind = Kind.ItemSummary, color = colors.title)
        }
        Icon(Modifier.size(18.dp), imageVector = CouiIcons.Filled.Next, contentDescription = null, tint = shade)
    }
    Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Shortcut(Modifier.weight(1f).fillMaxHeight(), CouiIcons.Filled.GridSliders, "全局模式",
            Ff.modeLabel(s["mode"]), colors) { edit(0) }
        Shortcut(Modifier.weight(1f).fillMaxHeight(), CouiIcons.Filled.Gamepad, "应用管理",
            if (s.isEmpty()) "—" else "${state.policies.size} 条策略 · ${state.games.size} 款游戏", colors) { edit(1) }
    }
    if (failed) {
        Group(colors = colors) { Detail("连接详情", state.statusErr.orEmpty().take(180)) }
    }
    if (s.isNotEmpty()) {
        ModelPanel(state, colors) { edit(0) }
        Group(colors = colors) {
            Item(title = { Text(text = "场景设置", kind = Kind.ItemTitle) },
                summary = { Text(text = "息屏 · " + Ff.cfgValueLabel("SCREEN_OFF_MODE", state.cfgMap) +
                    "     游戏 · " + Ff.cfgValueLabel("GAME_MODE", state.cfgMap), kind = Kind.ItemSummary, color = colors.summary) },
                icon = { Icon(imageVector = CouiIcons.Filled.Setting, contentDescription = null, tint = colors.accent) },
                trailing = { Icon(Modifier.size(16.dp), imageVector = CouiIcons.Filled.Next, contentDescription = null, tint = colors.summary) },
                onClick = { edit(2) })
        }
    }
}

@Composable
internal fun Snapshot(state: FfState, colors: CouiPageColors) {
    val s = state.st
    Group(title = "设备信息", colors = colors, headerActions = {
        Text(Modifier.clickable { state.refreshAll() }.padding(8.dp), text = "刷新", kind = Kind.ItemTitle, color = colors.accent)
    }) {
        Column(Modifier.padding(vertical = 6.dp)) {
            DataRow("设备", Build.MODEL, colors)
            DataRow("系统", "Android ${Build.VERSION.RELEASE}  ·  API ${Build.VERSION.SDK_INT}", colors)
            DataRow("内核", System.getProperty("os.version") ?: "—", colors)
            Divider()
            DataRow("调速器", Ff.nonEmpty(s["governor"], "—"), colors)
            Ff.batteryTemperature(s)?.let { DataRow("电池温度", it, colors) }
            DataRow("前台应用", Ff.nonEmpty(s["fg"], "—"), colors)
            DataRow("电量 / 屏幕", (s["battery"]?.takeIf { it.isNotBlank() }?.plus("%") ?: "—") +
                "  ·  " + when (s["screen"]) { "on","1" -> "亮屏"; "off","0" -> "息屏"; else -> "—" }, colors)
        }
    }
}

@Composable
private fun Meter(value: Float, colors: CouiPageColors) {
    val fraction by animateFloatAsState(if (value.isFinite()) value.coerceIn(0f, 1f) else 0f, label = "meter")
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)).background(colors.divider)) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(colors.accent))
    }
}

@Composable
private fun Trend(state: FfState, colors: CouiPageColors) {
    val points = state.history
    val graphics = if (colors.card.luminance() > .5f) Color(0xFF7351C5) else Color(0xFFC4AAFF)
    val cpu = if (colors.card.luminance() > .5f) Color(0xFF007C72) else Color(0xFF77E0CA)
    if (points.none { it.first != null || it.second != null }) return
    Column(Modifier.fillMaxWidth().padding(16.dp, 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (points.any { it.first != null }) Text(text = "● CPU", kind = Kind.ItemSummary, color = cpu)
            if (points.any { it.second != null }) Text(text = "● GPU", kind = Kind.ItemSummary, color = graphics)
            Text(Modifier.weight(1f), text = state.updatedAt, kind = Kind.ItemSummary,
                textAlign = TextAlign.End, color = colors.summary)
        }
        Canvas(Modifier.fillMaxWidth().height(88.dp).semantics {
            contentDescription = "最近 ${points.size} 次频率采样，占硬件上限的百分比"
        }) {
            val pad = 4.dp.toPx()
            val h = size.height - pad * 2
            for (i in 0..4) {
                val y = pad + h * i / 4
                drawLine(colors.divider, Offset(pad, y), Offset(size.width - pad, y), 1.dp.toPx())
            }
            fun series(color: Color, sample: (Pair<Float?, Float?>) -> Float?) {
                var previous: Offset? = null
                points.forEachIndexed { index, point ->
                    val next = sample(point)?.let {
                        Offset(size.width - pad - (points.lastIndex-index) * (size.width-2*pad) / 29,
                            pad + h * (1-it.coerceIn(0f, 1f)))
                    }
                    if (next != null) {
                        previous?.let { drawLine(color, it, next, 2.3.dp.toPx(), StrokeCap.Round) }
                        if (previous == null || index == points.lastIndex) drawCircle(color, 3.dp.toPx(), next)
                    }
                    previous = next
                }
            }
            series(cpu) { it.first }
            series(graphics) { it.second }
        }
        Text(text = "最近 ${points.size} 次采样 · CPU 取各簇中最高频率占比",
            kind = Kind.ItemSummary, color = colors.summary)
    }
}

@Composable
internal fun FreqGroup(state: FfState, colors: CouiPageColors) {
    if (state.st.isEmpty()) return
    Group(title = "实时频率", colors = colors) {
        Trend(state, colors)
        @Composable fun frequency(name: String, cur: Long, target: Long?, limit: Long?, max: Long) {
            Column(Modifier.padding(16.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(Modifier.weight(1f), text = name, kind = Kind.ItemTitle)
                    Text(text = if (cur > 0) "$cur MHz" else "未上报", kind = Kind.ItemTitle, color = colors.accent)
                }
                Meter(cur.toFloat() / max.coerceAtLeast(1), colors)
                val cap = when {
                    target == null -> "未接管"
                    target <= 0 -> "无可用目标频点"
                    else -> "目标 $target MHz"
                }
                val readback = when (limit) {
                    null -> ""
                    0L -> " · 节点未设限"
                    else -> " · 当前上限 $limit MHz"
                }
                Text(text = "$cap$readback · 硬件上限 $max MHz", kind = Kind.ItemSummary, color = colors.summary)
            }
        }
        val managed = state.st["alive"] == "1" && state.st["enabled"] == "1" &&
            state.st["effective"] !in listOf("off", "boot", "hold", null)
        state.cpus.forEach { row ->
            val name = Ff.roleLabel(row.role)
            val suffix = if (state.cpus.count { it.role == row.role } > 1) " · ${row.pol}" else ""
            frequency(name + suffix, row.cur / 1000, (row.tgt / 1000).takeIf { managed },
                (row.cmax / 1000).takeIf { it > 0 }, row.hw / 1000)
        }
        state.gpu?.takeIf { it.hw > 0 }?.let { row ->
            frequency("GPU", row.cur, row.tgt.takeIf { managed && state.cfgRaw("GPU_CAP") == "1" },
                state.st["gpu_max_mhz"]?.toLongOrNull()?.takeIf { it >= 0 }, row.hw)
        }
        if (state.cpus.isEmpty() && (state.gpu?.hw ?: 0) == 0L) Detail("暂无频率数据", "等待设备上报频率")
    }
}

@Composable
internal fun Schedule(state: FfState, colors: CouiPageColors, editWall: (String) -> Unit) {
    val s = state.st
    val ready = state.statusErr == null && s.isNotEmpty() && !state.busy
    @Composable fun toggle(label: String, hint: String, key: String, change: (Boolean) -> Unit) {
        Item(title = { Text(text = label, kind = Kind.ItemTitle) },
            summary = { Text(text = hint, kind = Kind.ItemSummary, color = colors.summary) },
            trailing = { Switch(checked = s[key] == "1", enabled = ready && key in s, onCheckedChange = change) })
    }
    val supported = Ff.supportsThermal(s)
    @Composable fun wallItem(key: String) {
        val wall = Ff.walls.getValue(key)
        val value = s[key.lowercase()]
        Item(title = { Text(text = wall.title, kind = Kind.ItemTitle) },
            summary = { Text(text = wall.hint, kind = Kind.ItemSummary, color = colors.summary) },
            trailing = { Text(text = "$value°C  ›", kind = Kind.ItemValue, color = colors.accent) },
            enabled = ready, onClick = { editWall(key) })
    }
    Group(title = "运行控制", colors = colors) {
        if (s["enabled"] == "1" && s["alive"] == "0") {
            Detail("重新启动调度", "守护进程未运行，点击启动") { state.setEnabled(true) }
        } else {
            toggle("启用调度", "关闭后恢复原有频率限制", "enabled", state::setEnabled)
        }
        Divider()
        toggle("智能调频", "允许 FreqMind 在智能模式下决策", "ai_enabled", state::setAi)
        if (state.statusErr != null) Detail("重试连接", "请确认已经授权 Root", state::refreshAll)
    }
    if (supported) {
        Group(title = "全局温控", colors = colors,
            footer = "开启后适用于所有受管模式，包括游戏和暂停训练时。芯片温度取 CPU、SoC 和 GPU 中的最高值。关闭后保留设置和 AI 原有保护。") {
            toggle("自定义温控墙", Ff.thermalSummary(s), "thermal_custom") {
                state.setCfg("THERMAL_CUSTOM", if (it) "1" else "0")
            }
            Ff.walls.keys.filter { it.startsWith("THERMAL_") }.forEach { key ->
                Divider()
                wallItem(key)
            }
        }
    } else if (ready) {
        Group(title = "全局温控", colors = colors) {
            Detail("温控设置不可用", "请更新洁律模块和 FreqMind 运行时")
        }
    }
    Group(title = "FreqMind · AI 模型训练", colors = colors,
        footer = "选择智能模式后，模型会根据实际负载在本机学习。暂停训练仍可使用已学到的策略。") {
        toggle("在线训练", state.training(), "ai_train") { state.setCfg("AI_TRAIN", if (it) "1" else "0") }
        Divider()
        toggle("游戏时自动暂停训练",
            if (ready && "ai_pause_on_game" !in s) "请更新洁律模块"
            else "白名单游戏在前台时暂停，退出宽限期结束后恢复原设置。",
            "ai_pause_on_game") { state.setCfg("AI_PAUSE_ON_GAME", if (it) "1" else "0") }
        if (supported) {
            Divider()
            toggle("训练温控", "CPU 或 GPU 达到温控墙时暂停训练。关闭后仍保留调频和电池保护。",
                "ai_train_thermal") { state.setCfg("AI_TRAIN_THERMAL", if (it) "1" else "0") }
            Divider()
            wallItem("AI_TRAIN_TEMP_C")
        }
        if (s["policy_ok"] == "1") {
            Divider()
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(Modifier.weight(1f), text = "决策  ${s["steps"] ?: "—"} 次", kind = Kind.ItemTitle)
                    Text(Modifier.weight(1f), textAlign = TextAlign.End, text = "权重更新  ${s["adam_t"] ?: "—"} 次", kind = Kind.ItemTitle, color = colors.accent)
                }
                Meter((s["replay"]?.toFloatOrNull() ?: 0f) / (s["replay_capacity"]?.toFloatOrNull() ?: 64f), colors)
                Text(text = "近期经验  ${s["replay"]} / ${s["replay_capacity"]}  ·  每批 ${s["batch"]} 条",
                    kind = Kind.ItemSummary, color = colors.summary)
                s.learningRows().forEach { (label, value) ->
                    Text(text = "$label  $value", kind = Kind.ItemSummary, color = colors.summary)
                }
                if (s["steps"] != "0") Text(text = "上次决策  CPU ${s["prev_cpu"]}%   GPU ${s["prev_gpu"]}%",
                    kind = Kind.ItemSummary, color = colors.summary)
            }
        } else if (ready) Detail("未读取到训练数据", "请确认洁律模块已启用")
    }
}

@Composable
internal fun About(state: FfState, colors: CouiPageColors) {
    val handler = LocalUriHandler.current
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(top = 30.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painter = painterResource(R.mipmap.ic_launcher), contentDescription = null,
            modifier = Modifier.size(88.dp).clip(CouiPageDefaults.shape))
        Text(text = "JieTune · 洁律", kind = Kind.HomeTitle, color = colors.title)
        Text(text = "自适应 CPU 与 GPU 调频", kind = Kind.ItemTitle, color = colors.summary)
    }
    Group(colors = colors) {
        DataRow("管理端", "v" + context.packageManager.getPackageInfo(context.packageName, 0).versionName, colors)
        Divider()
        DataRow("调度模块", state.st["version"]?.let { "v$it" } ?: "未连接", colors)
    }
    Group(title = "开发者", colors = colors) {
        Item(icon = { Mark(CouiIcons.Filled.UserCircle, colors.accent) }, iconSize = 38.dp,
            title = { Text(text = "凡世如笙", kind = Kind.ItemTitle) },
            summary = { Text(text = "GitHub  ·  @RuSheng920", kind = Kind.ItemSummary, color = colors.summary) },
            trailing = { Text(text = "↗", kind = Kind.TopBar, color = colors.accent) },
            onClick = {
                runCatching { handler.openUri(GITHUB) }.onFailure {
                    Toast.makeText(context, "没有可打开此链接的应用", Toast.LENGTH_SHORT).show()
                }
            })
    }
    Group(title = "关于技术", colors = colors) {
        Detail("FreqMind · Dueling Double DQN", "以 18 项设备特征为输入，在 30 种 CPU 与 GPU 组合中选择频率上限。")
        Divider()
        Detail("COUI-Kit", "17.0.2  ·  Jetpack Compose")
    }
}

internal fun settingHint(key: String) = when (key) {
    "AI_SHAPE_MODE" -> "按所选模式的相对比例分配各簇上限"
    "AI_COLD_FALLBACK" -> "智能调频关闭或推理失败时使用"
    "INTERVAL" -> "每 1–60 秒评估一次设备负载"
    "BOOT_GRACE" -> "开机后延迟接管的时间"
    "GAME_GRACE" -> "退出游戏后继续保持游戏模式"
    "GAME_MODE" -> "白名单游戏进入前台时使用"
    "SCREEN_OFF_MODE" -> "屏幕关闭后使用"
    "GPU_CAP" -> "允许调度器限制 GPU 频率"
    "WALT_CAP" -> "同步限制支持 WALT 的大核频率"
    "FIGHT_EXTERNAL" -> "仅压回高于目标的上限，保留系统设置的更低上限"
    else -> "设为 0 可取消额外限制"
}
