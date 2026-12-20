钢铁战役 / Battle of Steel · Windows 版 v1.3.23
================================================

运行环境：Windows 10/11 x64（64 位）

启动方式
--------
1. 把整个压缩包解压到任意目录（建议路径不含特殊符号；中文路径可用）。
2. 进入「钢铁战役」文件夹，双击「启动钢铁战役.bat」——会打开启动器。
3. 在启动器里点击「启动游戏」；游戏内用 GZL 账号登录。

启动器功能
----------
- 启动游戏 / 结束游戏、检查更新、更新日志、在线人数、账号显示
- 启动设置：渲染方式（OpenGL / DirectX 11 / DirectX 12）、运行内存（4–16 GB）、全屏显示、全屏分辨率、启动自动检查更新
  · DirectX 12（默认）：支持光影与更高帧率
  · DirectX 11：不支持光影；需要 DirectX 11 兼容显卡
  · OpenGL：兼容回退；出现异常时使用
  · 修改渲染方式后需重启游戏；首次使用 DX11/DX12 请启动两次（第一次会关闭 Forge 早期加载窗口）
- 渲染兼容层为 APIRender（dx12gl，LGPL-3.0-only，作者 thetiranix）；启动器会在启动前写入 config/dx12gl/config.properties
- 启动器会自动写入 options.txt 的 fullscreen / fullscreenResolution，再启动游戏
- 不提供“打开游戏目录”按钮；账号登录仍在游戏内完成

说明
----
- 本包为「游戏本体 + 启动脚本 + 启动器」：内含完整客户端（资源包、光影、配置）与内置运行环境（runtime/），不需要另外安装 Java。
- 如果启动器打不开，可运行 direct_start.bat 直接启动游戏；或在命令行运行 start.bat 查看报错；也可查看 logs\latest.log。
- Windows 版通过 APIRender 兼容层在 DirectX 12 / DirectX 11 / OpenGL 上渲染；默认 DirectX 12，失败时可回退 OpenGL。
- 默认内存 -Xms4G -Xmx8G；可通过环境变量 STEEL_XMS / STEEL_XMX 覆盖。
- 存档/配置在游戏目录内：saves/、config/、options.txt。
- 当前版本：1.3.23；服务端 client_version.json 需匹配。
- 完整客户端含第三方组件与资源，仅限合规分发。
