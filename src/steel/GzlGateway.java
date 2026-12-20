package steel.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * GZL 网关客户端（在线单机）：
 *  - 挑战-响应登录（密码不裸传），服务端下发会话；客户端不保存 game_api_key；
 *  - 所有动作（击杀/误伤/研发/对局开始/结束）带 seq+nonce+ts+HMAC 签名，服务端算资产；
 *  - 响应带服务端签名；断线/会话失效会强制回登录界面；
 *  - 本地 steel_profile.json 仅缓存展示，服务端资产才是权威。
 */
public final class GzlGateway {
    /** 客户端证明密钥（与 server/config.json 的 gateway.client_attest_secret 必须一致；可自行更换并重编译客户端）。 */
    private static final String ATTEST_SECRET = "GZL-ATTEST-9f3c7a1e5b2d8c4f6a0e7b9d1c3f5a2e";
    private static final String[] HASH_CLASSES = {
            "steel/client/GzlGateway.class",
            "steel/client/GzlLoginScreen.class",
            "steel/client/Profile.class",
            "steel/client/BattleStarter.class",
            "steel/client/BattleHud.class",
    };

    public interface ActionCallback {
        /** 回调在客户端主线程执行；result 可能为 null；error 非空表示网络/会话/协议错误。 */
        void done(JsonObject result, String error);
    }

    private static volatile boolean authenticated = false;
    private static volatile String status = "未连接";
    private static volatile String username = "";
    private static volatile String email = "";
    private static volatile String activeBattleId = null;
    private static volatile long lastActionAt = 0L;
    private static volatile int heartbeatFails = 0;
    private static volatile String buildHashCache = null;

    private static String sessionId;
    private static String clientNonce;
    private static String serverNonce;
    private static byte[] sessionKey;
    private static int seq = 0;

