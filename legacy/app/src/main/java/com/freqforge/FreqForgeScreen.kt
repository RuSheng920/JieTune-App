package com.freqforge

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.basic.SmallTitle
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import io.github.suqi8.coui.kmp.basic.Surface
import io.github.suqi8.coui.kmp.basic.Switch
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.basic.ToolbarTextButton
import io.github.suqi8.coui.kmp.basic.cardListPositionOf
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private sealed interface UiDialog {
    data class CfgNumber(val key: String) : UiDialog
    data class CfgChoice(val key: String) : UiDialog
    data class ModeChoice(val pkg: String) : UiDialog
    data object PickPolicy : UiDialog
    data object PickGame : UiDialog
}

private val OK_GREEN = Color(0xFF2FD27A)

@Composable
fun FreqForgeApp() {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val state = remember(scope) {
        FfState(scope) { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var dialog by remember { mutableStateOf<UiDialog?>(null) }

    LaunchedEffect(state) { state.refreshAll() }
    LaunchedEffect(state, lifecycleOwner) {
        while (true) {
            delay(5000)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                state.loadStatus()
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = "JieTune · 洁律",
                subtitle = "按簇百分比自适应封顶 · 应用策略 · 游戏豁免",
                actions = {
                    ToolbarTextButton(
                        text = if (state.busy) "…" else "刷新",
                        onClick = { state.refreshAll() },
                        enabled = !state.busy,
                    )
                },
            )
        },
        containerColor = COUITheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { StatusSection(state) }
            item { ModesSection(state) }
            item { FreqSection(state) }
            item {
                PolicySection(
                    state = state,
                    onAdd = { dialog = UiDialog.PickPolicy },
                    onDel = { state.delPolicy(it) },
                )
            }
            item {
                GameSection(
                    state = state,
                    onAdd = { dialog = UiDialog.PickGame },
                    onDel = { state.delGame(it) },
                )
            }
            item {
                SettingsSection(state = state) { key ->
                    dialog = if (Ff.isNumericCfg(key)) UiDialog.CfgNumber(key) else UiDialog.CfgChoice(key)
                }
            }
            item { LogSection(state) }
        }
    }

    when (val d = dialog) {
        null -> Unit
        is UiDialog.CfgNumber -> NumberDialog(
            title = Ff.cfgLabel(d.key),
            initial = state.cfgRaw(d.key),
            range = Ff.walls[d.key]?.let { Ff.wallRange(d.key, state.st) },
            wall = Ff.walls[d.key],
            onConfirm = { v ->
                state.setCfg(d.key, v)
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        is UiDialog.CfgChoice -> ChoiceDialog(
            title = Ff.cfgLabel(d.key),
            options = Ff.cfgOptions(d.key, state.modes),
            selected = state.cfgRaw(d.key),
            onPick = { v ->
                state.setCfg(d.key, v)
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        is UiDialog.PickPolicy -> {
            val apps by produceState<List<AppEntry>?>(null) {
                value = withContext(Dispatchers.IO) { state.loadApps(context.packageManager) }
            }
            AppPickerDialog(
                title = "选择应用",
                apps = apps ?: emptyList(),
                loading = apps == null,
                onPick = { pkg -> dialog = UiDialog.ModeChoice(pkg) },
                onDismiss = { dialog = null },
            )
        }
        is UiDialog.PickGame -> {
            val apps by produceState<List<AppEntry>?>(null) {
                value = withContext(Dispatchers.IO) { state.loadApps(context.packageManager) }
            }
            AppPickerDialog(
                title = "选择游戏应用",
                apps = apps ?: emptyList(),
                loading = apps == null,
                onPick = { pkg ->
                    state.addGame(pkg)
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        is UiDialog.ModeChoice -> {
            val options = state.modes.map { it.name to Ff.modeLabel(it.name) }
                .ifEmpty { listOf("balance" to "均衡") }
            ChoiceDialog(
                title = "为 ${d.pkg} 选择模式",
                options = options,
                selected = state.policies.firstOrNull { it.pkg == d.pkg }?.mode ?: "",
                onPick = { mode ->
                    state.addPolicy(d.pkg, mode)
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    SmallTitle(text = text, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
}

@Composable
private fun StatusSection(state: FfState) {
    val c = COUITheme.colorScheme
    val ts = COUITheme.textStyles
    val err = state.statusErr
    val alive = err == null && state.st["alive"] == "1"
    val dotColor = when {
        err != null -> c.error
        alive -> OK_GREEN
        else -> c.labelTertiary
    }
    val eff = state.st["effective"]
    val screen = state.st["screen"]
    val battery = state.st["battery"]?.takeIf { it.isNotEmpty() }?.let { "$it%" } ?: "—"

    Column {
        SectionTitle("运行状态")
        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = when {
                            err != null -> "无法读取状态"
                            alive -> "守护运行中"
                            else -> "守护未运行"
                        },
                        style = ts.headlineS,
                        color = c.labelPrimary,
                    )
                    Text(
                        text = if (err != null) err else "原因: " + Ff.reasonLabel(state.st["reason"]),
                        style = ts.bodyS,
                        color = c.labelSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = state.st["enabled"] == "1",
                    onCheckedChange = { state.setEnabled(it) },
                    enabled = err == null,
                )
            }

            Spacer(Modifier.height(14.dp))

            val cells = listOf(
                "配置模式" to Ff.modeLabel(state.st["mode"]),
                "生效模式" to when (eff) {
                    "off" -> "已关闭"
                    "hold" -> "保持"
                    else -> Ff.modeLabel(eff)
                },
                "前台应用" to Ff.nonEmpty(state.st["fg"], "无"),
                "屏幕" to when (screen) {
                    "on" -> "亮屏"
                    "off" -> "息屏"
                    else -> "未知"
                },
                "调速器" to Ff.nonEmpty(state.st["governor"], "—"),
                "电量" to battery,
            )
            cells.chunked(2).forEachIndexed { i, row ->
                if (i > 0) Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (label, value) ->
                        InfoCell(label = label, value = value, modifier = Modifier.weight(1f))
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Ff.batteryTemperature(state.st)?.let {
                Spacer(Modifier.height(8.dp))
                InfoCell("电池温度", it, Modifier.fillMaxWidth())
            }
        }
        val s = state.st
        if (err == null && s["policy_ok"] == "1") {
            SectionTitle("FreqMind · 本机学习")
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                val status = when {
                    !alive || eff != "ai" -> "等待智能模式生效"
                    s["ai_train"] == "0" -> "已暂停训练"
                    s["ai_game_paused"] == "1" -> "游戏期间已暂停"
                    else -> s.learningReason() ?: "已启用在线学习"
                }
                Text(text = status, style = ts.headlineS, color = c.labelPrimary)
                val rows = listOf(
                    "累计权重更新" to "${s["adam_t"] ?: "—"} 次",
                    "近期经验" to "${s["replay"]} / ${s["replay_capacity"]}"
                ) + s.learningRows()
                rows.forEach { (label, value) ->
                    Spacer(Modifier.height(6.dp))
                    Text(text = "$label  $value", style = ts.bodyS, color = c.labelSecondary)
                }
            }
        }
    }
}

@Composable
private fun InfoCell(label: String, value: String, modifier: Modifier = Modifier) {
    val c = COUITheme.colorScheme
    val ts = COUITheme.textStyles
    Surface(modifier = modifier, shape = RoundedCornerShape(12.dp), color = c.container8) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(text = label, style = ts.caption, color = c.labelSecondary)
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = ts.bodyL,
                color = c.labelPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ModesSection(state: FfState) {
    val c = COUITheme.colorScheme
    val ts = COUITheme.textStyles
    Column {
        SectionTitle("全局模式 · 点击切换")
        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp)) {
            if (state.modes.isEmpty()) {
                Text(
                    text = "未读取到模式表",
                    style = ts.bodyS,
                    color = c.labelSecondary,
                    modifier = Modifier.padding(4.dp),
                )
            } else {
                val current = state.st["mode"]
                state.modes.chunked(2).forEachIndexed { i, row ->
                    if (i > 0) Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m ->
                            val on = m.name == current
                            Surface(
                                onClick = { state.selectMode(m.name) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = if (on) c.containerThemeHalftone else c.container8,
                                border = if (on) BorderStroke(1.dp, c.primary) else null,
                            ) {
                                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                    Text(
                                        text = Ff.modeLabel(m.name),
                                        style = ts.headlineS,
                                        color = if (on) c.primaryText else c.labelPrimary,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "${m.prime}/${m.big}/${m.mid}/${m.little} · GPU ${m.gpu}%",
                                        style = ts.caption,
                                        color = c.labelSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun FreqSection(state: FfState) {
    val c = COUITheme.colorScheme
    val ts = COUITheme.textStyles
    val managed = state.st["alive"] == "1" && state.st["enabled"] == "1" &&
        state.st["effective"] !in listOf("off", "boot", "hold", null)
    Column {
        SectionTitle("实时频率 · 当前 / 目标 / 封顶占比")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            if (state.cpus.isEmpty() && state.gpu == null) {
                Text(text = "未读取到 cpufreq 节点", style = ts.bodyS, color = c.labelSecondary)
            } else {
                FreqRow(name = "簇", cur = "当前 MHz", tgt = "目标 MHz", pctText = "占比", header = true)
                state.cpus.forEach { r ->
                    FreqRow(
                        name = "${r.pol} ${Ff.roleLabel(r.role)}",
                        cur = "${r.cur / 1000}",
                        tgt = if (managed && r.tgt > 0) "${r.tgt / 1000}" else "—",
                        pctText = if (managed) "${r.pct}%" else "—",
                        pct = if (managed) r.pct else -1,
                        limit = (r.cmax / 1000).takeIf { it > 0 },
                    )
                }
                state.gpu?.let { g ->
                    val active = managed && state.cfgRaw("GPU_CAP") == "1"
                    FreqRow(name = "GPU", cur = "${g.cur}",
                        tgt = if (active && g.tgt > 0) "${g.tgt}" else "—",
                        pctText = if (active) "${g.pct}%" else "—",
                        pct = if (active) g.pct else -1,
                        limit = state.st["gpu_max_mhz"]?.toLongOrNull()?.takeIf { it >= 0 })
                }
            }
        }
    }
}

@Composable
private fun FreqRow(
    name: String,
    cur: String,
    tgt: String,
    pctText: String,
    header: Boolean = false,
    pct: Int = -1,
    limit: Long? = null,
) {
    val c = COUITheme.colorScheme
    val ts = COUITheme.textStyles
    val style = if (header) ts.caption else ts.bodyM
    val color = if (header) c.labelSecondary else c.labelPrimary
    Column(Modifier.padding(vertical = if (header) 4.dp else 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = name,
                style = style,
                color = color,
                modifier = Modifier.weight(1.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = cur, style = style, color = color, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
            Text(text = tgt, style = style, color = color, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
            Text(
                text = pctText,
                style = style,
                color = if (header) c.labelSecondary else c.primaryText,
                modifier = Modifier.weight(0.8f),
                textAlign = TextAlign.End,
            )
        }
        if (limit != null) {
            Text(text = if (limit == 0L) "节点未设限" else "当前上限 $limit MHz",
                style = ts.caption, color = c.labelSecondary)
        }
        if (pct >= 0) {
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(c.divider),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(pct.coerceIn(0, 100) / 100f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(c.primary),
                )
            }
        }
    }
}

@Composable
private fun PolicySection(state: FfState, onAdd: () -> Unit, onDel: (String) -> Unit) {
    val c = COUITheme.colorScheme
    val ts = COUITheme.textStyles
    Column {
        SectionTitle("应用策略 · 优先级高于游戏与全局")
        Card(modifier = Modifier.fillMaxWidth()) {
            if (state.policies.isEmpty()) {
                Text(
                    text = "暂无应用策略，全部按全局模式运行",
                    style = ts.bodyS,
                    color = c.labelSecondary,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                state.policies.forEachIndexed { i, p ->
                    BasicComponent(
                        title = p.pkg,
                        summary = "模式: " + Ff.modeLabel(p.mode),
                        cardListPosition = cardListPositionOf(i, state.policies.size),
                        endActions = {
                            TextButton(text = "删除", onClick = { onDel(p.pkg) })
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
            Text(text = "＋ 添加应用策略", style = ts.buttonM)
        }
    }
}

@Composable
private fun GameSection(state: FfState, onAdd: () -> Unit, onDel: (String) -> Unit) {
    val c = COUITheme.colorScheme
    val ts = COUITheme.textStyles
    Column {
        SectionTitle("游戏白名单 · 前台时切到游戏模式")
        Card(modifier = Modifier.fillMaxWidth()) {
            if (state.games.isEmpty()) {
                Text(
                    text = "白名单为空",
                    style = ts.bodyS,
                    color = c.labelSecondary,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                state.games.forEachIndexed { i, g ->
                    BasicComponent(
                        title = g,
                        cardListPosition = cardListPositionOf(i, state.games.size),
                        endActions = {
                            TextButton(text = "移除", onClick = { onDel(g) })
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
            Text(text = "＋ 添加游戏", style = ts.buttonM)
        }
    }
}

@Composable
private fun SettingsSection(state: FfState, onEdit: (String) -> Unit) {
    val c = COUITheme.colorScheme
    val ts = COUITheme.textStyles
    Column {
        SectionTitle("运行设置 · 点击修改，立即生效")
        Card(modifier = Modifier.fillMaxWidth()) {
            Ff.CFG_KEYS.forEachIndexed { i, key ->
                BasicComponent(
                    title = Ff.cfgLabel(key),
                    cardListPosition = cardListPositionOf(i, Ff.CFG_KEYS.size),
                    onClick = { onEdit(key) },
                    endActions = {
                        Text(
                            text = Ff.cfgValueLabel(key, state.cfgMap),
                            style = ts.bodyM,
                            color = c.primaryText,
                        )
                    },
                )
            }
        }
        if (state.statusErr == null && Ff.supportsThermal(state.st)) {
            SectionTitle("温控墙 · 全局设置适用于所有受管模式")
            val keys = listOf("THERMAL_CUSTOM", "THERMAL_SOFT_C", "THERMAL_HARD_C",
                "THERMAL_BATTERY_C", "THERMAL_ASSIST_C", "AI_TRAIN_THERMAL", "AI_TRAIN_TEMP_C")
            Card(modifier = Modifier.fillMaxWidth()) {
                keys.forEachIndexed { index, key ->
                    val raw = state.cfgRaw(key)
                    val summary = when (key) {
                        "THERMAL_CUSTOM" -> Ff.thermalSummary(state.st)
                        "AI_TRAIN_THERMAL" -> "芯片达到阈值时暂停训练。关闭仍保留调频和电池保护"
                        else -> Ff.walls.getValue(key).hint
                    }
                    val value = if (key in Ff.walls) "$raw°C" else if (raw == "1") "开启" else "关闭"
                    BasicComponent(
                        title = Ff.cfgLabel(key),
                        summary = summary,
                        cardListPosition = cardListPositionOf(index, keys.size),
                        onClick = { if (!state.busy) onEdit(key) },
                        endActions = { Text(text = value, style = ts.bodyM, color = c.primaryText) },
                    )
                }
            }
        } else if (state.statusErr == null && state.st.isNotEmpty()) {
            SectionTitle("温控设置不可用，请更新洁律模块和 FreqMind 运行时")
        }
    }
}

@Composable
private fun LogSection(state: FfState) {
    val c = COUITheme.colorScheme
    val ts = COUITheme.textStyles
    Column {
        SectionTitle("日志")
        if (state.debugSupported) {
            var showDebug by remember { mutableStateOf(false) }
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(text = "调度数据采集", style = ts.bodyM, color = c.primaryText)
                        Text(text = "关闭后保留已采集的数据", style = ts.bodyS, color = c.labelSecondary)
                    }
                    Switch(checked = state.st["debug_enabled"] == "1", enabled = !state.busy,
                        onCheckedChange = state::setDebug)
                }
                TextButton(text = "查看采集数据", onClick = { showDebug = true; state.loadDebug() })
            }
            Spacer(Modifier.height(8.dp))
            if (showDebug) Dialog(onDismissRequest = { showDebug = false }) {
                Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp),
                    color = c.backgroundWithCard) {
                    Column(Modifier.padding(16.dp)) {
                        Text(text = "调度数据 · 最近 50 行", style = ts.headlineS, color = c.labelPrimary)
                        Row {
                            TextButton(text = "关闭", onClick = { showDebug = false })
                            TextButton(text = "刷新", onClick = state::loadDebug)
                        }
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                            item {
                                SelectionContainer {
                                    Text(text = if (state.loadingDebug) "正在读取…" else state.debugText,
                                        style = ts.bodyS, fontFamily = FontFamily.Monospace, color = c.labelSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "最近 150 行", style = ts.bodyM, color = c.labelSecondary, modifier = Modifier.weight(1f))
                TextButton(text = "刷新", onClick = { state.loadLog() })
            }
            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = c.container8,
            ) {
                SelectionContainer {
                    Text(
                        text = state.log,
                        style = ts.bodyS,
                        fontFamily = FontFamily.Monospace,
                        color = c.labelSecondary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = COUITheme.colorScheme
    val ts = COUITheme.textStyles
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = c.backgroundWithCard,
        ) {
            Column(Modifier.padding(vertical = 20.dp)) {
                Text(
                    text = title,
                    style = ts.headlineS,
                    color = c.labelPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
                Spacer(Modifier.height(8.dp))
                options.forEach { (value, label) ->
                    BasicComponent(
                        title = label,
                        onClick = { onPick(value) },
                        endActions = {
                            if (value == selected) {
                                Text(text = "✓", style = ts.bodyL, color = c.primaryText)
                            }
                        },
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(text = "取消", onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun NumberDialog(
    title: String,
    initial: String,
    range: IntRange?,
    wall: Ff.Wall?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = COUITheme.colorScheme
    val ts = COUITheme.textStyles
    var text by remember { mutableStateOf(initial) }
    val number = text.trim().toIntOrNull()
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = c.backgroundWithCard,
        ) {
            Column(Modifier.padding(24.dp)) {
                Text(text = title, style = ts.headlineS, color = c.labelPrimary)
                if (range != null && wall != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(text = wall.hint, style = ts.bodyS, color = c.labelSecondary)
                    val valid = number in range
                    Text(text = if (valid) "范围 ${range.first}–${range.last}°C，默认 ${wall.default}°C"
                        else "数值无效，请输入 ${range.first}–${range.last}°C 的整数",
                        style = ts.bodyS, color = if (valid) c.labelSecondary else c.primaryText)
                }
                Spacer(Modifier.height(16.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = c.container8,
                ) {
                    BasicTextField(
                        value = text,
                        onValueChange = { s -> text = if (range == null) s.filter { it.isDigit() } else s },
                        singleLine = true,
                        textStyle = ts.bodyL.copy(color = c.labelPrimary),
                        cursorBrush = SolidColor(c.primary),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
                Spacer(Modifier.height(20.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(text = "取消", onClick = onDismiss)
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        text = "保存",
                        onClick = {
                            if (range != null) {
                                if (number != null && number in range) onConfirm(number.toString())
                            } else if (text.isEmpty()) onDismiss() else onConfirm(text)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AppPickerDialog(
    title: String,
    apps: List<AppEntry>,
    loading: Boolean,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = COUITheme.colorScheme
    val ts = COUITheme.textStyles
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            apps
        } else {
            apps.filter { it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) }
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = c.backgroundWithCard,
        ) {
            Column(Modifier.padding(vertical = 20.dp)) {
                Text(
                    text = title,
                    style = ts.headlineS,
                    color = c.labelPrimary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = c.container8,
                ) {
                    Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        if (query.isEmpty()) {
                            Text(text = "搜索应用名或包名", style = ts.bodyM, color = c.labelTertiary)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = ts.bodyM.copy(color = c.labelPrimary),
                            cursorBrush = SolidColor(c.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (loading) {
                    Text(
                        text = "正在读取已安装应用…",
                        style = ts.bodyS,
                        color = c.labelSecondary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp),
                    ) {
                        items(filtered, key = { it.pkg }) { e ->
                            BasicComponent(
                                title = e.label,
                                summary = e.pkg,
                                onClick = { onPick(e.pkg) },
                            )
                        }
                    }
                }
            }
        }
    }
}
