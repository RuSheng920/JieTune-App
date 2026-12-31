package com.freqforge

import android.os.Build
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.produceState
import androidx.core.graphics.drawable.toBitmap
import android.widget.Toast
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.pager.PagerState
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.navigation.NavigationBar
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.saveable.rememberSaveable
import com.itos.coui.segmentbutton.SegmentedControl
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.CouiSingleChoiceItem
import com.itos.coui.dialog.InputDialog
import com.itos.coui.dialog.SingleChoiceDialog
import com.itos.coui.icon.Icon
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.layout.rememberCouiImeInsets
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.textfield.TextField
import com.itos.coui.topappbar.TopAppBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
private fun PageNavigation(pager: PagerState) {
    val scope = rememberCoroutineScope()
    val select: (Int) -> Unit = { page ->
        scope.launch { pager.animateScrollToPage(page) }
    }
    val labels = remember { listOf("首页", "调度", "关于") }
    if (Build.VERSION.SDK_INT >= 34) {
        val renderer = remember { runCatching { CouiFloatingRenderer() }.getOrNull() }
        if (renderer != null) {
            val items = listOf(
                CouiNavigationItem(labels[0], CouiIcons.Outlined.LayoutSpliced, CouiIcons.Filled.Grid),
                CouiNavigationItem(labels[1], CouiIcons.Outlined.SliderCustom, CouiIcons.Filled.GridSliders),
                CouiNavigationItem(labels[2], CouiIcons.Outlined.Info, CouiIcons.Filled.Info),
            )
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                NavigationBar(
                    renderer = renderer,
                    items = items,
                    selectedIndex = pager.targetPage,
                    showSelectionIndicator = true,
                    pagerState = pager,
                    onSelection = select,
                )
            }
            return
        }
    }
    SegmentedControl(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp, 10.dp),
        labels = labels, selectedIndex = pager.currentPage, onSelected = select,
    )
}

