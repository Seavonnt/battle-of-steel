# 钢铁战役 Windows 版 v1.3.23 · 安装说明

> **推荐：在线安装器（单文件 zip，约 46.5 MB）**
> 下载 `BattleOfSteel-windows-installer-v1.3.23.zip` → 解压 → 双击 `安装钢铁战役.bat` → 打开安装器点“安装”。安装器会自动下载约 3.7 GB 游戏包、校验 SHA256 并安装到 `%LOCALAPPDATA%\GZL\BattleOfSteel`（可在界面更改目录），已有存档/配置会保留；完成后打开目录里的 `启动钢铁战役.bat` 即可。
> 首次安装需要联网（GitHub Releases；访问困难时请先开系统代理），建议预留约 13 GB 空闲空间。
>
> 下面的步骤是**离线完整包**（3 个 zip 分卷）方式。

> Windows 版由「游戏本体 + BAT 启动脚本 + 启动器」组成：不包含 macOS 启动器，不需要另外安装 Java（已内置运行环境）。

## 下载

从 GitHub Release 下载全部文件到同一目录：

- `BattleOfSteel-windows-v1.3.23.zip.partaa`
- `BattleOfSteel-windows-v1.3.23.zip.partab`
- `BattleOfSteel-windows-v1.3.23.zip.partac`
- `merge_and_unzip.bat`
- `README-Windows.txt`、`SHA256SUMS-windows.txt`

## 安装 / 启动

1. 双击 `merge_and_unzip.bat`（或在 cmd 里手动合并）：

```bat
copy /b BattleOfSteel-windows-v1.3.23.zip.partaa + BattleOfSteel-windows-v1.3.23.zip.partab + BattleOfSteel-windows-v1.3.23.zip.partac BattleOfSteel-windows-v1.3.23.zip
```

   然后用 7-Zip / WinRAR / Bandizip 解压 `BattleOfSteel-windows-v1.3.23.zip`，得到 `钢铁战役` 文件夹。

2. 进入 `钢铁战役` 文件夹，双击 **`启动钢铁战役.bat`**（或 `start.bat` / `SteelLauncher.bat`）——会打开 **钢铁战役启动器**。
3. 在启动器里点击“启动游戏”；游戏内用 GZL 账号登录。
   启动器支持：检查更新、更新日志、在线人数、运行内存/全屏/全屏分辨率设置、运行日志。

> 启动脚本会使用内置运行环境打开启动器，无需另外安装 Java。
> 启动器打不开时，可运行 `direct_start.bat` 直接启动游戏；或查看 `logs\latest.log`。
> 如果 Windows Defender/SmartScreen 拦截：更多信息 → 仍要运行。

## 环境要求

- Windows 10 / 11 x64（64 位）
- 支持 DirectX 12 的显卡（默认 DX12；不支持时可切 DirectX 11 或 OpenGL）、支持 OpenGL 4.x 的显卡驱动（NVIDIA/AMD/Intel 均可）
- 约 8 GB 空闲磁盘（解压后约 5.2 GB）
- 网络：登录/校验需连接 GZL 网关

## 说明

- 本包内含完整客户端、资源包、光影、配置与启动器；**不含**任何第三方源码（源码见 `BattlesOfSteel-source` 仓库）。
- **渲染方式**在启动器“启动设置 → 渲染方式”选择：
  - **DirectX 12（默认）**：支持光影与更高帧率；
  - **DirectX 11**：不支持光影；
  - **OpenGL**：兼容回退。
  修改后需重启游戏；首次使用 DX11/DX12 请启动两次（第一次仅关闭早期加载窗口）。渲染兼容层为 APIRender（LGPL-3.0-only，thetiranix），启动器启动前会写入 `config/dx12gl/config.properties`；若 DX 初始化失败会自动回退 OpenGL。
- 默认 `-Xms4G -Xmx8G`（可在启动前设置环境变量 `STEEL_XMS` / `STEEL_XMX`，或在 `launch.ps1` 中修改）。
- 存档/配置在 `钢铁战役\saves`、`钢铁战役\config`、`钢铁战役\options.txt`；首次运行为全新配置。
- 当前版本 `1.3.23`；服务端需匹配。
- 启动器源码见 `BattlesOfSteel-source/src/launcher-win`；不包含“打开游戏目录”按钮。
- 性能/光影效果在 Windows 上需真机验证；如遇问题请附 `logs\latest.log`。

## 操作说明（1.3.23 修订）

- W/S 只控制节流阀（直升机为总距），不再叠加俯仰；战斗机若仍出现按 W 抬头，请确认“设置 → 控制”里“上/下”没有和 W/S 绑定到同一键。鼠标瞄准仍控制俯仰。
