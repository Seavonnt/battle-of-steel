# 钢铁战役 · 启动器与游戏本体分离版（v1.3.23）

文件放在服务器的 `GZL index/downloads/`，由现有 `https://frp-net.com:13522` 静态服务提供；**不需要开新端口**。
`server/server.py` 已改为大文件流式发送 + Range 断点续传（不再把 3.5 GB 整个读进内存）；部署后需要重启 GZL 服务。

## 文件与直链

| 平台 | 用途 | 文件 | 直链 |
|---|---|---|---|
| macOS | 启动器（约 0.6 MB） | `mac/BattleOfSteel-macos-launcher-v1.3.23.dmg` | `https://frp-net.com:13522/downloads/mac/BattleOfSteel-macos-launcher-v1.3.23.dmg` |
| macOS | 游戏本体（约 3.5 GB） | `mac/BattleOfSteel-game-macos-v1.3.23.zip` | `https://frp-net.com:13522/downloads/mac/BattleOfSteel-game-macos-v1.3.23.zip` |
| Windows | 启动器（约 46.5 MB，含运行环境） | `win/BattleOfSteel-win-launcher-v1.3.23.zip` | `https://frp-net.com:13522/downloads/win/BattleOfSteel-win-launcher-v1.3.23.zip` |
| Windows | 游戏本体（约 3.6 GB，不含启动器/运行环境） | `win/BattleOfSteel-game-win-v1.3.23.zip` | `https://frp-net.com:13522/downloads/win/BattleOfSteel-game-win-v1.3.23.zip` |

校验：`SHA256SUMS.txt`、`manifest.json`。

## 行为

- 启动器不含游戏本体；首次打开检测不到游戏时，点“下载并安装游戏”，自动从上面的服务器直链下载、校验 SHA256、解压到：
  - macOS：`~/Library/Application Support/GZL/BattleOfSteel`（可在启动设置更改）
  - Windows：`%LOCALAPPDATA%\GZL\BattleOfSteel`（可在启动设置更改游戏目录）
- 游戏本体也可以手动下载 zip 解压到安装目录；启动器每 2 秒检测，发现即可启动。
- 更新时保留 `saves/`、`options.txt`、`config/` 里的账号/个人配置、`logs/`；启动器与游戏可分别删除/更新。
- macOS 启动器默认 Metal 加速（WineMetalGL）/ OpenGL；Windows 启动器默认 DirectX 12，可切 DirectX 11 / OpenGL（APIRender）。
- 这是后期构建拆分：从现有完整包/客户端目录解出游戏本体重新打包，未重新编译游戏 jar。

## 部署

把整个 `GZL index`（至少 `downloads/`、`battle-of-steel.html`、`game.css`、`server/server.py`）同步到远程服务器 `/Users/evan/Desktop/GZL index/`，然后重启 GZL 服务（`server/stop.sh` → `server/start.sh` 或你的 `开服.command`）。
`downloads/` 约 7.4 GB，请确认服务器磁盘空间；带宽由服务器承担。旧的 GitHub Release（分卷/在线安装器）保留作备选。