@Composable
internal fun FreqForgePage(dark: Boolean) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val state = remember {
        FfState(scope) { msg -> Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }
    }
    val colors = CouiPageDefaults.themeColors(dark)
    val bg = colors.background

    val pager = rememberPagerState { 3 }
    var section by rememberSaveable { mutableStateOf(0) }
    val sectionScroll = listOf(rememberScrollState(), rememberScrollState(), rememberScrollState())
    val pages = listOf("JieTune · 洁律", "调度", "关于")
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            state.refreshAll()
            while (true) {
                delay(3000)
                if (pager.currentPage != 2 && state.statusErr == null) state.loadStatus()
            }
        }
    }

    var modeDialog by remember { mutableStateOf<Policy?>(null) }
    var newPolicyApp by remember { mutableStateOf<AppEntry?>(null) }
    var cfgPick by remember { mutableStateOf<String?>(null) }
    var cfgInput by remember { mutableStateOf<String?>(null) }
    val inputState = remember { TextFieldState() }
    val sheetVisible = remember { mutableStateOf(false) }
    var pickTarget by remember { mutableStateOf("policy") }
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var labels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    var loadingApps by remember { mutableStateOf(false) }
    var appError by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    val inApps = pager.currentPage == 1 && section == 1
    LaunchedEffect(inApps, reload) {
        if (inApps) {
            loadingApps = true
            appError = false
            try {
                val entries = withContext(Dispatchers.IO) { state.loadApps(ctx.packageManager) }
                apps = entries
                labels = entries.associate { it.pkg to it.label }
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                appError = true
            } finally {
                loadingApps = false
            }
        }
    }
    LaunchedEffect(sheetVisible.value) { if (!sheetVisible.value) query = "" }
    LaunchedEffect(state.statusErr, state.modes) {
        if (state.statusErr != null || state.modes.isEmpty()) {
            sheetVisible.value = false
            modeDialog = null
            newPolicyApp = null
            cfgPick = null
            cfgInput = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .windowInsetsPadding(rememberCouiImeInsets()),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(title = { Text(text = pages[pager.currentPage], kind = CouiTextKind.TopBar) })
            },
            bottomBar = { PageNavigation(pager) },
            containerColor = bg,
        ) { padding ->
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                if (page == 1) {
                    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
                        SegmentedControl(Modifier.fillMaxWidth().padding(16.dp, 8.dp),
                            labels = listOf("调度", "应用", "参数"),
                            selectedIndex = section, onSelected = { section = it })
                        Column(Modifier.fillMaxWidth().weight(1f)
                            .couiVerticalScroll(sectionScroll[section])
                            .padding(bottom = padding.calculateBottomPadding() + 24.dp)) {
                            if (section != 0 && state.st.isEmpty()) {
                                Group(colors = colors) {
                                    Item(title = { Text(text = if (state.busy) "正在连接…" else "重新连接模块", kind = CouiTextKind.ItemTitle) },
                                        summary = { Text(text = state.statusErr ?: "正在读取设置", kind = CouiTextKind.ItemSummary) },
                                        enabled = !state.busy, onClick = state::refreshAll)
                                }
                            } else when (section) {
                                0 -> {
                                    ModeGroup(state, colors)
                                    Schedule(state, colors) { key ->
                                        inputState.setTextAndPlaceCursorAtEnd(state.st.getValue(key.lowercase()))
                                        cfgInput = key
                                    }
                                }
                                1 -> {
                                    PolicyGroup(state, colors, labels, onPolicyClick = { modeDialog = it }) {
                                        pickTarget = "policy"
                                        sheetVisible.value = true
                                    }
                                    GameGroup(state, colors, labels) {
                                        pickTarget = "game"
                                        sheetVisible.value = true
                                    }
                                }
                                else -> {
                                    SettingsGroup(state, colors) { key ->
                                        if (Ff.isNumericCfg(key)) {
                                            inputState.setTextAndPlaceCursorAtEnd(state.cfgRaw(key))
                                            cfgInput = key
                                        } else {
                                            cfgPick = key
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize().couiVerticalScroll(rememberScrollState())
                        .padding(padding).consumeWindowInsets(padding).padding(bottom = 28.dp)) {
                        if (page == 0) {
                            Overview(state, colors, dark) { target ->
                                section = target
                                scope.launch {
                                    sectionScroll[target].scrollTo(0)
                                    pager.animateScrollToPage(1)
                                }
                            }
                            FreqGroup(state, colors)
                            Snapshot(state, colors)
                            LogPanel(state, colors)
                        } else About(state, colors)
                    }
                }
            }
        }
    }

    // 已有策略：切换模式 / 删除
    val policyTarget = modeDialog ?: Policy("", "")
    run {
        SingleChoiceDialog(
            visible = modeDialog != null,
            title = "选择模式 · ${labels[policyTarget.pkg] ?: policyTarget.pkg}",
            items = modeOptions(state.modes),
            selectedValue = policyTarget.mode,
            onItemSelected = { name ->
                state.addPolicy(policyTarget.pkg, name)
                modeDialog = null
            },
            onDismissRequest = { modeDialog = null },
            actionRows = listOf(
                listOf(
                    CouiDialogAction(
                        text = "删除该策略",
                        onClick = {
                            state.delPolicy(policyTarget.pkg)
                            modeDialog = null
                        },
                        style = CouiDialogActionStyle.Primary,
                    ),
                ),
            ),
        )
    }

    // 新策略：选模式
    val newApp = newPolicyApp ?: AppEntry("", "")
    run {
        SingleChoiceDialog(
            visible = newPolicyApp != null,
            title = "选择模式 · ${newApp.label}",
            items = modeOptions(state.modes),
            selectedValue = null,
            onItemSelected = { name ->
                state.addPolicy(newApp.pkg, name)
                newPolicyApp = null
            },
            onDismissRequest = { newPolicyApp = null },
        )
    }

    // 设置项：枚举值
    val pickKey = cfgPick ?: "GPU_CAP"
    run {
        val opts = Ff.cfgOptions(pickKey, state.modes)
        val cur = state.cfgRaw(pickKey)
        SingleChoiceDialog(
                visible = cfgPick != null,
                title = Ff.cfgLabel(pickKey),
                items = opts.map { CouiSingleChoiceItem(it.first, it.second) },
                selectedValue = cur.takeIf { v -> opts.any { it.first == v } },
                onItemSelected = { v ->
                    state.setCfg(pickKey, v)
                    cfgPick = null
                },
                onDismissRequest = { cfgPick = null },
        )
    }

    // 设置项：数值输入
    val inputKey = cfgInput ?: "INTERVAL"
    run {
        val wall = Ff.walls[inputKey]
        val range = when {
            wall != null -> Ff.wallRange(inputKey, state.st)
            inputKey == "INTERVAL" -> 1..60
            else -> 0..Int.MAX_VALUE
        }
        val hint = when {
            wall != null -> "${wall.hint}。请输入 ${range.first}–${range.last}°C 的整数，默认 ${wall.default}°C。"
            inputKey.startsWith("MAX_") -> "输入整数，0 表示取消额外上限"
            range.first == 0 -> "输入非负整数，0 表示不等待"
            else -> "请输入 1 至 60 秒"
        }
        InputDialog(
            state = inputState,
            visible = cfgInput != null,
            title = Ff.cfgLabel(inputKey),
            message = hint,
            confirmAction = CouiDialogAction(
                text = "保存",
                onClick = {
                    val n = inputState.text.toString().trim().toIntOrNull()
                    if (n != null && n in range) {
                        state.setCfg(inputKey, n.toString())
                        cfgInput = null
                    } else {
                        Toast.makeText(ctx, hint, Toast.LENGTH_SHORT).show()
                    }
                },
                style = CouiDialogActionStyle.Primary,
            ),
            dismissAction = CouiDialogAction(text = "取消", onClick = { cfgInput = null }),
            onDismissRequest = { cfgInput = null },
        )
    }

    // 应用 / 游戏选择面板
    BottomSheet(
        visible = sheetVisible,
        scrollableContent = false,
        titleContent = {
            Text(
                text = if (pickTarget == "game") "选择游戏" else "选择应用",
                kind = CouiTextKind.SheetTitle,
            )
        },
        leadingButton = CouiSheetButton(label = "关闭", onClick = { sheetVisible.value = false }),
    ) {
        TextField(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            value = query,
            onValueChange = { query = it },
            placeholder = "搜索应用名或包名",
        )
        val filtered = remember(query, apps) {
            val term = query.trim()
            if (term.isEmpty()) apps else apps.filter {
                it.label.contains(term, true) || it.pkg.contains(term, true)
            }
        }
        val listState = rememberLazyListState()
        LaunchedEffect(query, pickTarget, sheetVisible.value) { listState.scrollToItem(0) }
        val selected = remember(pickTarget, state.games, state.policies) {
            if (pickTarget == "game") state.games.toSet() else state.policies.map { it.pkg }.toSet()
        }
        Text(Modifier.padding(18.dp, 6.dp), text = when {
            loadingApps -> "正在读取应用…"
            appError -> "读取失败"
            filtered.isEmpty() -> "没有匹配的应用"
            else -> "共 ${filtered.size} 个应用"
        }, kind = CouiTextKind.ItemSummary, color = colors.summary)
        if (appError) Item(title = { Text(text = "重新加载", kind = CouiTextKind.ItemTitle) },
            onClick = { reload++ })
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp), state = listState) {
            items(filtered, key = { it.pkg }) { app ->
                val added = app.pkg in selected
                Item(
                    icon = { PackageIcon(app.pkg) }, iconSize = 38.dp,
                    title = { Text(text = app.label, kind = CouiTextKind.ItemTitle) },
                    summary = { Text(text = app.pkg, kind = CouiTextKind.ItemSummary, color = colors.summary) },
                    trailing = {
                        if (added) Text(text = if (pickTarget == "game") "已加入" else "编辑",
                            kind = CouiTextKind.ItemSummary, color = colors.accent)
                    },
                    enabled = state.ready && !(added && pickTarget == "game"),
                    onClick = {
                        sheetVisible.value = false
                        if (pickTarget == "game") state.addGame(app.pkg)
                        else if (added) modeDialog = state.policies.find { it.pkg == app.pkg }
                        else newPolicyApp = app
                    },
                )
            }
        }
    }
}

