import AppKit
import WebKit
import Foundation
import CryptoKit
import Security

// MARK: - Installer bridge
final class InstallerBridge: NSObject, URLSessionDownloadDelegate, WKScriptMessageHandler {
    weak var window: NSWindow?
    weak var webView: WKWebView?

    // 发布信息（与 GitHub Release v1.3.23 对应）
    let version = "1.3.23"
    let baseURL = "https://github.com/Seavonnt/battle-of-steel/releases/download/v1.3.23/"
    let partNames = ["BattleOfSteel-launcher-v1.3.23.zip.partaa", "BattleOfSteel-launcher-v1.3.23.zip.partab"]
    let partSizes: [Int64] = [1_887_436_800, 1_884_451_922]
    let partHashes = ["ab807fe430142892fbf0c986f6bf94f99aa2a1942004614c385363b00881da5f", "400b9f8da31a0c7d24178db76a70519fb9b70ac6ab29612b66ac5163ff736db5"]
    let zipHash = "e3ba687b69cec447a2723981fffb7b631d382e579159119f9e4704aa092ed175"
    let appName = "钢铁战役启动器.app"
    let releasePage = "https://github.com/Seavonnt/battle-of-steel/releases/tag/v1.3.23"

    private var phase = "idle" // idle/downloading/verifying/extracting/installing/done/failed/cancelled
    private var progress: Double = 0
    private var status = "准备安装"
    private var detail = ""
    private var error: String? = nil
    private var installedPath = ""
    private var existingPath = ""
    private var freeBytes: Int64 = 0
    private var downloaded: Int64 = 0
    private var totalBytes: Int64 = 0
    private var startedAt = Date()
    private var lastSpeedAt = Date()
    private var lastSpeedBytes: Int64 = 0
    private var speed: Double = 0
    private var task: URLSessionDownloadTask?
    private var session: URLSession?
    private var workingDir: URL?
    private var combinedURL: URL?
    private var partIndex = 0
    private var fileHandle: FileHandle?
    private var isRunning = false
    private var cancelled = false
    private var pendingAppURL: URL?
    private var pendingZipURL: URL?
    private var usingTestZip = false
    private var testParts: [String] = []
    private var testSizes: [Int64] = []
    private var testSkipHashes = false
    private var appsDir: URL = URL(fileURLWithPath: "/Applications", isDirectory: true)

    override init() {
        super.init()
        let env = ProcessInfo.processInfo.environment
        if let d = env["STEEL_INSTALLER_APPS_DIR"], !d.isEmpty {
            appsDir = URL(fileURLWithPath: d, isDirectory: true)
        }
        if let tz = env["STEEL_INSTALLER_TEST_ZIP"], !tz.isEmpty, FileManager.default.fileExists(atPath: tz) {
            usingTestZip = true
            pendingZipURL = URL(fileURLWithPath: tz)
            testSkipHashes = true
        }
        if let tp = env["STEEL_INSTALLER_TEST_PARTS"], !tp.isEmpty {
            testParts = tp.split(separator: ",").map { String($0) }
            testSizes = (env["STEEL_INSTALLER_TEST_SIZES"] ?? "").split(separator: ",").map { Int64($0) ?? 0 }
            testSkipHashes = true
        }
        if env["STEEL_INSTALLER_TEST_SKIP_HASH"] == "1" { testSkipHashes = true }
    }

    // MARK: state
    func push() {
        let existing = detectExisting()
        var d: [String: Any] = [
            "version": version, "phase": phase, "progress": progress, "status": status, "detail": detail,
            "installedPath": installedPath, "existingPath": existing?.path ?? "",
            "hasExisting": existing != nil, "freeGB": Double(freeBytes) / 1_073_741_824.0,
            "downloadedGB": Double(downloaded) / 1_073_741_824.0, "totalGB": Double(totalBytes) / 1_073_741_824.0,
            "speedMB": speed / 1_048_576.0, "releasePage": releasePage, "appName": appName,
            "isRunning": isRunning, "testMode": usingTestZip || !testParts.isEmpty,
            "appsDir": appsDir.path
        ]
        if let e = existing { d["existingVersion"] = readVersion(e) }
        if let e = error { d["error"] = e }
        if let data = try? JSONSerialization.data(withJSONObject: d), let json = String(data: data, encoding: .utf8) {
            DispatchQueue.main.async { self.webView?.evaluateJavaScript("window.steelInstaller(\(json));", completionHandler: nil) }
        }
    }

