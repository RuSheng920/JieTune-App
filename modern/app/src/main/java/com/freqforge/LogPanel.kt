package com.freqforge

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.itos.coui.dialog.CouiSingleChoiceItem
import com.itos.coui.dialog.SingleChoiceDialog
import com.itos.coui.layout.*
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind as Kind
import com.itos.coui.text.Text
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class LogEntry(val time: LocalDateTime?, val category: String, val text: String, val raw: String)

private val timestamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", java.util.Locale.ROOT)
private val displayTime = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", java.util.Locale.ROOT)
private val warning = Regex("失败|异常|未确认|无法|外部|ai_fallback")
private val field = Regex("""(\S+?)=(\S+)""")

internal fun parseLog(raw: String): List<LogEntry> {
    val now = LocalDateTime.now()
    return raw.lineSequence().filter { it.isNotBlank() }.map { line ->
        val stamp = line.substringAfter('[', "").substringBefore(']', "")
        val date = runCatching {
            if (stamp.length == 14) {
                val recent = LocalDateTime.parse(now.year.toString() + "-" + stamp, timestamp)
                if (recent > now.plusMinutes(5)) recent.minusYears(1) else recent
            } else LocalDateTime.parse(stamp, timestamp)
        }.getOrNull()
        val body = line.substringAfter("] ", line)
        val fields = field.findAll(body).associate { it.groupValues[1] to it.groupValues[2] }
        val category = when {
            warning.containsMatchIn(body) -> "异常"
            body.startsWith("FreqMind ") -> "模型"
            body.startsWith("状态 ") -> "调度"
            else -> "系统"
        }
        val text = when {
            body.startsWith("状态 ") -> {
                val screen = when (fields["screen"]) { "on" -> "亮屏"; "off" -> "息屏"; else -> "未知屏幕状态" }
                val reason = Ff.reasonLabel(fields["原因"])
                Ff.modeLabel(fields["模式"]) + "  ·  " + screen + "  ·  " + reason +
                    fields["fg"]?.takeUnless { it == "无" || reason.contains(it) }?.let { "\n" + it }.orEmpty()
            }
            body.startsWith("FreqMind ") -> {
                val training = when {
                    fields["paused"] == "1" -> "游戏暂停训练"
                    fields["train"] == "1" -> "允许训练"
                    else -> "仅推理"
                }
                "CPU " + fields["cpu"] + "%  ·  GPU " + fields["gpu"] + "%  ·  " + training
            }
            else -> body
        }
        LogEntry(date, category, text, line)
    }.toList().asReversed()
}

private val scopes = listOf("warnings" to "仅异常", "standard" to "标准事件", "detail" to "含模型变化")
private val ranges = listOf("最近 50 条", "最近 150 条", "最近 500 条", "近 15 分钟", "近 1 小时", "近 24 小时", "当前文件全部")
private val categories = listOf("全部", "调度", "模型", "异常", "系统")