@Composable
private fun PackageIcon(pkg: String) {
    val pm = LocalContext.current.packageManager
    val image by produceState<ImageBitmap?>(null, pkg) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching { pm.getApplicationIcon(pkg).toBitmap(112, 112).asImageBitmap() }.getOrNull()
        }
    }
    val bitmap = image
    val modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
    if (bitmap != null) Image(bitmap, contentDescription = null, modifier = modifier)
    else Icon(modifier, imageVector = CouiIcons.Filled.Grid, contentDescription = null)
}

private fun modeOptions(modes: List<Mode>) =
    modes.map { CouiSingleChoiceItem(it.name, Ff.modeLabel(it.name)) }
        .ifEmpty { listOf(CouiSingleChoiceItem("", "暂无可用模式", enabled = false)) }

@Composable
private fun ModeGroup(state: FfState, colors: com.itos.coui.layout.CouiPageColors) {
    var open by remember { mutableStateOf(false) }
    val modes = state.modes
    val current = modes.find { it.name == state.st["mode"] }
    Group(colors = colors) {
        Item(
            icon = { Icon(imageVector = CouiIcons.Filled.GridSliders, contentDescription = null, tint = colors.accent) },
            title = { Text(text = "全局模式", kind = CouiTextKind.ItemTitle) },
            summary = { Text(text = when {
                current == null -> "等待模块提供模式列表"
                current.name == "ai" -> "按负载与温度动态调频"
                else -> "CPU ${current.prime} / ${current.big} / ${current.mid} / ${current.little}%  ·  GPU ${current.gpu}%"
            }, kind = CouiTextKind.ItemSummary, color = colors.summary) },
            trailing = { Text(text = Ff.modeLabel(current?.name) + "  ›", kind = CouiTextKind.ItemTitle, color = colors.accent) },
            onClick = { open = true }, enabled = modes.isNotEmpty() && state.ready)
    }
    SingleChoiceDialog(
        visible = open && state.statusErr == null, title = "全局模式",
        items = modeOptions(modes),
        selectedValue = current?.name,
        onItemSelected = { name -> open = false; if (name != current?.name) state.selectMode(name) },
        onDismissRequest = { open = false },
    )
}