    func diskFree() -> Int64 {
        let u = appsDir
        let vals = try? u.resourceValues(forKeys: [.volumeAvailableCapacityForImportantUsageKey])
        return Int64(vals?.volumeAvailableCapacityForImportantUsage ?? 0)
    }

    func detectExisting() -> URL? {
        let fm = FileManager.default
        let candidates = [appsDir.appendingPathComponent(appName), URL(fileURLWithPath: NSHomeDirectory()).appendingPathComponent("Applications/" + appName)]
        for c in candidates { if fm.fileExists(atPath: c.path) { return c } }
        return nil
    }

    func readVersion(_ app: URL) -> String {
        let p = app.appendingPathComponent("Contents/Resources/game/config/steel_client_version.txt")
        return (try? String(contentsOf: p, encoding: .utf8))?.split(separator: "\n").first.map(String.init) ?? ""
    }

    func start() {
        Task { @MainActor in
            self.freeBytes = self.diskFree()
            self.push()
        }
    }

    // MARK: actions from JS
    func handle(_ type: String, _ body: [String: Any]) {
        switch type {
        case "ready": start()
        case "install": startInstall()
        case "cancel": cancelInstall()
        case "openExisting": if let e = detectExisting() { NSWorkspace.shared.open(e) }
        case "openInstalled": if !installedPath.isEmpty { NSWorkspace.shared.open(URL(fileURLWithPath: installedPath)) }
        case "openRelease": if let u = URL(string: releasePage) { NSWorkspace.shared.open(u) }
        case "close": NSApp.terminate(nil)
        default: break
        }
    }

    func startInstall() {
        if isRunning { return }
        cancelled = false; isRunning = true; error = nil
        freeBytes = diskFree(); phase = "downloading"; progress = 0; downloaded = 0; speed = 0
        detail = "准备下载…"; status = "正在准备下载…"
        startedAt = Date(); lastSpeedAt = Date(); lastSpeedBytes = 0
        push()
        if freeBytes > 0 && freeBytes < 13_000_000_000 {
            fail("磁盘空间不足：安装需要约 14 GB 空闲空间，当前可用 \(String(format: "%.1f", Double(freeBytes) / 1_073_741_824.0)) GB。")
            return
        }
        DispatchQueue.global(qos: .userInitiated).async { self.prepareTempAndStart() }
    }

    func fail(_ msg: String) {
        DispatchQueue.main.async {
            self.error = msg; self.phase = "failed"; self.isRunning = false; self.status = "安装失败"; self.detail = msg
            self.cleanup(); self.push()
        }
    }

    func cancelInstall() {
        cancelled = true
        task?.cancel()
        session?.invalidateAndCancel()
        DispatchQueue.main.async {
            self.isRunning = false; self.phase = "cancelled"; self.status = "已取消"; self.detail = "下载已取消，可重新开始安装。"
            self.cleanup(); self.push()
        }
    }

    func prepareTempAndStart() {
        let fm = FileManager.default
        let dir = URL(fileURLWithPath: NSTemporaryDirectory()).appendingPathComponent("steel-installer-\(UUID().uuidString)", isDirectory: true)
        do {
            try fm.createDirectory(at: dir, withIntermediateDirectories: true)
        } catch { fail("无法创建临时目录：\(error.localizedDescription)"); return }
        workingDir = dir
        if usingTestZip {
            DispatchQueue.main.async { self.beginExtract(zip: self.pendingZipURL!, dir: dir) }
            return
        }
        combinedURL = dir.appendingPathComponent("BattleOfSteel.zip")
        fm.createFile(atPath: combinedURL!.path, contents: nil)
        fileHandle = try? FileHandle(forWritingTo: combinedURL!)
        partIndex = 0
        totalBytes = testParts.isEmpty ? partSizes.reduce(0, +) : testSizes.reduce(0, +)
        downloadNextPart()
    }

