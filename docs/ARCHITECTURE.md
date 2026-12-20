# 改造内容概览

## 客户端改造（`src/steel/`）

- **GZL 账号与网关**：`GzlGateway`、`GzlLoginScreen`、`Profile`、`ClientUpdate`。邮箱注册/登录、改绑邮箱、找回密码、记住我（仅预填，不自动登录）；用 challenge-response + 签名访问服务端；资产/战绩服务端校验。
- **战斗**：`BattleStarter`（开局、AI 坦克/直升机、队伍、出生推进、AI LOD 按最近敌人、红方卡死传送兜底、受伤统计、区块票据）、`BattleHud`（蓝红击毁进度、倒计时、提示、玩家载具受伤红色边缘光）、`BattleSelectScreen`、`ResultScreen`。
- **载具与操控**：`SteelHeliCollectiveMixin`（玩家直升机 W/S 仅控制总距、不改俯仰）、`SteelThermalPerfMixin`（热成像实体/烟雾二次绘制每 2 帧刷新）、`SteelChunkCullMixin` 等。
- **界面**：`UiKit`（圆角面板、渐变、发光、流光、缓动、滚动、雷达/金尘背景）、`TitleScreen`、`SteelSettingsScreen`、`SteelShaderPresetScreen`、`SteelKeyBindsScreen`、`SteelLanguageScreen`、`PauseScreen`、`SteelPopupScreen`、`SteelMenuOverlayScreen`、`SteelMenuScreen`、`TechTreeScreen`、`ChatScreen` 等。
- **资源/按键策略**：`SteelKeyPolicy`（解绑原版玩法键、Iris/Oculus 光影按键）、`SteelHudOptions`、`SteelFpsOverlay`。
- **AI/玩法修复**：红方出生推进、玩家 40m 内优先还击、AI 瞄准提前量、直升机火箭/机炮射速与目标规则、残骸清理、远距离射击/AI 的 entity-ticking 区块票据等。

## 启动器（`src/launcher/`）

- AppKit 无边框窗口 + WKWebView 界面（`ui/index.html`）：主页、启动设置、更新日志、账号/在线状态、日志弹窗。
- 原生桥接：启动/结束游戏进程、捕获日志、检测外部启动的游戏、版本检查（`/api/game/client/version`）、在线状态（`/api/game/online`）。
- 启动设置：运行内存、渲染方式（WineMetalGL/OpenGL）、全屏显示、全屏分辨率下拉（自动枚举显示器模式，写入 `options.txt`）、自动检查更新。

## 第三方

- `third_party/winemetalgl/`：LGPL-3.0-or-later 渲染层源码；客户端 `winemetalgl/` 目录为其编译产物。
- 其它第三方组件见根目录 `THIRD_PARTY.md`；不包含在源码包内。
