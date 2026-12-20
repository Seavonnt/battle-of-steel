钢铁战役 / Battle of Steel · Windows 版 v1.3.23
================================================

运行环境：Windows 10/11 x64（64 位）

启动方式
--------
1. 把整个压缩包解压到任意目录（建议路径不含特殊符号；中文路径可用）。
2. 双击「启动钢铁战役.bat」（或 start.bat / SteelLauncher.bat）——这会打开启动器。
3. 在启动器里点击「启动游戏」；游戏内用 GZL 账号登录。

启动器功能
----------
- 启动游戏 / 结束游戏、检查更新、更新日志、在线人数、账号显示
- 启动设置：运行内存（4–16 GB）、全屏显示、全屏分辨率、启动自动检查更新
- 启动器会自动写入 options.txt 的 fullscreen / fullscreenResolution，再调用 launch.ps1 启动游戏
- 不提供“打开游戏目录”按钮；账号登录仍在游戏内完成

说明
----
- 本包为「JAR 本体 + BAT 启动」：内含 Minecraft 1.20.1 / Forge 47.4.29 /
  YWZJ / RVP / 资源包 / 光影 / 配置、内置 Temurin 17 JRE（runtime/），以及
  SteelLauncher.jar（Java 启动器）。
- 不需要安装 Java/JDK；BAT 自动使用 runtime\bin\javaw.exe。
  如删除 runtime/，则尝试系统 JDK 17（或设置 STEEL_JAVA 指向 java.exe）。
- 如启动器打不开，可运行 direct_start.bat 直接启动游戏，或在 cmd 运行 start.bat 查看报错；
  也可查看 logs\latest.log。
- Windows 版不走 WineMetalGL（macOS 专用）；使用原生 OpenGL 渲染，
  保留 AcceleratedRendering、Embeddium、Oculus、BSL 光影等。
- 默认内存 -Xms4G -Xmx8G；可通过环境变量 STEEL_XMS / STEEL_XMX 覆盖。
- 存档/配置在游戏目录内：saves/、config/、options.txt。
- 当前版本：1.3.23；服务端 client_version.json 需匹配。
- 完整客户端含 Minecraft/Forge/第三方 Mod 与光影/资源包，仅限合规分发。