    func downloadNextPart() {
        if cancelled { return }
        let useTest = !testParts.isEmpty
        if partIndex >= (useTest ? testParts.count : partNames.count) {
            DispatchQueue.main.async { self.beginVerifyAndExtract() }
            return
        }
        let urlStr = useTest ? testParts[partIndex] : baseURL + partNames[partIndex]
        guard let url = URL(string: urlStr) else { fail("下载地址无效：\(urlStr)"); return }
        DispatchQueue.main.async {
            self.phase = "downloading"
            self.status = "正在下载游戏包（\(self.partIndex + 1)/\(useTest ? self.testParts.count : self.partNames.count)）…"
            self.detail = "从 GitHub Releases 下载分卷；如长时间无速度，请检查网络或系统代理。"
            self.push()
        }
        let cfg = URLSessionConfiguration.ephemeral
        cfg.timeoutIntervalForRequest = 60
        cfg.timeoutIntervalForResource = 3600
        cfg.requestCachePolicy = .reloadIgnoringLocalCacheData
        let s = URLSession(configuration: cfg, delegate: self, delegateQueue: nil)
        session = s
        let t = s.downloadTask(with: url)
        task = t
        t.resume()
    }

    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didWriteData bytesWritten: Int64, totalBytesWritten: Int64, totalBytesExpectedToWrite: Int64) {
        guard !cancelled else { return }
        let now = Date()
        let elapsed = now.timeIntervalSince(lastSpeedAt)
        if elapsed >= 0.5 {
            let delta = totalBytesWritten - lastSpeedBytes
            speed = Double(delta) / elapsed
            lastSpeedAt = now; lastSpeedBytes = totalBytesWritten
        }
        let before = testParts.isEmpty ? partSizes.prefix(partIndex).reduce(0, +) : testSizes.prefix(partIndex).reduce(0, +)
        downloaded = before + totalBytesWritten
        let total = max(1, totalBytes)
        progress = min(0.72, 0.72 * Double(downloaded) / Double(total))
        status = "正在下载游戏包（\(partIndex + 1)/\(testParts.isEmpty ? partNames.count : testParts.count)）… "
        detail = String(format: "已下载 %.2f / %.2f GB · %.1f MB/s", Double(downloaded) / 1_073_741_824.0, Double(total) / 1_073_741_824.0, speed / 1_048_576.0)
        push()
    }

    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didFinishDownloadingTo location: URL) {
        guard !cancelled else { return }
        let fm = FileManager.default
        let useTest = !testParts.isEmpty
        let expected = useTest ? (partIndex < testSizes.count ? testSizes[partIndex] : 0) : partSizes[partIndex]
        do {
            let attrs = try fm.attributesOfItem(atPath: location.path)
            let size = (attrs[.size] as? Int64) ?? 0
            if expected > 0 && size != expected {
                fail("分卷 \(partIndex + 1) 大小不正确（期望 \(expected)，实际 \(size)），请重试。"); return
            }
            if !testSkipHashes {
                let h = try sha256File(location)
                if h != partHashes[partIndex] {
                    fail("分卷 \(partIndex + 1) 校验失败（SHA256 不匹配），请重试。"); return
                }
            }
            // 追加到合并 zip
            let inHandle = try FileHandle(forReadingFrom: location)
            while true {
                let data = try inHandle.read(upToCount: 4 * 1024 * 1024) ?? Data()
                if data.isEmpty { break }
                try fileHandle?.write(contentsOf: data)
            }
            try inHandle.close()
            try? fm.removeItem(at: location)
            partIndex += 1
            task = nil
            downloadNextPart()
        } catch {
            fail("保存分卷失败：\(error.localizedDescription)")
        }
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError err: Error?) {
        if cancelled { return }
        if let err {
            let ns = err as NSError
            if ns.domain == NSURLErrorDomain && ns.code == NSURLErrorCancelled { return }
            fail("下载失败：\(err.localizedDescription)\n可检查网络/代理后点击“重试”。")
        }
    }

    func sha256File(_ url: URL) throws -> String {
        var h = SHA256()
        let fh = try FileHandle(forReadingFrom: url)
        while true {
            let d = try fh.read(upToCount: 4 * 1024 * 1024) ?? Data()
            if d.isEmpty { break }
            h.update(data: d)
        }
        try fh.close()
        return h.finalize().map { String(format: "%02x", $0) }.joined()
    }

    func beginVerifyAndExtract() {
        DispatchQueue.main.async {
            self.phase = "verifying"; self.status = "正在校验完整性…"; self.detail = "校验合并后的安装包（约 3.5 GB，可能需要几十秒）"
            self.progress = 0.74; self.push()
        }
        DispatchQueue.global(qos: .userInitiated).async {
            do {
                try self.fileHandle?.close(); self.fileHandle = nil
                if !self.testSkipHashes, let z = self.combinedURL {
                    let h = try self.sha256File(z)
                    if h != self.zipHash { self.fail("合并后的安装包校验失败（SHA256 不匹配），请重新安装。"); return }
                }
            } catch { self.fail("校验失败：\(error.localizedDescription)"); return }
            DispatchQueue.main.async {
                self.phase = "extracting"; self.status = "正在解压启动器…"; self.detail = "解压后约 5.2 GB，需要一点时间"
                self.progress = 0.82; self.push()
                self.beginExtract(zip: self.combinedURL!, dir: self.workingDir!)
            }
        }
    }

    func beginExtract(zip: URL, dir: URL) {
        DispatchQueue.global(qos: .userInitiated).async {
            let out = dir.appendingPathComponent("extract", isDirectory: true)
            do {
                try FileManager.default.createDirectory(at: out, withIntermediateDirectories: true)
                let p = Process()
                p.executableURL = URL(fileURLWithPath: "/usr/bin/ditto")
                p.arguments = ["-x", "-k", zip.path, out.path]
                try p.run(); p.waitUntilExit()
                if p.terminationStatus != 0 { self.fail("解压失败（ditto 退出码 \(p.terminationStatus)）"); return }
                let app = out.appendingPathComponent(self.appName)
                guard FileManager.default.fileExists(atPath: app.appendingPathComponent("Contents/MacOS/SteelLauncher").path) else {
                    self.fail("解压后没有找到 \(self.appName)，请重试。"); return
                }
                self.installApp(app)
            } catch {
                self.fail("解压失败：\(error.localizedDescription)")
            }
        }
    }

    func installApp(_ app: URL) {
        let fm = FileManager.default
        DispatchQueue.main.async {
            self.phase = "installing"; self.status = "正在安装到 Applications…"; self.detail = "安装启动器（游戏与存档会保留在用户目录）"
            self.progress = 0.92; self.push()
        }
        do {
            try fm.createDirectory(at: appsDir, withIntermediateDirectories: true)
            let dest = appsDir.appendingPathComponent(appName)
            if fm.fileExists(atPath: dest.path) {
                // 若已安装，先移到临时备份，失败可回滚
                let backup = appsDir.appendingPathComponent(".steel-old-\(UUID().uuidString)")
                try fm.moveItem(at: dest, to: backup)
                do {
                    try fm.moveItem(at: app, to: dest)
                    try? fm.removeItem(at: backup)
                } catch {
                    try? fm.moveItem(at: backup, to: dest)
                    throw error
                }
            } else {
                try fm.moveItem(at: app, to: dest)
            }
            // 去掉隔离属性，避免首次打开被 Gatekeeper 拦
            let x = Process(); x.executableURL = URL(fileURLWithPath: "/usr/bin/xattr"); x.arguments = ["-dr", "com.apple.quarantine", dest.path]
            try? x.run(); x.waitUntilExit()
            installedPath = dest.path
            DispatchQueue.main.async {
                self.phase = "done"; self.progress = 1.0; self.isRunning = false; self.status = "安装完成"; self.detail = "已安装到 \(dest.path)；首次打开启动器会把游戏安装到用户目录，可在“启动设置”更改安装路径。"
                self.cleanup(); self.push()
                if ProcessInfo.processInfo.environment["STEEL_INSTALLER_NO_LAUNCH"] != "1" {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) { NSWorkspace.shared.open(dest) }
                }
            }
        } catch {
            fail("安装失败：\(error.localizedDescription)")
        }
    }

    func cleanup() {
        if let d = workingDir { try? FileManager.default.removeItem(at: d) }
        workingDir = nil; combinedURL = nil; fileHandle = nil; task = nil; session = nil
    }

    func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
        guard let body = message.body as? [String: Any], let type = body["type"] as? String else { return }
        handle(type, body)
    }
}

