<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/banner-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/banner-light.svg">
    <img src="docs/assets/banner-light.svg" alt="JieTune 管理端" width="100%">
  </picture>

  <p><strong><a href="https://github.com/RuSheng920/JieTune">洁律 JieTune</a> 模块的原生 Android 管理端</strong><br>保留原有应用包名 <code>com.freqforge</code>，新版 COUI 与兼容版双轨并行</p>

  <p>
    <a href="https://github.com/RuSheng920/JieTune-App/releases/latest"><img src="https://img.shields.io/github/v/release/RuSheng920/JieTune-App?style=flat-square&color=6366f1&label=Release" alt="Release"></a>
    <img src="https://img.shields.io/badge/Android-8.0%20–%20Latest-10b981?style=flat-square&logo=android&logoColor=white" alt="Android">
    <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-6366f1?style=flat-square" alt="Kotlin Compose">
    <img src="https://img.shields.io/badge/UI-COUI--Kit-0ea5e9?style=flat-square" alt="COUI-Kit">
    <img src="https://img.shields.io/badge/Package-com.freqforge-64748b?style=flat-square" alt="Package">
    <img src="https://img.shields.io/badge/License-PolyForm%20Strict%201.0.0-orange?style=flat-square" alt="License: PolyForm Strict 1.0.0">
  </p>

  <p>
    <a href="#-下载与版本选择">下载与版本选择</a> ·
    <a href="#-功能一览">功能一览</a> ·
    <a href="#-双工程架构">双工程架构</a> ·
    <a href="#-构建与发布">构建与发布</a> ·
    <a href="#-模块协同">模块协同</a>
  </p>

  <p>
    <a href="https://github.com/RuSheng920/JieTune-App/releases/latest"><b>⬇ 下载正式版</b></a> &nbsp;·&nbsp;
    <a href="https://github.com/RuSheng920/JieTune">洁律模块</a> &nbsp;·&nbsp;
    <a href="https://github.com/RuSheng920/FreqMind">FreqMind 模型</a>
  </p>
</div>

---

## 📲 下载与版本选择