    private static final BlockingQueue<Object[]> QUEUE = new LinkedBlockingQueue<>();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "gzl-gateway");
        t.setDaemon(true);
        return t;
    });
    private static final ScheduledExecutorService HEARTBEAT = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "gzl-heartbeat");
        t.setDaemon(true);
        return t;
    });
    private static final Object LOGIN_LOCK = new Object();

    static {
        WORKER.submit(GzlGateway::workerLoop);
        HEARTBEAT.scheduleAtFixedRate(GzlGateway::heartbeatTick, 8, 8, TimeUnit.SECONDS);
    }

    private GzlGateway() {}

    // ---------------- 状态 ----------------
    public static boolean isAuthenticated() { return authenticated; }
    public static String username() { return username; }

    /** 记录 GZL 用户名到本地：启动脚本读取它作为 --username，usernamecache 同步离线 UUID，避免 RVP/YWZJ 显示成 Dev。 */
    public static void rememberUsername(String n) {
        if (n == null || n.isEmpty()) return;
        username = n;
        try {
            java.io.File dir = new java.io.File(net.minecraft.client.Minecraft.m_91087_().f_91069_, "config");
            dir.mkdirs();
            java.nio.file.Files.write(new java.io.File(dir, "steel_username.txt").toPath(), n.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Throwable ignored) {}
        try {
            java.io.File uc = new java.io.File(net.minecraft.client.Minecraft.m_91087_().f_91069_, "usernamecache.json");
            com.google.gson.JsonObject root = new com.google.gson.JsonObject();
            if (uc.isFile()) {
                try (var r = java.nio.file.Files.newBufferedReader(uc.toPath(), java.nio.charset.StandardCharsets.UTF_8)) {
                    var el = com.google.gson.JsonParser.parseReader(r);
                    if (el != null && el.isJsonObject()) root = el.getAsJsonObject();
                } catch (Throwable ignored) {}
            }
            root.addProperty("00000000-0000-0000-0000-000000000000", n);
            java.nio.file.Files.writeString(uc.toPath(), root.toString(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Throwable ignored) {}
    }
    public static String email() { return email; }
    public static String statusText() { return status; }
    public static String accountLabel() {
        if (!authenticated) return "";
        return username != null && !username.isEmpty() ? username : email;
    }
    /** 客户端发布版本号；与服务端 server/client_version.json 的 version 对应展示。 */
    public static final String CLIENT_VERSION = "1.2.1";

    /** 检查更新结果。 */
    public static final class UpdateInfo {
        public boolean ok = false;
        public boolean upToDate = false;
        public String version = "";
        public String buildHash = "";
        public String downloadUrl = "";
        public String notes = "";
        public String error = "";
        public String localVersion = CLIENT_VERSION;
        public String localHash = "";
    }

    /** 向服务端查询当前客户端发布信息（无需登录；发现哈希不在白名单时返回 upToDate=false）。 */
    public static void checkUpdate(Consumer<UpdateInfo> cb) {
        Thread t = new Thread(() -> {
            UpdateInfo info = new UpdateInfo();
            try {
                info.localHash = buildHash();
                JsonObject r = getJson("/api/game/client/version");
                info.ok = true;
                info.version = r.has("version") ? r.get("version").getAsString() : "";
                info.buildHash = r.has("buildHash") ? r.get("buildHash").getAsString() : "";
                info.downloadUrl = r.has("downloadUrl") ? r.get("downloadUrl").getAsString() : "";
                info.notes = r.has("notes") ? r.get("notes").getAsString() : "";
                boolean up = info.localHash.equalsIgnoreCase(info.buildHash);
                if (r.has("allowedBuildHashes") && r.get("allowedBuildHashes").isJsonArray()) {
                    for (JsonElement e : r.getAsJsonArray("allowedBuildHashes")) {
                        try { if (e != null && info.localHash.equalsIgnoreCase(e.getAsString())) up = true; } catch (Throwable ignored) {}
                    }
                }
                info.upToDate = up;
            } catch (Throwable e) {
                info.error = String.valueOf(e.getMessage() == null ? e : e.getMessage());
            }
            final UpdateInfo fi = info;
            runOnClient(() -> cb.accept(fi));
        }, "gzl-update-check");
        t.setDaemon(true);
        t.start();
    }

    public static String serverUrl() {
        String prop = System.getProperty("gzl.server");
        if (prop != null && !prop.trim().isEmpty()) return normalizeUrl(prop.trim());
        try {
            Minecraft mc = Minecraft.m_91087_();
            if (mc != null && mc.f_91069_ != null) {
                File f = new File(mc.f_91069_, "config/gzl_server.txt");
                if (f.exists()) {
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                        String line = r.readLine();
                        if (line != null && !line.trim().isEmpty() && !line.trim().startsWith("#")) return normalizeUrl(line.trim());
                    }
                }
            }
        } catch (Throwable ignored) {}
        return "http://127.0.0.1:25565";
    }
    private static String normalizeUrl(String u) { while (u.endsWith("/")) u = u.substring(0, u.length() - 1); return u; }

    public static void requireLogin() {
        if (authenticated) return;
        runOnClient(() -> {
            Minecraft mc = Minecraft.m_91087_();
            if (mc != null && !(mc.f_91080_ instanceof GzlLoginScreen)) showLogin("请先登录 GZL 账号并连接服务器");
        });
    }

    /** 安全地打开登录界面：如果当前还在世界里（例如会话中途失效），先完整断开集成服务器/清空世界，
     *  否则登录后回到机库再点「加入战役」会重复打开同一个世界而触发 OverlappingFileLockException。 */
    public static void showLogin(String msg) {
        Minecraft mc = Minecraft.m_91087_();
        if (mc == null) return;
        GzlLoginScreen scr = new GzlLoginScreen(msg == null || msg.isEmpty() ? "请先登录 GZL 账号并连接服务器" : msg);
        try {
            if (mc.f_91073_ != null || mc.m_91092_() != null) {
                mc.m_91320_(scr);
            } else {
                mc.m_91152_(scr);
            }
        } catch (Throwable t) {
            mc.m_91152_(scr);
        }
    }

    /** 安全地回到机库：有世界时走 closeLevel 流程彻底断开并清空，避免世界文件锁残留。 */
    public static void openTitle() {
        Minecraft mc = Minecraft.m_91087_();
        if (mc == null) return;
        try {
            if (mc.f_91073_ != null || mc.m_91092_() != null) {
                mc.m_91320_(new net.minecraft.client.gui.screens.TitleScreen());
            } else {
                mc.m_91152_(new net.minecraft.client.gui.screens.TitleScreen());
            }
        } catch (Throwable t) {
            mc.m_91152_(new net.minecraft.client.gui.screens.TitleScreen());
        }
    }

    private static void runOnClient(Runnable r) {
        try {
            Minecraft mc = Minecraft.m_91087_();
            if (mc != null) mc.execute(r);
            else r.run();
        } catch (Throwable ignored) {
            try { r.run(); } catch (Throwable ignored2) {}
        }
    }

    // ---------------- 登录 ----------------
    public static void loginAsync(String accountIn, String password, Consumer<String> cb) {
        status = "正在连接服务器…";
        new Thread(() -> {
            String err;
            synchronized (LOGIN_LOCK) {
                err = doLogin(accountIn == null ? "" : accountIn.trim(), password == null ? "" : password);
            }
            if (err == null) {
                authenticated = true;
                status = "已连接";
                heartbeatFails = 0;
                lastActionAt = System.currentTimeMillis();
                final String okMsg = null;
                runOnClient(() -> cb.accept(okMsg));
            } else {
                authenticated = false;
                status = "登录失败";
                final String em = err;
                runOnClient(() -> cb.accept(em));
            }
        }, "gzl-login").start();
    }

    private static String doLogin(String account, String password) {
        try {
            if (account.isEmpty() || password.isEmpty()) return "请输入账号和密码";
            String bh = buildHash();
            if (bh == null) return "客户端完整性校验失败（缺少关键类），请重新安装客户端";
            String cn = randomHex(16);
            JsonObject chReq = new JsonObject();
            chReq.addProperty("account", account);
            chReq.addProperty("clientNonce", cn);
            chReq.addProperty("buildHash", bh);
            JsonObject ch = postJson("/api/game/gateway/challenge", chReq);
            String cid = ch.get("challengeId").getAsString();
            byte[] salt = hexToBytes(ch.get("salt").getAsString());
            int iters = ch.get("iterations").getAsInt();
            String sn = ch.get("serverNonce").getAsString();
            byte[] key = pbkdf2(password, salt, iters);
            String loginProof = hmacHex(key, "gzl-login|" + cid + "|" + cn + "|" + sn + "|" + bh);
            String attest = hmacHex(ATTEST_SECRET.getBytes(StandardCharsets.UTF_8), "gzl-attest|" + cid + "|" + cn + "|" + sn + "|" + bh);
            JsonObject req = new JsonObject();
            req.addProperty("challengeId", cid);
            req.addProperty("account", account);
            req.addProperty("buildHash", bh);
            req.addProperty("loginProof", loginProof);
            req.addProperty("attest", attest);
            JsonObject r = postJson("/api/game/gateway/login", req);
            String sid = r.get("sessionId").getAsString();
            String rsn = r.get("serverNonce").getAsString();
            long expires = r.get("expiresAt").getAsLong();
            JsonObject assets = r.has("assets") && r.get("assets").isJsonObject() ? r.getAsJsonObject("assets") : new JsonObject();
            byte[] sk = hexToBytes(hmacHex(key, "gzl-session|" + sid + "|" + cn + "|" + rsn + "|" + bh));
            String assetsSha = sha256Hex(canon(assets).getBytes(StandardCharsets.UTF_8));
            String expectProof = hmacHex(sk, "gzl-login-ok|" + sid + "|" + cn + "|" + rsn + "|" + bh + "|" + expires + "|" + assetsSha);
            if (!constantTimeEq(expectProof, r.has("serverProof") ? r.get("serverProof").getAsString() : "")) {
                return "服务器身份校验失败（serverProof 不匹配），请检查服务器地址";
            }
            sessionId = sid;
            clientNonce = cn;
            serverNonce = rsn;
            sessionKey = sk;
            seq = 0;
            activeBattleId = null;
            username = r.has("account") && r.getAsJsonObject("account").has("username") ? r.getAsJsonObject("account").get("username").getAsString() : account;
            rememberUsername(username);
            email = r.has("account") && r.getAsJsonObject("account").has("email") ? r.getAsJsonObject("account").get("email").getAsString() : "";
            final JsonObject fa = assets;
            runOnClient(() -> {
                Profile.applyServerAssets(fa);
                Lineup.syncWithServer();
            });
            return null;
        } catch (HttpError e) {
            return e.getMessage();
        } catch (Exception e) {
            return "无法连接 GZL 服务器（" + serverUrl() + "）：" + String.valueOf(e.getMessage());
        }
    }

    /** 断开并回到登录界面（会话失效 / 断线）。 */
    public static void sessionLost(String reason) {
        if (!authenticated && sessionKey == null) return;
        authenticated = false;
        status = "连接已断开";
        sessionKey = null;
        sessionId = null;
        activeBattleId = null;
        heartbeatFails = 0;
        Profile.resetLocalCache();
        final String msg = reason == null || reason.isEmpty() ? "与服务器的连接已断开，请重新登录" : reason;
        runOnClient(() -> {
            Minecraft mc = Minecraft.m_91087_();
            if (mc != null && !(mc.f_91080_ instanceof GzlLoginScreen)) showLogin(msg);
        });
    }

    /** 主动退出登录（回登录界面）。 */
    public static void logout() {
        if (authenticated) {
            try { enqueueAction("logout", new JsonObject(), null, true); } catch (Throwable ignored) {}
        }
        authenticated = false;
        status = "未登录";
        sessionKey = null;
        sessionId = null;
        activeBattleId = null;
        Profile.resetLocalCache();
        runOnClient(() -> {
            Minecraft mc = Minecraft.m_91087_();
            if (mc != null) mc.m_91152_(new GzlLoginScreen("已退出登录，请重新登录"));
        });
    }

    // ---------------- 动作 ----------------
    public static void action(String action, JsonObject payload, ActionCallback cb) {
        if (!authenticated || sessionKey == null) {
            if (cb != null) runOnClient(() -> cb.done(null, "未登录 GZL 账号"));
            return;
        }
        enqueueAction(action, payload == null ? new JsonObject() : payload, cb, false);
    }

    public static void startBattle(String vehicleId, ActionCallback cb) {
        if (activeBattleId != null) {
            JsonObject r = new JsonObject();
            r.addProperty("ok", true);
            r.addProperty("battleId", activeBattleId);
            r.addProperty("resumed", true);
            if (cb != null) cb.done(r, null);
            return;
        }
        JsonObject p = new JsonObject();
        if (vehicleId != null) p.addProperty("vehicleId", vehicleId);
        action("battle_start", p, (result, err) -> {
            if (err != null) { if (cb != null) cb.done(null, err); return; }
            if (result != null && result.has("ok") && result.get("ok").getAsBoolean() && result.has("battleId")) {
                activeBattleId = result.get("battleId").getAsString();
            }
            if (cb != null) cb.done(result, null);
        });
    }

    public static void clearActiveBattle() { activeBattleId = null; }

    public static void abandonBattle() {
        if (activeBattleId == null) return;
        activeBattleId = null;
        try { action("battle_abandon", new JsonObject(), null); } catch (Throwable ignored) {}
    }

    private static void enqueueAction(String action, JsonObject payload, ActionCallback cb, boolean logout) {
        QUEUE.offer(new Object[]{action, payload, cb, logout});
    }

    private static void workerLoop() {
        while (true) {
            try {
                Object[] req = QUEUE.take();
                String action = (String) req[0];
                JsonObject payload = (JsonObject) req[1];
                ActionCallback cb = (ActionCallback) req[2];
                boolean logout = (Boolean) req[3];
                processAction(action, payload, cb, logout);
            } catch (InterruptedException e) {
                return;
            } catch (Throwable t) {
                System.out.println("[gzl] worker error: " + t);
            }
        }
    }

    private static void processAction(String action, JsonObject payload, ActionCallback cb, boolean logout) {
        if (sessionKey == null || sessionId == null) {
            if (cb != null) runOnClient(() -> cb.done(null, "未登录 GZL 账号"));
            return;
        }
        String error = null;
        JsonObject result = null;
        try {
            int mySeq = ++seq;
            String nonce = randomHex(16);
            long ts = System.currentTimeMillis() / 1000L;
            String payloadSha = sha256Hex(canon(payload).getBytes(StandardCharsets.UTF_8));
            String sig = hmacHex(sessionKey, "gzl-action|" + sessionId + "|" + mySeq + "|" + nonce + "|" + ts + "|" + action + "|" + payloadSha);
            JsonObject body = new JsonObject();
            body.addProperty("sessionId", sessionId);
            body.addProperty("seq", mySeq);
            body.addProperty("nonce", nonce);
            body.addProperty("ts", ts);
            body.addProperty("action", action);
            body.add("payload", payload);
            body.addProperty("sig", sig);
            JsonObject resp = postActionWithRetry(body);
            JsonObject respCopy = resp.deepCopy();
            String gotSig = respCopy.has("sig") ? respCopy.get("sig").getAsString() : "";
            respCopy.remove("sig");
            String expect = hmacHex(sessionKey, "gzl-response|" + sessionId + "|" + sha256Hex(canon(respCopy).getBytes(StandardCharsets.UTF_8)));
            if (!constantTimeEq(expect, gotSig)) {
                sessionLost("服务器响应校验失败，请重新登录");
                error = "服务器响应校验失败";
            } else {
                JsonObject assets = resp.has("assets") && resp.get("assets").isJsonObject() ? resp.getAsJsonObject("assets") : null;
                result = resp.has("result") && resp.get("result").isJsonObject() ? resp.getAsJsonObject("result") : new JsonObject();
                final JsonObject fa = assets;
                if (fa != null) runOnClient(() -> {
                    synchronized (LOGIN_LOCK) { Profile.applyServerAssets(fa); }
                });
                status = "已同步";
                lastActionAt = System.currentTimeMillis();
            }
        } catch (HttpError e) {
            if (e.code == 401 || e.code == 403 || e.code == 409) {
                sessionLost(e.getMessage());
                error = e.getMessage();
            } else {
                error = e.getMessage();
            }
        } catch (Exception e) {
            error = "网络错误：" + String.valueOf(e.getMessage());
            status = "同步失败";
        }
        if (logout) {
            authenticated = false;
            sessionKey = null;
            sessionId = null;
            return;
        }
        final JsonObject fr = result;
        final String fe = error;
        if (cb != null) runOnClient(() -> cb.done(fr, fe));
    }

    private static JsonObject postActionWithRetry(JsonObject body) throws Exception {
        Exception last = null;
        for (int attempt = 0; attempt < 4; attempt++) {
            try {
                return postJson("/api/game/gateway/action", body);
            } catch (HttpError e) {
                last = e;
                boolean retryable = e.code == 429 || e.code >= 500;
                if (!retryable) throw e;
            } catch (IOException e) {
                last = e;
            }
            try { Thread.sleep(350L * (attempt + 1)); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); throw new IOException("interrupted"); }
        }
        if (last instanceof HttpError he) throw he;
        if (last != null) throw last;
        throw new IOException("network error");
    }

    private static void heartbeatTick() {
        if (!authenticated || sessionKey == null || System.currentTimeMillis() - lastActionAt < 5000) return;
        action("sync", new JsonObject(), (result, err) -> {
            if (err != null || result == null || !result.has("ok") || !result.get("ok").getAsBoolean()) {
                heartbeatFails++;
                status = "连接不稳定（重试中）";
                if (heartbeatFails >= 4) sessionLost("与服务器的连接已断开，请重新登录");
            } else {
                heartbeatFails = 0;
                status = "已连接";
            }
        });
    }

    // ---------------- 协议工具 ----------------
    private static final class HttpError extends Exception {
        final int code;
        HttpError(int code, String msg) { super(msg); this.code = code; }
    }

    private static JsonObject getJson(String path) throws Exception {
        HttpURLConnection c = null;
        try {
            URL u = new URL(serverUrl() + path);
            c = (HttpURLConnection) u.openConnection(Proxy.NO_PROXY);
            if (c instanceof HttpsURLConnection hc) {
                hc.setSSLSocketFactory(trustAllFactory());
                hc.setHostnameVerifier((host, session) -> true);
            }
            c.setRequestMethod("GET");
            c.setConnectTimeout(6000);
            c.setReadTimeout(9000);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("User-Agent", "GZLLauncher/1.0 (Steel)");
            int code = c.getResponseCode();
            InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String raw = readAll(is);
            JsonObject out;
            try {
                out = raw.isEmpty() ? new JsonObject() : JsonParser.parseString(raw).getAsJsonObject();
            } catch (Exception pe) {
                throw new HttpError(code, "服务器返回异常（HTTP " + code + "）");
            }
            if (code >= 400 || !out.has("ok") || !out.get("ok").getAsBoolean()) {
                String err = out.has("error") ? out.get("error").getAsString() : ("请求失败（HTTP " + code + "）");
                throw new HttpError(code, err);
            }
            return out;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static JsonObject postJson(String path, JsonObject body) throws Exception {
        HttpURLConnection c = null;
        try {
            URL u = new URL(serverUrl() + path);
            c = (HttpURLConnection) u.openConnection(Proxy.NO_PROXY);
            // GZL 网关允许 SakuraFrp 自动 HTTPS 的自签证书：TLS 仅做传输加密，
            // 服务端身份由登录 serverProof 与后续请求/响应 HMAC 签名校验（协议层认证）。
            if (c instanceof HttpsURLConnection hc) {
                hc.setSSLSocketFactory(trustAllFactory());
                hc.setHostnameVerifier((host, session) -> true);
            }
            c.setRequestMethod("POST");
            c.setConnectTimeout(8000);
            c.setReadTimeout(15000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("User-Agent", "GZLLauncher/1.0 (Steel)");
            byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(data.length);
            try (OutputStream os = c.getOutputStream()) { os.write(data); }
            int code = c.getResponseCode();
            InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String raw = readAll(is);
            JsonObject out;
            try {
                out = raw.isEmpty() ? new JsonObject() : JsonParser.parseString(raw).getAsJsonObject();
            } catch (Exception pe) {
                throw new HttpError(code, "服务器返回异常（HTTP " + code + "）");
            }
            if (code >= 400 || !out.has("ok") || !out.get("ok").getAsBoolean()) {
                String err = out.has("error") ? out.get("error").getAsString() : ("请求失败（HTTP " + code + "）");
                throw new HttpError(code, err);
            }
            return out;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static volatile SSLSocketFactory TRUST_ALL;

    private static SSLSocketFactory trustAllFactory() {
        if (TRUST_ALL != null) return TRUST_ALL;
        try {
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, new TrustManager[]{new X509TrustManager() {
                @Override public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType) {}
                @Override public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType) {}
                @Override public java.security.cert.X509Certificate[] getAcceptedIssuers() { return new java.security.cert.X509Certificate[0]; }
            }}, new java.security.SecureRandom());
            TRUST_ALL = sc.getSocketFactory();
        } catch (Throwable t) {
            System.out.println("[gzl] trustAll init failed: " + t);
        }
        return TRUST_ALL;
    }

    private static String readAll(InputStream is) throws IOException {
        if (is == null) return "";
        try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toString(StandardCharsets.UTF_8);
        }
    }

    private static byte[] pbkdf2(String password, byte[] salt, int iters) throws Exception {
        SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iters, 256);
        try { return f.generateSecret(spec).getEncoded(); } finally { spec.clearPassword(); }
    }

    private static String hmacHex(byte[] key, String msg) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return bytesToHex(mac.doFinal(msg.getBytes(StandardCharsets.UTF_8)));
    }

    private static String sha256Hex(byte[] data) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return bytesToHex(md.digest(data));
    }

    private static byte[] hexToBytes(String s) {
        int n = s.length() / 2;
        byte[] out = new byte[n];
        for (int i = 0; i < n; i++) out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        return out;
    }

    private static String bytesToHex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) sb.append(String.format("%02x", x & 0xff));
        return sb.toString();
    }

    private static String randomHex(int nBytes) {
        byte[] b = new byte[nBytes];
        new java.security.SecureRandom().nextBytes(b);
        return bytesToHex(b);
    }

    private static boolean constantTimeEq(String a, String b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    /** 客户端构建哈希：与 server/config.json 的 gateway.allowed_build_hashes 对应。 */
    public static String buildHash() {
        if (buildHashCache != null) return buildHashCache;
        try {
            ClassLoader cl = GzlGateway.class.getClassLoader();
            StringBuilder all = new StringBuilder();
            for (String name : HASH_CLASSES) {
                InputStream is = cl != null ? cl.getResourceAsStream(name) : null;
                if (is == null) is = GzlGateway.class.getResourceAsStream("/" + name);
                if (is == null) return null;
                byte[] data = readAllBytes(is);
                all.append(name).append('\n').append(sha256Hex(data)).append('\n');
            }
            buildHashCache = sha256Hex(all.toString().getBytes(StandardCharsets.UTF_8));
            return buildHashCache;
        } catch (Throwable t) {
            System.out.println("[gzl] buildHash failed: " + t);
            return null;
        }
    }

    private static byte[] readAllBytes(InputStream is) throws IOException {
        try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }

    /** 与 Python json.dumps(sort_keys=True, separators=(",",":"), ensure_ascii=False) 对齐的规范化 JSON。 */
    public static String canon(JsonElement e) {
        if (e == null || e.isJsonNull()) return "null";
        if (e.isJsonPrimitive()) {
            com.google.gson.JsonPrimitive p = e.getAsJsonPrimitive();
            if (p.isString()) return quoteJson(p.getAsString());
            if (p.isBoolean()) return p.getAsBoolean() ? "true" : "false";
            if (p.isNumber()) {
                // 必须保留服务端 JSON 里的数字字面量：Python json.dumps 会把 float 写成 2.0 / 1.2 / 12.0，
                // 而旧逻辑把 2.0 归一成 2，导致带浮点字段（mult/br）的响应验签全部失败。
                // Gson 解析出的 LazilyParsedNumber.toString() 保留原始字面量（2.0 -> "2.0"，12 -> "12"）。
                try {
                    String raw = p.getAsNumber().toString();
                    if (raw != null && !raw.isEmpty()) return raw;
                } catch (Throwable ignored) {}
                double d = p.getAsDouble();
                if (d == Math.rint(d) && Math.abs(d) < 9.0E15) return Long.toString(p.getAsLong());
                return java.math.BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
            }
            return "null";
        }
        if (e.isJsonArray()) {
            JsonArray arr = e.getAsJsonArray();
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < arr.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(canon(arr.get(i)));
            }
            return sb.append(']').toString();
        }
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            List<String> keys = new ArrayList<>(o.keySet());
            Collections.sort(keys);
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (String k : keys) {
                if (!first) sb.append(',');
                first = false;
                sb.append(quoteJson(k)).append(':').append(canon(o.get(k)));
            }
            return sb.append('}').toString();
        }
        return "null";
    }

    private static String quoteJson(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }
}
