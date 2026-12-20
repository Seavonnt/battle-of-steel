# Windows 版打包（JAR 本体 + BAT 启动）

Windows 版不重写游戏逻辑，也不包含 macOS 启动器；直接复用同一套 Java jar（client-srg.jar / forge-client.jar / ywzj_vehicle.jar 等）与资源/Mod/光影，加 Windows 启动脚本与内置 Windows JRE。

## 打包步骤（在 macOS 上即可完成，产物为 Windows zip）

1. 取干净客户端目录（与启动器完整包同一 payload；见 `docs/RELEASE.md`、`docs/POST_BUILD.md`）。
2. 移除 macOS 专用部分：`runtime/`（macOS JRE）、`winemetalgl/`、`launch*.sh`、`钢铁战役启动器.app`、`启动钢铁战役.command`。
3. 放入 **Temurin 17 Windows x64 JRE** 到 `runtime/`：
   - 来源：Tsinghua Adoptium mirror：`https://mirrors.tuna.tsinghua.edu.cn/Adoptium/17/jre/x64/windows/`
   - 解压 `OpenJDK17U-jre_x64_windows_hotspot_17.0.21.1_2.zip`，把 `jdk-17.0.21.1+2-jre/` 作为 `runtime/`；`runtime/bin/java.exe` 必须存在。
4. 从 classpath 里的 LWJGL 3.3.1 x64 natives jar（`lwjgl`, `lwjgl-glfw`, `lwjgl-opengl`, `lwjgl-openal`, `lwjgl-stb`, `lwjgl-jemalloc`, `lwjgl-tinyfd` 的 `-natives-windows.jar`）提取 `.dll` 到 `versions/钢铁战役/natives-windows/`（7 个 DLL）。
5. 生成 `launch-cp.txt` / `launch-mp.txt`：从 `launch_title.sh` 展开的 `-cp` / `-p` 参数，去掉游戏目录前缀后转成 Windows 相对路径（`/`→`\`，一行一个）。
6. 放入启动脚本与启动器：
   - `launch.ps1`（UTF-8 **BOM**，Windows PowerShell 5.1 才能正确读中文；用 `$PSScriptRoot` 定位目录；读 `runtime\bin\java.exe`；读 `launch-cp.txt`/`launch-mp.txt` 拼 `;` classpath；用参数数组调用 Java，规避 cmd 8191 字符限制——classpath 约 8.8KB）；
   - `SteelLauncher.jar`（`src/launcher-win/SteelLauncher.java`，Java Swing 启动器；`./build.sh` 构建）；
   - `启动钢铁战役.bat` / `start.bat` / `SteelLauncher.bat`：用 `runtime\bin\javaw.exe -jar SteelLauncher.jar` 启动启动器；启动器再调用 `launch.ps1` 启动游戏；
   - `direct_start.bat`：直接调用 `launch.ps1`（启动器异常时的兜底）；
   - `README-Windows.txt`。
7. `options.txt`：`fullscreen:true`，移除 `fullscreenResolution`（Windows 由显示器决定；游戏内设置可改）。
8. 打 zip（Python zipfile，UTF-8 文件名；顶层 `钢铁战役/`），按 1.8 GiB 分卷；生成 `SHA256SUMS-windows.txt` / manifest；上传 GitHub Release。
9. 安装辅助：`merge_and_unzip.bat`（`copy /b` 合并 + PowerShell `Expand-Archive`）随 Release 提供。

## Windows 启动参数差异

- 去掉 macOS 专用：`-Xdock:*`、`-Dapple.*`、`-XstartOnFirstThread`、`-Dorg.lwjgl.glfw.libname`、`-Dorg.lwjgl.opengl.libname`、`-javaagent:*wmgl*`、`natives-macos-arm64` 路径。
- 保留 Forge/MC 参数、`--launchTarget forgeclient` 等；`-Djava.library.path`/`jna.tmpdir`/`SharedLibraryExtractPath`/`io.netty.native.workdir` 指向 `versions\钢铁战役\natives-windows`。
- 默认内存 `-Xms4G -Xmx8G`，支持 `STEEL_XMS` / `STEEL_XMX`。
- Windows 用原生 OpenGL；`AcceleratedRendering-Turned` 可保留；`winemetalgl` 不参与。

## 验证状态

- 已在 macOS 上完成：Windows JRE 解压与 `java.exe` 存在性、7 个 x64 DLL 提取、classpath/module path 生成（109 / 8 条）、PS1 UTF-8 BOM、zip 内启动脚本/资源检查。
- 启动器已在本机以 Java 17 headless 快照渲染验证 UI（home/settings/updates），并通过 `--release 17` 编译；尚未在真实 Windows 机器上做启动/登录/渲染/帧率验证；首次真机测试请附 `logs\latest.log` 与 `hs_err_pid*.log`（如有）。

## 渲染后端（Metal / DX11 / DX12）

- macOS：WineMetalGL（Metal 转译，默认）/ OpenGL 回退；Apple Silicon + Forge 1.20.1 无原生 Metal 渲染器，Mercury 等同样基于 WineMetalGL。
- Windows：APIRender（`mods/apirender-5.0.0r.jar`，Forge 1.20.1 通用，LGPL-3.0-only）提供 DirectX 12 / DirectX 11 / Vulkan；启动器在 `config/dx12gl/config.properties` 写 `enabled=true` 与 `api=dx12|dx11|opengl`；DX12 支持光影，DX11 不支持光影；首次使用 DX 需启动两次；失败回退 OpenGL。