// MARK: - App
final class AppDelegate: NSObject, NSApplicationDelegate, WKNavigationDelegate {
    var window: NSWindow!
    var webView: WKWebView!
    let bridge = InstallerBridge()

    func applicationDidFinishLaunching(_ notification: Notification) {
        let cfg = WKWebViewConfiguration()
        cfg.userContentController.add(bridge, name: "steelInstaller")
        let wv = WKWebView(frame: NSRect(x: 0, y: 0, width: 780, height: 580), configuration: cfg)
        wv.navigationDelegate = self
        wv.setValue(false, forKey: "drawsBackground")
        webView = wv
        bridge.webView = wv

        let win = NSWindow(contentRect: NSRect(x: 0, y: 0, width: 780, height: 580), styleMask: [.titled, .closable, .miniaturizable], backing: .buffered, defer: false)
        win.title = "安装钢铁战役"
        win.titlebarAppearsTransparent = true
        win.titleVisibility = .hidden
        win.isMovableByWindowBackground = true
        win.backgroundColor = NSColor(calibratedRed: 0.03, green: 0.05, blue: 0.07, alpha: 1)
        win.isReleasedWhenClosed = false
        win.contentView = wv
        win.center()
        window = win
        bridge.window = win

        if let url = Bundle.main.url(forResource: "index", withExtension: "html", subdirectory: "ui") {
            wv.loadFileURL(url, allowingReadAccessTo: url.deletingLastPathComponent())
        } else {
            wv.loadHTMLString("<html><body style='background:#0b1016;color:#fff;font-family:-apple-system'>找不到安装界面资源</body></html>", baseURL: nil)
        }

        // 离屏快照（开发预览）：--snapshot <png> [--phase idle|downloading|done|failed]
        if let si = CommandLine.arguments.firstIndex(of: "--snapshot"), si + 1 < CommandLine.arguments.count {
            let outPath = CommandLine.arguments[si + 1]
            var mockPhase = "idle"
            if let pi = CommandLine.arguments.firstIndex(of: "--phase"), pi + 1 < CommandLine.arguments.count { mockPhase = CommandLine.arguments[pi + 1] }
            win.orderBack(nil)
            let mock: [String: Any] = [
                "version": "1.3.23", "phase": mockPhase, "progress": mockPhase == "downloading" ? 0.42 : (mockPhase == "done" ? 1.0 : 0.0),
                "status": mockPhase == "downloading" ? "正在下载游戏包（1/2）…" : (mockPhase == "done" ? "安装完成" : (mockPhase == "failed" ? "安装失败" : "准备安装")),
                "detail": mockPhase == "downloading" ? "已下载 1.45 / 3.51 GB · 18.6 MB/s" : (mockPhase == "done" ? "已安装到 /Applications/钢铁战役启动器.app" : "下载约 3.5 GB，解压后约 5.2 GB；首次打开启动器后再把游戏安装到用户目录。"),
                "installedPath": "", "existingPath": "", "hasExisting": false, "freeGB": 129.0,
                "downloadedGB": mockPhase == "downloading" ? 1.45 : 0.0, "totalGB": 3.51, "speedMB": 18.6,
                "releasePage": "https://github.com/Seavonnt/battle-of-steel/releases/tag/v1.3.23",
                "appName": "钢铁战役启动器.app", "isRunning": mockPhase == "downloading", "testMode": false,
                "appsDir": "/Applications"
            ]
            var m = mock
            if mockPhase == "failed" { m["error"] = "下载失败：网络连接超时。可检查网络/代理后点击“重试”。" }
            if mockPhase == "existing" { m["hasExisting"] = true; m["existingPath"] = "/Applications/钢铁战役启动器.app"; m["existingVersion"] = "1.3.23"; m["phase"] = "idle" }
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.0) {
                if let data = try? JSONSerialization.data(withJSONObject: m), let json = String(data: data, encoding: .utf8) {
                    wv.evaluateJavaScript("(function(){var st=document.createElement('style');st.textContent='*{transition:none!important;animation:none!important}';document.head.appendChild(st);window.steelInstaller(\(json));})();", completionHandler: nil)
                }
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.8) {
                let snap = WKSnapshotConfiguration(); snap.rect = NSRect(x: 0, y: 0, width: 780, height: 580)
                wv.takeSnapshot(with: snap) { image, _ in
                    if let image, let tiff = image.tiffRepresentation, let rep = NSBitmapImageRep(data: tiff), let png = rep.representation(using: .png, properties: [:]) {
                        try? png.write(to: URL(fileURLWithPath: outPath))
                    }
                    DispatchQueue.main.async { NSApp.terminate(nil) }
                }
            }
            return
        }
        if ProcessInfo.processInfo.environment["STEEL_INSTALLER_HIDDEN"] == "1" {
            win.orderBack(nil)
        } else {
            win.makeKeyAndOrderFront(nil)
            NSApp.activate(ignoringOtherApps: true)
        }
        if ProcessInfo.processInfo.environment["STEEL_INSTALLER_AUTO_INSTALL"] == "1" {
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.0) { self.bridge.startInstall() }
        }
    }
    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) { bridge.start() }
    func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool { true }
}

let app = NSApplication.shared
let delegate = AppDelegate()
app.delegate = delegate
app.setActivationPolicy(.regular)
app.run()
