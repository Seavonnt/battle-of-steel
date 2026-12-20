package steel.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 玩家档案：研发点(RP) / 银币(SL) / 已解锁载具 / 战绩。
 * 持久化到 config/steel_profile.json；首次运行自动创建并赠送新手载具。
 *
 * 开线规则：科技树每个分支按权重从低到高排列，第 1 辆为起始车（可研发）；
 * 后面的载具必须先解锁同一分支的上一辆，再花研发点 + 银币研发解锁。
 * 收益规则：每局结算时按 参战 / 团队击毁 / 胜负 / 是否零阵亡 发放研发点与银币。
 */
public final class Profile {
    public static int rp = 0;
    public static int sl = 0;
    public static int battles = 0;
    public static int wins = 0;
    public static int teamKills = 0;
    public static int deaths = 0;
    /** 已解锁载具 ID（如 rvp:m1a2sep / dragonrise_reforge_ywzj:ztz99ah）。 */
    public static final Set<String> UNLOCKED = new LinkedHashSet<>();

    private static boolean loaded = false;

    /** 新手赠送：每个分支的起始车 + 一辆武装直升机 + 初始资金。 */
    // 开线载具：主战 / 防空 / 支援 / 战机 4 条线的第一辆免费拥有；
    // 直升机线不送开线载具（AH-1Z 也要自己研发，之后按顺序往上一辆辆研发）。
    private static final String[] STARTER_IDS = {
            "dragonrise_reforge_ywzj:m3stuart", // 主战坦克线第一辆：M3斯图亚特
            "dragonrise_reforge_ywzj:wlhgzu23", // 防空线第一辆：五菱宏光ZU-23
            "dragonrise_reforge_ywzj:fav_a",    // 支援线第一辆：FAV-A
            "dragonrise_reforge_ywzj:camel"     // 战机线第一辆：Camel
    };
    /** 击败敌方单位：立即奖励 */
    public static final int KILL_RP = 90;
    public static final int KILL_SL = 300;
    /** 击毁友军：扣银币（最多扣到 0） */
    public static final int TEAMKILL_PENALTY = 600;
    public static final int START_RP = 2000;
    public static final int START_SL = 6000;

    private Profile() {}

    // ---------------- 持久化 ----------------
    private static File dir() {
        String override = System.getProperty("steel.profile.dir");
        if (override != null && !override.isEmpty()) return new File(override);
        try {
            Minecraft mc = Minecraft.m_91087_();
            if (mc != null && mc.f_91069_ != null) return new File(mc.f_91069_, "config");
        } catch (Throwable ignored) {}
        return new File("config");
    }

    private static File file() {
        File d = dir();
        if (!d.exists()) d.mkdirs();
        return new File(d, "steel_profile.json");
    }

