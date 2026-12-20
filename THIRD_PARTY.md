# 第三方组件与发行注意

## 不包含在本源码包中的第三方内容

- **Minecraft Java Edition 1.20.1**、**Minecraft Forge 47.4.29**（游戏本体/加载器；受 Mojang/Microsoft EULA 与 Forge 许可证约束）
- **YWZJ Vehicle 0.6.2.1**、**YWZJ RVP 1.0.0_preview_0.6.2.1**、**SnAssets 1.0.3**、**wtarmor 1.0.0**（第三方载具/装甲 Mod）
- **BSL v10.1.9** 光影包、**Optimum Realism R4.2.2 64x**、**Dramatic Skys** 资源包
- AcceleratedRendering-Turned、Embeddium、Oculus、ModernFix、FerriteCore、BadOptimizations、Saturn、EntityCulling、Canary、smoothterrain、hidelabels 等优化/渲染 Mod
- **APIRender（dx12gl）**：Windows 包内 `mods/apirender-5.0.0r.jar`，LGPL-3.0-only，作者 thetiranix；为 Minecraft Forge 1.20.1 提供 DirectX 12 / DirectX 11 / Vulkan 渲染兼容层。来源：<https://www.curseforge.com/minecraft/mc-mods/apirender>；源码/许可证以该发布为准，Windows 包随附 jar 内 `licenses/`。
- JDK/JRE 运行环境（完整客户端内已内置 Temurin 17.0.21.1 JRE，位于 `runtime/`，GPLv2+Classpath；源码包不含 JRE 二进制）

以上仅存在于完整客户端发行包中，或由用户自备；本源码包不含其源码或二进制。**对外发布完整客户端前，请确认你拥有再分发这些内容所需的许可**（尤其 Minecraft 本体与第三方 Mod/光影/资源包的许可条款）。

## 包含的第三方源码

### WineMetalGL（`third_party/winemetalgl/`）

- 许可证：**LGPL-3.0-or-later**（见 `third_party/winemetalgl/LICENSE` 与 `LICENSES/`）
- 完整客户端使用其编译产物（`winemetalgl/` 目录）实现 OpenGL → Metal 渲染加速；按 LGPL 要求随源码包提供对应源码与构建脚本。
- `Game Specific Patched Files/Minecraft (Java Edition)/` 是 WineMetalGL 上游用于 Minecraft/GLFW 的粘合层源码（非 Minecraft 本体源码）；Minecraft 本体不在本仓库。
- 上游：https://github.com/metalsharp/WineMetalGL （GZL 在本地做了适配构建，源码保留在 `third_party/winemetalgl/`）。
- 其它依赖（SPIRV-Cross、glslang、tessellator 等）的许可证见 `third_party/winemetalgl/LICENSES/`。

## 构建所需的自备依赖（版本匹配）

| 组件 | 版本 |
|---|---|
| Minecraft | 1.20.1 |
| Forge | 47.4.29 |
| YWZJ Vehicle | 0.6.2.1 |
| YWZJ RVP | 1.0.0_preview_0.6.2.1 |
| SnAssets | 1.0.3 |
| wtarmor | 1.0.0 |
| JDK | 17（macOS arm64） |

构建步骤见 `docs/BUILD.md`。