@Composable
private fun PolicyGroup(
    state: FfState,
    colors: com.itos.coui.layout.CouiPageColors,
    labels: Map<String, String>,
    onPolicyClick: (Policy) -> Unit,
    onAdd: () -> Unit,
) {
    Group(title = "应用策略 · ${state.policies.size}", footer = "应用在前台时覆盖全局模式", colors = colors) {
        state.policies.forEachIndexed { index, policy ->
            Item(
                icon = { PackageIcon(policy.pkg) }, iconSize = 38.dp,
                title = { Text(text = labels[policy.pkg] ?: policy.pkg, kind = CouiTextKind.ItemTitle) },
                summary = {
                    Text(text = policy.pkg, kind = CouiTextKind.ItemSummary, color = colors.summary)
                },
                trailing = {
                    Text(
                        text = Ff.modeLabel(policy.mode),
                        kind = CouiTextKind.ItemValue,
                        color = colors.summary,
                    )
                },
                onClick = { onPolicyClick(policy) },
                enabled = state.ready && state.modes.isNotEmpty(),
            )
            if (index < state.policies.lastIndex) Divider()
        }
        if (state.policies.isNotEmpty()) Divider()
        Item(
            title = { Text(text = "添加应用策略", kind = CouiTextKind.ItemTitle) },
            enabled = state.ready && state.modes.isNotEmpty(),
            onClick = onAdd,
            trailing = {
                Icon(
                    modifier = Modifier.size(20.dp),
                    imageVector = CouiIcons.Filled.Add,
                    contentDescription = null,
                    tint = colors.summary,
                )
            },
        )
    }
}

