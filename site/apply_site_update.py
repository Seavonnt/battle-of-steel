#!/usr/bin/env python3
# 在服务器上就地更新 GZL 官网游戏专区（无需传输文件）：下载链接、安装说明、配置要求、更新日志、联系区、client_version.json。
# 用法：cd "/Users/evan/Desktop/GZL index" && python3 apply_site_update.py
import json, os, shutil, sys, time

ROOT = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else ".")
os.chdir(ROOT)
RELURL = "https://github.com/Seavont/battle-of-steel/releases/tag/v1.3.23"

def backup(path):
    if os.path.exists(path):
        b = path + ".bak-" + time.strftime("%Y%m%d-%H%M%S")
        shutil.copy2(path, b)

def rep(s, old, new, label):
    if old not in s:
        raise SystemExit("找不到待替换片段：" + label + "（文件可能不是旧版，或已被改过）")
    return s.replace(old, new, 1)

# ---------- battle-of-steel.html ----------
p = "battle-of-steel.html"
s = open(p, encoding="utf-8").read()
if "releases/tag/v1.3.23" in s and "download-files" in s:
    print("[skip] battle-of-steel.html 已经是新版")
else:
    backup(p)
    s = rep(s, '<span class="mono-label">VERSION v1.x · 2026.12</span>',
               '<span class="mono-label">VERSION v1.3.23 · 2026.12</span>', "版本号")
    s = rep(s, '''              <p class="download-desc">
                《钢铁战役 / Battle of Steel》独立客户端：下载解压即可游玩，
                已包含完整的载具、AI、界面与后续更新。
              </p>''', '''              <p class="download-desc">
                《钢铁战役 / Battle of Steel》独立客户端：Windows 与 macOS 双平台，
                完整包已内置运行环境（无需另外安装 Java），下载后按说明合并分卷即可开玩。
              </p>''', "下载简介")
    s = rep(s, '''              <div class="download-actions">
                <!-- TODO: 把 href 换成真实下载链接（网盘 / GitHub Releases / 群文件） -->
                <a class="btn btn-primary auth-login-only" href="#" data-placeholder="download" data-requires-login>
                  下载游戏 · 链接待补充
                  <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3v12M7 10l5 5 5-5M4 19h16" /></svg>
                </a>
                <a class="btn btn-primary auth-logout-only" href="account.html?next=battle-of-steel.html%23download">
                  登录 GZL 账号后下载
                  <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3v12M7 10l5 5 5-5M4 19h16" /></svg>
                </a>
                <button class="btn btn-ghost" type="button" data-copy="1138392139">
                  复制群号 · 1138392139
                  <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="9" y="9" width="11" height="11" rx="2" /><path d="M5 15H4a2 2 0 01-2-2V4a2 2 0 012-2h9a2 2 0 012 2v1" /></svg>
                </button>
              </div>
              <p class="download-hint">下载需先登录 GZL 账号（还没有账号？<a href="account.html" style="color:var(--cyan);border-bottom:1px dashed rgba(83,224,255,.4);">注册 / 登录</a>）。下载链接还在整理中，也可以先加入<strong>创作者交流 QQ 群 1138392139</strong> 获取最新测试版。</p>''', '''              <div class="download-actions">
                <a class="btn btn-primary auth-login-only" href="https://github.com/Seavonnt/battle-of-steel/releases/tag/v1.3.23" target="_blank" rel="noopener" data-requires-login>
                  下载游戏 · GitHub Releases v1.3.23
                  <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3v12M7 10l5 5 5-5M4 19h16" /></svg>
                </a>
                <a class="btn btn-primary auth-logout-only" href="account.html?next=battle-of-steel.html%23download">
                  登录 GZL 账号后下载
                  <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3v12M7 10l5 5 5-5M4 19h16" /></svg>
                </a>
                <a class="btn btn-ghost" href="https://github.com/Seavonnt/battle-of-steel/releases/tag/v1.3.23" target="_blank" rel="noopener" data-requires-login>
                  查看发行页与校验文件
                </a>
                <button class="btn btn-ghost" type="button" data-copy="1138392139">
                  复制群号 · 1138392139
                  <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="9" y="9" width="11" height="11" rx="2" /><path d="M5 15H4a2 2 0 01-2-2V4a2 2 0 012-2h9a2 2 0 012 2v1" /></svg>
                </button>
              </div>
              <p class="download-hint">下载需先登录 GZL 账号（还没有账号？<a href="account.html" style="color:var(--cyan);border-bottom:1px dashed rgba(83,224,255,.4);">注册 / 登录</a>）。推荐从 GitHub Releases 下载<strong>全部分卷 + 安装脚本 + 校验文件</strong>；GitHub 访问困难时，可先启动系统代理或加入 <strong>创作者交流 QQ 群 1138392139</strong> 获取帮助。</p>
              <div class="download-files">
                <span class="mono-label">FILES · v1.3.23</span>
                <p><b>macOS（Apple Silicon）</b>：<code>BattleOfSteel-launcher-v1.3.23.zip.partaa</code> / <code>.partab</code> + <code>unzip_and_run.command</code> + <code>INSTALL.md</code>（启动器完整包，内含游戏）</p>
                <p><b>Windows（x64）</b>：<code>BattleOfSteel-windows-v1.3.23.zip.partaa</code> / <code>.partab</code> + <code>merge_and_unzip.bat</code> + <code>WINDOWS_INSTALL.md</code>（分卷合并解压后双击 bat 打开启动器）</p>
                <p><b>校验</b>：<code>SHA256SUMS.txt</code>、<code>SHA256SUMS-windows.txt</code>、<code>manifest.json</code>、<code>manifest-windows.json</code>；均在同一 Release 附件中。</p>
              </div>''', "下载按钮/提示/文件清单")
    s = rep(s, '''              <ol>
                <li>
                  <span class="step-no">01</span>
                  <div><strong>下载客户端</strong><p>下载并解压《钢铁战役》客户端；无需额外安装其它组件。</p></div>
                </li>
                <li>
                  <span class="step-no">02</span>
                  <div><strong>启动游戏</strong><p>运行客户端内启动程序，首次启动会自动初始化资源与地图。</p></div>
                </li>
                <li>
                  <span class="step-no">03</span>
                  <div><strong>进入战场</strong><p>等待加载完成，进入主菜单与选车界面。</p></div>
                </li>
                <li>
                  <span class="step-no">04</span>
                  <div><strong>加入战役</strong><p>点击「加入战役」→ 选择载具与出生点 → 限时 10 分钟混战开始。</p></div>
                </li>
              </ol>''', '''              <ol>
                <li>
                  <span class="step-no">01</span>
                  <div><strong>下载全部分卷</strong><p>从 GitHub Releases 下载对应平台的两个分卷、安装脚本与校验文件（macOS / Windows 分别下载）。</p></div>
                </li>
                <li>
                  <span class="step-no">02</span>
                  <div><strong>合并并解压</strong><p>macOS 运行 <code>unzip_and_run.command</code>；Windows 运行 <code>merge_and_unzip.bat</code>（也可用 7-Zip 合并分卷后解压）。</p></div>
                </li>
                <li>
                  <span class="step-no">03</span>
                  <div><strong>启动并首次安装</strong><p>macOS 打开 <code>钢铁战役启动器.app</code>，首次会自动安装到用户目录（可在“启动设置”里更改安装路径）；Windows 双击 <code>启动钢铁战役.bat</code> 打开启动器。</p></div>
                </li>
                <li>
                  <span class="step-no">04</span>
                  <div><strong>登录并加入战役</strong><p>在启动器点「启动游戏」，游戏内用 GZL 账号登录；随后「加入战役」→ 选载具与出生点 → 限时 10 分钟混战开始。</p></div>
                </li>
              </ol>''', "安装步骤")
    s = rep(s, '''                <li><b>系统</b><span>Windows 10 / 11 或 macOS 12+</span></li>
                <li><b>处理器</b><span>四核 CPU</span></li>
                <li><b>内存</b><span>最低 8 GB，建议 16 GB</span></li>
                <li><b>显卡</b><span>支持 OpenGL 3.2+，建议独立显卡</span></li>
                <li><b>存储</b><span>预留 2 GB 以上</span></li>
                <li><b>网络</b><span>首次下载 / 更新需联网</span></li>
              </ul>
              <p class="req-note">请下载完整客户端；如有更新，使用客户端内更新或直接覆盖安装。</p>''', '''                <li><b>系统</b><span>macOS 14+（Apple Silicon）或 Windows 10 / 11 x64</span></li>
                <li><b>处理器</b><span>四核 CPU 以上</span></li>
                <li><b>内存</b><span>最低 8 GB，建议 16 GB</span></li>
                <li><b>显卡</b><span>支持 OpenGL 4.x，建议独立显卡</span></li>
                <li><b>存储</b><span>首次安装预留约 10 GB（客户端 + 安装副本）</span></li>
                <li><b>网络</b><span>下载 / 登录 / 校验需联网</span></li>
              </ul>
              <p class="req-note">完整包已内置运行环境，无需另外安装 Java；macOS 首次打开启动器会把游戏安装到用户目录（约 5.2 GB），可在启动器“启动设置”中更改安装路径。</p>''', "配置要求")
    s = rep(s, '''              创作者交流 QQ 群已开放：<strong>1138392139</strong>。下载链接、邮箱与 GitHub 还在整理中；
              想第一时间拿到测试包、反馈 bug 或讨论平衡，欢迎先加群。''', '''              创作者交流 QQ 群已开放：<strong>1138392139</strong>。游戏下载已开放至 GitHub Releases；
              想反馈 bug、讨论平衡或获取下载帮助，欢迎加群。''', "联系区文案")
    s = rep(s, '''              <a class="btn btn-ghost" href="https://github.com/Seavonnt" target="_blank" rel="noopener">
                GitHub · Seavonnt
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 19c-4 1.5-4-2.5-6-3m12 6v-3.5c0-1 .1-1.4-.5-2 2.8-.3 5.5-1.4 5.5-6a4.6 4.6 0 00-1.3-3.2 4.2 4.2 0 00-.1-3.2s-1.1-.3-3.5 1.3a12 12 0 00-6.2 0C6.5 2.8 5.4 3.1 5.4 3.1a4.2 4.2 0 00-.1 3.2A4.6 4.6 0 004 9.5c0 4.6 2.7 5.7 5.5 6-.5.5-.5 1-.5 1.5V22" /></svg>
              </a>''', '''              <a class="btn btn-ghost" href="https://github.com/Seavonnt/battle-of-steel/releases/tag/v1.3.23" target="_blank" rel="noopener">
                GitHub · 下载与发行
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3v12M7 10l5 5 5-5M4 19h16" /></svg>
              </a>
              <a class="btn btn-ghost" href="https://github.com/Seavonnt" target="_blank" rel="noopener">
                GitHub · Seavonnt
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 19c-4 1.5-4-2.5-6-3m12 6v-3.5c0-1 .1-1.4-.5-2 2.8-.3 5.5-1.4 5.5-6a4.6 4.6 0 00-1.3-3.2 4.2 4.2 0 00-.1-3.2s-1.1-.3-3.5 1.3a12 12 0 00-6.2 0C6.5 2.8 5.4 3.1 5.4 3.1a4.2 4.2 0 00-.1 3.2A4.6 4.6 0 004 9.5c0 4.6 2.7 5.7 5.5 6-.5.5-.5 1-.5 1.5V22" /></svg>
              </a>''', "联系区按钮")
    newcard = '''        <div class="changelog-list">
          <article class="changelog-card reveal">
            <div class="changelog-meta">
              <span class="changelog-ver">v1.3.23</span>
              <span class="mono-label">2026.12 · 启动器与体验</span>
            </div>
            <div class="changelog-body">
              <h3>启动器完整包、安装路径与操作修复</h3>
              <ul>
                <li><b>下载已开放</b>：macOS 启动器完整包内置游戏与运行环境，首次自动安装到用户目录，无需另外安装 Java；可在“启动设置 → 游戏安装位置”更改/恢复安装路径，迁移时保留存档、配置与账号记录。</li>
                <li><b>Windows 版</b>：分卷合并解压后，双击 <code>启动钢铁战役.bat</code> 打开启动器，再由启动器启动游戏；同样内置运行环境。</li>
                <li><b>操作修复</b>：固定翼按 W 抬头已修复——W/S 只控制节流阀（直升机为总距），不再叠加俯仰；俯仰用鼠标瞄准，或把“上/下”改绑到其他键。</li>
                <li><b>界面与性能</b>：科技树改为仅拖拽入队（取消单击放入 1 栏）；热成像开镜降载；远距离射击 / AI 区块票据修复；玩家载具受伤红色边缘光；移除记分条光效。</li>
              </ul>
              <div class="tag-row"><span class="tag">启动器</span><span class="tag">安装路径</span><span class="tag">操作</span><span class="tag">性能</span><span class="tag">UI</span></div>
            </div>
          </article>

          <article class="changelog-card reveal">
            <div class="changelog-meta">
              <span class="changelog-ver">v1.2</span>
              <span class="mono-label">2026.12 · 平衡与 AI</span>'''
    s = rep(s, '''        <div class="changelog-list">
          <article class="changelog-card reveal">
            <div class="changelog-meta">
              <span class="changelog-ver">v1.x</span>
              <span class="mono-label">2026.12 · 平衡与 AI</span>''', newcard, "更新日志首卡")
    s = rep(s, '''            <div class="contact-item">
              <span class="mono-label">GITHUB</span>
              <span><a href="https://github.com/Seavonnt" target="_blank" rel="noopener">github.com/Seavonnt</a></span>
            </div>''', '''            <div class="contact-item">
              <span class="mono-label">GITHUB</span>
              <span><a href="https://github.com/Seavonnt" target="_blank" rel="noopener">github.com/Seavonnt</a></span>
            </div>
            <div class="contact-item">
              <span class="mono-label">RELEASES</span>
              <span><a href="https://github.com/Seavonnt/battle-of-steel/releases/tag/v1.3.23" target="_blank" rel="noopener">钢铁战役 · v1.3.23 下载</a></span>
            </div>''', "联系区 Releases")
    open(p, "w", encoding="utf-8").write(s)
    print("[ok] battle-of-steel.html")

