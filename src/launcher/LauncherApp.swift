import AppKit
import WebKit
import Foundation
import CoreGraphics
import CryptoKit

// MARK: - Launcher accounts (本机保存的 GZL 登录账号；token 只留在 Swift 侧，不下发给界面 JS)
struct LauncherAccount: Codable {
    var id: String          // email 小写；没有 email 时用 username 小写
    var username: String
    var email: String
    var token: String
    var expiresAt: Double   // unix 秒；0 表示服务端未返回
    var updatedAt: Double   // 本机保存/刷新该 token 的时间（unix 秒）
}

struct LauncherAccountStore: Codable {
    var currentId: String?
    var accounts: [LauncherAccount]
}

// MARK: - Bridge model (native side)
final class Bridge: NSObject, URLSessionDelegate, URLSessionDownloadDelegate {
    weak var window: NSWindow?
    weak var webView: WKWebView?

    private(set) var gameDir: URL
    private var managedGameDir: URL
    private let defaultManagedGameDir: URL
    private let installPathEnvLocked: Bool
    private let embeddedGameURL: URL?
    private let separatedMode: Bool
    private let devMode: Bool
    private let devDefaultGameDir: URL
    private let remoteGameURL: URL?
    private let remoteGameSHA: String
    private let gameVersionHint: String
    private var needsInstall = false
    private var isInstalling = false
    private var installProgress: Double = 0
    private var gameDLSession: URLSession?
    private var gameDLTask: URLSessionDownloadTask?
    private var gameDLWork: DispatchWorkItem?
    private var process: Process?
    private var logs: [String] = []
    private var status = "准备就绪"
    private var isRunning = false
    private var externalRunning = false
    private var lastError: String? = nil
    private var username = "Player"
    private var localVersion = "1.3.22"
    private var localHash = ""
    private var remoteVersion = ""
    private var remoteHash = ""
    private var remoteNotes = ""
    private var remoteDownload = "https://frp-net.com:13522/battle-of-steel.html#download"
    private var mandatory = false
    private var updatePhase = "idle"
    private var onlineCount: Int? = nil
    private var onlineNames: [String] = []
    private var memoryGB = 8
    private var useMetal = true
    private var autoCheck = true
    private var fullscreen = true
    private var fullscreenResolution = ""
    private var displayModes: [[String: Any]] = []
    private var timer: Timer?
    private var onlineTick = 0
    private var pushWork: DispatchWorkItem?
    private var started = false
    private var launchStartedAt: Double? = nil
    private var dragStartMouse = NSPoint.zero
    private var dragStartOrigin = NSPoint.zero

    // 账号状态（只存在于启动器进程内 + launcher-accounts.json；token 不进入 stateDict）
    private var accounts: [LauncherAccount] = []
    private var currentAccountId: String? = nil
    private(set) var accountBusy = false
    private var accountError: String? = nil

    private lazy var session: URLSession = {
        let cfg = URLSessionConfiguration.ephemeral
        cfg.timeoutIntervalForRequest = 9
        cfg.timeoutIntervalForResource = 12
        return URLSession(configuration: cfg, delegate: self, delegateQueue: nil)
    }()

    /// 登录请求专用会话（比版本/在线人数轮询的超时略长，不影响现有请求）。
    private lazy var authSession: URLSession = {
        let cfg = URLSessionConfiguration.ephemeral
        cfg.timeoutIntervalForRequest = 15
        cfg.timeoutIntervalForResource = 20
        cfg.requestCachePolicy = .reloadIgnoringLocalCacheData
        return URLSession(configuration: cfg, delegate: self, delegateQueue: nil)
    }()

    override init() {
        let fm = FileManager.default
        let env = ProcessInfo.processInfo.environment
        let info = Bundle.main.infoDictionary ?? [:]
        let sep = ((info["SteelSeparated"] as? Bool) ?? ((info["SteelSeparated"] as? String) == "true"))
        separatedMode = sep || env["STEEL_SEPARATED"] == "1"
        let embeddedLocal: URL? = {
            let g = Bundle.main.resourceURL?.appendingPathComponent("game", isDirectory: true)
            guard let g, fm.fileExists(atPath: g.appendingPathComponent("launch_title.sh").path) else { return nil }
            return g
        }()
        devMode = !separatedMode && embeddedLocal == nil
        devDefaultGameDir = URL(fileURLWithPath: "/Users/seavont/Desktop/钢铁战役")
        let plistURL = (info["SteelGameURL"] as? String) ?? ""
        let envURL = env["STEEL_TEST_GAME_URL"] ?? ""
        remoteGameURL = URL(string: envURL.isEmpty ? plistURL : envURL)
        remoteGameSHA = env["STEEL_TEST_GAME_SHA"] ?? ((info["SteelGameSHA256"] as? String) ?? "")
        gameVersionHint = (info["SteelGameVersion"] as? String) ?? "1.3.23"
        // 1) 完整客户端安装目录（嵌入启动器时首次安装/更新到这里；可改路径；STEEL_MANAGED_DIR 仅用于测试覆盖）
        let support = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? URL(fileURLWithPath: NSHomeDirectory()).appendingPathComponent("Library/Application Support")
        let defaultManaged = support.appendingPathComponent("GZL/BattleOfSteel", isDirectory: true)
        defaultManagedGameDir = defaultManaged
        var managed = defaultManaged
        var pathLocked = false
        if let env = ProcessInfo.processInfo.environment["STEEL_MANAGED_DIR"], !env.isEmpty {
            managed = URL(fileURLWithPath: env, isDirectory: true)
            pathLocked = true
        } else if let saved = UserDefaults.standard.string(forKey: "steelInstallPath"), saved.hasPrefix("/") {
            managed = URL(fileURLWithPath: saved, isDirectory: true)
        }
        managedGameDir = managed
        installPathEnvLocked = pathLocked
        // 2) 启动器内嵌的完整客户端（Contents/Resources/game）
        let embedded: URL? = embeddedLocal
        embeddedGameURL = embedded
        // 3) 游戏目录：
        //    - 嵌入版（发布给玩家）：始终使用安装目录（默认 Application Support，可改）；不因为本机还放着开发目录就绕过安装/路径设置
        //    - 开发版（小启动器，无内嵌）：自动找可运行游戏目录（STEEL_GAME_DIR / 应用旁边 / 桌面开发目录 / 当前目录）
        var found: URL? = nil
        let forceEmbedded = ProcessInfo.processInfo.environment["STEEL_FORCE_EMBEDDED"] == "1"
        if !forceEmbedded, let eg = ProcessInfo.processInfo.environment["STEEL_GAME_DIR"], !eg.isEmpty {
            let c = URL(fileURLWithPath: eg)
            if fm.fileExists(atPath: c.appendingPathComponent("launch_title.sh").path),
               fm.fileExists(atPath: c.appendingPathComponent("libraries").path) { found = c }
        }
        if found == nil && !forceEmbedded && embedded == nil && !separatedMode {
            if let saved = UserDefaults.standard.string(forKey: "steelDevGameDir"), saved.hasPrefix("/") {
                let c = URL(fileURLWithPath: saved)
                if fm.fileExists(atPath: c.appendingPathComponent("launch_title.sh").path),
                   fm.fileExists(atPath: c.appendingPathComponent("libraries").path) { found = c }
            }
        }
        if found == nil && !forceEmbedded && embedded == nil && !separatedMode {
            var candidates: [URL] = []
            candidates.append(Bundle.main.bundleURL.deletingLastPathComponent())
            candidates.append(URL(fileURLWithPath: "/Users/seavont/Desktop/钢铁战役"))
            candidates.append(URL(fileURLWithPath: fm.currentDirectoryPath))
            for c in candidates {
                if fm.fileExists(atPath: c.appendingPathComponent("launch_title.sh").path),
                   fm.fileExists(atPath: c.appendingPathComponent("libraries").path) { found = c; break }
            }
        }
        if let f = found {
            gameDir = f
            needsInstall = false
        } else if let emb = embedded {
            gameDir = managed
            let installed = fm.fileExists(atPath: managed.appendingPathComponent("launch_title.sh").path)
            if !installed {
                needsInstall = true
            } else {
                let installedVer = (try? String(contentsOf: managed.appendingPathComponent("config/steel_client_version.txt"), encoding: .utf8))?.split(separator: "\n").first.map(String.init) ?? ""
                let payloadVer = (try? String(contentsOf: emb.appendingPathComponent("config/steel_client_version.txt"), encoding: .utf8))?.split(separator: "\n").first.map(String.init) ?? ""
                needsInstall = !payloadVer.isEmpty && installedVer != payloadVer
            }
        } else if separatedMode {
            // 分离版：启动器只负责启动/管理；游戏本体在安装目录（默认 Application Support，可改），首次由启动器下载
            gameDir = managed
            let installed = fm.fileExists(atPath: managed.appendingPathComponent("launch_title.sh").path)
            needsInstall = !installed
        } else {
            gameDir = URL(fileURLWithPath: "/Users/seavont/Desktop/钢铁战役")
            needsInstall = !fm.fileExists(atPath: gameDir.appendingPathComponent("launch_title.sh").path)
        }
        super.init()
        loadAccounts()
        buildDisplayModes()
        loadFiles()
    }

