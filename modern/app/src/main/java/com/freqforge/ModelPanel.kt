package com.freqforge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.*
import com.itos.coui.text.CouiTextKind as Kind
import com.itos.coui.text.Text
import org.json.JSONObject

data class ModelInfo(val version: String, val integrity: String, val rows: List<Pair<String, String>>) {
    companion object {
        fun read(raw: String): ModelInfo? = runCatching {
            val actual = raw.lineSequence().firstOrNull { it.startsWith("ai_policy_sha=") }
                ?.substringAfter('=')?.trim().orEmpty()
            val card = JSONObject(raw.substring(raw.indexOf('{')))
            val expected = card.getJSONObject("policy_txt").getString("sha256")
            val arch = card.getJSONObject("architecture")
            val binary = card.optJSONObject("binary_model")
            val training = card.getJSONObject("training")
            val params = training.optJSONObject("parameters")
            val runtime = card.getJSONObject("runtime")
            val safety = card.getJSONObject("safety")
            fun levels(key: String) = arch.getJSONArray(key).join(" / ") + " %"
            val check = when {
                actual.isBlank() -> "无法校验"
                actual.equals(expected, ignoreCase = true) -> "SHA-256 一致"
                else -> "策略与模型卡不匹配"
            }
            val rows = buildList {
                add("基础策略" to check)
                val layers = arch.optJSONArray("hidden_layers")?.let { array ->
                    (0 until array.length()).joinToString(" → ") { array.getInt(it).toString() }
                }
                add("网络结构" to buildString {
                    if (!layers.isNullOrBlank()) append("${arch.getInt("feature_dim")} → $layers → 输出 · ")
                    append("${arch.getInt("params")} 参数")
                })
                binary?.let {
                    val bytes = it.optLong("bytes", 0L)
                    if (bytes > 0) add("模型文件" to "FP32 二进制 · %.1f MB".format(bytes / 1048576.0))
                }
                add("动作组合" to "${arch.getInt("n_actions")} 种")
                add("CPU 档位" to levels("cpu_levels"))
                add("GPU 档位" to levels("gpu_levels"))
                if (params?.optString("method") == "factored") {
                    add("分路预训练" to "CPU / GPU 各更新 ${params.getInt("updates_per_axis")} 次")
                }
                add("离线训练" to "${training.getInt("steps")} 步")
                add("基准学习率" to java.math.BigDecimal(runtime.getString("device_lr")).stripTrailingZeros().toPlainString())
                add("基准探索率" to "${runtime.getDouble("device_eps") * 100}%")
                add("更新间隔" to "每 ${runtime.getInt("device_learn_every")} 条训练样本")
                add("模型默认温控" to "${safety.getInt("temp_soft")}°C 限制 · ${safety.getInt("temp_hard")}°C 最低档")
            }
            ModelInfo(card.optString("model_version").ifBlank { card.getString("module_version") }, check, rows)
        }.getOrNull()
    }
}

@Composable
internal fun ModelPanel(state: FfState, colors: CouiPageColors, training: () -> Unit) {
    val s = state.st
    val model = state.model
    var expanded by rememberSaveable { mutableStateOf(false) }
    val loaded = s["policy_ok"] == "1"
    val last = loaded && (s["steps"]?.toLongOrNull() ?: 0L) > 0
    val cooldown = when {
        s["thermal_custom"] == "1" -> s["thermal_cooldown"]
        s["effective"] == "ai" -> s["cooldown"]
        else -> null
    }?.toIntOrNull() ?: 0
    Group(colors = colors) {
        Item(
            icon = { Icon(imageVector = CouiIcons.Filled.AI, contentDescription = null, tint = colors.accent) },
            title = { Text(text = "FreqMind  " + (model?.version ?: "版本未知"), kind = Kind.ItemTitle) },
            summary = { Text(text = state.training(), kind = Kind.ItemSummary, color = colors.summary) },
            trailing = { Text(text = "训练  ›", kind = Kind.ItemTitle, color = colors.accent) },
            onClick = training,
        )
        if (model == null || model.integrity != "SHA-256 一致") {
            Text(Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                text = model?.integrity ?: "未能读取模型卡", kind = Kind.ItemTitle, color = colors.title)
        }
        if (loaded) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
                .background(colors.accent.copy(alpha = .08f), RoundedCornerShape(16.dp)).padding(12.dp, 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("决策次数" to s["steps"], "权重更新" to s["adam_t"],
                    "近期经验" to "${s["replay"] ?: "—"}/${s["replay_capacity"] ?: "—"}").forEach { (label, value) ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(text = label, kind = Kind.ItemSummary, color = colors.summary)
                        Text(text = value ?: "—", kind = Kind.TopBar, color = colors.title)
                    }
                }
            }
            if (last) DataRow("上次决策", "CPU ${s["prev_cpu"]}%  ·  GPU ${s["prev_gpu"]}%", colors)
            if (cooldown > 0) DataRow("温控冷却", "剩余 $cooldown 步", colors)
        }
        if (model != null) {
            Divider()
            Item(title = { Text(text = if (expanded) "收起模型详情" else "查看模型详情", kind = Kind.ItemTitle) },
                trailing = { Text(text = if (expanded) "收起" else "D3QN  ›", kind = Kind.ItemSummary, color = colors.accent) },
                onClick = { expanded = !expanded })
            if (expanded) (s.learningRows() + model.rows).forEach { (label, value) -> DataRow(label, value, colors) }
        }
    }
}
