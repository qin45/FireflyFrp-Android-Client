# Third-Party Notices

## frp / frpc（修改版）

`app/src/main/jniLibs/arm64-v8a/libfrpc.so`、`app/src/main/jniLibs/x86_64/libfrpc.so` 以及 APK 中打包的同名文件来自 frp 项目，并使用 **FireflyFrp 修改版 frpc** 交叉编译为静态 Linux ELF：

- 上游项目：<https://github.com/fatedier/frp>
- 上游版本：0.72.0
- 修改版源码：<https://github.com/qin45/FireflyFrp-Core>（分支 `feat/live-traffic-kick`）
- 许可证：Apache License 2.0
- 完整许可证：[licenses/Apache-2.0.txt](licenses/Apache-2.0.txt)
- 版权：frp 原始代码版权归 frp Authors 所有；FireflyFrp 的修改部分按同一 Apache-2.0 许可证分发

对 frpc 的修改：

- `client/control_session.go`：服务器明确拒绝登录（隧道令牌失效、流量耗尽、账号禁用等）时返回 `LoginRejectedError`，与普通网络错误区分。
- `client/service.go`：开启 `loginFailExit` 时，重连阶段遇到服务器拒绝登录会结束服务并退出 frpc，不再无限重试。这样在“接管”隧道或服务端踢出后，旧客户端上的 frpc 会退出并显示断开。

完整修改说明见 FireflyFrp-Core 仓库的 `FIREFLYFRP_MODIFICATIONS.md`。

### 重新编译原生 frpc

在 FireflyFrp-Core 仓库根目录执行：

```bash
GOOS=linux GOARCH=arm64 CGO_ENABLED=0 go build -trimpath -tags "frpc,noweb" -ldflags "-s -w" \
  -o ../FireflyFrp-Andriod-Client/app/src/main/jniLibs/arm64-v8a/libfrpc.so ./cmd/frpc

GOOS=linux GOARCH=amd64 CGO_ENABLED=0 go build -trimpath -tags "frpc,noweb" -ldflags "-s -w" \
  -o ../FireflyFrp-Andriod-Client/app/src/main/jniLibs/x86_64/libfrpc.so ./cmd/frpc
```

## 其他依赖

应用还使用了以下开源库（均为 Apache License 2.0 或 MIT 许可证）：

- AndroidX / Jetpack Compose / Material 3
- Kotlin 与 kotlinx.coroutines
- OkHttp（Apache License 2.0）

FireflyFrp Android 客户端自身代码使用仓库根部的 MIT 许可证。