    /// 枚举显示器支持的分辨率（每个分辨率只取最高刷新率），并读取 options.txt 当前值。
    private func buildDisplayModes() {
        var best: [String: (w: Int, h: Int, hz: Int)] = [:]
        if let modes = CGDisplayCopyAllDisplayModes(CGMainDisplayID(), nil) as? [CGDisplayMode] {
            for m in modes {
                let w = m.width, h = m.height
                let hz = max(1, Int(m.refreshRate.rounded()))
                let key = "\(w)x\(h)"
                if let old = best[key], old.hz >= hz { continue }
                best[key] = (w, h, hz)
            }
        }
        let arr = best.values.map { ["w": $0.w, "h": $0.h, "hz": $0.hz, "value": "\($0.w)x\($0.h)@\($0.hz):24", "label": "\($0.w) × \($0.h) · \($0.hz) Hz"] as [String: Any] }
        displayModes = arr.sorted {
            let a = ($0["w"] as? Int ?? 0) * ($0["h"] as? Int ?? 0)
            let b = ($1["w"] as? Int ?? 0) * ($1["h"] as? Int ?? 0)
            return a > b
        }
    }

    // MARK: files / config
    var configURL: URL { gameDir.appendingPathComponent("config/launcher.json") }
    var versionURL: URL { gameDir.appendingPathComponent("config/steel_client_version.txt") }
    var loginScriptURL: URL { gameDir.appendingPathComponent("launch_title.sh") }

    /// 账号保存位置：~/Library/Application Support/GZL/launcher-accounts.json（0600）。
    /// 可用 STEEL_ACCOUNTS_FILE 指向别的文件，便于本地测试而不碰真实账号。
    private var accountsURL: URL {
        if let p = ProcessInfo.processInfo.environment["STEEL_ACCOUNTS_FILE"], !p.isEmpty {
            return URL(fileURLWithPath: p)
        }
        let support = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? URL(fileURLWithPath: NSHomeDirectory()).appendingPathComponent("Library/Application Support")
        return support.appendingPathComponent("GZL/launcher-accounts.json")
    }

    /// 登录接口（默认 GZL 网关；STEEL_AUTH_BASE_URL 可指向本地测试服务）。
    private var loginURL: URL? {
        var base = ProcessInfo.processInfo.environment["STEEL_AUTH_BASE_URL"] ?? "https://frp-net.com:13522"
        while base.hasSuffix("/") { base.removeLast() }
        return URL(string: base + "/api/auth/launcher/login")
    }

    /// 游戏标题界面读取的免登录会话文件（<gameDir>/config/steel_launcher_session.json）。
    private var sessionURL: URL { gameDir.appendingPathComponent("config/steel_launcher_session.json") }