# ---------- game.css ----------
p = "game.css"
s = open(p, encoding="utf-8").read()
if ".download-files" not in s:
    backup(p)
    old = ".download-hint { font-size: 11.5px; color: var(--dim); }\n"
    new = '''.download-hint { font-size: 11.5px; color: var(--dim); line-height: 1.6; }

.download-files {
  margin-top: 14px;
  padding: 13px 15px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: rgba(7, 12, 18, .55);
  display: grid;
  gap: 6px;
}
.download-files .mono-label { display: block; margin-bottom: 1px; }
.download-files p { margin: 0; font-size: 11.5px; line-height: 1.65; color: var(--dim); }
.download-files b { color: var(--text-soft); font-weight: 600; }
.download-files code, .install-steps code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 10.8px;
  color: var(--cyan);
  word-break: break-all;
  background: rgba(83, 224, 255, .06);
  border: 1px solid rgba(83, 224, 255, .14);
  border-radius: 4px;
  padding: 0 3px;
}
'''
    s = rep(s, old, new, "CSS download-hint")
    open(p, "w", encoding="utf-8").write(s)
    print("[ok] game.css")
else:
    print("[skip] game.css 已是新版")

# ---------- server/client_version.json ----------
p = "server/client_version.json"
try:
    c = json.load(open(p, encoding="utf-8"))
    backup(p)
    c["downloadUrl"] = RELURL
    c["notes"] = "热成像开镜卡顿优化；远距离射击/AI 区块票据修复；启动器完整包（内置运行环境，可更改安装路径）；修复固定翼 W/S 抬头；科技树仅拖拽入队。"
    json.dump(c, open(p, "w", encoding="utf-8"), ensure_ascii=False, indent=2)
    print("[ok] server/client_version.json ->", c.get("version"), c["downloadUrl"])
except FileNotFoundError:
    print("[warn] server/client_version.json 不存在，跳过")

print("\n完成。静态页面刷新即可；client_version.json 无需重启服务（若客户端仍读旧值，重启 server 或等下一次请求）。")
