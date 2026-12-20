# 构建与版本流程（参考）

> 构建依赖 MC 1.20.1 / Forge 47.4.29 / YWZJ 0.6.2.1 / RVP 1.0.0_preview_0.6.2.1 / SnAssets 1.0.3 / wtarmor 1.0.0 的合法副本；本仓库不提供这些文件。
> 原始开发环境：macOS arm64（Apple M4 Pro）、JDK 17、Xcode Command Line Tools（swiftc）。

## 1. 运行环境准备

1. 准备一个可运行的 Forge 1.20.1 客户端目录（`libraries/`、`assets/`、`mods/`、`versions/`、`options.txt` 等）。
2. 安装上述 Mod 与光影/资源包到对应目录。
3. 安装 JDK 17（脚本会自动寻找 `runtime/bin/java`、`jdk-17.0.2.jdk`、`temurin-17` 或 `java_home -v 17`）。

## 2. 编译客户端改造代码（`src/steel/`）

参考 `patches/build_steel.sh`：它从 `launch.sh` 提取依赖 jar，将 `src/steel/*.java` 编译到临时目录，并把 `.class` 写回：

- `steel/client/*.class` → `libraries/net/minecraft/client/.../client-...-srg.jar` 与 `forge-client.jar`
- `libraries/net/minecraft/...` 的 UI 类 → 同上（`net/minecraft/client/gui/screens` 等）
- `org/ywzj/vehicle/mixin/client/Steel*.class` → `mods/ywzj_vehicle-...jar`，并同步 `mixins.ywzj_vehicle.json` 的 `client` 列表

最小 classpath（开发时实际使用）：

```
/tmp/steelclasses
libraries/com/google/code/gson/gson/2.10.1/gson-2.10.1.jar
libraries/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar
$(cat /tmp/cp120.txt)                       # 从 launch.sh 的 -cp 提取
mods/ywzj_vehicle-1.20.1-0.6.2.1.jar
mods/ywzj_rvp-1.20.1-1.0.0_preview_0.6.2.1-full.jar
mods/SnAssets-1.0.3.jar
mods/wtarmor-1.0.0.jar
```

注意：
- `SteelWindowMixin` 已废弃（Mixin 不允许在构造器 HEAD 注入，会导致启动崩溃），不要加回。
- `ywzj_vehicle` 内 mixin 配置 `mixins.ywzj_vehicle.json` 中 `client` 列表包含 `SteelHeliCollectiveMixin`、`SteelThermalPerfMixin` 等；修改 mixin 后需同步改包内配置。
- 资源/语言字符串（如总距键标签）写在 `mods/ywzj_vehicle` 的 `assets/ywzj_vehicle/lang/zh_cn.json` 与 `en_us.json`。

## 3. 构建哈希与版本号

`GzlGateway.buildHash()` 的哈希覆盖以下 5 个类的 `.class` 文件内容（按固定顺序拼接 `类名\nSHA256(class)\n` 再取 SHA256）：

```
steel/client/GzlGateway.class
steel/client/GzlLoginScreen.class
steel/client/Profile.class
steel/client/BattleStarter.class
steel/client/BattleHud.class
```

更新流程：
1. 修改 `GzlGateway.CLIENT_VERSION`（如 `"1.3.23"`）；
2. 重新编译 `GzlGateway`、`GzlLoginScreen`（注意 `GzlLoginScreen` 中引用了 `CLIENT_VERSION` 编译期常量，必须一起重编，否则登录页仍显示旧版本号）；
3. 计算新哈希；
4. 同步 `config/steel_client_version.txt`（两行：版本号 / 哈希）——启动器读它显示本地版本；
5. 更新网站/服务端 `server/client_version.json`（version / buildHash / allowedBuildHashes / notes）并同步 `server/config.example.json`；
6. 发布新客户端分卷（见 `docs/RELEASE.md`）。

## 4. 构建启动器

```bash
cd src/launcher
./build.sh
```

`build.sh` 会用 `swiftc` 编译 `LauncherApp.swift`（AppKit + WebKit），打包 `钢铁战役启动器.app`，把界面 `ui/index.html` 放入 `Contents/Resources/ui/`，并复制到游戏目录、在桌面建立快捷方式。需要 Xcode Command Line Tools（`swiftc` 可用）。

- 启动器读取游戏目录：优先 `Bundle.main.bundleURL.deletingLastPathComponent()`（应用放在游戏目录内时自动识别），否则回退到 `/Users/seavont/Desktop/钢铁战役` 或当前目录。
- 图标由 `make_icon.py` 生成（需要 Pillow；可用 DSH 内置 Python 或系统安装 Pillow 后运行）。
- 调试快照：`SteelLauncher --snapshot /tmp/snap.png --page home|settings|updates [--click '#res-btn']`（不弹前台窗口，适合改 UI 时自检）。

## 5. 启动脚本

`launch_title.sh`（WineMetalGL 加速）、`launch_title_apple.sh`（OpenGL 兼容）均为**可移植脚本**：

- 通过脚本所在目录自动定位 `GAME_DIR`；
- 自动探测 `$GAME_DIR/runtime/bin/java` → 系统 JDK 17 → `java`；
- 支持环境变量 `STEEL_XMS` / `STEEL_XMX`（启动器传入内存设置）、`STEEL_JAVA`（指定 java 路径）、`STEEL_PROFILE`（profile 脚本）；
- 不再硬编码 `/Users/seavont/...` 路径。

如果新增需要写回 jar 的类，请保持 `tools/build_steel.sh` 与上述路径一致（或直接在开发环境按第 2 步手工编译）。