    public static void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        load();
    }

    public static void load() {
        loaded = true;
        UNLOCKED.clear();
        File f = file();
        if (!f.exists()) {
            rp = START_RP; sl = START_SL; battles = 0; wins = 0; teamKills = 0; deaths = 0;
            for (String id : STARTER_IDS) UNLOCKED.add(id);
            save();
            System.out.println("[steel] profile created: starter vehicles unlocked, RP=" + rp + " SL=" + sl);
            return;
        }
        try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
            JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
            rp = Math.max(0, o.has("rp") ? o.get("rp").getAsInt() : START_RP);
            sl = Math.max(0, o.has("sl") ? o.get("sl").getAsInt() : START_SL);
            battles = o.has("battles") ? o.get("battles").getAsInt() : 0;
            wins = o.has("wins") ? o.get("wins").getAsInt() : 0;
            teamKills = o.has("teamKills") ? o.get("teamKills").getAsInt() : 0;
            deaths = o.has("deaths") ? o.get("deaths").getAsInt() : 0;
            if (o.has("unlocked") && o.get("unlocked").isJsonArray()) {
                for (JsonElement e : o.getAsJsonArray("unlocked")) {
                    String id = e.getAsString();
                    if (id != null && !id.isEmpty()) UNLOCKED.add(id);
                }
            }
            // 每条线的第一辆载具始终作为「开线载具」免费拥有（老档案也自动补齐）
            boolean changed = false;
            for (String id : STARTER_IDS) if (UNLOCKED.add(id)) changed = true;
            if (UNLOCKED.isEmpty()) for (String id : STARTER_IDS) UNLOCKED.add(id);
            if (changed) save();
        } catch (Throwable t) {
            System.out.println("[steel] profile load failed, recreating: " + t);
            rp = START_RP; sl = START_SL; battles = 0; wins = 0; teamKills = 0; deaths = 0;
            UNLOCKED.clear();
            for (String id : STARTER_IDS) UNLOCKED.add(id);
            save();
        }
    }

    public static void save() {
        try {
            JsonObject o = new JsonObject();
            o.addProperty("version", 1);
            o.addProperty("rp", rp);
            o.addProperty("sl", sl);
            o.addProperty("battles", battles);
            o.addProperty("wins", wins);
            o.addProperty("teamKills", teamKills);
            o.addProperty("deaths", deaths);
            JsonArray arr = new JsonArray();
            for (String id : UNLOCKED) arr.add(id);
            o.add("unlocked", arr);
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            try (Writer w = new OutputStreamWriter(new FileOutputStream(file()), StandardCharsets.UTF_8)) {
                gson.toJson(o, w);
            }
        } catch (Throwable t) {
            System.out.println("[steel] profile save failed: " + t);
        }
    }

    /** 用服务端返回的资产覆盖本地（服务端是唯一权威；本地文件只作缓存展示）。 */
    public static void applyServerAssets(com.google.gson.JsonObject a) {
        if (a == null) return;
        loaded = true;
        try {
            rp = a.has("rp") ? a.get("rp").getAsInt() : 0;
            sl = a.has("sl") ? a.get("sl").getAsInt() : 0;
            battles = a.has("battles") ? a.get("battles").getAsInt() : 0;
            wins = a.has("wins") ? a.get("wins").getAsInt() : 0;
            teamKills = a.has("teamKills") ? a.get("teamKills").getAsInt() : 0;
            deaths = a.has("deaths") ? a.get("deaths").getAsInt() : 0;
            UNLOCKED.clear();
            if (a.has("unlocked") && a.get("unlocked").isJsonArray()) {
                for (com.google.gson.JsonElement e : a.getAsJsonArray("unlocked")) {
                    String id = e.getAsString();
                    if (id != null && !id.isEmpty()) UNLOCKED.add(id);
                }
            }
            save();
        } catch (Throwable t) {
            System.out.println("[steel] applyServerAssets failed: " + t);
        }
    }

    /** 清空本地缓存（退出登录时用）。 */
    public static void resetLocalCache() {
        loaded = true;
        rp = 0; sl = 0; battles = 0; wins = 0; teamKills = 0; deaths = 0;
        UNLOCKED.clear();
    }

    // ---------------- 查询 ----------------
    public static boolean isUnlocked(String name) {
        ensureLoaded();
        if (name == null) return false;
        String id = VehicleIds.of(name);
        return id != null && UNLOCKED.contains(id);
    }

    public static boolean isUnlockedById(String id) {
        ensureLoaded();
        return id != null && UNLOCKED.contains(id);
    }

    /** 把当前出战队列里的载具加入已解锁（保证玩家现有队列始终可玩）。 */
    public static void ensureLineupUnlocked(String[] ids) {
        if (ids == null) return;
        ensureLoaded();
        boolean changed = false;
        for (String id : ids) {
            if (id != null && !id.isEmpty() && UNLOCKED.add(id)) changed = true;
        }
        if (changed) save();
    }

    public static double br(String name) {
        try { return Double.parseDouble(Weights.of(name)); } catch (Throwable t) { return 11.0; }
    }

    /** 研发/购买价格：权重越高越贵。返回 {研发点, 银币}。 */
    public static int[] cost(String name) {
        double br = br(name);
        int rpCost = 400 + (int) Math.round(Math.max(0.0, br - 1.0) * 400.0);
        int slCost = 800 + (int) Math.round(Math.max(0.0, br - 1.0) * 500.0);
        return new int[]{rpCost, slCost};
    }

    public static final class ResearchResult {
        public boolean ok;
        public String message;
        public String name;
        public ResearchResult(boolean ok, String message, String name) { this.ok = ok; this.message = message; this.name = name; }
    }

    /** 研发并解锁一辆载具（调用方需先确认前置已解锁）。 */
    public static ResearchResult tryResearch(String name) {
        ensureLoaded();
        if (isUnlocked(name)) return new ResearchResult(false, "该载具已解锁", name);
        int[] c = cost(name);
        if (rp < c[0]) return new ResearchResult(false, "研发点不足：需要 " + fmt(c[0]) + "，当前 " + fmt(rp), name);
        if (sl < c[1]) return new ResearchResult(false, "银币不足：需要 " + fmt(c[1]) + "，当前 " + fmt(sl), name);
        rp -= c[0]; sl -= c[1];
        UNLOCKED.add(VehicleIds.of(name));
        save();
        return new ResearchResult(true, "已研发解锁：" + name + "（-" + fmt(c[0]) + " 研发点 / -" + fmt(c[1]) + " 银币）", name);
    }

    // ---------------- 收益结算 ----------------
    public static final class Reward {
        public boolean win;
        public int baseRp, baseSl;
        public int winRp, winSl;
        public int extraRp, extraSl;
        public int totalRp, totalSl;
        public int playerDeaths;
        public int rpAfter, slAfter;
    }

    /** 玩家击毁敌方单位：立即发放击杀奖励并落盘。返回 {研发点, 银币}。 */
    public static int[] awardPlayerKill() {
        ensureLoaded();
        rp += KILL_RP;
        sl += KILL_SL;
        teamKills += 1;
        save();
        System.out.println("[steel] KILL reward +" + KILL_RP + " RP +" + KILL_SL + " SL (RP=" + rp + " SL=" + sl + ")");
        return new int[]{KILL_RP, KILL_SL};
    }

    /** 玩家击毁友军：扣银币（扣到 0 为止）。返回实际扣除的银币。 */
    public static int applyTeamKillPenalty() {
        ensureLoaded();
        int pen = Math.min(Math.max(0, sl), TEAMKILL_PENALTY);
        sl -= pen;
        save();
        System.out.println("[steel] TEAMKILL penalty -" + pen + " SL (SL=" + sl + ")");
        return pen;
    }

    /** 对局结束奖励：参战 + 胜负 + 零阵亡（击杀奖励在击杀时已即时发放，不在这里重复）。 */
    public static Reward awardBattle(boolean win, int deathsIn) {
        ensureLoaded();
        Reward r = new Reward();
        r.win = win;
        r.playerDeaths = Math.max(0, deathsIn);
        r.baseRp = 200; r.baseSl = 800;
        r.winRp = win ? 400 : 100; r.winSl = win ? 1500 : 400;
        r.extraRp = r.playerDeaths == 0 ? 100 : 0; r.extraSl = r.playerDeaths == 0 ? 400 : 0;
        r.totalRp = r.baseRp + r.winRp + r.extraRp;
        r.totalSl = r.baseSl + r.winSl + r.extraSl;
        rp += r.totalRp; sl += r.totalSl;
        battles += 1;
        if (win) wins += 1;
        Profile.deaths += r.playerDeaths;
        r.rpAfter = rp; r.slAfter = sl;
        save();
        return r;
    }

    /** 对局结算明细（不含击杀/误伤；击杀与误伤在发生时即时结算并单独展示）。 */
    public static String detail(Reward r) {
        StringBuilder sb = new StringBuilder();
        sb.append("参战 +").append(r.baseRp).append("/+").append(r.baseSl);
        sb.append(r.win ? " · 胜利" : " · 战败").append(" +").append(r.winRp).append("/+").append(r.winSl);
        if (r.extraRp > 0 || r.extraSl > 0) sb.append(" · 零阵亡 +").append(r.extraRp).append("/+").append(r.extraSl);
        return sb.toString();
    }

    // ---------------- 格式化 ----------------
    public static String fmt(int n) {
        try { return new DecimalFormat("#,###").format(n); } catch (Throwable t) { return String.valueOf(n); }
    }
    public static String rpText() { return "研发点 " + fmt(rp); }
    public static String slText() { return "银币 " + fmt(sl); }
    public static String ecoText() { return "研发点 " + fmt(rp) + "   银币 " + fmt(sl); }
}
