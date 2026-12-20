# 后期构建（Post-build）：源码仓干净，完整客户端打进启动器

## 目标

- 源码仓库只放 GZL 自有代码（`src/steel`、`src/launcher`、补丁脚本、文档），**不包含** Minecraft/Forge/YWZJ/RVP/SnAssets/wtarmor 等任何第三方源码或二进制。
- 完整客户端（MC/Forge/Mod/资源包/光影/配置/我们的补丁）在构建阶段生成，并**嵌入启动器 app**（`Contents/Resources/game/`）；发布物为“启动器完整包”，下载解压后只有一个 `钢铁战役启动器.app`，首次打开自动安装到 `~/Library/Application Support/GZL/BattleOfSteel`，随后启动游戏。

## 流程

1. 准备干净客户端目录（基础 MC/Forge/各 Mod/光影/资源包 + 我们的补丁；清理个人数据/工具/日志/备份；见 `docs/RELEASE.md` 与 `src/launcher/package_embedded.sh`）。
2. 运行 `src/launcher/package_embedded.sh <干净客户端目录> <输出目录> <版本>`：
   - 先 `build.sh` 构建小体积启动器；
   - 把干净客户端复制到 `钢铁战役启动器.app/Contents/Resources/game/`；
   - 重新 ad-hoc 签名；
   - 用 Python zipfile 以 UTF-8 文件名打 zip（启动器 app 名含中文），按 1.8 GiB 分卷，生成 `SHA256SUMS.txt`；
3. 上传分卷到 GitHub Releases（单卷 ≤2 GiB，满足限制）；源码仓库不需要上传客户端文件。

## 启动器行为（`LauncherApp.swift`）

- 启动时按以下顺序定位游戏目录：
  1. `STEEL_GAME_DIR`（开发/调试）；
  2. 启动器所在目录（旁边有 `launch_title.sh` 且有 `libraries/`，开发机布局）；
  3. 固定回退 `/Users/seavont/Desktop/钢铁战役`（开发机）；
  4. 若 app 内嵌 `Contents/Resources/game`：使用/安装到 `~/Library/Application Support/GZL/BattleOfSteel`；
- 首次运行或内嵌版本与已安装版本不一致：显示“安装并启动”，点击后 `rsync -a --delete` 把内嵌客户端同步到安装目录，**保留** `saves/`、`logs/`、`options.txt`、`config/gzl_remember.txt`、`config/steel_username.txt`、`config/steel_profile.json`、`config/launcher.json`、`config/steel_lineup.txt`；完成后自动启动。
- 安装目录可通过环境变量 `STEEL_MANAGED_DIR` 覆盖（测试用）；`STEEL_FORCE_EMBEDDED=1` 强制走内嵌安装路径；`STEEL_AUTO_INSTALL=1` 用于自动化测试。
- 完整包内嵌 Temurin 17 JRE 于 `runtime/`（GPLv2+Classpath）；启动脚本优先 `runtime/bin/java`。源码仓库不含 JRE 二进制，仅发布包携带。
- 启动脚本在安装目录中按自身位置定位 `GAME_DIR`；启动器传入 `STEEL_XMS/STEEL_XMX`、`STEEL_LAUNCHER=1`。

## 与“直接解压版”的关系

- `启动器完整包/`：推荐发布物（启动器内嵌客户端，自动安装/更新）。
- 根目录的 `BattlesOfSteel-client-v1.3.23.zip.part*`：等价完整客户端直接解压版（备用/调试）。
- 两者内容一致；源码仓库均不含任何第三方源码或二进制。

## CI / 自托管说明

- 需要一份干净基础客户端（构建原料）。可以放 R2/OSS/自有服务器/网盘直链或自托管 runner 本机；Actions 的 macOS arm64 runner 磁盘约 14GB，5GB 基础包 + 3.8GB 中间 zip + 分卷可能吃紧，建议：自托管 M4 runner、流式 zip→split，或只在 runner 上做补丁构建/上传、分卷在本地完成。
- 公开 Release 无 GZL 登录门槛；需要登录下载时，把分卷放 R2/自有服务器，网站登录后发签名链接（源码仓库可保持私有/公开）。
