# 启动器账号登录 / 多账号切换 / 游戏免登录（v1.3.23）

## 体验

1. 官网下载启动器（macOS/Windows）。
2. 启动器左下角账号卡片：
   - 未登录：点击可输入 **GZL 邮箱或用户名 + 密码** 登录（调用官网同一套密码校验）。
   - 已登录：显示用户名/邮箱；点击可打开账号弹窗：已保存账号列表一键切换、添加其他账号、退出当前账号、删除已保存账号。
   - 支持保存多个账号 token（不保存明文密码）；切换账号无需重新输密码。
3. 启动器把当前账号写入游戏目录 `config/steel_launcher_session.json`；启动游戏时客户端读取它并自动登录，**不再弹出游戏内登录界面**。
4. 启动器未登录/退出当前账号时会删除该 session 文件，游戏回到正常登录界面。
5. 手动游戏内登录仍然可用（兼容旧流程）；启动器切换账号后重启游戏生效。

## 服务端接口（server.py 新增；必须更新并重启服务）

- `POST /api/auth/launcher/login`：`{account, password}` → `{ok, token, expiresAt, account:{username,email,...}}`（调用与官网相同的密码校验/限流/锁定）。
- `POST /api/game/gateway/launcher_login`：`{token, buildHash, clientNonce}` → 网关会话 `{sessionId, sessionKey, expiresAt, account, assets, ...}`；校验 token 对应会话、构建哈希白名单。
- 现有 `/api/game/gateway/*`、`/api/auth/*`、构建哈希白名单均不变。

## 安全说明

- 启动器不保存密码；只保存会话 token（用于免密切换）与用户名/邮箱。
- 游戏目录的 `steel_launcher_session.json` 含会话 token；退出启动器账号时删除；注意不要把游戏目录/启动器账号文件分享给他人。
- 建议后续在 ModelScope 账号设置中重置曾出现在截图里的访问令牌（仅影响数据集上传，不影响玩家）。

## 部署

1. 把本次更新后的 `server/server.py` 覆盖到服务器 `/Users/evan/Desktop/GZL index/server/server.py`，重启 GZL 服务。
2. 重新上传更新后的启动器包与游戏本体包（ModelScope：`Seavont/battleofsteel`），更新 `SHA256SUMS.txt`/`manifest.json`。
3. 玩家更新启动器/游戏后即可使用。
