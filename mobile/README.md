# 家庭健康记录 · 安卓版和 iOS 版（Family Health Record）

Compose Multiplatform（Kotlin）原生 app，安卓和 iPhone 共用同一套界面和逻辑代码。资料只存在手机本机：SQLCipher 加密数据库，病例单为 AES-GCM 加密文件，密钥由 Android Keystore / iOS 钥匙串（只限本机）保护。app 不联网。

## 功能

- 家人设置、新增/编辑/复制/删除记录、症状快捷选项、睡眠时间、病例单（选文件或拍照）
- 彩色月历和关键词/家人/日期搜索、睡眠统计
- 指纹、面容（Face ID / Touch ID）或手机锁屏密码解锁
- 记录转移：导出带密码的加密备份文件（.chjbackup），在新手机导入；同一条记录不会重复导入
- 从网页版服务器数据库（health.sqlite3 或每日备份快照）导入家人、记录和病例单

## 构建

- 推送到 `android-app` 分支：GitHub Actions 运行单元测试并产出 debug APK（Actions artifact）。
- 推送到 `main`：如果 `mobile/VERSION` 里的版本还没发布过，就用仓库 Secrets 里的签名钥匙打包正式 APK，并发布为 GitHub Release `v<版本>`。要发新版，改 `mobile/VERSION`。

签名钥匙不放进仓库。需要在 Settings → Secrets and variables → Actions 添加：

| Secret | 内容 |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | PKCS12 钥匙文件的 base64（别名 `healthjournal`） |
| `ANDROID_KEYSTORE_PASSWORD` | 钥匙文件密码 |

本地构建需要 Android SDK：`cd mobile && ./gradlew :composeApp:assembleDebug`。

## 备份文件格式（iOS 版需兼容）

见 `composeApp/src/androidMain/kotlin/com/dantelin/healthjournal/android/Backup.kt` 文件开头的说明。

## iOS 版

代码：`composeApp/src/iosMain`（iOS 专用部分）+ `iosApp/`（Xcode 项目，只有一个 Swift 入口文件）。

| 部分 | iOS 做法 |
|---|---|
| 资料库 | SQLCipher（Xcode 通过 Swift Package 自动下载 `sqlcipher/SQLCipher.swift`），256 位原始密钥 |
| 密钥 | 随机主密钥存在钥匙串，`ThisDeviceOnly`，不进 iCloud、不进备份 |
| 病例单 | 与安卓相同：每个文件 12 字节 nonce + AES-256-GCM，文件名作 AAD |
| 资料夹 | Application Support/HealthJournal，已排除在 iCloud/电脑备份之外 |
| 解锁 | Face ID / Touch ID，失败可用手机密码；离开 app 超过 1 分钟再回来要重新解锁 |
| 病例单来源 | 照片图库（HEIC 自动转 JPG）、“文件”app、相机 |
| 转移 | 同一种 `.chjbackup` 文件，安卓和 iPhone 互通；导出时选择存到“文件”的位置 |

CI：推送 `ios-app` 分支会在 GitHub 的 Mac 编译机上运行 `.github/workflows/ios.yml`：Kotlin 单元测试和界面流程测试（iOS 模拟器）、编译模拟器版和真机版、在模拟器里运行 app 自检（钥匙串、SQLCipher、加密文件、备份互通），并截图。

`tools/chjbackup.py` 是备份格式的参考读写工具，CI 用它确认 iOS 导出的文件能被读取、并用它做的文件测试导入。

### 用免费 Apple ID 装到自己的 iPhone

需要：一台 Mac（Xcode 15 或更新；CI 用 Xcode 26.6 编译通过）、JDK 17 或更新（Android Studio 自带的也行，Xcode 会自动找）、数据线。

1. `git clone https://github.com/dantelin000/child-health-journal.git`，切到要装的分支（例如 `git checkout ios-app`）。
2. 打开 `mobile/iosApp/iosApp.xcodeproj`。第一次打开 Xcode 会下载 SQLCipher，需要一点时间。
3. Xcode → Settings → Accounts，加入你的 Apple ID。
4. 左边点 iosApp 项目 → TARGETS 选 iosApp → Signing & Capabilities → Team 选“(你的名字) (Personal Team)”。如果提示 Bundle Identifier 已被占用，在 `mobile/iosApp/Configuration/Config.xcconfig` 把 `BUNDLE_ID` 改成别的（例如加个 2）。
5. iPhone 用线连 Mac，手机上点“信任”。iOS 16 以上要打开 设置 → 隐私与安全性 → 开发者模式，手机会重启。
6. Xcode 顶部选你的 iPhone，按 ▶︎ 运行。第一次会编译 Kotlin 代码，要几分钟。
7. 第一次打开时手机会提示“不受信任的开发者”：设置 → 通用 → VPN 与设备管理 → 点你的 Apple ID → 信任。

免费 Apple ID 装的 app 7 天后会打不开，需要再连 Mac 按一次 ▶︎；资料不会丢。卸载 app 会删除本机全部资料，卸载前请先导出加密备份。
