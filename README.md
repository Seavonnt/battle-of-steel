# 钢铁战役 / Battle of Steel — 自有源码包（v1.3.23）

本仓库只包含 **GZL 自己编写/修改的源码**：

- 客户端改造代码：`src/steel/`（Java，Mixin/界面/账号网关/AI/战斗逻辑等）
- 启动器：`src/launcher/`（AppKit + WKWebView + HTML/CSS/JS；含 `package_embedded.sh` 后期构建脚本，可把干净客户端打进 `Contents/Resources/game/`）
- 自有补丁工具：`patches/`（`Patch*.java`、构建/导入参考脚本）
- 启动器游戏安装路径：macOS 完整包可在“启动设置”更改/恢复安装目录（迁移现有游戏；默认 `~/Library/Application Support/GZL/BattleOfSteel`）；实现见 `src/launcher/LauncherApp.swift` 的 `chooseInstallPath/applyInstallPath` 与 `src/launcher/ui/index.html`
- macOS 在线安装器：`src/installer/`（小体积 DMG；自动下载 Release 分卷并安装 `钢铁战役启动器.app`；`build.sh` 构建）
- Windows 在线安装器：`src/win-installer/`（`SteelWinInstaller.java`，Swing 安装器；下载 Release 分卷 → 校验 → 解压 → 安装到目录；`安装钢铁战役.bat` 启动；安装器 zip 含内置 JRE）
- Windows 启动脚本与启动器：`src/windows/`（`launch.ps1`、`启动钢铁战役.bat`、`direct_start.bat`、`README-Windows.txt`）与 `src/launcher-win/`（`SteelLauncher.java`，Java Swing 启动器，`SteelLauncher.jar` 由 `build.sh` 构建）
- 第三方渲染层：`third_party/winemetalgl/`（WineMetalGL，LGPL-3.0-or-later，按其许可证要求附带源码；其中 `Game Specific Patched Files/Minecraft (Java Edition)/` 是 WineMetalGL 上游的 Minecraft 粘合层，不是 Minecraft 本体源码）

**不包含、也不会包含**：

- Minecraft 1.20.1 客户端、Forge 47.4.29 的任何源码或二进制；
- YWZJ Vehicle / YWZJ RVP / SnAssets / wtarmor 等任何第三方 Mod 的源码或二进制；
- BSL、Optimum Realism、Dramatic Skys、AcceleratedRendering、Embeddium、Oculus 等第三方光影/资源包/Mod 的文件；
- 完整可执行客户端、游戏存档、密钥/账号配置（完整版作为 GitHub Releases 发行包单独发布，当前为 2 个 ≤2 GiB 分卷，见 `发布说明.md`）。

> 因此，**仅凭本仓库无法直接编译出可运行的客户端**；需要自行准备上述 MC/Forge/Mod 的合法副本（构建原料），再用 `src/launcher/package_embedded.sh` 把干净客户端打进启动器。完整客户端请从 Releases 下载“启动器完整包”。

## 目录结构

```
src/steel/          客户端改造源码（编译进 client-srg.jar / forge-client.jar / ywzj_vehicle.jar）
src/launcher/       原生 macOS 启动器（Swift + HTML/CSS/JS，含 build.sh、make_icon.py、Info.plist）
patches/            自有 Patch*.java 与构建/导入参考脚本
third_party/winemetalgl/  WineMetalGL 源码与许可证（LGPL-3.0-or-later；完整客户端使用其编译产物）
docs/BUILD.md       构建与版本发布流程
docs/POST_BUILD.md  后期构建：把客户端打入启动器（完整包）
docs/RELEASE.md     完整客户端分卷、校验与 GitHub Release 发布流程
docs/ARCHITECTURE.md 改造内容与模块说明
docs/WINDOWS.md     Windows 版（JAR 本体 + BAT/PowerShell 启动）打包说明
docs/SEPARATED.md   启动器与游戏本体分离版：ModelScope 下载节点、启动器自动下载游戏
 docs/ACCOUNT-LOGIN.md 启动器内 GZL 账号登录、多账号切换、游戏免登录协议与部署说明
src/postbuild/      后期构建脚本：从完整包解压重组出 launcher / game
```

## 版本与完整性

- 当前版本：`v1.3.23`（完整客户端约 3.5 GiB 分卷，解压约 5.2 GiB，另见 Releases）
- 构建哈希：`7dbb4bcc05fd04f0f157808d2a0dd45aa70960b35f891a66f004fffa9a476f3d`
- 哈希算法见 `docs/BUILD.md`（`GzlGateway.buildHash()`）：覆盖 `GzlGateway`、`GzlLoginScreen`、`Profile`、`BattleStarter`、`BattleHud` 五个类。

## 许可

- 除 `third_party/` 外，本仓库中 GZL 自有代码版权归 GZL 所有，**保留所有权利（All Rights Reserved）**；未经书面许可，不得再分发、商用或用于衍生作品。公开可见不等于开源（详见 `LICENSE`）。
- `third_party/winemetalgl/` 遵循其自身许可证（LGPL-3.0-or-later 等，见目录内 `LICENSE`、`LICENSES/`）。
- 第三方 Mod/光影/资源包/游戏本体不在此仓库，其版权与许可由各自权利人约束；分发完整客户端前请自行确认合规性。

## 安全

仓库不包含任何账号、邮箱、SMTP 授权码、FRP 密钥、`game_api_key`、登录记忆令牌或用户存档；路径已做可移植处理（脚本按自身位置定位游戏目录，自动探测 JDK 17 / 随包 runtime）。
