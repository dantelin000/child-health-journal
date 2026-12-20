# 家庭健康记录 · 安卓版（Family Health Record）

Compose Multiplatform（Kotlin）原生 app。资料只存在手机本机：SQLCipher 加密数据库，病例单为 AES-GCM 加密文件，密钥由 Android Keystore 保护。app 没有联网权限。

## 功能

- 家人设置、新增/编辑/复制/删除记录、症状快捷选项、睡眠时间、病例单（选文件或拍照）
- 彩色月历和关键词/家人/日期搜索、睡眠统计
- 指纹、面容或手机锁屏密码解锁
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
