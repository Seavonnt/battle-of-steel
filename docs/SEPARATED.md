# 钢铁战役 · 启动器与游戏本体分离版（v1.3.23）

官网：<https://frp-net.com:13522/battle-of-steel.html#download>（只下载启动器；游戏本体由启动器首次运行自动安装）。
下载节点：**ModelScope 魔搭** 数据集 `Seavont/battleofsteel`（公开；匿名可直接下载）。
直链格式：`https://www.modelscope.cn/datasets/Seavont/battleofsteel/resolve/master/<文件名>`。

## 文件

| 平台 | 用途 | 文件 | 大小 |
|---|---|---|---|
| macOS | 启动器 | `BattleOfSteel-macos-launcher-v1.3.23.zip`（备选 `.dmg`） | 约 0.6 MB |
| macOS | 游戏本体 | `BattleOfSteel-game-macos-v1.3.23.zip` | 约 2.7 GB |
| Windows | 启动器（含运行环境） | `BattleOfSteel-win-launcher-v1.3.23.zip` | 约 46 MB |
| Windows | 游戏本体 | `BattleOfSteel-game-win-v1.3.23.zip` | 约 2.8 GB |

校验：`SHA256SUMS.txt`、`manifest.json`。

## 启动器账号（本次新增）

- 启动器左下角账号卡片可登录 GZL 账号（邮箱/用户名 + 密码，调用官网同一套验证；`POST /api/auth/launcher/login`）。
- 支持保存多个账号并随时切换；不保存密码；只保存会话 token。
- 登录后启动器写 `<gameDir>/config/steel_launcher_session.json`，游戏启动时自动登录（`POST /api/game/gateway/launcher_login`），不再显示游戏内登录界面。
- 退出/删除当前账号会删除 session 文件；游戏恢复登录界面。切换账号后重新启动游戏生效。
- **必须同步更新 `server/server.py` 并重启 GZL 服务**，否则启动器登录接口为 404。详见 `../账号登录说明.md`。

## 部署

1. 服务端：把 `server/server.py` 覆盖到远程 `/Users/evan/Desktop/GZL index/server/server.py`，重启 GZL 服务。
2. 下载文件：已上传到 ModelScope `Seavont/battleofsteel`；本地 `GZL index/downloads/` 为备份。
3. 官网 HTML 已切到 ModelScope 直链（顶部/首屏/下载区按钮直接下载启动器）。
