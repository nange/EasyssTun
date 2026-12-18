# EasyssTun

> **Note:** 此仓库原始代码 fork 自 [bingooo/EasyssTun](https://github.com/bingooo/EasyssTun)。现已完成整体重构。

基于 [easyss](https://github.com/nange/easyss) 代理的轻量级 Android VPN，底层使用高性能、低开销的 [tun2socks](https://github.com/heiher/hev-socks5-tunnel) 实现。

## APP截图

<div align="center">
  <img src="assets/app1.jpg" width="30%" alt="App Screenshot 1" />
  &nbsp;&nbsp;
  <img src="assets/app2.jpg" width="30%" alt="App Screenshot 3" />
</div>
<div align="center">
  <img src="assets/app4.jpg" width="30%" alt="App Screenshot 5" />
  &nbsp;&nbsp;
  <img src="assets/app5.jpg" width="30%" alt="App Screenshot 6" />
</div>

## 构建方式

```bash
git clone https://github.com/nange/EasyssTun.git
cd EasyssTun
make build
```

首次构建时会自动从 GitHub Release 下载 `libeasyss.aar` 与 `hev-socks5-tunnel.aar` 到 `app/libs/`，无需 NDK。

Windows 下同样可以直接 `make build`（Makefile 会按平台自动选择 wrapper：Windows 上统一经 `cmd /c gradlew.bat` 调用，兼容 cmd.exe、PowerShell 与 Git Bash/MSYS）；若未安装 GNU Make，在 PowerShell/cmd 中执行 `.\gradlew.bat assembleDebug` 即可。

也可直接在Release页面下载编译好的APK文件。

## Nightly 构建

仓库提供仅手动触发、且只允许在 `main` 上运行的 Nightly Release：在 GitHub Actions 中运行 `Nightly` workflow，它会构建该次运行原始提交的签名 `release` APK，版本名与 tag 为 `{versionName}-nightly.{run_number}`，并发布为 GitHub Pre-release。

- nightly 不修改 `version.properties`，也不增加 `versionCode`；与正式版共用包名和签名，是供手动安装的预发布版本，不提供 nightly 自动更新。
- 重跑会继续构建原提交；如果目标 tag 已指向其他提交，工作流会失败，不会覆盖已有 Release。
- nightly 客户端检查正式版时，同基线且 `versionCode` 相同的正式版按已是最新处理；下一正式版的 `versionCode` 增长后仍会正常提示。
- 正式版客户端通过 `/releases/latest` 检查更新，不会收到 pre-release。不要把 nightly 改成普通 Release，也不要把 `-nightly.` 后缀用于正式版本。

## 应用内更新

App 内置更新检查，无需再到 Release 页面手动找包：

- 首页统计卡片下方有「软件更新」模块，显示当前版本；启动时自动检查一次 GitHub Release（24 小时内不重复检查，可在该模块关闭自动检查），发现新版本会弹窗展示版本号与更新说明，也可以手动「检查更新」。
- 点「下载并安装」后，APK 会下载到应用缓存目录并校验大小与 SHA-256，然后交给系统安装器。首次使用需要在系统设置中允许 EasyssTun「安装未知应用」。
- 更新包必须与已安装版本使用同一签名 key，否则系统会拒绝覆盖安装（换过签名或自行改包时请到 Release 页面手动安装）。
- VPN 已连接时，检查与下载会优先走 libeasyss 的本地 HTTP 代理，代理不可用时回退直连；安装会关闭 App 并断开当前 VPN，装完重新打开即可。
- 调试构建（包名 `.debug`）不启用更新功能。

> 维护者注意：应用内更新依赖 Release 资产命名 `EasyssTun_v{versionName}_{versionCode}_{abi}_{variant}_{yyyyMMdd}.apk`、tag 与 `versionName` 一致、`versionCode` 递增，且正式通道 Release 不能标记为 pre-release/draft；nightly 必须发布为 pre-release，且 tag 不带 `v` 前缀。详见 `AGENTS.md` 的「应用内更新」约定。

## 升级 tun2socks

hev-socks5-tunnel（tun2socks）以预编译 AAR 形式引入，版本由 `version.properties` 中的 `hevSocks5TunnelVersion` 锁定。升级步骤：

1. 到上游 [heiher/hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel) 的 Releases 页面确认新版本已包含 `hev-socks5-tunnel.aar` 资产（上游自 `2.18.0` 起官方构建 AAR，无需 fork）。
2. 更新本仓库 `version.properties` 中的 `hevSocks5TunnelVersion` 为上游 tag（如 `2.18.0`）。
3. 删除本地 `app/libs/hev-socks5-tunnel.aar`，下次构建自动重新下载。
4. 上游 AAR 必须带 `classes.jar`（绑定类 `hev.htproxy.TProxyService`），否则 Kotlin 编译期即失败；JNI 契约由 `TProxyJniContractTest` 守护。
