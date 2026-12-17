# FireflyFrp Android 客户端

[English](README.md) | [简体中文](README_zh.md)

FireflyFrp（萤火内网穿透）原生 Android 客户端，使用 Kotlin 与 Jetpack Compose（Material 3）开发，功能与桌面端对齐：

- 登录 / 注册 / 自动登录 / 保存登录状态 / 退出登录
- 展示用户名、剩余流量、总配额、限速与并发上限
- 隧道列表（TCP / UDP / HTTP / HTTPS）及状态（在线、隧道已关闭、连接中、其他客户端、流量已耗尽、连接断开）
- 启动 / 停止 / 接管 / 新建 / 编辑（名称、本地 IP、端口）/ 删除隧道
- 流量耗尽后自动停止本地隧道并给出提示；账号被禁用（403）时退出登录并提示
- HTTPS 证书校验：不可信证书（如自签证书）弹窗确认并记住 SHA-256 指纹，也可在配置中预置信任证书
- 在线时点击映射地址复制到剪贴板
- 浅色 / 深色 / 跟随系统主题
- 内置 FireflyFrp-Core 修改版 `frpc`，通过前台服务运行，切后台或锁屏后隧道保持在线
- 常驻通知展示剩余 / 总流量、本次使用流量与实时带宽，并提供“停止所有隧道”操作
- Android 16+ 灵动岛（Live Updates）：支持时状态栏实时显示带宽，展开可查看剩余 / 总流量、本次使用流量、实时带宽；可在“我的 → 灵动岛”开关（默认开启）

## 相关仓库

- 服务端：<https://github.com/qin45/FireflyFrp-Server>
- Windows 客户端：<https://github.com/qin45/FireflyFrp-Client>
- Linux 客户端：<https://github.com/qin45/FireflyFrp-Linux-Client>
- Android 客户端：<https://github.com/qin45/FireflyFrp-Andriod-Client>
- 修改版 frp 内核（frps/frpc 源码）：<https://github.com/qin45/FireflyFrp-Core>

## 服务端配置

服务端地址在 `app/src/main/assets/client.config.json` 中配置，字段与桌面端一致：

```json
{
  "serverUrl": "",
  "lockServerUrl": false,
  "pollIntervalSeconds": 3,
  "requestTimeoutSeconds": 10,
  "trustedCertificates": []
}
```

- `lockServerUrl = true` 时登录页隐藏服务端地址输入框，始终使用 `serverUrl`。
- `trustedCertificates` 可填写 SHA-256 指纹（可带或不带 `:`），或放在 `app/src/main/assets/` 下的证书文件（PEM/DER）文件名。
- 支持 `http://` 地址，建议使用 HTTPS。

## 构建

环境要求：

- JDK 25（设置 `JAVA_HOME` 或 `org.gradle.java.home`）
- Android SDK platform 37 与 build-tools 36+
- Gradle 依赖优先使用阿里云镜像源，官方仓库作为回退（见 `settings.gradle.kts`）

提供两个 product flavor：

- `standard`：通用版，服务端地址配置在 `app/src/main/assets/client.config.json`
- `personal`：个人服务器专用版，使用 `app/src/personal/assets/` 下本地预置的 `client.config.json` 与 `certs/server.crt` 覆盖通用配置；这两个文件已被 `.gitignore` 忽略，不会进入仓库。可复制同目录下的 `client.config.example.json` 为 `client.config.json` 后填入自己的服务器地址与证书

```bash
./gradlew testStandardDebugUnitTest testPersonalDebugUnitTest
./gradlew assembleStandardRelease   # app/build/outputs/apk/standard/release/app-standard-release.apk（已签名）
./gradlew assemblePersonalRelease   # app/build/outputs/apk/personal/release/app-personal-release.apk（已签名）
./gradlew assembleDebug             # 同时构建两个 flavor 的 debug 包
```

原生 `frpc`（`libfrpc.so`）按 ABI（arm64-v8a 与 x86_64）打包，安装时解压到 `nativeLibraryDir` 以便执行。重新编译方法见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

发布签名：仓库根目录存在 `keystore.properties` 时，`assembleStandardRelease` / `assemblePersonalRelease` 会自动使用其中的密钥库签名，产物可直接安装：

```properties
storeFile=signing/fireflyfrp-release.jks
storePassword=...
keyAlias=fireflyfrp
keyPassword=...
```

密钥库与 `keystore.properties` 已加入 `.gitignore`，请妥善备份；后续升级必须使用同一签名。缺少 `keystore.properties` 时回退为未签名 release。debug 构建仍使用调试签名。

## 权限说明

- `INTERNET`、`ACCESS_NETWORK_STATE`：接口请求与隧道流量
- `ACCESS_LOCAL_NETWORK`：Android 17+ 访问局域网 / 本机服务端（含模拟器宿主机 `10.0.2.2`）所需的运行时权限
- `POST_NOTIFICATIONS`：前台服务常驻通知
- `POST_PROMOTED_NOTIFICATIONS`：Android 16+ 灵动岛（Live Updates）
- `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`：后台保持隧道运行
- `WAKE_LOCK`：有隧道运行时保持 CPU 唤醒

部分厂商系统会清理后台服务，如出现后台断连，可在系统设置中关闭 FireflyFrp 的电池优化（“我的 → 电池优化”可跳转设置）。

## 许可证

客户端代码使用 MIT 许可证（见 [LICENSE](LICENSE)）。内置的修改版 `frpc` 使用 Apache License 2.0，详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 与 [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt)。