@Composable
internal fun LogPanel(state: FfState, colors: CouiPageColors) {
    val open = remember { mutableStateOf(false) }
    val debugOpen = remember(state.debugSupported) { mutableStateOf(false) }
    var chooseScope by remember { mutableStateOf(false) }
    var chooseRange by remember { mutableStateOf(false) }
    var range by rememberSaveable { mutableStateOf(1) }
    var category by rememberSaveable { mutableStateOf(0) }
    val scope = state.st["log_scope"]
    val scopeTitle = scopes.find { it.first == scope }?.second ?: "需更新模块"
    Group(title = "运行日志", colors = colors) {
        Item(title = { Text(text = "记录范围", kind = Kind.ItemTitle) },
            summary = { Text(text = when (scope) {
                "warnings" -> "仅记录失败、回退及外部改写"
                "detail" -> "标准事件及 CPU、GPU 决策或训练状态变化"
                "standard" -> "记录启停、调度切换、节点恢复及异常"
                else -> "连接新版洁律模块后可选择"
            }, kind = Kind.ItemSummary, color = colors.summary) },
            trailing = { Text(text = scopeTitle, kind = Kind.ItemValue, color = colors.accent) },
            enabled = state.ready && scope != null, onClick = { chooseScope = true })
        Divider()
        Item(title = { Text(text = "查看日志", kind = Kind.ItemTitle) },
            trailing = { Text(text = ranges[range] + "  ›", kind = Kind.ItemSummary, color = colors.accent) },
            onClick = { open.value = true; state.loadLog() })
        if (state.debugSupported) {
            Divider()
            Item(title = { Text(text = "调度数据采集", kind = Kind.ItemTitle) },
                summary = { Text(text = "关闭后保留已采集的数据", kind = Kind.ItemSummary, color = colors.summary) },
                trailing = { Switch(checked = state.st["debug_enabled"] == "1", enabled = state.ready,
                    onCheckedChange = state::setDebug) })
            Divider()
            Item(title = { Text(text = "查看采集数据", kind = Kind.ItemTitle) },
                trailing = { Text(text = "最近 50 行  ›", kind = Kind.ItemSummary, color = colors.accent) },
                onClick = { debugOpen.value = true; state.loadDebug() })
        }
    }
    if (state.debugSupported) {
        BottomSheet(visible = debugOpen, scrollableContent = true,
            titleContent = { Text(text = "调度数据 · 最近 50 行", kind = Kind.SheetTitle) },
            leadingButton = CouiSheetButton(label = "关闭", onClick = { debugOpen.value = false }),
            trailingButton = CouiSheetButton(label = "刷新", enabled = !state.loadingDebug, onClick = state::loadDebug)) {
            SelectionContainer {
                Text(Modifier.fillMaxWidth().padding(16.dp),
                    text = if (state.loadingDebug) "正在读取…" else state.debugText,
                    kind = Kind.ItemSummary, color = colors.title)
            }
        }
    }
    SingleChoiceDialog(visible = chooseScope, title = "后续记录范围",
        items = scopes.map { CouiSingleChoiceItem(it.first, it.second) }, selectedValue = scope,
        onItemSelected = { chooseScope = false; state.setCfg("LOG_SCOPE", it) },
        onDismissRequest = { chooseScope = false })
    BottomSheet(visible = open, scrollableContent = false,
        titleContent = { Text(text = "运行日志", kind = Kind.SheetTitle) },
        leadingButton = CouiSheetButton(label = "关闭", onClick = { open.value = false }),
        trailingButton = CouiSheetButton(label = "刷新", enabled = !state.loadingLog, onClick = state::loadLog)) {
        val list = rememberLazyListState()
        val shown = remember(state.log, range, category, state.loadingLog) {
            val filtered = state.log.filter { category == 0 || it.category == categories[category] }
            when (range) {
                in 0..2 -> filtered.take(listOf(50, 150, 500)[range])
                in 3..5 -> {
                    val now = LocalDateTime.now()
                    val lower = now.minusMinutes(listOf(15L, 60L, 1440L)[range - 3])
                    filtered.filter { it.time != null && it.time in lower..now }
                }
                else -> filtered
            }
        }
        LaunchedEffect(range, category, state.loadingLog) { list.scrollToItem(0) }
        SegmentedControl(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            labels = categories, selectedIndex = category, onSelected = { category = it })
        Item(title = { Text(text = ranges[range] + "  ▾", kind = Kind.ItemTitle, color = colors.accent) },
            trailing = { Text(text = "共 " + shown.size + " 条 · 最新在前", kind = Kind.ItemSummary, color = colors.summary) },
            onClick = { chooseRange = true })
        val message = when {
            state.loadingLog -> "正在读取日志…"
            state.logError != null -> "读取失败 · " + state.logError
            shown.isEmpty() && category == 2 && scope != "detail" -> "暂无模型记录。选择「含模型变化」后开始记录。"
            shown.isEmpty() -> "此范围内没有记录"
            else -> null
        }
        if (message != null) {
            Text(Modifier.padding(24.dp), text = message, kind = Kind.ItemTitle, color = colors.summary)
        } else {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 510.dp), state = list) {
                items(shown) { entry -> LogRow(entry, colors) }
            }
        }
    }
    SingleChoiceDialog(visible = chooseRange, title = "查看范围",
        items = ranges.mapIndexed { index, text -> CouiSingleChoiceItem(index, text) }, selectedValue = range,
        onItemSelected = { range = it; chooseRange = false }, onDismissRequest = { chooseRange = false })
}

@Composable
private fun LogRow(entry: LogEntry, colors: CouiPageColors) {
    val dark = colors.card.luminance() < .5f
    val tone = when (entry.category) {
        "异常" -> if (dark) Color(0xFFFFAA8A) else Color(0xFFAB3811)
        "模型" -> if (dark) Color(0xFFB8ABFF) else Color(0xFF6443BC)
        "调度" -> colors.accent
        else -> colors.summary
    }
    var expanded by remember(entry) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(Modifier.background(tone.copy(alpha = .1f), RoundedCornerShape(8.dp)).padding(8.dp, 3.dp),
                text = entry.category, kind = Kind.ItemSummary, color = tone)
            Text(text = entry.time?.format(displayTime) ?: "时间未知", kind = Kind.ItemSummary, color = colors.summary)
        }
        SelectionContainer {
            Text(Modifier.fillMaxWidth().padding(vertical = 10.dp), text = entry.text, kind = Kind.ItemTitle, color = colors.title)
        }
        if (entry.raw.substringAfter("] ") != entry.text) {
            Text(Modifier.clickable { expanded = !expanded }.padding(bottom = 10.dp),
                text = if (expanded) "收起原文" else "查看原文", kind = Kind.ItemSummary, color = colors.accent)
            if (expanded) SelectionContainer {
                Text(Modifier.padding(bottom = 12.dp), text = entry.raw, kind = Kind.ItemSummary, color = colors.summary)
            }
        }
    }
    Divider()
}
