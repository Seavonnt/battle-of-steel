# 钢铁战役 macOS 在线安装器

- 小体积 DMG（单文件，约 0.5 MB）：`BattleOfSteel-macos-installer-v1.3.23.dmg`。
- 安装时自动从 GitHub Release v1.3.23 下载 `BattleOfSteel-launcher-v1.3.23.zip.partaa/.partab`（约 3.5 GB），校验分卷与合并 zip 的 SHA256，`ditto` 解压后把 `钢铁战役启动器.app` 安装到 `/Applications`（不可写时回退 `~/Applications`），去掉 quarantine 并启动。
- 不是全离线包：首次安装需联网；离线包（DMG 3 分卷 / ZIP 2 分卷）仍保留在 Release。
- 构建：`./build.sh`（需 Xcode 命令行工具 / Swift；依赖 AppKit、WebKit、CryptoKit）。
- 预览：`--snapshot out.png --phase idle|downloading|done|failed|existing`。
- 测试钩子（不暴露 UI）：`STEEL_INSTALLER_TEST_ZIP=/path/test.zip`（跳过下载直接解压安装）、`STEEL_INSTALLER_TEST_PARTS=url1,url2` + `STEEL_INSTALLER_TEST_SIZES=…`（本地 HTTP 测试下载合并）、`STEEL_INSTALLER_TEST_SKIP_HASH=1`、`STEEL_INSTALLER_APPS_DIR=/tmp/apps`、`STEEL_INSTALLER_HIDDEN=1`、`STEEL_INSTALLER_AUTO_INSTALL=1`、`STEEL_INSTALLER_NO_LAUNCH=1`。
- 发布信息硬编码在 `InstallerApp.swift`（part 大小/哈希、zip 哈希与 Release 版本）；版本更新时需同步 `baseURL`、分卷信息，并重新构建 DMG。
