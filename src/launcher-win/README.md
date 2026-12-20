# 钢铁战役 Windows 启动器（Java Swing）

- 入口：`SteelLauncher.java`；无第三方依赖，编译为 `SteelLauncher.jar`；Windows 包中由 `启动钢铁战役.bat` 用内置 JRE 启动（`javaw.exe -jar SteelLauncher.jar`）。
- 功能：启动/结束游戏（调用同目录 `launch.ps1`）、检查更新、在线人数、账号显示、启动设置（内存 4–16GB / 全屏 / 全屏分辨率 / 自动检查更新；写入 `config/launcher.json` 与 `options.txt`）、更新日志、运行日志。
- 版本号每次刷新：读取 `config/steel_client_version.txt`，避免长时间运行后显示旧版本（例如 1.3.22 而实际 1.3.23）。
- 不包含“打开游戏目录”按钮；账号登录仍在游戏内完成。
- 构建：`./build.sh`（需要 JDK 17；`--release 17` 字节码，Windows JRE 可直接运行）。
- 离线预览快照（开发用，不启动游戏）：`java -Djava.awt.headless=true -cp build SteelLauncher --snapshot out.png --page home|settings|updates`。
- 注意：`launch.ps1` 仅在 Windows 上有效；在 macOS 上只用于 UI 预览。
