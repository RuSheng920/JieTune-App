# JieTune · 洁律

[洁律模块](https://github.com/RuSheng920/JieTune) 的 Android 管理端。保留原有应用 ID `com.freqforge`。模型由 [FreqMind](https://github.com/RuSheng920/FreqMind) 单独发布。

[下载正式版](https://github.com/RuSheng920/JieTune-App/releases/latest)

- JieTune.apk 用于 Android 12 及以上，COUI-Kit、Compose、JDK 21、Gradle 9.7.1、SDK 37.1。
- JieTune-legacy.apk 用于 Android 8–11，JDK 17、Gradle 8.11.1、SDK 37。

## 发布

修改 VERSION 和递增 BUILD，两个工程共享展示版本。兼容版 versionCode 为 BUILD × 2，新版再加 1。可在 Android Studio 分别打开 modern 和 legacy。两者使用同一台维护机原有 Android debug 签名以兼容既有安装，其他机器生成的密钥不能覆盖安装官方包。

维护者使用 PowerShell 7，按 build.ps1 配置 SDK、JDK 和 Gradle 目录。本地构建用 `./build.ps1`。提交并推送 main 后，在已登录 GitHub CLI 的签名机执行 `python publish.py --publish`。可追加 `--offline` 使用维护机缓存。脚本重新构建、发布两版 APK 和校验清单并触发模块更新。云端工作流未启用时会调用同级目录 JieTune 的 release.py。
