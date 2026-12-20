package steel.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.function.Consumer;

/**
 * 启动器账号免登录：
 * 启动器在游戏目录写入 config/steel_launcher_session.json（官网密码登录换取 token），
 * 游戏标题界面初始化时读取 token，通过 /api/game/gateway/launcher_login 换取网关会话，
 * 成功后直接进入机库，不再弹出游戏内登录界面。
 *
 * 说明：本类不在构建哈希覆盖的 5 个类里；通过反射复用 GzlGateway 的私有网络/会话字段，
 * 避免改动已发布客户端的构建哈希与服务端白名单。
 */
public final class SteelLauncherAutoLogin {
    private static final String SESSION_FILE = "config/steel_launcher_session.json";
    private static volatile boolean inFlight = false;

    private SteelLauncherAutoLogin() {}

    /** 标题界面调用：有启动器 session 就开始异步登录并返回 true；没有/失败返回 false（由调用方显示登录界面）。 */
    public static boolean tryAutoLogin() {
        if (GzlGateway.isAuthenticated() || inFlight) return GzlGateway.isAuthenticated() || inFlight;
        final String token = readToken();
        if (token.isEmpty()) return false;
        inFlight = true;
        new Thread(() -> {
            String err;
            synchronized (SteelLauncherAutoLogin.class) {
                err = doTokenLogin(token);
            }
            inFlight = false;
            if (err == null) {
                set("authenticated", Boolean.TRUE);
                set("status", "已连接（启动器账号）");
                set("heartbeatFails", 0);
                set("lastActionAt", System.currentTimeMillis());
                runOnClient(() -> {
                    try {
                        Minecraft mc = Minecraft.m_91087_();
                        if (mc != null && mc.f_91080_ instanceof GzlLoginScreen) GzlGateway.openTitle();
                    } catch (Throwable ignored) {}
                });
            } else {
                set("authenticated", Boolean.FALSE);
                set("status", "启动器账号登录失败");
                boolean stale = err.contains("过期") || err.contains("重新登录") || err.contains("无效");
                if (stale) deleteSession();
                final String em = err;
                runOnClient(() -> {
                    try {
                        Minecraft mc = Minecraft.m_91087_();
                        if (mc != null && !(mc.f_91080_ instanceof GzlLoginScreen)) {
                            GzlGateway.showLogin("启动器账号自动登录失败：" + em + "；请重新登录 GZL 账号");
                        }
                    } catch (Throwable ignored) {}
                });
            }
        }, "gzl-launcher-autologin").start();
        return true;
    }

    private static String doTokenLogin(String token) {
        try {
            String bh = str(GzlGateway.class, "buildHash", null);
            if (bh == null) bh = callBuildHash();
            if (bh == null || bh.isEmpty()) return "客户端完整性校验失败，请重新安装客户端";
            JsonObject req = new JsonObject();
            req.addProperty("token", token);
            req.addProperty("buildHash", bh);
            req.addProperty("clientNonce", randomHex(16));
            JsonObject r = (JsonObject) callPost("/api/game/gateway/launcher_login", req);
            String sid = r.get("sessionId").getAsString();
            String skHex = r.get("sessionKey").getAsString();
            byte[] sk = hexToBytes(skHex);
            set("sessionId", sid);
            set("sessionKey", sk);
            set("clientNonce", r.has("clientNonce") ? r.get("clientNonce").getAsString() : "");
            set("serverNonce", r.has("serverNonce") ? r.get("serverNonce").getAsString() : "");
            set("seq", 0);
            set("activeBattleId", null);
            String uname = r.has("account") && r.getAsJsonObject("account").has("username") ? r.getAsJsonObject("account").get("username").getAsString() : "";
            String mail = r.has("account") && r.getAsJsonObject("account").has("email") ? r.getAsJsonObject("account").get("email").getAsString() : "";
            set("username", uname);
            set("email", mail);
            try { GzlGateway.rememberUsername(uname); } catch (Throwable ignored) {}
            JsonObject assets = r.has("assets") && r.get("assets").isJsonObject() ? r.getAsJsonObject("assets") : new JsonObject();
            runOnClient(() -> {
                try {
                    Profile.applyServerAssets(assets);
                    Lineup.syncWithServer();
                } catch (Throwable ignored) {}
            });
            return null;
        } catch (InvocationTargetException ite) {
            Throwable c = ite.getCause();
            String m = c == null ? ite.getMessage() : c.getMessage();
            return m == null || m.isEmpty() ? "启动器账号登录失败" : m;
        } catch (Throwable t) {
            return "无法连接 GZL 服务器（" + GzlGateway.serverUrl() + "）：" + String.valueOf(t.getMessage());
        }
    }

    private static String readToken() {
        try {
            Minecraft mc = Minecraft.m_91087_();
            if (mc == null) return "";
            File f = new File(mc.f_91069_, SESSION_FILE);
            if (!f.isFile()) return "";
            try (var r = Files.newBufferedReader(f.toPath(), StandardCharsets.UTF_8)) {
                var el = JsonParser.parseReader(r);
                if (el != null && el.isJsonObject()) {
                    JsonObject o = el.getAsJsonObject();
                    if (o.has("token") && o.get("token").isJsonPrimitive()) return o.get("token").getAsString().trim();
                }
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private static void deleteSession() {
        try {
            Minecraft mc = Minecraft.m_91087_();
            if (mc != null) {
                File f = new File(mc.f_91069_, SESSION_FILE);
                if (f.isFile()) f.delete();
            }
        } catch (Throwable ignored) {}
    }

    private static void runOnClient(Runnable r) {
        try {
            Minecraft mc = Minecraft.m_91087_();
            if (mc != null) mc.execute(r); else r.run();
        } catch (Throwable ignored) {
            try { r.run(); } catch (Throwable ignored2) {}
        }
    }

    private static Method findMethod(String name, Class<?>... args) throws Exception {
        Method m = GzlGateway.class.getDeclaredMethod(name, args);
        m.setAccessible(true);
        return m;
    }

    private static String callBuildHash() {
        try {
            Method m = findMethod("buildHash");
            Object r = m.invoke(null);
            return r instanceof String ? (String) r : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object callPost(String path, JsonObject body) throws Exception {
        Method m = findMethod("postJson", String.class, JsonObject.class);
        return m.invoke(null, path, body);
    }

    private static void set(String name, Object value) {
        try {
            Field f = GzlGateway.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(null, value);
        } catch (Throwable ignored) {}
    }

    private static String str(Class<?> c, String field, Object fallback) {
        try {
            Field f = c.getDeclaredField(field);
            f.setAccessible(true);
            Object v = f.get(null);
            return v == null ? null : String.valueOf(v);
        } catch (Throwable t) {
            return fallback == null ? null : String.valueOf(fallback);
        }
    }

    private static byte[] hexToBytes(String hex) {
        if (hex == null) return new byte[0];
        int n = hex.length() / 2;
        byte[] out = new byte[n];
        for (int i = 0; i < n; i++) out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return out;
    }

    private static String randomHex(int n) {
        byte[] b = new byte[n];
        new java.security.SecureRandom().nextBytes(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }
}