前往 [Releases](https://github.com/RuSheng920/JieTune-App/releases/latest) 下载正式版 APK：

| 安装包 | 适用系统 | 界面与技术栈 | minSdk / targetSdk |
| --- | --- | --- | --- |
| **`JieTune.apk`** | **Android 12 及以上** | COUI-Kit（`17.0.2`）· Jetpack Compose · JDK 21 · Gradle 9.7.1 · SDK 37.1 | `31` / `37` |
| **`JieTune-legacy.apk`** | **Android 8 – 11** | COUI KMP（`2.3.0`）· Compose · JDK 17 · Gradle 8.11.1 · SDK 37 | `26` / `36` |

- 两个 APK 包名均为 **`com.freqforge`**，模型由 [FreqMind](https://github.com/RuSheng920/FreqMind) 单独发布、随 JieTune 完整模块打包注入。
- 本管理端需要配合已刷入的 [JieTune 模块](https://github.com/RuSheng920/JieTune) 与 **Root 权限** 使用；通过 `su -c` 调用模块 CLI `/data/adb/modules/freqforge/bin/freqforge`。
- **安装入口提示**：直接刷入 JieTune 完整模块 ZIP 时，发布包内已包含对应两版 APK；模块安装/升级流程会按系统版本放置对应管理端。

> [!WARNING]
> **签名与覆盖安装**：两版 `release` 包都使用维护机原有 Android debug 签名（`signingConfigs.debug`），以保证老用户从 FreqForge 或旧版洁律直接覆盖安装。两版证书摘要相同，但**其他机器自行生成的密钥无法覆盖安装官方包**，请勿混装不同来源签名的 APK。

## ✨ 功能一览

### 新版 `modern`（Android 12+）

- **首页状态总览**：当前生效模式与原因（含 `ai_fallback` 回退状态展示）、场景摘要（息屏 / 游戏模式）、设备信息卡片、最近 **30 次采样**的 CPU / GPU 频率趋势曲线（CPU 取各簇当前频率与硬件上限比值中的最大值）以及各簇实时频率与硬件上限。
- **实际读数** 两版首页均显示模块上报的电池温度及来源（AaTempSpoof 或系统）。实时频率区分运行频率、调度目标和节点当前上限。学习卡在字段存在时显示上次芯片温度、CPU 采样间隔排队占比和 10 秒 PSI，并对模块缺少字段的旧版本自动隐藏。
- **调度控制**：切换工作模式（`ai` / `turbo` / `balance` 等）、调整 CPU 簇比例与场景参数、管理应用专属策略和游戏白名单。
- **全局温控** 在 Android 12+ 的「调度 → 全局温控」或 Android 8–11 的「运行设置」下方开启自定义温控墙。可以调整软限频、硬降档、电池保护和 AI 反馈与探索截止温度。默认关闭自定义，开启后适用于全部受管模式，暂停训练也生效。训练温控有独立开关与阈值。旧模块或旧运行时缺少能力标记时会提示更新。
- **可调范围** 五项温控墙的输入上限均为 120°C，默认值保持不变。如需提高软限频温度，先提高硬降档温度。两者均为 120°C 时优先硬降档。AI 模型的 80°C 软限频和 92°C 硬降档仍生效。调高电池阈值会延迟保护，建议保留默认值。
- **本机学习状态** 两版读取模块 `status` 中的训练暂停原因、有效与异常样本、近期与长期回放、应用及场景画像、实际学习率和探索率、更新误差、权重偏移和回退次数。模型卡中的基准配置与运行时读数分开展示。与基础决策不同的次数只在更新时抽样。
- **FreqMind 模型面板**：读取 `ai status` / `ai info`，展示模型版本、策略哈希 `ai_policy_sha`、决策次数 `steps`、权重更新次数 `adam_t`、样本池占用（`replay / replay_capacity`）与上次决策；支持模型开关、重置训练、在线训练开关（`AI_TRAIN`）与「游戏时自动暂停训练」（`AI_PAUSE_ON_GAME`）。
- **日志与交互**：日志刷新与复制、频率趋势可视化；Android 14+（API 34+）使用 COUI-Kit `NavigationBar` 柔光玻璃悬浮底栏，选中胶囊随页面滑动；Android 12–13 或柔光渲染器初始化失败时自动回退为分段底栏，保证稳定可用。

### 兼容版 `legacy`（Android 8–11）

- 保留核心运行控制、模式与参数设置（「运行设置 · 点击修改，立即生效」）、应用策略与日志查看，专为老系统与旧渲染环境适配。

## 🏗 双工程架构

```mermaid
flowchart LR
    subgraph M["modern/ · Android 12+ (minSdk 31)"]
        UI1["Pages.kt · ModelPanel.kt · LogPanel.kt<br/>FreqForgeUi.kt"]
        C1["COUI-Kit 17.0.2<br/>Compose · API 34 玻璃材质回退"]
        UI1 --> C1
    end
    subgraph L["legacy/ · Android 8–11 (minSdk 26)"]
        UI2["FreqForgeScreen.kt<br/>运行设置 / 应用策略 / 日志"]
        C2["COUI KMP 2.3.0<br/>经典列表与设置项"]
        UI2 --> C2
    end
    CORE["FfCore.kt / FfState.kt<br/>su -c 调用模块 CLI · 解析 key=value / cpu| / gpu| / ai info"]
    MOD["JieTune 模块<br/>/data/adb/modules/freqforge/bin/freqforge"]
    C1 --> CORE
    C2 --> CORE
    CORE <--> MOD
```

- **两套 UI 库严格隔离**：`modern/` 只用 `com.itos.coui.*`（`io.github.itoseo:coui` 与 `coui-icons` 版本对齐）；`legacy/` 只用 `io.github.suqi8.coui.kmp.*`，互不混用。
- **共享契约**：两版的 `FfCore.kt` 都解析模块 `status` 输出的 `key=value` 与 `cpu|...`、`gpu|...` 行，并调用 `modes`、`set <k> <v>`、`ai status` / `ai info` / `ai on|off|reset`、`policy-*`、`game-*`、`log` 等子命令。模块侧修改 CLI 或 `config.conf` 键语义时，两版需同步适配。

## 🛠 构建与发布

### 版本与编号规则

- 展示版本统一取自根目录 `VERSION` 文件，两工程共享同一展示版本。
- 内部编号取自 `BUILD` 文件，按公式计算且**只增不减**：
  - 兼容版 `versionCode = BUILD × 2`
  - 新版 `versionCode = BUILD × 2 + 1`
- 日常代码改动**不修改** `VERSION` / `BUILD`；只有正式发布时才修改 `VERSION` 并同步递增 `BUILD`。

### 本地开发

可以在 Android Studio 中分别打开 `modern/` 和 `legacy/` 工程。命令行构建需使用 **PowerShell 7**，并按 `build.ps1` 配置好本机 SDK、JDK 与 Gradle 路径：

```powershell
# 完整两版打包：构建 + lintVitalRelease + apksigner 与 aapt2 badging 校验
./build.ps1            # 联网拉取依赖并构建
./build.ps1 -Offline   # 使用维护机离线缓存构建
```

> 离线构建 `modern` 需带本地 Maven 仓库参数 `-PffLocalRepo`；`build.ps1` 会在 ASCII 临时目录构建两版并输出到 `dist/JieTune.apk`、`dist/JieTune-legacy.apk`（会覆盖同名产物）。

### 正式发布（维护者）

只维护 `main` 分支，日常提交直接推送到 `main` 即可。修改 `VERSION` 并递增 `BUILD` 后提交并推送 `main`，`.github/workflows/release.yml` 会自动安装 Android SDK、使用仓库 Secrets 中的原维护机签名构建 modern 与 legacy 两版 Release APK，校验证书 SHA-256、`versionCode` 与 `versionName`，并创建正式 Release 上传 `JieTune.apk`、`JieTune-legacy.apk` 和 `manifest.json`。若 `v<VERSION>` Release 已存在则幂等跳过；也可在 GitHub Actions 页面手动运行 `Release JieTune-App`。

模型与 App 新版本发布完成后，[JieTune 模块](https://github.com/RuSheng920/JieTune) 会自动打包并同时提供正式版与 Log 采集版模块包。

本地签名机备用方式（已登录 GitHub CLI 的维护机）：

   ```powershell
   python publish.py --publish
   # 可追加 --offline 使用维护机缓存
   ```

   脚本会重新构建、发布 `JieTune.apk`、`JieTune-legacy.apk` 和校验清单，并触发 [JieTune 模块](https://github.com/RuSheng920/JieTune) 的自动更新。若云端模块工作流未启用，将调用同级目录 `JieTune` 的 `release.py`（要求同级目录检出最新干净的 `JieTune` 主分支）。

## 🔗 模块协同

| 项目 | 链接 |
| --- | --- |
| 洁律调频模块（上游/本体） | [RuSheng920/JieTune](https://github.com/RuSheng920/JieTune) |
| 模型训练与设备端运行时 | [RuSheng920/FreqMind](https://github.com/RuSheng920/FreqMind) |
| 模块在线更新清单 | [update.json](https://github.com/RuSheng920/JieTune/releases/latest/download/update.json) |

---

## 📄 许可证

本应用自有源码（`modern/`、`legacy/`）、构建与发布脚本、文档，以及官方 Release 的 APK（`JieTune.apk`、`JieTune-legacy.apk`，含模块内重命名后的 `FreqForge.apk` / `FreqForge-legacy.apk`）采用 **[PolyForm Strict License 1.0.0](LICENSE)**（源码可见 / Source-Available，**非 OSI 定义的开源协议**）。

- **允许**：个人及非商业目的下载、阅读源码、安装并使用官方 APK；非商业原样分享未修改的仓库或官方 APK；将官方原版 APK **作为未修改官方 JieTune 模块包的组成部分**原样随附转发。
- **禁止（未经作者事先书面许可）**：修改源码、反编译/篡改 APK 后二次打包发布、放进非官方魔改模块包中分发、冒称官方构建发布、任何商业使用。通过 App 界面修改正常设置不属于修改本软件。需要授权请联系 [@RuSheng920](https://github.com/RuSheng920)。
- **第三方开源组件**：`modern/` 使用的 COUI-Kit 采用 **MPL-2.0**，`legacy/` 使用的 COUI KMP 以及 AndroidX / Jetpack / Kotlin 库采用 **Apache-2.0**。这些组件按各自许可证授权，详见 [NOTICE](NOTICE)，不受本仓库 PolyForm Strict 条款限制。

> 本段中文说明仅供参考，正式条款以 [LICENSE](LICENSE) 中的英文文本为准。

---

<div align="center">
  <sub>作者：<a href="https://github.com/RuSheng920">凡世如笙</a> · 应用包名 <code>com.freqforge</code>（兼容旧版 FreqForge）</sub><br>
  <sub><a href="https://github.com/RuSheng920/JieTune">JieTune 模块</a> · <a href="https://github.com/RuSheng920/JieTune-App">JieTune-App 管理端</a> · <a href="https://github.com/RuSheng920/FreqMind">FreqMind 模型</a></sub>
</div>
