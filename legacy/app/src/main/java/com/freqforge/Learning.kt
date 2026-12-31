package com.freqforge

internal fun Map<String, String>.learningReason(): String? = when (get("train_reason")) {
    "telemetry" -> "暂停更新 · 负载或温度数据不完整"
    "context" -> "暂停更新 · 系统压力或电池保护"
    "thermal" -> if ((get("cooldown")?.toIntOrNull() ?: 0) > 0)
        "上次暂停 · 高温冷却中" else "上次暂停 · 达到训练温控墙"
    "app" -> "等待有效前台应用"
    "session" -> "等待同一应用的下一次采样"
    "rollback" -> "更新异常 · 已回退权重"
    "off" -> "上次决策未启用训练"
    else -> null
}

internal fun Map<String, String>.learningRows(): List<Pair<String, String>> {
    if (!containsKey("train_samples")) return emptyList()
    fun v(key: String) = get(key) ?: "—"
    val valid = get("train_samples")?.toLongOrNull() ?: 0L
    val invalid = get("invalid_samples")?.toLongOrNull() ?: 0L
    val seen = valid + invalid
    val rate = if (seen > 0) "${valid * 100 / seen}%" else "—"
    val scene = listOf("轻载", "CPU 密集", "GPU 密集", "双高负载").getOrNull(get("scene")?.toIntOrNull() ?: -1)
    return listOf(
        "入池 / 遥测异常" to "$valid / $invalid · $rate",
        "长期经验" to "${v("archive")} / ${v("archive_capacity")}",
        "应用 / 场景画像" to "${v("profile_apps")} / ${v("profile_scenes")}",
        "上次负载" to (scene ?: "—"),
        "上次学习率" to v("active_lr"),
        "上次探索率" to "${v("active_eps_pct")}% · 累计 ${v("explorations")} 次",
        "平均绝对 TD 误差" to v("td_mae"),
        "平滑奖励" to v("reward_ema"),
        "最大权重偏移" to v("weight_drift"),
        "与基础决策不同" to "${v("policy_diff")} / ${v("policy_checks")}",
        "异常回退" to "${v("rollbacks")} 次",
        "训练文件总量" to "${(get("training_bytes")?.toLongOrNull() ?: 0L) / 1024} KiB"
    )
}