@Composable
private fun GameGroup(
    state: FfState,
    colors: com.itos.coui.layout.CouiPageColors,
    labels: Map<String, String>,
    onAdd: () -> Unit,
) {
    Group(title = "游戏白名单 · ${state.games.size}", footer = "应用专属策略优先于游戏模式", colors = colors) {
        state.games.forEachIndexed { index, pkg ->
            Item(
                icon = { PackageIcon(pkg) }, iconSize = 38.dp,
                title = { Text(text = labels[pkg] ?: pkg, kind = CouiTextKind.ItemTitle) },
                summary = { Text(text = pkg, kind = CouiTextKind.ItemSummary, color = colors.summary) },
                trailing = {
                    Button(
                        onClick = { state.delGame(pkg) },
                        style = CouiButtonStyle.Transparent,
                        enabled = !state.busy,
                    ) {
                        Text(text = "移除", kind = CouiTextKind.Button, color = colors.summary)
                    }
                },
            )
            if (index < state.games.lastIndex) Divider()
        }
        if (state.games.isNotEmpty()) Divider()
        Item(
            title = { Text(text = "添加游戏", kind = CouiTextKind.ItemTitle) },
            enabled = state.ready,
            onClick = onAdd,
            trailing = {
                Icon(
                    modifier = Modifier.size(20.dp),
                    imageVector = CouiIcons.Filled.Add,
                    contentDescription = null,
                    tint = colors.summary,
                )
            },
        )
    }
}

@Composable
private fun SettingsGroup(
    state: FfState,
    colors: com.itos.coui.layout.CouiPageColors,
    onEdit: (String) -> Unit,
) {
    val groups = listOf(
        "FreqMind 调度" to listOf("AI_SHAPE_MODE", "AI_COLD_FALLBACK"),
        "场景设置" to listOf("SCREEN_OFF_MODE", "GAME_MODE", "GAME_GRACE"),
        "调度时机" to listOf("INTERVAL", "BOOT_GRACE"),
        "频率限制" to listOf("MAX_CPU_KHZ", "MAX_GPU_MHZ", "GPU_CAP", "WALT_CAP", "FIGHT_EXTERNAL"),
    )
    groups.forEach { (title, keys) ->
        Group(title = title, colors = colors) {
            keys.forEachIndexed { index, key ->
                val raw = state.cfgRaw(key)
                val isBool = key == "GPU_CAP" || key == "WALT_CAP" || key == "FIGHT_EXTERNAL"
                Item(
                    title = { Text(text = Ff.cfgLabel(key), kind = CouiTextKind.ItemTitle) },
                    summary = { Text(text = settingHint(key), kind = CouiTextKind.ItemSummary, color = colors.summary) },
                    trailing = {
                        if (isBool) {
                            Switch(
                                checked = raw == "1",
                                onCheckedChange = { state.setCfg(key, if (it) "1" else "0") },
                                enabled = !state.busy,
                            )
                        } else {
                            Text(
                                text = if (key.startsWith("MAX_") && raw == "0") "不限" else Ff.cfgValueLabel(key, state.cfgMap),
                                kind = CouiTextKind.ItemValue,
                                color = colors.summary,
                            )
                        }
                    },
                    enabled = state.ready,
                    onClick = if (isBool) null else {
                        { onEdit(key) }
                    },
                )
                if (index < keys.lastIndex) Divider()
            }
        }
    }
}
