# 钢铁战役 Windows 在线安装器

- 单文件下载：`BattleOfSteel-windows-installer-v1.3.23.zip`（约 45 MB，含 Windows 运行环境，不需要用户装 Java）。
- 包里：`安装钢铁战役.bat`、`SteelInstaller.jar`、`runtime/`（Temurin 17 Windows x64 JRE）、`安装说明.txt`。
- 双击 `安装钢铁战役.bat` 打开安装器：从 GitHub Release v1.3.23 下载 `BattleOfSteel-windows-v1.3.23.zip.partaa/.partab/.partac`（约 3.7 GB），逐卷/合并校验 SHA256，解压，保留已有 `saves/`、`config/`、`options.txt`、`logs/`，安装到默认 `%LOCALAPPDATA%\GZL\BattleOfSteel`（可在界面更改目录），完成后可打开安装目录并自动启动 `启动钢铁战役.bat`。
- 构建：`./build.sh`（需 JDK 17；`--release 17` 字节码）。
- 预览：`--snapshot out.png --phase idle|downloading|done|failed|existing`。
- 测试钩子：`STEEL_INSTALLER_TEST_PARTS=url1,url2,...` + `STEEL_INSTALLER_TEST_SIZES=…`、`STEEL_INSTALLER_TEST_SKIP_HASH=1`、`STEEL_INSTALLER_APPS_DIR=/tmp/dir`、`STEEL_INSTALLER_HIDDEN=1`、`STEEL_INSTALLER_AUTO_INSTALL=1`、`STEEL_INSTALLER_NO_LAUNCH=1`。
- 更新版本时需同步 `SteelWinInstaller.java` 中的 VERSION/BASE/PARTS/SIZES/HASHES/ZIP_HASH/ZIP_SIZE，并重打安装器 zip 与更新文档。