    func loadFiles() {
        if let u = try? String(contentsOf: gameDir.appendingPathComponent("config/steel_username.txt"), encoding: .utf8)
            .trimmingCharacters(in: .whitespacesAndNewlines), !u.isEmpty { username = u }
        if let txt = try? String(contentsOf: versionURL, encoding: .utf8) {
            let lines = txt.split(separator: "\n").map { String($0).trimmingCharacters(in: .whitespacesAndNewlines) }
            if lines.count > 0, !lines[0].isEmpty { localVersion = lines[0] }
            if lines.count > 1 { localHash = lines[1] }
        }
        // 当前 options.txt 中的全屏分辨率（作为默认值）
        let opts = readOptions()
        if let cur = opts["fullscreenResolution"], !cur.isEmpty { fullscreenResolution = cur }
        // 默认按全屏启动（用户要求可切换全屏分辨率）；仅在启动器设置里显式关闭过才用窗口模式
        // 启动器自己的设置优先
        if let data = try? Data(contentsOf: configURL),
           let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            if let m = obj["memoryGB"] as? Double { memoryGB = min(16, max(4, Int(m))) }
            if let m = obj["memoryGB"] as? Int { memoryGB = min(16, max(4, m)) }
            if let b = obj["useMetal"] as? Bool { useMetal = b }
            if let b = obj["autoCheck"] as? Bool { autoCheck = b }
            if let b = obj["fullscreen"] as? Bool { fullscreen = b }
            if let r = obj["fullscreenResolution"] as? String, !r.isEmpty { fullscreenResolution = r }
        }
        // 如果历史分辨率不在当前显示器列表里，回退到最高分辨率
        if !displayModes.isEmpty && !displayModes.contains(where: { ($0["value"] as? String) == fullscreenResolution }) {
            if let sameSize = displayModes.first(where: { ($0["value"] as? String)?.hasPrefix(fullscreenResolution.split(separator: "@").first.map(String.init) ?? "___") == true }) {
                fullscreenResolution = (sameSize["value"] as? String) ?? fullscreenResolution
            } else {
                fullscreenResolution = (displayModes.first?["value"] as? String) ?? fullscreenResolution
            }
        }
        // 启动/切换游戏目录/安装更新后同步免登录会话：
        // 已登录 → 写入当前账号；未登录 → 删除可能残留的旧会话文件（避免游戏自动登录到旧账号）。
        _ = syncSessionFile()
    }

    private var optionsURL: URL { gameDir.appendingPathComponent("options.txt") }

    private func readOptions() -> [String: String] {
        var out: [String: String] = [:]
        if let txt = try? String(contentsOf: optionsURL, encoding: .utf8) {
            for line in txt.split(separator: "\n", omittingEmptySubsequences: false) {
                let s = String(line)
                if let i = s.firstIndex(of: ":") {
                    let k = String(s[..<i]); let v = String(s[s.index(after: i)...])
                    if !k.isEmpty && !k.hasPrefix("#") { out[k] = v }
                }
            }
        }
        return out
    }

    /// 启动前把全屏分辨率写入 options.txt（游戏运行时不会写，避免覆盖正在运行的设置）。
    private func applyDisplayOptions() {
        var txt = (try? String(contentsOf: optionsURL, encoding: .utf8)) ?? ""
        var lines = txt.components(separatedBy: "\n")
        var sawFs = false, sawRes = false
        for i in lines.indices {
            if lines[i].hasPrefix("fullscreen:") { lines[i] = "fullscreen:" + (fullscreen ? "true" : "false"); sawFs = true }
            else if lines[i].hasPrefix("fullscreenResolution:") { lines[i] = "fullscreenResolution:" + fullscreenResolution; sawRes = true }
        }
        if !sawFs { lines.append("fullscreen:" + (fullscreen ? "true" : "false")) }
        if !sawRes { lines.append("fullscreenResolution:" + fullscreenResolution) }
        txt = lines.joined(separator: "\n")
        try? txt.write(to: optionsURL, atomically: true, encoding: .utf8)
    }

    func saveConfig() {
        let obj: [String: Any] = ["memoryGB": memoryGB, "useMetal": useMetal, "autoCheck": autoCheck, "fullscreen": fullscreen, "fullscreenResolution": fullscreenResolution]
        if let data = try? JSONSerialization.data(withJSONObject: obj, options: [.prettyPrinted]) {
            try? FileManager.default.createDirectory(at: configURL.deletingLastPathComponent(), withIntermediateDirectories: true)
            try? data.write(to: configURL)
        }
    }

    // MARK: lifecycle
    func start() {
        guard !started else { return }
        started = true
        // 测试钩子：自动切换/恢复安装路径（不暴露在 UI；不写偏好时可配合 STEEL_TEST_NO_SAVE=1）
        if let tp = ProcessInfo.processInfo.environment["STEEL_INSTALL_PATH_TEST"], !tp.isEmpty {
            applyInstallPath(target: URL(fileURLWithPath: tp, isDirectory: true), isReset: false)
        } else if ProcessInfo.processInfo.environment["STEEL_RESET_INSTALL_PATH"] == "1" {
            applyInstallPath(target: defaultManagedGameDir, isReset: true)
        }
        if ProcessInfo.processInfo.environment["STEEL_AUTO_INSTALL"] == "1" && needsInstall {
            installClient()
        }
        detectRunning()
        refreshOnline()
        if autoCheck { checkUpdate() }
        timer = Timer.scheduledTimer(withTimeInterval: 2.0, repeats: true) { [weak self] _ in
            guard let self else { return }
            if self.separatedMode && !self.isInstalling && !self.isRunning {
                let was = self.needsInstall
                self.recomputeNeedsInstall()
                if was != self.needsInstall {
                    if !self.needsInstall { self.loadFiles() }
                    self.pushState()
                }
            }
            self.detectRunning()
            self.onlineTick += 1
            if self.onlineTick % 15 == 0 { self.refreshOnline() }
        }
    }

    /// 每次推送状态时重新读取本地版本文件，避免启动器长时间运行后仍显示旧版本（如实际 1.3.23 却显示 1.3.22）。
    private func refreshVersionFromDisk() {
        if let txt = try? String(contentsOf: versionURL, encoding: .utf8) {
            let lines = txt.split(separator: "\n").map { String($0).trimmingCharacters(in: .whitespacesAndNewlines) }
            if lines.count > 0, !lines[0].isEmpty { localVersion = lines[0] }
            if lines.count > 1 { localHash = lines[1] }
        }
    }

    // MARK: state → JS
    func stateDict() -> [String: Any] {
        refreshVersionFromDisk()
        let current = currentAccount
        var d: [String: Any] = [
            "username": current?.username ?? username,
            "loggedIn": current != nil,
            "accountEmail": current?.email ?? "",
            "accounts": accounts.map { a -> [String: Any] in
                ["id": a.id, "username": a.username, "email": a.email, "current": a.id == currentAccountId]
            },
            "accountBusy": accountBusy,
            "accountError": accountError ?? "",
            "localVersion": localVersion,
            "localHash": localHash,
            "remoteVersion": remoteVersion,
            "remoteHash": remoteHash,
            "remoteNotes": remoteNotes,
            "remoteDownload": remoteDownload,
            "mandatory": mandatory,
            "updatePhase": updatePhase,
            "isRunning": isRunning,
            "externalRunning": externalRunning,
            "status": status,
            "memoryGB": memoryGB,
            "useMetal": useMetal,
            "autoCheck": autoCheck,
            "fullscreen": fullscreen,
            "fullscreenResolution": fullscreenResolution,
            "displayModes": displayModes,
            "gameDir": gameDir.path,
            "launchScript": useMetal ? "launch_title.sh" : "launch_title_apple.sh",
            "logs": logs,
            "logCount": logs.count,
            "launchStartedAt": launchStartedAt ?? 0,
            "needsInstall": needsInstall,
            "isInstalling": isInstalling,
            "managedGameDir": devMode ? gameDir.path : managedGameDir.path,
            "defaultManagedDir": devMode ? devDefaultGameDir.path : defaultManagedGameDir.path,
            "isCustomInstallPath": devMode ? (gameDir.standardizedFileURL.path != devDefaultGameDir.standardizedFileURL.path) : (managedGameDir.standardizedFileURL.path != defaultManagedGameDir.standardizedFileURL.path),
            "installPathEnvLocked": installPathEnvLocked,
            "canChangeInstallPath": (embeddedGameURL != nil || separatedMode || devMode) && !installPathEnvLocked && !isInstalling && !isRunning && !externalRunning,
            "hasEmbeddedGame": embeddedGameURL != nil || separatedMode || devMode,
            "devMode": devMode,
            "separated": separatedMode,
            "gameDownloadURL": remoteGameURL?.absoluteString ?? "",
            "installProgress": installProgress,
            "gameVersionHint": gameVersionHint
        ]
        if let c = onlineCount { d["onlineCount"] = c }
        if !onlineNames.isEmpty { d["onlineNames"] = onlineNames }
        if let e = lastError { d["lastError"] = e }
        return d
    }

    func pushState(force: Bool = true) {
        if pushWork != nil, !force { return }
        let work = DispatchWorkItem { [weak self] in
            guard let self else { return }
            self.pushWork = nil
            guard let data = try? JSONSerialization.data(withJSONObject: self.stateDict()),
                  let json = String(data: data, encoding: .utf8) else { return }
            self.webView?.evaluateJavaScript("window.steelNative(\(json));", completionHandler: nil)
        }
        pushWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + (force ? 0.0 : 0.18), execute: work)
    }

    // MARK: actions from JS
    func handle(_ type: String, _ body: [String: Any]) {
        switch type {
        case "ready":
            start(); pushState()
        case "launch":
            launch()
        case "install":
            installClient()
        case "downloadGame":
            if let u = remoteGameURL { NSWorkspace.shared.open(u) }
        case "chooseInstallPath":
            chooseInstallPath()
        case "resetInstallPath":
            resetInstallPath()
        case "stop":
            stopGame()
        case "checkUpdate":
            checkUpdate()
        case "refreshOnline":
            refreshOnline()
        case "openGameDir":
            NSWorkspace.shared.open(gameDir)
        case "openConfigDir":
            NSWorkspace.shared.open(gameDir.appendingPathComponent("config"))
        case "openLogsDir":
            NSWorkspace.shared.open(gameDir.appendingPathComponent("logs"))
        case "openURL":
            if let s = body["url"] as? String, let u = URL(string: s) { NSWorkspace.shared.open(u) }
        case "setConfig":
            if let m = body["memoryGB"] as? Double { memoryGB = min(16, max(4, Int(m))) }
            if let b = body["useMetal"] as? Bool { useMetal = b }
            if let b = body["autoCheck"] as? Bool { autoCheck = b }
            if let b = body["fullscreen"] as? Bool { fullscreen = b }
            if let r = body["fullscreenResolution"] as? String, !r.isEmpty { fullscreenResolution = r }
            saveConfig(); pushState()
        case "close":
            NSApp.terminate(nil)
        case "minimize":
            window?.miniaturize(nil)
        case "zoom":
            window?.zoom(nil)
        case "dragStart":
            dragStartMouse = NSEvent.mouseLocation
            dragStartOrigin = window?.frame.origin ?? .zero
        case "dragMove":
            if let w = window {
                let m = NSEvent.mouseLocation
                w.setFrameOrigin(NSPoint(x: dragStartOrigin.x + (m.x - dragStartMouse.x), y: dragStartOrigin.y + (m.y - dragStartMouse.y)))
            }
        case "dragEnd":
            break
        case "clearLogs":
            logs.removeAll(); pushState()
        case "accountLogin":
            loginAccount(account: (body["account"] as? String) ?? "", password: (body["password"] as? String) ?? "")
        case "accountSwitch":
            switchAccount(id: (body["id"] as? String) ?? "")
        case "accountLogout":
            logoutAccount()
        case "accountRemove":
            removeAccount(id: (body["id"] as? String) ?? "")
        default: break
        }
    }

    // MARK: accounts (启动器内 GZL 登录 / 多账号切换 / 免登录会话)
    private var currentAccount: LauncherAccount? {
        guard let id = currentAccountId else { return nil }
        return accounts.first { $0.id == id }
    }

    /// 持久化 id：email 小写优先，没有 email 用 username 小写。
    private func makeAccountId(email: String, username: String, fallback: String) -> String {
        let e = email.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if !e.isEmpty { return e }
        let u = username.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if !u.isEmpty { return u }
        return fallback.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    }

    private func loadAccounts() {
        guard let data = try? Data(contentsOf: accountsURL),
              let store = try? JSONDecoder().decode(LauncherAccountStore.self, from: data) else {
            accounts = []
            currentAccountId = nil
            return
        }
        var seen = Set<String>()
        accounts = store.accounts.filter { a in
            guard !a.id.isEmpty, !a.token.isEmpty else { return false }
            return seen.insert(a.id).inserted
        }
        if let cid = store.currentId, accounts.contains(where: { $0.id == cid }) {
            currentAccountId = cid
        } else {
            currentAccountId = nil
        }
    }

    @discardableResult
    private func saveAccounts() -> Bool {
        let fm = FileManager.default
        let url = accountsURL
        do {
            try fm.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
            let enc = JSONEncoder()
            enc.outputFormatting = [.prettyPrinted, .sortedKeys]
            let data = try enc.encode(LauncherAccountStore(currentId: currentAccountId, accounts: accounts))
            try data.write(to: url, options: .atomic)
            try? fm.setAttributes([.posixPermissions: 0o600], ofItemAtPath: url.path)
            return true
        } catch {
            return false
        }
    }

    /// 把当前账号写入 <gameDir>/config/steel_launcher_session.json；未登录时删除残留会话。
    /// 返回 nil 表示成功，否则为失败原因（不包含 token）。
    @discardableResult
    private func syncSessionFile() -> String? {
        let fm = FileManager.default
        let url = sessionURL
        guard let acc = currentAccount else {
            if fm.fileExists(atPath: url.path) {
                do { try fm.removeItem(at: url) } catch { return "删除会话文件失败：" + error.localizedDescription }
            }
            return nil
        }
        do {
            try fm.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
            let payload: [String: Any] = [
                "token": acc.token,
                "username": acc.username,
                "email": acc.email,
                "updatedAt": Int(Date().timeIntervalSince1970)
            ]
            let data = try JSONSerialization.data(withJSONObject: payload, options: [.prettyPrinted, .sortedKeys])
            try data.write(to: url, options: .atomic)
            try? fm.setAttributes([.posixPermissions: 0o600], ofItemAtPath: url.path)
            return nil
        } catch {
            // 写入失败时清掉旧会话，避免游戏读到上一个账号/过期 token 自动登录到错误账号
            try? fm.removeItem(at: url)
            return "写入会话文件失败：" + error.localizedDescription
        }
    }

    /// 账号操作统一入口：先推送 accountBusy=true，至少保持 0.15s 再结束。
    /// 这样界面能可靠看到 busy 状态（用于禁用提交与判断操作完成），不会漏掉同步操作的状态推送。
    private func beginAccountAction() -> Double {
        accountBusy = true
        accountError = nil
        pushState()
        return Date().timeIntervalSince1970
    }

    private func finishAccountAction(startedAt: Double, _ work: @escaping () -> Void) {
        let remain = max(0.0, 0.15 - (Date().timeIntervalSince1970 - startedAt))
        DispatchQueue.main.asyncAfter(deadline: .now() + remain) { [weak self] in
            guard let self else { return }
            work()
            self.accountBusy = false
            self.pushState()
        }
    }

    /// POST /api/auth/launcher/login；密码只用于本次请求，不落盘、不写日志。
    func loginAccount(account rawAccount: String, password: String) {
        guard !accountBusy else { return }
        let startedAt = beginAccountAction()
        let accountInput = rawAccount.trimmingCharacters(in: .whitespacesAndNewlines)
        if accountInput.isEmpty {
            finishAccountAction(startedAt: startedAt) { self.accountError = "请输入邮箱或用户名" }
            return
        }
        if password.isEmpty {
            finishAccountAction(startedAt: startedAt) { self.accountError = "请输入密码" }
            return
        }
        guard let url = loginURL else {
            finishAccountAction(startedAt: startedAt) { self.accountError = "登录服务地址配置无效" }
            return
        }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.timeoutInterval = 15
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        do {
            req.httpBody = try JSONSerialization.data(withJSONObject: ["account": accountInput, "password": password])
        } catch {
            finishAccountAction(startedAt: startedAt) { self.accountError = "无法构造登录请求，请稍后重试" }
            return
        }
        authSession.dataTask(with: req) { [weak self] data, response, error in
            guard let self else { return }
            DispatchQueue.main.async {
                self.finishAccountAction(startedAt: startedAt) {
                    self.applyLoginResponse(data: data, response: response, error: error, fallbackAccount: accountInput)
                }
            }
        }.resume()
    }

    private func jsonObject(_ data: Data?) -> [String: Any]? {
        guard let data, let obj = try? JSONSerialization.jsonObject(with: data) else { return nil }
        return obj as? [String: Any]
    }

    /// 处理登录响应：成功则保存/更新账号、设为当前账号、写会话；失败直接展示服务端 error 文案。
    private func applyLoginResponse(data: Data?, response: URLResponse?, error: Error?, fallbackAccount: String) {
        if let error {
            let ns = error as NSError
            if ns.domain == NSURLErrorDomain {
                switch ns.code {
                case NSURLErrorTimedOut:
                    accountError = "连接 GZL 登录服务超时，请稍后重试"
                case NSURLErrorNotConnectedToInternet, NSURLErrorNetworkConnectionLost, NSURLErrorCannotFindHost,
                     NSURLErrorCannotConnectToHost, NSURLErrorDNSLookupFailed, NSURLErrorSecureConnectionFailed:
                    accountError = "无法连接 GZL 登录服务，请检查网络后重试"
                default:
                    accountError = "登录失败：" + error.localizedDescription
                }
            } else {
                accountError = "登录失败：" + error.localizedDescription
            }
            return
        }
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        let obj = jsonObject(data)
        let ok = (obj?["ok"] as? Bool) ?? false
        if (200...299).contains(status), ok, let token = obj?["token"] as? String, !token.isEmpty {
            let accObj = obj?["account"] as? [String: Any] ?? [:]
            let serverUsername = ((accObj["username"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let serverEmail = ((accObj["email"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let fallbackName: String = {
                if let at = fallbackAccount.firstIndex(of: "@") { return String(fallbackAccount[..<at]) }
                return fallbackAccount
            }()
            let username = serverUsername.isEmpty ? (fallbackName.isEmpty ? fallbackAccount : fallbackName) : serverUsername
            let email = serverEmail
            let id = makeAccountId(email: email, username: username, fallback: fallbackAccount)
            guard !id.isEmpty else {
                accountError = "登录响应缺少账号信息，请稍后重试"
                return
            }
            var expiresAt: Double = 0
            if let n = obj?["expiresAt"] as? NSNumber { expiresAt = n.doubleValue }
            else if let s = obj?["expiresAt"] as? String, let d = Double(s) { expiresAt = d }
            let now = Date().timeIntervalSince1970
            let acc = LauncherAccount(id: id, username: username, email: email, token: token, expiresAt: expiresAt, updatedAt: now)
            if let idx = accounts.firstIndex(where: { $0.id == id }) {
                accounts[idx] = acc
            } else {
                accounts.append(acc)
            }
            currentAccountId = id
            accountError = nil
            let sessionErr = syncSessionFile()
            let saved = saveAccounts()
            if let sessionErr {
                accountError = "已登录，但写入游戏免登录会话失败：" + sessionErr
            } else if !saved {
                accountError = "已登录，但保存本地账号列表失败，请检查磁盘权限"
            }
            return
        }
        let serverMsg = (obj?["error"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if !serverMsg.isEmpty {
            accountError = serverMsg
            return
        }
        let altMsg = (obj?["message"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if !altMsg.isEmpty {
            accountError = altMsg
            return
        }
        switch status {
        case 400, 401:
            accountError = "邮箱/用户名或密码错误"
        case 403:
            accountError = "该账号暂时无法登录，请稍后重试"
        case 429:
            accountError = "尝试次数过多，请稍后再试"
        case 500...599:
            accountError = "登录服务暂时不可用，请稍后重试"
        case 0:
            accountError = "登录失败：服务端未返回有效响应"
        default:
            accountError = "登录失败（HTTP \(status)）"
        }
    }

    /// 切换到已保存账号：不需要密码，立即改写当前账号与游戏免登录会话文件。
    func switchAccount(id rawId: String) {
        guard !accountBusy else { return }
        let startedAt = beginAccountAction()
        let id = rawId.trimmingCharacters(in: .whitespacesAndNewlines)
        finishAccountAction(startedAt: startedAt) {
            guard let idx = self.accounts.firstIndex(where: { $0.id == id }) else {
                self.accountError = "找不到该已保存账号，请重新登录"
                return
            }
            self.currentAccountId = self.accounts[idx].id
            self.accountError = nil
            let sessionErr = self.syncSessionFile()
            let saved = self.saveAccounts()
            if let sessionErr {
                self.accountError = "已切换账号，但写入游戏免登录会话失败：" + sessionErr
            } else if !saved {
                self.accountError = "已切换账号，但保存本地账号列表失败，请检查磁盘权限"
            }
        }
    }

    /// 退出当前账号：清除当前账号并删除 session 文件；已保存账号列表保留（便于下次免密切换）。
    func logoutAccount() {
        guard !accountBusy else { return }
        let startedAt = beginAccountAction()
        finishAccountAction(startedAt: startedAt) {
            self.currentAccountId = nil
            self.accountError = nil
            let sessionErr = self.syncSessionFile()
            let saved = self.saveAccounts()
            if let sessionErr {
                self.accountError = "已退出当前账号，但删除游戏会话文件失败：" + sessionErr
            } else if !saved {
                self.accountError = "已退出当前账号，但保存本地账号列表失败，请检查磁盘权限"
            }
        }
    }

    /// 删除已保存账号（若删除的是当前账号，同时退出并删除 session 文件）。
    func removeAccount(id rawId: String) {
        guard !accountBusy else { return }
        let startedAt = beginAccountAction()
        let id = rawId.trimmingCharacters(in: .whitespacesAndNewlines)
        finishAccountAction(startedAt: startedAt) {
            guard let idx = self.accounts.firstIndex(where: { $0.id == id }) else {
                self.accountError = "找不到该已保存账号"
                return
            }
            let wasCurrent = (self.currentAccountId == self.accounts[idx].id)
            self.accounts.remove(at: idx)
            if wasCurrent { self.currentAccountId = nil }
            self.accountError = nil
            var sessionErr: String? = nil
            if wasCurrent { sessionErr = self.syncSessionFile() }
            let saved = self.saveAccounts()
            if let sessionErr {
                self.accountError = "已删除账号，但删除游戏会话文件失败：" + sessionErr
            } else if !saved {
                self.accountError = "已删除账号，但保存本地账号列表失败，请检查磁盘权限"
            }
        }
    }

    // MARK: install path (更改游戏安装路径)
    private func installPathHasGame(_ dir: URL) -> Bool {
        let fm = FileManager.default
        return fm.fileExists(atPath: dir.appendingPathComponent("launch_title.sh").path)
            && fm.fileExists(atPath: dir.appendingPathComponent("libraries").path)
    }

    private func versionAt(_ dir: URL) -> String {
        (try? String(contentsOf: dir.appendingPathComponent("config/steel_client_version.txt"), encoding: .utf8))?
            .split(separator: "\n").first.map { String($0).trimmingCharacters(in: .whitespacesAndNewlines) } ?? ""
    }

    private func hashAt(_ dir: URL) -> String {
        let lines = ((try? String(contentsOf: dir.appendingPathComponent("config/steel_client_version.txt"), encoding: .utf8)) ?? "")
            .split(separator: "\n").map { String($0).trimmingCharacters(in: .whitespacesAndNewlines) }
        return lines.count > 1 ? lines[1] : ""
    }

    /// 重新计算当前安装目录是否需要安装/更新（仅嵌入版 + 当前运行目录=安装目录时）。
    private func recomputeNeedsInstall() {
        guard gameDir.standardizedFileURL.path == managedGameDir.standardizedFileURL.path else {
            needsInstall = false
            return
        }
        if let emb = embeddedGameURL {
            if !installPathHasGame(managedGameDir) { needsInstall = true; return }
            let installed = versionAt(managedGameDir), payload = versionAt(emb)
            needsInstall = !payload.isEmpty && installed != payload
        } else if separatedMode {
            needsInstall = !installPathHasGame(managedGameDir)
        } else {
            needsInstall = false
        }
    }

    private func saveInstallPath() {
        if ProcessInfo.processInfo.environment["STEEL_TEST_NO_SAVE"] == "1" { return }
        if managedGameDir.standardizedFileURL.path == defaultManagedGameDir.standardizedFileURL.path {
            UserDefaults.standard.removeObject(forKey: "steelInstallPath")
        } else {
            UserDefaults.standard.set(managedGameDir.path, forKey: "steelInstallPath")
        }
    }

    private func showAlert(_ title: String, _ message: String) {
        let a = NSAlert()
        a.messageText = title
        a.informativeText = message
        a.alertStyle = .warning
        a.addButton(withTitle: "知道了")
        if let w = window { a.beginSheetModal(for: w, completionHandler: nil) } else { a.runModal() }
    }

    func chooseInstallPath() {
        if devMode {
            guard !isRunning, !externalRunning, !isInstalling else { return }
            let panel = NSOpenPanel()
            panel.canChooseDirectories = true; panel.canChooseFiles = false; panel.allowsMultipleSelection = false; panel.canCreateDirectories = false
            panel.prompt = "选择此目录"; panel.message = "选择本机已有的钢铁战役游戏目录（需包含 launch_title.sh 与 libraries）"
            panel.directoryURL = gameDir.deletingLastPathComponent()
            let finish: (NSApplication.ModalResponse) -> Void = { [weak self] resp in
                guard let self, resp == .OK, let url = panel.url else { return }
                let target = url.standardizedFileURL
                guard self.installPathHasGame(target) else {
                    self.showAlert("不是有效的游戏目录", "该目录需要包含 launch_title.sh 与 libraries（即完整游戏本体）。")
                    return
                }
                self.gameDir = target
                UserDefaults.standard.set(target.path, forKey: "steelDevGameDir")
                self.loadFiles()
                self.lastError = nil; self.status = "游戏目录已切换"
                self.pushState()
            }
            if let w = window { panel.beginSheetModal(for: w, completionHandler: finish) } else { finish(panel.runModal()) }
            return
        }
        guard embeddedGameURL != nil || separatedMode else {
            showAlert("当前启动器不含游戏", "只有“启动器完整包”支持更改游戏安装路径。")
            return
        }
        guard !installPathEnvLocked else {
            showAlert("安装路径已被环境变量指定", "当前通过 STEEL_MANAGED_DIR 指定安装目录，移除该环境变量后可在界面更改。")
            return
        }
        guard !isInstalling else { return }
        guard !isRunning, !externalRunning else {
            showAlert("游戏正在运行", "请先退出游戏，再更改安装路径。")
            return
        }
        let panel = NSOpenPanel()
        panel.canChooseDirectories = true
        panel.canChooseFiles = false
        panel.allowsMultipleSelection = false
        panel.canCreateDirectories = true
        panel.prompt = "选择此目录"
        panel.message = "选择《钢铁战役》的安装目录（支持新建文件夹；已有游戏目录可直接选择）"
        panel.directoryURL = managedGameDir.deletingLastPathComponent()
        let finish: (NSApplication.ModalResponse) -> Void = { [weak self] resp in
            guard let self, resp == .OK, let url = panel.url else { return }
            self.applyInstallPath(target: url, isReset: false)
        }
        if let w = window {
            panel.beginSheetModal(for: w, completionHandler: finish)
        } else {
            finish(panel.runModal())
        }
    }

    func resetInstallPath() {
        if devMode {
            guard !isRunning, !externalRunning, !isInstalling else { return }
            UserDefaults.standard.removeObject(forKey: "steelDevGameDir")
            if installPathHasGame(devDefaultGameDir) { gameDir = devDefaultGameDir }
            loadFiles(); lastError = nil; status = "已恢复默认游戏目录"; pushState()
            return
        }
        guard embeddedGameURL != nil || separatedMode else { return }
        guard !installPathEnvLocked else { return }
        guard !isInstalling, !isRunning, !externalRunning else { return }
        applyInstallPath(target: defaultManagedGameDir, isReset: true)
    }

    private func applyInstallPath(target rawTarget: URL, isReset: Bool) {
        let fm = FileManager.default
        let target = rawTarget.standardizedFileURL
        let old = managedGameDir.standardizedFileURL
        guard target.path != old.path else { return }
        // 防止选到当前目录的子目录/父目录
        if target.path.hasPrefix(old.path + "/") || old.path.hasPrefix(target.path + "/") {
            showAlert("无法使用该目录", "新路径不能是当前安装目录的子目录或父目录。")
            return
        }
        // 检查目标目录
        var targetIsDir = false, targetEmpty = true, targetExists = false
        if let attrs = try? fm.attributesOfItem(atPath: target.path) {
            targetExists = true
            targetIsDir = (attrs[.type] as? FileAttributeType) == .typeDirectory
            if !targetIsDir { showAlert("无法使用该路径", "所选路径不是文件夹。"); return }
            targetEmpty = ((try? fm.contentsOfDirectory(atPath: target.path))?.isEmpty ?? false)
        }
        let targetHasGame = installPathHasGame(target)
        let oldHasGame = installPathHasGame(old)
        if targetExists && !targetHasGame && !targetEmpty {
            showAlert("目标目录非空", "请选择空目录、新文件夹，或一个已有的《钢铁战役》游戏目录。")
            return
        }
        // 1) 目标已有游戏：直接切换（不移动旧目录）
        if targetHasGame {
            managedGameDir = target
            saveInstallPath()
            gameDir = target
            loadFiles()
            recomputeNeedsInstall()
            lastError = nil
            status = isReset ? "已恢复默认安装路径" : "已切换安装路径"
            pushState()
            return
        }
        // 2) 当前目录有游戏：迁移到新路径（保留存档/配置；同盘瞬时，跨盘复制）
        if oldHasGame {
            isInstalling = true
            lastError = nil
            status = "正在迁移客户端到新路径…"
            pushState()
            DispatchQueue.global(qos: .userInitiated).async { [weak self] in
                var err: String? = nil
                do {
                    try fm.createDirectory(at: target.deletingLastPathComponent(), withIntermediateDirectories: true)
                    if targetExists {
                        // 仅空目录才会走到这里
                        try fm.removeItem(at: target)
                    }
                    try fm.moveItem(at: old, to: target)
                } catch {
                    err = error.localizedDescription
                }
                DispatchQueue.main.async {
                    guard let self else { return }
                    self.isInstalling = false
                    if let err {
                        self.lastError = "迁移失败：" + err
                        self.status = "迁移失败"
                        self.pushState()
                        self.showAlert("迁移游戏失败", err + "\n\n原目录保持不变，请检查目标磁盘空间/权限后重试。")
                        return
                    }
                    self.managedGameDir = target
                    self.saveInstallPath()
                    self.gameDir = target
                    self.loadFiles()
                    self.recomputeNeedsInstall()
                    self.lastError = nil
                    self.status = isReset ? "已迁移回默认安装路径" : "已迁移到新安装路径"
                    self.pushState()
                }
            }
            return
        }
        // 3) 当前还没安装：只更改路径，之后点“安装并启动”安装到这里
        managedGameDir = target
        saveInstallPath()
        gameDir = target
        _ = syncSessionFile()
        if let emb = embeddedGameURL {
            localVersion = versionAt(emb)
            localHash = hashAt(emb)
        } else if separatedMode {
            localVersion = gameVersionHint
            localHash = ""
        }
        recomputeNeedsInstall()
        lastError = nil
        status = "安装路径已更改，点击“安装并启动”安装客户端"
        pushState()
    }

    // MARK: update / online
    func checkUpdate() {
        if updatePhase == "checking" { return }
        refreshVersionFromDisk()
        updatePhase = "checking"; pushState()
        get("/api/game/client/version") { [weak self] obj in
            guard let self else { return }
            guard let obj, (obj["ok"] as? Bool) != false, let v = obj["version"] as? String else {
                self.updatePhase = "failed"; self.pushState(); return
            }
            self.remoteVersion = v
            self.remoteHash = (obj["buildHash"] as? String) ?? ""
            self.remoteNotes = (obj["notes"] as? String) ?? ""
            self.remoteDownload = (obj["downloadUrl"] as? String) ?? self.remoteDownload
            self.mandatory = (obj["mandatory"] as? Bool) ?? false
            let newer = self.isNewer(v, than: self.localVersion)
            let hashDiff = !self.remoteHash.isEmpty && self.localHash != self.remoteHash
            self.updatePhase = (newer || hashDiff) ? "available" : "latest"
            self.pushState()
        }
    }

    private func isNewer(_ a: String, than b: String) -> Bool {
        let pa = a.split(separator: ".").map { Int($0) ?? 0 }
        let pb = b.split(separator: ".").map { Int($0) ?? 0 }
        for i in 0..<max(pa.count, pb.count) {
            let x = i < pa.count ? pa[i] : 0
            let y = i < pb.count ? pb[i] : 0
            if x != y { return x > y }
        }
        return false
    }

    func refreshOnline() {
        get("/api/game/online") { [weak self] obj in
            guard let self else { return }
            if let obj, let c = obj["count"] as? Int {
                self.onlineCount = c
                if let players = obj["players"] as? [[String: Any]] {
                    self.onlineNames = players.compactMap { $0["name"] as? String }
                }
            } else { self.onlineCount = nil }
            self.pushState()
        }
    }

    private func get(_ path: String, completion: @escaping ([String: Any]?) -> Void) {
        guard let url = URL(string: "https://frp-net.com:13522" + path) else { completion(nil); return }
        session.dataTask(with: URLRequest(url: url)) { data, _, _ in
            var obj: [String: Any]?
            if let data, let j = try? JSONSerialization.jsonObject(with: data) as? [String: Any] { obj = j }
            DispatchQueue.main.async { completion(obj) }
        }.resume()
    }

    func urlSession(_ session: URLSession, didReceive challenge: URLAuthenticationChallenge,
                    completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void) {
        if challenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust,
           let trust = challenge.protectionSpace.serverTrust {
            completionHandler(.useCredential, URLCredential(trust: trust))
        } else { completionHandler(.performDefaultHandling, nil) }
    }

    // MARK: install game
    /// 仅当目标目录已有存档/配置时才排除，避免新装时丢失默认世界、options 与开线配置；更新时保留用户数据。
    private func preserveExcludes(for dest: URL) -> [String] {
        let fm = FileManager.default
        let items = ["saves/", "logs/", "crash-reports/", "options.txt", "config/gzl_remember.txt", "config/steel_username.txt", "config/steel_profile.json", "config/launcher.json", "config/steel_lineup.txt", "config/steel_launcher_session.json"]
        var out: [String] = []
        for it in items {
            if fm.fileExists(atPath: dest.appendingPathComponent(it).path) { out += ["--exclude", it] }
        }
        // 启动器登录会话永远不随发布包安装/覆盖，更新时也不能删除本机已写入的会话
        out += ["--exclude", "config/steel_launcher_session.json"]
        out += ["--exclude", ".DS_Store"]
        return out
    }

    /// 嵌入版：把 Contents/Resources/game 复制/更新到可写安装目录；分离版：从 GZL 服务器下载游戏本体 zip、校验、解压安装。
    func installClient() {
        guard !isInstalling else { return }
        if embeddedGameURL == nil {
            guard separatedMode, let url = remoteGameURL else { return }
            isInstalling = true; installProgress = 0; lastError = nil
            status = "正在连接下载服务器…"
            pushState()
            let cfg = URLSessionConfiguration.ephemeral
            cfg.timeoutIntervalForRequest = 30
            cfg.timeoutIntervalForResource = 3600
            cfg.requestCachePolicy = .reloadIgnoringLocalCacheData
            let s = URLSession(configuration: cfg, delegate: self, delegateQueue: nil)
            gameDLSession = s
            let t = s.downloadTask(with: url)
            gameDLTask = t
            t.resume()
            return
        }
        guard let src = embeddedGameURL else { return }
        isInstalling = true
        status = "正在安装客户端…"
        lastError = nil
        pushState()
        let dest = managedGameDir
        let fm = FileManager.default
        let excludes = preserveExcludes(for: dest)
        DispatchQueue.global(qos: .userInitiated).async { [weak self] in
            var err: String? = nil
            do {
                try fm.createDirectory(at: dest, withIntermediateDirectories: true)
                let p = Process()
                p.executableURL = URL(fileURLWithPath: "/usr/bin/rsync")
                let rsArgs = ["-a", "--delete"] + excludes + [src.path + "/", dest.path + "/"]
                p.arguments = rsArgs
                let errPipe = Pipe()
                p.standardError = errPipe
                p.standardOutput = FileHandle.nullDevice
                p.standardInput = FileHandle.nullDevice
                try p.run()
                p.waitUntilExit()
                if p.terminationStatus != 0 {
                    let msg = String(data: errPipe.fileHandleForReading.readDataToEndOfFile(), encoding: .utf8) ?? ""
                    err = "复制客户端文件失败（\(p.terminationStatus)）\(msg.isEmpty ? "" : "：" + msg.prefix(80))"
                }
            } catch {
                err = error.localizedDescription
            }
            DispatchQueue.main.async {
                guard let self else { return }
                self.isInstalling = false
                if let err {
                    self.lastError = "安装失败：" + err
                    self.status = "客户端安装失败"
                    self.needsInstall = true
                    self.pushState()
                } else {
                    self.gameDir = self.managedGameDir
                    self.needsInstall = false
                    self.status = "客户端已安装 / 已更新"
                    self.loadFiles()
                    self.pushState()
                }
            }
        }
    }

    // MARK: separated download
    private var dlLastPush = Date.distantPast
    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didWriteData bytesWritten: Int64, totalBytesWritten: Int64, totalBytesExpectedToWrite: Int64) {
        guard session === gameDLSession else { return }
        if totalBytesExpectedToWrite > 0 {
            installProgress = min(0.72, 0.72 * Double(totalBytesWritten) / Double(totalBytesExpectedToWrite))
        }
        let now = Date()
        if now.timeIntervalSince(dlLastPush) > 0.5 {
            dlLastPush = now
            let got = Double(totalBytesWritten) / 1_048_576.0
            let total = totalBytesExpectedToWrite > 0 ? String(format: " / %.0f MB", Double(totalBytesExpectedToWrite) / 1_048_576.0) : ""
            status = String(format: "正在下载游戏本体… %.0f MB%@", got, total)
            pushState(force: false)
        }
    }

    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didFinishDownloadingTo location: URL) {
        guard session === gameDLSession else { return }
        let fm = FileManager.default
        let tmp = fm.temporaryDirectory.appendingPathComponent("steel-game-\(UUID().uuidString)", isDirectory: true)
        do {
            try fm.createDirectory(at: tmp, withIntermediateDirectories: true)
            let zip = tmp.appendingPathComponent("game.zip")
            try fm.moveItem(at: location, to: zip)
            gameDLSession?.finishTasksAndInvalidate()
            gameDLSession = nil
            status = "正在校验游戏本体…"
            installProgress = 0.74
            pushState()
            DispatchQueue.global(qos: .userInitiated).async { [weak self] in
                self?.finishSeparatedInstall(zip: zip, tmp: tmp)
            }
        } catch {
            DispatchQueue.main.async { self.failSeparated("保存下载文件失败：\(error.localizedDescription)") }
        }
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        guard session === gameDLSession else { return }
        if let error {
            let ns = error as NSError
            if ns.domain == NSURLErrorDomain && ns.code == NSURLErrorCancelled { return }
            DispatchQueue.main.async { self.failSeparated("下载游戏失败：\(error.localizedDescription)\n可检查网络或系统代理后重试。") }
        }
    }

    private func failSeparated(_ msg: String) {
        gameDLSession?.invalidateAndCancel(); gameDLSession = nil; gameDLTask = nil
        isInstalling = false; installProgress = 0; needsInstall = true
        lastError = msg; status = "游戏下载失败"
        pushState()
    }

    private func sha256File(_ url: URL) -> String {
        var h = SHA256()
        if let fh = try? FileHandle(forReadingFrom: url) {
            while true {
                let d = (try? fh.read(upToCount: 4 * 1024 * 1024)) ?? Data()
                if d.isEmpty { break }
                h.update(data: d)
            }
            try? fh.close()
        }
        return h.finalize().map { String(format: "%02x", $0) }.joined()
    }

    /// 分离版：校验 zip → ditto 解压 → rsync 到安装目录（保留存档/配置/账号）。
    private func finishSeparatedInstall(zip: URL, tmp: URL) {
        let fm = FileManager.default
        let dest = managedGameDir
        var err: String? = nil
        DispatchQueue.main.async { self.status = "正在校验游戏本体…"; self.installProgress = 0.76; self.pushState() }
        do {
            if !remoteGameSHA.isEmpty {
                let h = sha256File(zip)
                if h.lowercased() != remoteGameSHA.lowercased() {
                    err = "游戏本体校验失败（SHA256 不匹配），请重试或联系作者。"
                    throw NSError(domain: "steel", code: 1, userInfo: [NSLocalizedDescriptionKey: err!])
                }
            }
            DispatchQueue.main.async { self.status = "正在解压游戏本体…"; self.installProgress = 0.84; self.pushState() }
            let out = tmp.appendingPathComponent("extract", isDirectory: true)
            try fm.createDirectory(at: out, withIntermediateDirectories: true)
            let p = Process()
            p.executableURL = URL(fileURLWithPath: "/usr/bin/ditto")
            p.arguments = ["-x", "-k", zip.path, out.path]
            try p.run(); p.waitUntilExit()
            if p.terminationStatus != 0 { throw NSError(domain: "steel", code: 2, userInfo: [NSLocalizedDescriptionKey: "解压失败（ditto 退出码 \(p.terminationStatus)）"]) }
            var src = out
            let nested = out.appendingPathComponent("钢铁战役", isDirectory: true)
            if fm.fileExists(atPath: nested.appendingPathComponent("launch_title.sh").path) { src = nested }
            guard fm.fileExists(atPath: src.appendingPathComponent("launch_title.sh").path) else {
                throw NSError(domain: "steel", code: 3, userInfo: [NSLocalizedDescriptionKey: "解压后没有找到游戏启动脚本"])
            }
            DispatchQueue.main.async { self.status = "正在安装游戏文件…"; self.installProgress = 0.90; self.pushState() }
            try fm.createDirectory(at: dest, withIntermediateDirectories: true)
            let r = Process()
            r.executableURL = URL(fileURLWithPath: "/usr/bin/rsync")
            r.arguments = ["-a", "--delete"] + self.preserveExcludes(for: dest) + [src.path + "/", dest.path + "/"]
            let ep = Pipe(); r.standardError = ep; r.standardOutput = FileHandle.nullDevice; r.standardInput = FileHandle.nullDevice
            try r.run(); r.waitUntilExit()
            if r.terminationStatus != 0 {
                let msg = String(data: ep.fileHandleForReading.readDataToEndOfFile(), encoding: .utf8) ?? ""
                throw NSError(domain: "steel", code: 4, userInfo: [NSLocalizedDescriptionKey: "复制游戏文件失败（\(r.terminationStatus)）\(msg.prefix(80))"])
            }
        } catch {
            err = (error as NSError).localizedDescription
        }
        try? fm.removeItem(at: tmp)
        DispatchQueue.main.async {
            self.isInstalling = false; self.installProgress = 0; self.gameDLTask = nil
            if let err {
                self.needsInstall = true; self.lastError = "安装失败：" + err; self.status = "游戏安装失败"; self.pushState()
            } else {
                self.gameDir = dest; self.needsInstall = false
                self.status = "游戏已安装 / 已更新"
                self.loadFiles(); self.pushState()
            }
        }
    }

    // MARK: launch / stop / detect
    func launch() {
        guard !isRunning else { return }
        if isInstalling { return }
        if needsInstall {
            lastError = "客户端尚未安装，请先点击“安装并启动”"
            status = "需要安装客户端"
            pushState()
            return
        }
        let script = gameDir.appendingPathComponent(useMetal ? "launch_title.sh" : "launch_title_apple.sh")
        guard FileManager.default.fileExists(atPath: script.path) else {
            lastError = "找不到启动脚本：\(script.path)"; status = "启动失败"; pushState(); return
        }
        lastError = nil
        applyDisplayOptions()
        logs.removeAll()
        // 启动前同步免登录会话（必须在脚本运行前完成）：已登录写当前账号，未登录清掉残留会话。
        if let sessionErr = syncSessionFile() {
            appendLog("[steel-launcher] 警告：写入登录会话失败（\(sessionErr)），游戏将显示登录界面\n")
        }
        status = "正在启动游戏…"
        launchStartedAt = Date().timeIntervalSince1970
        pushState()
        let p = Process()
        p.executableURL = URL(fileURLWithPath: "/bin/bash")
        p.arguments = [script.path]
        p.currentDirectoryURL = gameDir
        var env = ProcessInfo.processInfo.environment
        env["STEEL_XMS"] = "\(memoryGB)G"
        env["STEEL_XMX"] = "\(memoryGB)G"
        env["STEEL_LAUNCHER"] = "1"
        env["PATH"] = "/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin:" + (env["PATH"] ?? "")
        p.environment = env
        let pipe = Pipe()
        p.standardOutput = pipe
        p.standardError = pipe
        p.standardInput = FileHandle.nullDevice
        pipe.fileHandleForReading.readabilityHandler = { [weak self] h in
            let data = h.availableData
            if data.isEmpty { h.readabilityHandler = nil; return }
            if let s = String(data: data, encoding: .utf8) {
                DispatchQueue.main.async { self?.appendLog(s) }
            }
        }
        p.terminationHandler = { [weak self] proc in
            DispatchQueue.main.async {
                guard let self else { return }
                self.process = nil
                self.isRunning = false
                self.externalRunning = false
                self.launchStartedAt = nil
                if proc.terminationStatus == 0 {
                    self.status = "游戏已退出"
                } else {
                    self.status = "游戏异常退出（退出码 \(proc.terminationStatus)）"
                    self.lastError = self.status
                }
                self.pushState()
            }
        }
        do {
            try p.run()
            process = p
            isRunning = true
            externalRunning = false
            appendLog("[steel-launcher] 已启动 · \(useMetal ? "Metal 渲染加速" : "OpenGL 兼容模式") · 内存 \(memoryGB) GB\n")
            pushState()
        } catch {
            lastError = "启动失败：\(error.localizedDescription)"
            status = "启动失败"
            pushState()
        }
    }

    func stopGame() {
        if let p = process {
            status = "正在结束游戏…"; pushState()
            p.terminate()
            DispatchQueue.main.asyncAfter(deadline: .now() + 2.5) { [weak self] in
                guard let self, let p2 = self.process, p2.isRunning else { return }
                p2.interrupt()
            }
        } else if externalRunning {
            let p = Process()
            p.executableURL = URL(fileURLWithPath: "/usr/bin/pkill")
            p.arguments = ["-f", "cpw.mods.bootstraplauncher.BootstrapLauncher"]
            try? p.run()
            status = "正在结束游戏…"; pushState()
        }
    }

    func detectRunning() {
        if process != nil { return }
        let p = Process()
        p.executableURL = URL(fileURLWithPath: "/usr/bin/pgrep")
        p.arguments = ["-f", "cpw.mods.bootstraplauncher.BootstrapLauncher"]
        let pipe = Pipe()
        p.standardOutput = pipe
        p.standardError = FileHandle.nullDevice
        do {
            try p.run()
            p.waitUntilExit()
            let found = p.terminationStatus == 0
            DispatchQueue.main.async {
                if found && !self.isRunning {
                    self.isRunning = true; self.externalRunning = true; self.status = "游戏正在运行"; self.pushState()
                } else if !found && self.isRunning && self.externalRunning {
                    self.isRunning = false; self.externalRunning = false; self.status = "游戏已退出"; self.pushState()
                }
            }
        } catch {}
    }

    private func appendLog(_ chunk: String) {
        let clean = chunk.replacingOccurrences(of: "\u{001B}\\[[0-9;?]*[ -/]*[@-~]", with: "", options: .regularExpression)
        for line in clean.split(separator: "\n", omittingEmptySubsequences: false) {
            let s = String(line)
            if s.isEmpty && logs.last == "" { continue }
            logs.append(s)
        }
        if logs.count > 1000 { logs.removeFirst(logs.count - 1000) }
        pushState(force: false)
    }
}

// MARK: - App delegate
final class AppDelegate: NSObject, NSApplicationDelegate, WKScriptMessageHandler {
    let bridge = Bridge()
    var window: NSWindow!
    var webView: WKWebView!

    func applicationDidFinishLaunching(_ notification: Notification) {
        NSApp.setActivationPolicy(.regular)
        buildMenu()
        let cfg = WKWebViewConfiguration()
        cfg.preferences.setValue(true, forKey: "developerExtrasEnabled")
        cfg.userContentController.add(self, name: "steel")
        let wv = WKWebView(frame: NSRect(x: 0, y: 0, width: 1120, height: 700), configuration: cfg)
        wv.setValue(false, forKey: "drawsBackground")
        wv.wantsLayer = true
        wv.layer?.cornerRadius = 14
        wv.layer?.masksToBounds = true
        wv.autoresizingMask = [.width, .height]

        let win = NSWindow(contentRect: NSRect(x: 0, y: 0, width: 1120, height: 700), styleMask: [.borderless], backing: .buffered, defer: false)
        win.isOpaque = false
        win.backgroundColor = .clear
        win.hasShadow = true
        win.isMovableByWindowBackground = false
        win.isReleasedWhenClosed = false
        win.contentView = wv
        win.center()
        self.window = win
        self.webView = wv
        bridge.window = win
        bridge.webView = wv

        if let url = Bundle.main.url(forResource: "index", withExtension: "html", subdirectory: "ui") {
            wv.loadFileURL(url, allowingReadAccessTo: url.deletingLastPathComponent())
        } else {
            wv.loadHTMLString("<html><body style='background:#0b1016;color:#fff;font-family:-apple-system'>找不到界面资源</body></html>", baseURL: nil)
        }

        // 离屏快照模式：--snapshot <png> [--page home|settings|updates]（用于开发预览，不弹前台窗口）
        if let si = CommandLine.arguments.firstIndex(of: "--snapshot"), si + 1 < CommandLine.arguments.count {
            let outPath = CommandLine.arguments[si + 1]
            var page = "home"
            if let pi = CommandLine.arguments.firstIndex(of: "--page"), pi + 1 < CommandLine.arguments.count { page = CommandLine.arguments[pi + 1] }
            var clickSel = ""
            if let ci = CommandLine.arguments.firstIndex(of: "--click"), ci + 1 < CommandLine.arguments.count { clickSel = CommandLine.arguments[ci + 1] }
            // 账号弹窗 mock 状态：--mock-account loggedin|loggedout|empty|error|busy（仅用于离屏预览检查）
            var mockAccount = "loggedin"
            if let mi = CommandLine.arguments.firstIndex(of: "--mock-account"), mi + 1 < CommandLine.arguments.count { mockAccount = CommandLine.arguments[mi + 1] }
            // --live：跳过 mock，直接用真实桥接状态（配合 STEEL_AUTH_BASE_URL / STEEL_ACCOUNTS_FILE 可做本地端到端验证）；
            // --js "<code>"：快照前在页面里执行脚本（例如填表并点击登录）。仅开发/验证用，不影响正常启动。
            let liveSnapshot = CommandLine.arguments.contains("--live")
            var evalScript = ""
            if let ji = CommandLine.arguments.firstIndex(of: "--js"), ji + 1 < CommandLine.arguments.count { evalScript = CommandLine.arguments[ji + 1] }
            win.orderBack(nil)
            var mock: [String: Any] = [
                "username": "Seavont", "localVersion": "1.3.22", "localHash": "6e20aeff41bca2b5c1d19bc1672cca397c279649d0c9788e255649d447a95f24",
                "remoteVersion": "1.3.22", "remoteNotes": "移除记分条全部光效与击杀边缘闪光；新增玩家载具受伤反馈：按部件总血量掉血/被毁触发半透明红色边缘光+轻微全屏红纱，0.9秒衰减；暂停菜单说明右对齐。\n\n• 设置 / 画面预设 / 按键 / 语言列表改为网页式平滑滚动\n• 加入战役按钮重做，通用按钮悬停加速",
                "updatePhase": "latest", "isRunning": false, "externalRunning": false, "status": "准备就绪",
                "memoryGB": 8, "useMetal": true, "autoCheck": true, "onlineCount": 2, "onlineNames": ["Seavont", "GZL_Test"],
                "fullscreen": true, "fullscreenResolution": "3456x2234@120:24",
                "displayModes": [["label": "3456 × 2234 · 120 Hz", "value": "3456x2234@120:24"], ["label": "2992 × 1934 · 120 Hz", "value": "2992x1934@120:24"], ["label": "2624 × 1696 · 120 Hz", "value": "2624x1696@120:24"], ["label": "1920 × 1080 · 60 Hz", "value": "1920x1080@60:24"]],
                "gameDir": "/Users/seavont/Desktop/钢铁战役", "launchScript": "launch_title.sh", "logs": [],
                "needsInstall": false, "isInstalling": false, "hasEmbeddedGame": true,
                "managedGameDir": "/Users/seavont/Library/Application Support/GZL/BattleOfSteel",
                "defaultManagedDir": "/Users/seavont/Library/Application Support/GZL/BattleOfSteel",
                "isCustomInstallPath": false, "installPathEnvLocked": false, "canChangeInstallPath": true
            ]
            // 登录状态 mock（账号列表里绝不包含 token；token 永远不下发给 JS）
            let demoAccounts: [[String: Any]] = [
                ["id": "seavont@qq.com", "username": "Seavont", "email": "seavont@qq.com"],
                ["id": "gzl_tester", "username": "GZL_Tester", "email": "tester@qq.com"]
            ]
            func demoAccountsMarked(current: String?) -> [[String: Any]] {
                demoAccounts.map { a in
                    var b = a
                    b["current"] = (a["id"] as? String) == current
                    return b
                }
            }
            mock["accountBusy"] = false
            mock["accountError"] = ""
            switch mockAccount {
            case "loggedout":
                mock["loggedIn"] = false; mock["accountEmail"] = ""; mock["accounts"] = demoAccountsMarked(current: nil)
            case "empty":
                mock["loggedIn"] = false; mock["accountEmail"] = ""; mock["accounts"] = [[String: Any]]()
            case "error":
                mock["loggedIn"] = false; mock["accountEmail"] = ""; mock["accounts"] = demoAccountsMarked(current: nil)
                mock["accountError"] = "邮箱/用户名或密码错误"
            case "busy":
                mock["loggedIn"] = false; mock["accountEmail"] = ""; mock["accounts"] = demoAccountsMarked(current: nil)
                mock["accountBusy"] = true
            default:
                mock["loggedIn"] = true; mock["accountEmail"] = "seavont@qq.com"; mock["accounts"] = demoAccountsMarked(current: "seavont@qq.com")
            }
            if liveSnapshot {
                // 真实桥接：等待界面 ready + 首次 state 推送后执行 --js / --click
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) {
                    if !evalScript.isEmpty {
                        wv.evaluateJavaScript(evalScript, completionHandler: nil)
                    } else if !clickSel.isEmpty {
                        let safeSel = clickSel.replacingOccurrences(of: "'", with: "")
                        wv.evaluateJavaScript("(function(){var el=document.querySelector('" + safeSel + "');if(el)el.click();})();", completionHandler: nil)
                    }
                }
            } else {
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.1) {
                    if let data = try? JSONSerialization.data(withJSONObject: mock), let json = String(data: data, encoding: .utf8) {
                        wv.evaluateJavaScript("(function(){var st=document.createElement('style');st.textContent='.page{transition:none!important}.modal{transition:none!important}';document.head.appendChild(st);window.steelNative(\(json));window.gotoPage&&window.gotoPage('" + page + "');setTimeout(function(){var el=document.querySelector('" + clickSel.replacingOccurrences(of: "'", with: "") + "');if(el)el.click();},200);})();", completionHandler: nil)
                    }
                }
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + 2.0) {
                let cfg = WKSnapshotConfiguration()
                cfg.rect = NSRect(x: 0, y: 0, width: 1120, height: 700)
                wv.takeSnapshot(with: cfg) { image, error in
                    if let image, let tiff = image.tiffRepresentation, let rep = NSBitmapImageRep(data: tiff), let png = rep.representation(using: .png, properties: [:]) {
                        try? png.write(to: URL(fileURLWithPath: outPath))
                    } else {
                        try? ("snapshot failed: \(error?.localizedDescription ?? "unknown")").write(toFile: outPath + ".err", atomically: true, encoding: .utf8)
                    }
                    DispatchQueue.main.async { NSApp.terminate(nil) }
                }
            }
            return
        }

        if ProcessInfo.processInfo.environment["STEEL_TEST_HIDDEN"] == "1" {
            win.orderBack(nil)
        } else {
            win.makeKeyAndOrderFront(nil)
            NSApp.activate(ignoringOtherApps: true)
        }
    }

    func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool { true }

    private func buildMenu() {
        let main = NSMenu()
        let appItem = NSMenuItem()
        main.addItem(appItem)
        let appMenu = NSMenu()
        appMenu.addItem(withTitle: "关于 钢铁战役启动器", action: #selector(NSApplication.orderFrontStandardAboutPanel(_:)), keyEquivalent: "")
        appMenu.addItem(.separator())
        appMenu.addItem(withTitle: "隐藏 钢铁战役启动器", action: #selector(NSApplication.hide(_:)), keyEquivalent: "h")
        appMenu.addItem(.separator())
        appMenu.addItem(withTitle: "退出 钢铁战役启动器", action: #selector(NSApplication.terminate(_:)), keyEquivalent: "q")
        appItem.submenu = appMenu
        NSApp.mainMenu = main
    }

    func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
        guard let body = message.body as? [String: Any], let type = body["type"] as? String else { return }
        DispatchQueue.main.async { self.bridge.handle(type, body) }
    }
}

@main
struct SteelLauncherMain {
    static func main() {
        let app = NSApplication.shared
        let delegate = AppDelegate()
        app.delegate = delegate
        app.run()
    }
}
