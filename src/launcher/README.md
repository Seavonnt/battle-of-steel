# 钢铁战役启动器

macOS 原生启动器（AppKit + WKWebView），替代原来的 `启动钢铁战役.command`。

## 使用

- 桌面双击 **钢铁战役启动器.app**（指向 `钢铁战役/钢铁战役启动器.app`）
- 或直接打开 `钢铁战役/钢铁战役启动器.app`

启动器功能：

- **启动游戏**：调用 `launch_title.sh`（WineMetalGL 渲染加速）；运行中可「结束游戏」
- **自动检测游戏进程**：从其它入口启动的游戏也会显示为「游戏运行中」
- **版本检查**：读取 `config/steel_client_version.txt`，连接 GZL 网关 `/api/game/client/version` 比较版本与构建哈希；有新版本时显示更新提醒与下载入口
- **在线状态**：`/api/game/online`，显示当前在线人数与玩家名
- **账号**：读取 `config/steel_username.txt` 显示 GZL 账号；登录仍在游戏内完成（不保存/不读取密码）
- **启动设置**：
  - 运行内存（4–16 GB）、启动时自动检查更新
  - **渲染方式**：`WineMetalGL`（本地已适配，默认） / `OpenGL`（兼容回退）
  - **显示**：全屏显示开关 + **全屏分辨率**下拉（自动枚举当前显示器分辨率，取每个分辨率最高刷新率；下拉菜单在底部会自动向上展开，避免被面板/窗口裁切）；启动前写入 `options.txt` 的 `fullscreen` / `fullscreenResolution`，下次启动生效。选择分辨率会自动开启全屏
  - 配置保存在 `config/launcher.json`
- 已按要求移除「打开游戏目录」按钮（主页与设置页均移除）
- **运行日志**：捕获游戏标准输出/错误，支持复制、自动滚动
- **更新日志**：显示服务端下发的最新版本说明

## 文件

```
tools/launcher/
  LauncherApp.swift     AppKit 窗口 + WKWebView + 游戏进程/网络桥接
  ui/index.html         界面（HTML/CSS/JS，含 SVG 坦克与动画）
  build.sh              编译、打包 .app、安装到游戏目录并创建桌面快捷方式
  make_icon.py          生成 AppIcon.icns（需 Pillow，使用 DSH 内置 Python）
  Info.plist            应用元数据（bundle id: com.gzl.steel.launcher）
  preview-home.png      界面预览（主页）
  preview-settings.png  界面预览（启动设置）
  preview-updates.png   界面预览（更新日志）
```

重新构建：

```bash
cd "/Users/seavont/Desktop/钢铁战役/tools/launcher"
./build.sh
```

## 后期构建：启动器完整包（把客户端打进启动器）

```bash
# 先按 docs/RELEASE.md 生成干净客户端目录（默认 /tmp/steel_client_release/钢铁战役）
./package_embedded.sh "/tmp/steel_client_release/钢铁战役" "/Users/seavont/Desktop/钢铁战役-发布/启动器完整包" 1.3.23
```

- 生成 `BattleOfSteel-launcher-v1.3.23.zip.partaa/partab`（每个 ≤1.8 GiB）与 `SHA256SUMS.txt`
- 启动器 app 内含 `Contents/Resources/game/` 完整客户端；首次打开/版本变化时自动安装到 `~/Library/Application Support/GZL/BattleOfSteel`（保留存档、options、账号配置）
- 源码仓库仍只含自有代码；MC/Forge/Mod/资源/光影只作为构建原料在打包阶段放入启动器
- 可用环境变量调试：`STEEL_FORCE_EMBEDDED=1`、`STEEL_MANAGED_DIR=/tmp/xxx`、`STEEL_AUTO_INSTALL=1`

## 说明 / 待办

- 当前更新流程是「检查版本 → 展示说明 → 打开下载页」；网站下载链接还是占位（`battle-of-steel.html#download`），等真实客户端安装包/更新源确定后，可在启动器内做自动下载、校验、解压替换。
- 账号登录目前由游戏内 `GzlLoginScreen` 完成；如果要做启动器内登录，需要接入 GZL 网关 challenge/login/签名流程。
- 启动器 UI 用系统 WebKit 渲染，修改 `ui/index.html` 后重新运行 `./build.sh` 即生效。
- 调试预览（不弹前台窗口、不影响正在运行的游戏）：

```bash
'/Users/seavont/Desktop/钢铁战役/钢铁战役启动器.app/Contents/MacOS/SteelLauncher' \
  --snapshot /tmp/snap.png --page home
# page: home | settings | updates
```

- 每次游戏版本升级时，同步更新 `config/steel_client_version.txt` 的两行内容（版本号 / 构建哈希），启动器的本地版本判定才会准确。
