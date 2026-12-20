# 钢铁战役 Windows 版 v1.3.23 · 安装说明

> Windows 版按“JAR 本体 + BAT 启动”制作：不包含 macOS 启动器，不需要安装 JDK（内置 Temurin 17 JRE）。

## 下载

从 GitHub Release 下载全部文件到同一目录：

- `BattleOfSteel-windows-v1.3.23.zip.partaa`
- `BattleOfSteel-windows-v1.3.23.zip.partab`
- `merge_and_unzip.bat`
- `README-Windows.txt`、`SHA256SUMS-windows.txt`

## 安装 / 启动

1. 双击 `merge_and_unzip.bat`（或在 cmd 里手动合并）：

```bat
copy /b BattleOfSteel-windows-v1.3.23.zip.partaa + BattleOfSteel-windows-v1.3.23.zip.partab BattleOfSteel-windows-v1.3.23.zip
```

   然后用 7-Zip / WinRAR / Bandizip 解压 `BattleOfSteel-windows-v1.3.23.zip`，得到 `钢铁战役` 文件夹。

2. 进入 `钢铁战役` 文件夹，双击 **`启动钢铁战役.bat`**（或 `start.bat`）。
3. 游戏内用 GZL 账号登录。

> 脚本会优先使用 `runtime\bin\java.exe`（内置 Temurin 17 JRE），无需安装 JDK。
> 如果 Windows Defender/SmartScreen 拦截：更多信息 → 仍要运行；若一闪而过，在 cmd 中运行 `start.bat` 查看报错，或查看 `logs\latest.log`。

## 环境要求

- Windows 10 / 11 x64（64 位）
- 可用 OpenGL 4.x 的显卡驱动（NVIDIA/AMD/Intel 均可）
- 约 8 GB 空闲磁盘（解压后约 5.2 GB）
- 网络：登录/校验需连接 GZL 网关

## 说明

- 本包含 Minecraft 1.20.1、Forge 47.4.29、YWZJ/RVP、资源包、BSL 光影、配置与我们修改过的客户端/载具 jar；
  **不含** 任何 MC/Forge/第三方 Mod 源码（源码见 `BattlesOfSteel-source` 仓库）。
- Windows 版**不使用 WineMetalGL**（macOS 专用）；走原生 OpenGL；保留 AcceleratedRendering、Embeddium、Oculus、BSL 等。
- 默认 `-Xms4G -Xmx8G`（可在启动前设置环境变量 `STEEL_XMS` / `STEEL_XMX`，或在 `launch.ps1` 中修改）。
- 存档/配置在 `钢铁战役\saves`、`钢铁战役\config`、`钢铁战役\options.txt`；首次运行为全新配置。
- 当前版本 `1.3.23`，构建哈希 `7dbb4bcc05fd04f0f157808d2a0dd45aa70960b35f891a66f004fffa9a476f3d`；服务端需匹配。
- 性能/光影效果在 Windows 上需真机验证；如遇问题请附 `logs\latest.log`。
