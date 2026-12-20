package steel.client;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.all.AllItems;
import org.ywzj.vehicle.custom.CommonAssetsManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import org.ywzj.vehicle.custom.vehicle.BaseVehicleData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.part.PartUnit;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;
import org.ywzj.vehicle.vehicle.weapon.AbstractVehicleWeapon;

import java.util.ArrayList;
import java.util.List;

/** 服务端开局：玩家 M1A2 + 三辆敌方 T-90M，构成可打的目标。 */
public final class BattleStarter {
    private static int tick;
    private static boolean done;
    private static boolean seen;
    private static MinecraftServer lastServer;
    private static boolean selectOpened;
    private static boolean pendingUi;
    private static boolean eventsRegistered;
    private static boolean deployRequested;
    private static final boolean TEST_AUTO_DEPLOY = false;
    private static final double MAP_CENTER = 0.0;
    private static final double MAP_HALF = 400.0;
    // 北蓝 / 南红
    private static final double BLUE_PLANE_X = -53, BLUE_PLANE_Y = 34, BLUE_PLANE_Z = -184;
    private static final double BLUE_TANK_X = -27, BLUE_TANK_Y = 34, BLUE_TANK_Z = -175;
    private static final double RED_PLANE_X = -1, RED_PLANE_Y = 38, RED_PLANE_Z = 543;
    private static final double RED_TANK_X = -35, RED_TANK_Y = 38, RED_TANK_Z = 546;
    // 战斗区域（第一张平面图）
    // 紧凑战场（按整区块对齐）：x 区块 -8..7，z 区块 -14..21；边界外区块客户端直接丢弃不渲染
    // 战场边界稍微放宽：原 -128..127 / -320..639 → -180..179 / -380..699（360×1080），两个机场都在内
    private static final double ARENA_MIN_X = -180, ARENA_MAX_X = 179;
    private static final double ARENA_MIN_Z = -380, ARENA_MAX_Z = 699;
    private static final double EDGE_WARN = 20.0;
    private static int edgeCooldown;
    private static boolean airportBuilt;
    private static boolean arenaBuilt;
    private static ServerLevel lastLevel;
    private static boolean playerWest = true;
    private static boolean playerAir;
    private static boolean playerFighter; // 玩家开的是战斗机/电子战机：AI 直升机不主动攻击
    private static final java.util.List<AbstractVehicle> aiTanks = new java.util.ArrayList<>();
    /** 已击毁但还没被 YWZJ 自动清理的残骸（YWZJ 约 60 秒后才 discard；期间必须保护它们不被清理逻辑误删）。 */
    private static final java.util.List<AbstractVehicle> wrecks = new java.util.ArrayList<>();
    private static final java.util.Map<AbstractVehicle, Integer> spawnProtectTicks = new java.util.HashMap<>(); // 出生保护剩余 tick（刚出生 10 秒无敌）
    private static final java.util.Map<AbstractVehicle, Integer> wreckBorn = new java.util.HashMap<>();
    // 残骸/尸体清理：至少保留 20 秒，之后每 20 秒只消失一个（按阵亡先后顺序）
    private static final int WRECK_MIN_AGE = 20 * 20;
    private static final int WRECK_REMOVE_INTERVAL = 20 * 20;
    private static int lastWreckRemoveTick = 0;

    private static void trackWreck(AbstractVehicle v) {
        if (v == null || v.m_213877_() || !v.isDestroyed()) return;
        if (!wrecks.contains(v)) {
            wrecks.add(v);
            wreckBorn.put(v, matchTicks);
            System.out.println("[steel] wreck tracked " + v.getVehicleId());
        }
    }

    private static void pruneWrecks() {
        try {
            java.util.List<AbstractVehicle> gone = new java.util.ArrayList<>();
            for (AbstractVehicle v : wrecks) {
                if (v == null || v.m_213877_()) { gone.add(v); }
            }
            for (AbstractVehicle v : gone) {
                if (v != null && !v.m_213877_()) System.out.println("[steel] wreck removed by YWZJ " + v.getVehicleId());
                wreckBorn.remove(v);
            }
            wrecks.removeAll(gone);
            // 性能：残骸过多时拖慢渲染。远处（>220 米且已存在 3 秒）的残骸立即清理；同屏残骸最多保留 6 具（超过时清最旧的）
            if (playerTank != null) {
                for (int i = wrecks.size() - 1; i >= 0; i--) {
                    AbstractVehicle w = wrecks.get(i);
                    if (w == null || w.m_213877_()) continue;
                    int ageW = matchTicks - wreckBorn.getOrDefault(w, matchTicks);
                    if (ageW > 60 && w.m_20275_(playerTank.m_20185_(), playerTank.m_20186_(), playerTank.m_20189_()) > 220.0 * 220.0) {
                        wrecks.remove(i); wreckBorn.remove(w);
                        try { w.m_146870_(); } catch (Throwable ignored) {}
                        System.out.println("[steel] wreck culled far>220m remaining=" + wrecks.size());
                    }
                }
            }
            while (wrecks.size() > 6) {
                AbstractVehicle oldW = wrecks.remove(0); wreckBorn.remove(oldW);
                try { oldW.m_146870_(); } catch (Throwable ignored) {}
                System.out.println("[steel] wreck culled over-cap remaining=" + wrecks.size());
            }
            // 每 20 秒最多清理一个残骸；残骸至少保留 20 秒，按阵亡顺序一个个消失
            if (!wrecks.isEmpty() && matchTicks - lastWreckRemoveTick >= WRECK_REMOVE_INTERVAL) {
                AbstractVehicle oldest = wrecks.get(0);
                int born = wreckBorn.getOrDefault(oldest, matchTicks);
                if (matchTicks - born >= WRECK_MIN_AGE) {
                    wrecks.remove(0);
                    wreckBorn.remove(oldest);
                    try { oldest.m_146870_(); } catch (Throwable ignored) {}
                    lastWreckRemoveTick = matchTicks;
                    System.out.println("[steel] wreck removed (one per 20s): " + oldest.getVehicleId() + " age=" + ((matchTicks - born) / 20) + "s remaining=" + wrecks.size());
                }
            }
        } catch (Throwable ignored) {}
    }
    private static final java.util.Map<AbstractVehicle, Boolean> aiTeam = new java.util.HashMap<>();
    private static final java.util.Map<AbstractVehicle, Integer> aiStuck = new java.util.HashMap<>();
    private static final java.util.Map<AbstractVehicle, Boolean> aiSteerLeft = new java.util.HashMap<>();
    private static final java.util.Map<AbstractVehicle, double[]> aiLastPos = new java.util.HashMap<>();
    private static int aiTimer;
    private static int blueTickets = 4, redTickets = 4;
    private static int blueKills, redKills, matchTicks;
    private static int playerDeaths; // 玩家本局阵亡次数（载具被毁/徒步阵亡），用于收益结算
    private static int playerKills; // 玩家本局击毁敌方单位数（即时结算）
    private static int playerTeamKills; // 玩家本局击毁友军数
    private static int battleKillRp, battleKillSl; // 本局击杀即时奖励累计
    private static int battlePenaltySl; // 本局误伤扣款累计
    // 记分条下方的小字提示（击毁/误伤），由 BattleHud 渲染
    private static String noticeText;
    private static long noticeUntil;
    private static int noticeColor = 0xFFFF4D4D;

    private static void setNotice(String text, int color, long ms) {
        noticeText = text;
        noticeColor = color;
        noticeUntil = System.currentTimeMillis() + ms;
    }

    public static String hudNoticeText() {
        return (noticeText != null && System.currentTimeMillis() < noticeUntil) ? noticeText : null;
    }

    public static int hudNoticeColor() { return noticeColor; }
    private static boolean battleStarted;
    private static boolean gameOver;
    private static boolean aiSpawned;
    private static boolean terrainCleaned;
    private static boolean protectionRegistered;
    private static boolean respawnOnly;
    private static final java.util.List<net.minecraft.world.phys.Vec3> redRespawnPos = new java.util.ArrayList<>();
    private static final java.util.List<Integer> redRespawnTimer = new java.util.ArrayList<>();
    private static final java.util.List<net.minecraft.world.phys.Vec3> blueRespawnPos = new java.util.ArrayList<>();
    private static final java.util.List<Integer> blueRespawnTimer = new java.util.ArrayList<>();
    private static final java.util.Map<String, net.minecraft.nbt.CompoundTag> modPartsByVehicle = new java.util.LinkedHashMap<>();
    private static boolean modsLoaded;
    private static final java.util.Set<Integer> firedOnce = new java.util.HashSet<>();
    private static final java.util.Map<AbstractVehicle, float[]> aiInput = new java.util.HashMap<>();
    /** 红方 AI 直升机（独立于坦克 AI 的飞行/射击逻辑） */
    private static final java.util.List<AbstractVehicle> aiHelis = new java.util.ArrayList<>();
    private static final int[] heliRespawnCooldown = new int[2]; // 2 架直升机各自的重生倒计时
    private static boolean enemyAirEnabled = true; // 本局是否有同权重直升机（有才出 2 架 AH-1Z；没有则不出空中单位、红方多 1 台坦克）
    private static int redAiTarget = 5;            // 红方坦克目标数量（无同权重直升机时为 6）
    private static int blueAiTarget = 4;           // 我方 AI 目标数量（玩家 + AI 共 5 辆载具）
    private static final java.util.Map<AbstractVehicle, Double> aiHeliAlt = new java.util.HashMap<>();
    private static final java.util.Map<AbstractVehicle, Double> aiLastHp = new java.util.HashMap<>();
    private static final java.util.Map<AbstractVehicle, net.minecraft.world.phys.Vec3> aiRetreatStart = new java.util.HashMap<>();
    private static final java.util.Map<AbstractVehicle, Integer> aiRetreatTicks = new java.util.HashMap<>();
    // 开炮后倒车约 3 米（shoot-and-scoot）：打完就挪窝，不再站着当靶子
    private static final java.util.Map<AbstractVehicle, net.minecraft.world.phys.Vec3> aiScootStart = new java.util.HashMap<>();
    private static final java.util.Map<AbstractVehicle, Integer> aiScootTicks = new java.util.HashMap<>();
    // 装填期间的规避锚点：边退/边蛇形直到装填完成，然后重新前压
    private static final java.util.Map<AbstractVehicle, net.minecraft.world.phys.Vec3> aiReloadAnchor = new java.util.HashMap<>();
    /** 红方 AI 出生锚点与“已自动脱困”标记：出生后 5 秒还挪不动就传送到前方开阔地。 */
    private static final java.util.Map<AbstractVehicle, net.minecraft.world.phys.Vec3> aiSpawnAnchor = new java.util.HashMap<>();
    private static final java.util.Set<Integer> aiUnstuckDone = java.util.concurrent.ConcurrentHashMap.newKeySet();
    // 红方正在追玩家的单位（追击规则：75m 内无蓝方 AI 且玩家进入 50m → 追；直到 70m 内出现蓝方 AI → 回防 AI）
    private static final java.util.Set<Integer> aiChasingPlayer = java.util.concurrent.ConcurrentHashMap.newKeySet();
    // 友军 AI 开火间隔（压慢输出节奏，避免友军 AI 太强）
    private static final java.util.Map<AbstractVehicle, Integer> aiBlueFireHold = new java.util.HashMap<>();
    // 红方 AI 出生保护（防蓝方蹲出生点秒杀）
    private static final java.util.Map<AbstractVehicle, Integer> aiSpawnProtect = new java.util.HashMap<>();
    // AI 直升机机炮循环：5 秒无间断扫射 + 2 秒停顿
    private static final java.util.Map<Integer, Long> heliCannonCycleStart = new java.util.concurrent.ConcurrentHashMap<>();
    // 直升机 80 米内随机攻击任意目标（玩家或蓝方 AI）；5 秒后重新随机
    private static final java.util.Map<AbstractVehicle, AbstractVehicle> heliRandomTarget = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<AbstractVehicle, Long> heliRandomUntil = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Random heliRng = new java.util.Random();
    private static AbstractVehicle previewVehicle;
    private static String previewId;
    private static int previewCooldown;
    private static String previewSpawnedId;
    private static int previewEntityId = -1;
    private static int cactusCX = Integer.MIN_VALUE, cactusCZ;
    private static boolean pendingResult;
    private static boolean awaitingResult;
    private static String resultText = "";
    private static AbstractVehicle pendingMount;
    private static int pendingMountTicks;
    private static final java.util.Set<AbstractVehicle> countedDeaths = new java.util.HashSet<>();
    private static final java.util.Map<AbstractVehicle, Integer> aiEvade = new java.util.HashMap<>();
    private static final java.util.Map<AbstractVehicle, Integer> aiMoveMode = new java.util.HashMap<>();
    private static final java.util.Map<AbstractVehicle, Integer> aiMoveHold = new java.util.HashMap<>();
    private static final java.util.Map<AbstractVehicle, Integer> aiBlockedTicks = new java.util.HashMap<>();
    private static final java.util.Map<AbstractVehicle, String> aiMarker = new java.util.HashMap<>();
    private static final java.util.Map<AbstractVehicle, AbstractVehicle> aiTarget = new java.util.HashMap<>();
    /** 瞄准提前量：{目标 entityId, 上次 x, 上次 z, 上次 tick, 平滑 vx, 平滑 vz}（key=射手） */
    private static final java.util.Map<AbstractVehicle, double[]> aiAimTrack = new java.util.HashMap<>();
    private static boolean pendingTitle;
    /** 从战场/结算页彻底退出到机库：断开集成服务器并清空世界，避免再次点「加入战役」时世界锁冲突崩溃。 */
    public static void goTitle() {
        GzlGateway.openTitle();
    }

    /** 把玩家显示名改成 GZL 账号名，并只保留实际乘坐的那个座位（避免 RVP 的 startRiding + changeSeat 各写一次导致 [名字] 出现两次）。 */
    private static void applyGzlIdentity(ServerPlayer p, AbstractVehicle v, int seatIdx) {
        try {
            String n = steel.client.GzlGateway.username();
            if (n != null && !n.isEmpty()) {
                steel.client.GzlGateway.rememberUsername(n);
                p.m_6593_(net.minecraft.network.chat.Component.m_237113_(n));
                p.m_20340_(true);
            }
        } catch (Throwable ignored) {}
        try {
            if (v != null && p != null && !v.seats.isEmpty()) {
                int pid = p.m_19879_();
                int keep = Math.max(0, Math.min(seatIdx, v.seats.size() - 1));
                for (int i = 0; i < v.seats.size(); i++) {
                    var st = v.seats.get(i);
                    if (i == keep) st.passengerId = pid;
                    else if (st.passengerId != null && st.passengerId == pid) st.passengerId = -1;
                }
            }
        } catch (Throwable ignored) {}
    }

    public static void requestTitle() {
        // 战斗未结束就逃离战场：服务端撤销本局已发的击杀收益，且不发任何胜负增益（友军误伤扣款不退）。
        if (GzlGateway.isAuthenticated()) {
            GzlGateway.clearActiveBattle();
            GzlGateway.action("battle_abandon", new com.google.gson.JsonObject(), (result, err) -> {
                if (err != null) { localChat("离开战场同步失败：" + err); return; }
                boolean ok = result != null && result.has("ok") && result.get("ok").getAsBoolean();
                if (!ok) return;
                boolean ab = result.has("abandoned") && result.get("abandoned").getAsBoolean();
                if (ab) {
                    int rr = gi(result, "rolledBackRp", 0), rsl = gi(result, "rolledBackSl", 0), pen = gi(result, "penaltySl", 0);
                    localChat("已逃离战场：本局击杀收益已撤销（研发点 -" + rr + " / 银币 -" + rsl + "），未获得胜负增益"
                            + (pen > 0 ? "；友军误伤扣款 -" + pen + " 银币不退还" : "")
                            + "（当前 " + Profile.ecoText() + "）");
                }
            });
        }
        pendingTitle = true;
    }
    private static int westAirportY = 100, eastAirportY = 100;
    private static AbstractVehicle playerTank;
    private static final List<AbstractVehicle> enemies = new ArrayList<>();
    private static final List<Vec3> enemySpawns = new ArrayList<>();
    private static int respawnCooldown;
    private BattleStarter() {}

    public static String hudScoreText() {
        int total = 12000;
        int left = Math.max(0, (total - matchTicks) / 20);
        String t = String.format("%d:%02d", left / 60, left % 60);
        return t + "   蓝 " + blueKills + " : " + redKills + " 红";
    }

    public static int hudTimeLeftSec() { return Math.max(0, (12000 - matchTicks) / 20); }
    public static int hudBlueKills() { return blueKills; }
    public static int hudRedKills() { return redKills; }

    // ---- 玩家载具受伤反馈（HUD 红色半透明光效）----
    private static long playerHitAt = 0L;
    private static float playerHitPower = 0f;
    private static int playerHitVehId = -1;
    private static float playerHitLastHp = -1f;
    private static boolean playerHitLastDead = false;

    public static long hudDamageAt() { return playerHitAt; }
    public static float hudDamagePower() { return playerHitPower; }

    /** 服务端每 tick 统计玩家载具各部件总血量；掉血/被毁时记录时间与强度，供 HUD 画红色受伤光效。 */
    private static void tickPlayerDamage(MinecraftServer server) {
        try {
            AbstractVehicle pv = null;
            for (ServerPlayer p : server.m_6846_().m_11314_()) {
                if (p.m_20202_() instanceof AbstractVehicle av) { pv = av; break; }
            }
            if (pv == null && playerTank != null && !playerTank.isDestroyed()) pv = playerTank;
            if (pv == null) { playerHitVehId = -1; playerHitLastHp = -1f; playerHitLastDead = false; return; }
            int vid = pv.m_19879_();
            float hp = 0f, max = 0f;
            for (PartUnit<?> pu : pv.getPartUnits()) { hp += pu.getHealth(); max += pu.getMaxHealth(); }
            boolean dead = pv.isDestroyed();
            if (vid != playerHitVehId) {
                playerHitVehId = vid; playerHitLastHp = hp; playerHitLastDead = dead; return;
            }
            float delta = playerHitLastHp - hp;
            if (delta > 0.05f) {
                float ratio = max > 0f ? Math.min(1f, delta / Math.max(1f, max * 0.30f)) : Math.min(1f, delta / 80f);
                playerHitAt = System.currentTimeMillis();
                playerHitPower = Math.max(playerHitPower, 0.40f + 0.60f * ratio);
            }
            if (dead && !playerHitLastDead) {
                playerHitAt = System.currentTimeMillis();
                playerHitPower = 1f;
            }
            playerHitLastHp = hp; playerHitLastDead = dead;
        } catch (Throwable ignored) {}
    }

    private static int combatTicketTick = 0;

    /** 让远处目标与飞行中的炮弹所在区块保持 entity-ticking：解决 simulationDistance 较小时远距离射击无效/远处 AI 不行动。 */
    private static void tickCombatChunkTickets(MinecraftServer server) {
        try {
            if ((combatTicketTick++ & 3) != 0) return;
            if (aiTanks.isEmpty() && aiHelis.isEmpty()) return;
            ServerLevel level = null;
            for (ServerLevel l : server.m_129785_()) { level = l; break; }
            if (level == null) return;
            // 1) AI 载具周围 3x3 区块 entity-ticking（半径 3 -> 中心 level 30，相邻 level 31）
            for (AbstractVehicle v : aiTanks) {
                if (v == null || v.isDestroyed() || v.m_213877_()) continue;
                try {
                    var cp = new net.minecraft.world.level.ChunkPos(v.m_20183_());
                    level.m_7726_().m_8387_(net.minecraft.server.level.TicketType.f_9448_, cp, 3, 700000 + v.m_19879_());
                } catch (Throwable ignored) {}
            }
            for (AbstractVehicle v : aiHelis) {
                if (v == null || v.isDestroyed() || v.m_213877_()) continue;
                try {
                    var cp = new net.minecraft.world.level.ChunkPos(v.m_20183_());
                    level.m_7726_().m_8387_(net.minecraft.server.level.TicketType.f_9448_, cp, 3, 710000 + v.m_19879_());
                } catch (Throwable ignored) {}
            }
            // 2) 玩家瞄准方向 8..700m 的路径区块（半径 2 -> 中心 entity-ticking），保证炮弹/导弹飞行途中持续 tick
            ServerPlayer pl = null;
            for (ServerPlayer p : server.m_6846_().m_11314_()) { pl = p; break; }
            if (pl != null) {
                try {
                    net.minecraft.world.phys.Vec3 eye = new net.minecraft.world.phys.Vec3(pl.m_20185_(), pl.m_20186_() + 1.6, pl.m_20189_());
                    net.minecraft.world.phys.Vec3 look = pl.m_20154_();
                    java.util.HashSet<Long> seen = new java.util.HashSet<>();
                    for (double d = 8.0; d <= 700.0; d += 8.0) {
                        net.minecraft.world.phys.Vec3 pp = eye.m_82549_(look.m_82490_(d));
                        int bx = (int) Math.floor(pp.f_82479_), by = (int) Math.floor(pp.f_82480_), bz = (int) Math.floor(pp.f_82481_);
                        var cp = new net.minecraft.world.level.ChunkPos(new net.minecraft.core.BlockPos(bx, by, bz));
                        long key = cp.m_45588_();
                        if (!seen.add(key)) continue;
                        level.m_7726_().m_8387_(net.minecraft.server.level.TicketType.f_9448_, cp, 2, 720000 + (int) (key & 0xFFFFF));
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    public static void clientTick(net.minecraft.client.Minecraft mc) {
        try {
            org.lwjgl.glfw.GLFW.glfwSetWindowTitle(mc.m_91268_().m_85439_(), "Battle of Steel (Beta version)");
        } catch (Throwable ignored) {}
        // 后台检查客户端更新：战斗中只记录，战局结束后/退出后/不在战局时才提示
        try { steel.client.ClientUpdate.tick(); } catch (Throwable ignored) {}
        // 战斗中禁止打开原版背包/容器界面（避免原版 UI 露出、键盘输入被吞）
        try {
            net.minecraft.client.gui.screens.Screen cur = mc.f_91080_;
            boolean inWorld = mc.f_91073_ != null || mc.m_91092_() != null;
            boolean vanillaLeak = cur instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
                    || cur instanceof net.minecraft.client.gui.screens.advancements.AdvancementsScreen
                    || cur instanceof net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
            if (vanillaLeak && inWorld) {
                mc.m_91152_(null);
                if (mc.f_91074_ != null) mc.f_91074_.m_213846_(net.minecraft.network.chat.Component.m_237113_("战斗中无法打开该界面"));
                org.lwjgl.glfw.GLFW.glfwSetInputMode(mc.m_91268_().m_85439_(), org.lwjgl.glfw.GLFW.GLFW_CURSOR, org.lwjgl.glfw.GLFW.GLFW_CURSOR_DISABLED);
            }
        } catch (Throwable ignored) {}
        if (pendingTitle) {
            pendingTitle = false;
            awaitingResult = false;
            battleStarted = false; gameOver = false;
            blueTickets = 4; redTickets = 4; countedDeaths.clear();
            blueKills = 0; redKills = 0; playerDeaths = 0; playerKills = 0; playerTeamKills = 0; battleKillRp = 0; battleKillSl = 0; battlePenaltySl = 0; matchTicks = 0; aiSpawned = false;
            aiTanks.clear(); aiTeam.clear(); aiMarker.clear(); countedDeaths.clear();
            redRespawnPos.clear(); redRespawnTimer.clear(); blueRespawnPos.clear(); blueRespawnTimer.clear();
            respawnCooldown = 0; respawnOnly = false; deployRequested = false; done = false; pendingMount = null;
            if (previewVehicle != null) { previewVehicle.m_146870_(); previewVehicle = null; }
            previewId = null; previewSpawnedId = null; previewEntityId = -1;
            goTitle();
            return;
        }
        if (pendingResult) {
            pendingResult = false;
            mc.m_91152_(new net.minecraft.client.gui.screens.ResultScreen(resultText));
            return;
        }
        if (mc.f_91080_ instanceof net.minecraft.client.gui.screens.DeathScreen) {
            // 不要原版“你死了”界面（分数显示也不对）；由服务端的 7 秒重生/选车流程接管
            mc.m_91152_(null);
            return;
        }
        if (mc.f_91080_ instanceof net.minecraft.client.gui.screens.BattleSelectScreen bs) bs.pollPendingAction();
        if (pendingUi) {
            pendingUi = false;
            mc.m_91152_(new net.minecraft.client.gui.screens.BattleSelectScreen());
        }
    }

    /** 是否处于选车阶段（done=false）；用于暂停菜单的“继续/ESC”返回选车页而不是直接暴露世界。 */
    public static boolean isSelectPhase() { return !done; }

    /** 本局是否已经结束（用于把更新提示延后到战局结束/退出之后）。 */
    public static boolean isBattleOver() { return gameOver; }

    /** 只由服务端 tick 调用，保证骑乘/座位在 Server thread 执行。 */
    public static void serverTick(MinecraftServer server) {
        tick(server);
    }

    /** 放弃当前载具：判定击毁，回到出生选择。 */
    public static void abandonCurrent() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.m_91087_();
        net.minecraft.server.MinecraftServer s = mc.m_91092_();
        if (s == null) return;
        s.execute(() -> {
            try {
                if (playerTank != null) {
                    playerTank.setDestroyed();
                    awardPlayerLoss(playerTank, "弃机");
                    trackWreck(playerTank);
                }
                for (ServerPlayer p : s.m_6846_().m_11314_()) {
                    p.m_8127_();
                    // 弃机后不要把人留在半空/爆炸里（否则会触发原版死亡界面）；直接拉回蓝方基地等待重新选车
                    try {
                        ServerLevel lv = (ServerLevel) p.m_9236_();
                        var sp = ground(lv, BLUE_TANK_X, BLUE_TANK_Z);
                        p.m_8999_(lv, sp.m_7096_(), sp.m_7098_() + 2.5, sp.m_7094_(), 0f, 0f);
                        p.m_20334_(0, 0, 0);
                        p.m_21153_(p.m_21233_());
                        p.m_150110_().f_35934_ = true;
                    } catch (Throwable ignored) {}
                }
                playerTank = null; spawnProtectTicks.clear(); playerHitAt = 0L; playerHitPower = 0f; playerHitVehId = -1; playerHitLastHp = -1f; playerHitLastDead = false;
                done = false;
                deployRequested = false;
                selectOpened = true;
            } catch (Throwable ignored) {}
        });
    }

    /** 由出生选择界面调用，等下一 tick 在服务端生成载具。 */
    public static void deploy(int index, double x, double z) {
        playerWest = true; // 玩家固定蓝方（北侧）
        steel.client.BattleConfig.lineupIndex = index;
        steel.client.BattleConfig.vehicleId = steel.client.Lineup.IDS[index] != null ? steel.client.Lineup.IDS[index] : steel.client.BattleConfig.vehicleId;
        steel.client.BattleConfig.spawnX = x;
        steel.client.BattleConfig.spawnZ = z;
        deployRequested = true;
    }

    public static void setPreviewVehicle(String id) { previewId = id; }
    public static int previewEntityId() { return previewEntityId; }

    private static void ensureModsLoaded() {
        if (modsLoaded) return;
        modsLoaded = true;
        try {
            var f = new java.io.File("config/steel_mods.nbt");
            if (!f.exists()) return;
            var root = net.minecraft.nbt.NbtIo.m_128937_(f);
            if (root == null) return;
            for (String k : root.m_128431_()) {
                var t = root.m_128423_(k);
                if (t instanceof net.minecraft.nbt.CompoundTag ct && t.m_6426_() instanceof net.minecraft.nbt.CompoundTag copy) {
                    modPartsByVehicle.put(k, copy);
                }
            }
            System.out.println("[steel] loaded mods for " + modPartsByVehicle.size() + " vehicles");
        } catch (Throwable ignored) {}
    }

    private static void saveMods() {
        try {
            var root = new net.minecraft.nbt.CompoundTag();
            for (var e : modPartsByVehicle.entrySet()) root.m_128365_(e.getKey(), e.getValue().m_6426_());
            var f = new java.io.File("config/steel_mods.nbt");
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            net.minecraft.nbt.NbtIo.m_128944_(root, f);
        } catch (Throwable t) {
            System.out.println("[steel] save mods failed: " + t);
        }
    }

    /** RVP 部署的辅助载具（UAV/UGV）会登记父子链接，不能被战局清场逻辑误删。 */
    private static boolean isLinkedAux(AbstractVehicle av) {
        try {
            var id = av.m_20148_();
            if (org.ywzj.rvp.uav.RVP_DeployableUavLinkRegistry.getParentUuid(id) != null) return true;
            if (org.ywzj.rvp.uav.RVP_DeployableUavLinkRegistry.getChildUuid(id) != null) return true;
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isPlayerOccupied(AbstractVehicle v) {
        try {
            if (v.m_20197_().stream().anyMatch(e -> e instanceof net.minecraft.world.entity.player.Player)) return true;
            if (v.controlUnit != null && v.controlUnit.getOperator() instanceof net.minecraft.world.entity.player.Player) return true;
        } catch (Throwable ignored) {}
        return false;
    }

    /** 清场时始终保留的载具：玩家/预览/AI/残骸 + 已部署的辅助载具 + 玩家正在乘坐/操控的载具。 */
    private static boolean keepVehicleForBattle(AbstractVehicle av) {
        return av == previewVehicle || av == playerTank || av == pendingMount || aiTanks.contains(av) || wrecks.contains(av)
                || isLinkedAux(av) || isPlayerOccupied(av);
    }

    private static final java.util.Map<AbstractVehicle, Integer> straySeen = new java.util.HashMap<>();
    private static final java.util.Set<Integer> auxKeptLogged = new java.util.HashSet<>();

    /** 清理不属于当前战局的遗留载具/炮手（例如上次存档里还没加载出来的旧 AI），防止它们突然出现或自行开火。 */
    private static void sweepStrayEntities(ServerLevel lv) {
        try {
            java.util.List<net.minecraft.world.entity.Entity> drop = new java.util.ArrayList<>();
            for (var e : lv.m_8583_()) {
                if (e instanceof AbstractVehicle av) {
                    if (keepVehicleForBattle(av)) {
                        straySeen.remove(av);
                        if (isLinkedAux(av) && auxKeptLogged.add(av.m_19879_()))
                            System.out.println("[steel] keep aux vehicle " + av.getVehicleId() + " (linked, sweep)");
                        continue;
                    }
                    // 存档里遗留的旧 AI 直升机（上局堆出来的）一律立即清掉，不再给宽限
                    String vid = String.valueOf(av.getVehicleId());
                    if (vid.equals("rvp:mi28") || vid.equals("rvp:ah64") || vid.equals("rvp:ah1z") || vid.equals("rvp:z10")) {
                        System.out.println("[steel] sweep drop leftover heli " + vid);
                        drop.add(av);
                        continue;
                    }
                    // 战斗中给新出现的未知载具 6 秒宽限：RVP 部署辅助载具时，生成与父子链接之间可能差几 tick
                    if (battleStarted) {
                        int seen = straySeen.getOrDefault(av, -1);
                        if (seen < 0) { straySeen.put(av, tick); System.out.println("[steel] sweep grace unknown " + av.getVehicleId()); continue; }
                        if (tick - seen < 120) continue;
                    }
                    System.out.println("[steel] sweep drop stray " + av.getVehicleId());
                    drop.add(av);
                } else if (e instanceof org.ywzj.rvp.entity.gunner.GunnerEntity) {
                    var veh = e.m_20202_();
                    if (veh instanceof AbstractVehicle av2 && (keepVehicleForBattle(av2) || av2 == previewVehicle)) continue;
                    if (veh != null && veh.m_20197_().stream().anyMatch(p -> p instanceof net.minecraft.world.entity.player.Player)) continue;
                    drop.add(e);
                } else if (e instanceof net.minecraft.world.entity.item.FallingBlockEntity) {
                    drop.add(e);
                }
            }
            for (var e : drop) { if (e instanceof AbstractVehicle av) straySeen.remove(av); e.m_146870_(); }
            pruneWrecks();
        } catch (Throwable ignored) {}
    }

    private static void tickPreview(MinecraftServer server) {
        try {
            if (previewId == null) {
                if (previewVehicle != null) { previewVehicle.m_146870_(); previewVehicle = null; }
                previewEntityId = -1; previewSpawnedId = null;
                return;
            }
            var players = server.m_6846_().m_11314_();
            if (players.isEmpty()) return;
            var p = players.get(0);
            if (previewVehicle != null && (previewVehicle.isDestroyed() || previewVehicle.m_213877_())) { previewVehicle = null; previewEntityId = -1; }
            if (previewVehicle != null && previewId.equals(previewSpawnedId)) return;
            if (previewVehicle != null) previewVehicle.m_146870_();
            previewVehicle = null; previewEntityId = -1;
            var lv = (ServerLevel) p.m_9236_();
            loadChunk(lv, (int)p.m_20185_(), (int)p.m_20189_());
            var pos = new net.minecraft.world.phys.Vec3(p.m_20185_() + 6, p.m_20186_(), p.m_20189_() + 6);
            var v = spawn(lv, previewId, pos, p.m_146908_());
            if (v != null) {
                v.m_6593_(net.minecraft.network.chat.Component.m_237113_("steel_preview"));
                previewVehicle = v;
                previewSpawnedId = previewId;
                previewEntityId = v.m_19879_();
                // 预览车套用该载具已保存的改装数据，让改装在选择界面/重生后仍然保留
                ensureModsLoaded();
                var savedMods = modPartsByVehicle.get(previewId);
                if (savedMods != null) {
                    try {
                        var dm = AbstractVehicle.class.getDeclaredMethod("deserializePartUnitsData", net.minecraft.nbt.CompoundTag.class);
                        dm.setAccessible(true);
                        dm.invoke(v, savedMods.m_6426_());
                        for (var seat : v.seats) seat.passengerId = -1;
                        v.toggleEngine(true);
                    } catch (Throwable ignored) {}
                }
                // 清理同一位置遗留的旧预览车（上一局/存档里的），否则改装界面可能认成旧车
                java.util.List<AbstractVehicle> stale = new java.util.ArrayList<>();
                for (var e : lv.m_8583_()) {
                    if (!(e instanceof AbstractVehicle av) || av == v || av == playerTank || aiTanks.contains(av)) continue;
                    if (av.m_20275_(pos.m_7096_(), pos.m_7098_(), pos.m_7094_()) < 400.0) stale.add(av);
                }
                for (var av : stale) av.m_146870_();
            }
        } catch (Throwable t) {
            System.out.println("[steel] preview failed: " + t);
        }
    }

    public static void tick(MinecraftServer server) {
        if (!GzlGateway.isAuthenticated()) { GzlGateway.requireLogin(); awaitingResult = false; return; }
        try { Profile.ensureLoaded(); } catch (Throwable ignored) {}
        tickPlayerDamage(server);
        tickCombatChunkTickets(server);
        if (server != lastServer) {
            lastServer = server;
            selectOpened = false;
            pendingUi = false;
            done = false;
            deployRequested = false;
            playerTank = null; spawnProtectTicks.clear(); playerHitAt = 0L; playerHitPower = 0f; playerHitVehId = -1; playerHitLastHp = -1f; playerHitLastDead = false;
            airportBuilt = false;
            tick = 0;
            aiTanks.clear(); aiTeam.clear(); aiMarker.clear(); countedDeaths.clear(); wrecks.clear(); wreckBorn.clear(); lastWreckRemoveTick = 0;
            playerHuntLogged.clear(); playerFireLogged.clear();
            aiInput.clear(); aiLastHp.clear(); aiRetreatStart.clear(); aiRetreatTicks.clear(); aiScootStart.clear(); aiScootTicks.clear(); aiReloadAnchor.clear(); aiSpawnAnchor.clear(); aiUnstuckDone.clear(); aiChasingPlayer.clear(); aiBlueFireHold.clear(); aiSpawnProtect.clear(); heliCannonCycleStart.clear(); heliRandomTarget.clear(); heliRandomUntil.clear();
            aiStuck.clear(); aiSteerLeft.clear(); aiLastPos.clear(); aiEvade.clear();
            aiMoveMode.clear(); aiMoveHold.clear(); aiBlockedTicks.clear(); straySeen.clear(); auxKeptLogged.clear(); aiTarget.clear(); aiAimTrack.clear(); aiHelis.clear(); aiHeliAlt.clear(); java.util.Arrays.fill(heliRespawnCooldown, 0);
            redRespawnPos.clear(); redRespawnTimer.clear(); blueRespawnPos.clear(); blueRespawnTimer.clear();
            battleStarted = false; aiSpawned = false; respawnOnly = false; respawnCooldown = 0; pendingMount = null;
            terrainCleaned = false; cactusScan = 0;
            // 进入世界时清掉上一局/存档里遗留的载具，避免选车界面背后还有 AI 在自行开火
            try {
                for (ServerLevel lv : server.m_129785_()) {
                    java.util.List<net.minecraft.world.entity.Entity> old = new java.util.ArrayList<>();
                    for (var e : lv.m_8583_()) {
                        if (e instanceof AbstractVehicle || e instanceof net.minecraft.world.entity.item.FallingBlockEntity
                                || e instanceof net.minecraft.world.entity.decoration.ArmorStand) old.add(e);
                    }
                    for (var e : old) e.m_146870_();
                }
                System.out.println("[steel] cleaned old battle entities on join");
            } catch (Throwable ignored) {}
        }
        if (!seen) { seen = true; System.out.println("[steel] BattleStarter active"); }
        if (!protectionRegistered) {
            protectionRegistered = true;
            try { net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(steel.client.NoBlockDamage.class); } catch (Throwable ignored) {}
        }
        if (tick % 20 == 0) {
            for (ServerLevel lv : server.m_129785_()) {
                for (net.minecraft.world.entity.Entity e : lv.m_8583_()) {
                    if (e instanceof net.minecraft.world.entity.Mob mob) {
                        var key = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(mob.m_6095_());
                        if (key != null && key.m_135827_().equals("minecraft")) mob.m_146870_();
                    }
                }
            }
        }
        ServerLevel cur = server.m_129785_().iterator().next();
        tickPreview(server);
        tickCactusCleanup(cur);
        if (battleStarted) { if (tick % 20 == 0) sweepStrayEntities(cur); } // 清场扫描降频到 1 秒一次
        else sweepStrayEntities(cur); // 选车阶段持续清理，包括后加载出来的旧载具
        if (cur != lastLevel) { lastLevel = cur; airportBuilt = false; arenaBuilt = false; }
        // 不再按 x/z 把人传到 1000,1000；之前蓝方出生点直接命中越界条件
        ++tick;
        List<ServerPlayer> online = server.m_6846_().m_11314_();
        if (playerTank != null && !online.isEmpty()) {
            ServerPlayer pp = online.get(0);
            ServerLevel lv = (ServerLevel) pp.m_9236_();
            for (net.minecraft.world.entity.Entity e : lv.m_8583_()) {
                if (!(e instanceof AbstractVehicle v) || v == playerTank || aiTanks.contains(v) || v.isDestroyed()) continue;
                if (v.m_20275_(pp.m_20185_(), pp.m_20186_(), pp.m_20189_()) < 9216.0) {
                    assignTeam(lv, v, playerWest);
                    v.toggleEngine(true);
                }
            }
        }
        tryPendingMount(server);
        if (done) { battleTick(server); return; }
        if (tick < 20) return;
        if (!done) {
            // 非战斗阶段（选车/弃机）若玩家意外死亡，直接救回基地，避免卡在原版死亡界面
            try {
                List<ServerPlayer> ps = server.m_6846_().m_11314_();
                if (!ps.isEmpty()) {
                    ServerPlayer pp = ps.get(0);
                    if (pp.m_21223_() <= 0.0f || !pp.m_6084_()) {
                        ServerLevel lv = (ServerLevel) pp.m_9236_();
                        var sp = ground(lv, BLUE_TANK_X, BLUE_TANK_Z);
                        pp.m_8127_();
                        pp.m_8999_(lv, sp.m_7096_(), sp.m_7098_() + 2.5, sp.m_7094_(), 0f, 0f);
                        pp.m_20334_(0, 0, 0);
                        pp.m_21153_(pp.m_21233_());
                        pp.m_150110_().f_35934_ = true;
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (!selectOpened && !deployRequested) {
            selectOpened = true;
            if (TEST_AUTO_DEPLOY) {
                deploy(0, 1000.0, 1000.0);
                return;
            }
            pendingUi = true;
            return;
        }
        if (!deployRequested) return;
        if (battleStarted && aiSpawned) respawnOnly = true;
        List<ServerPlayer> players = server.m_6846_().m_11314_();
        if (players.isEmpty()) return;
        done = true;
        ServerPlayer p = players.get(0);
        ServerLevel level = (ServerLevel) p.m_9236_();
        try {
            loadChunk(level, (int)BLUE_TANK_X, (int)BLUE_TANK_Z);
            loadChunk(level, (int)RED_TANK_X, (int)RED_TANK_Z);
            if (respawnOnly) {
                if (playerTank != null) {
                    // 玩家活着但通过选车界面换车/重新开始：旧载具也算损失一辆，并保留残骸
                    awardPlayerLoss(playerTank, "换车/放弃");
                    playerTank.setDestroyed();
                    trackWreck(playerTank);
                }
            } else {
                for (net.minecraft.world.entity.Entity e : level.m_8583_()) {
                    if (e instanceof AbstractVehicle || e instanceof net.minecraft.world.entity.item.FallingBlockEntity) e.m_146870_();
                }
                for (AbstractVehicle old : aiTanks) { try { old.m_146870_(); } catch (Throwable ignored) {} }
                aiTanks.clear(); aiTeam.clear(); aiMarker.clear(); aiSpawned = false;
                wrecks.clear(); wreckBorn.clear(); lastWreckRemoveTick = 0; playerHuntLogged.clear(); playerFireLogged.clear();
                redRespawnPos.clear(); redRespawnTimer.clear();
                blueRespawnPos.clear(); blueRespawnTimer.clear();
                respawnCooldown = 0;
            }
            playerTank = null; spawnProtectTicks.clear(); playerHitAt = 0L; playerHitPower = 0f; playerHitVehId = -1; playerHitLastHp = -1f; playerHitLastDead = false;
            buildAirport(level);
            clearOldArenaWalls(level);
            String vtype = steel.client.Lineup.TYPES[steel.client.BattleConfig.lineupIndex] == null ? "主战坦克" : steel.client.Lineup.TYPES[steel.client.BattleConfig.lineupIndex];
            boolean isAir = vtype.contains("战斗") || vtype.contains("直升") || vtype.contains("电子");
            boolean isNaval = vtype.contains("驱逐") || vtype.contains("舰");
            playerAir = isAir;
            playerFighter = vtype.contains("战斗") || vtype.contains("电子");
            if (!terrainCleaned) {
                terrainCleaned = true;
                clearCactiAround(level, (int)BLUE_TANK_X, (int)BLUE_TANK_Z, 80);
                clearCactiAround(level, (int)RED_TANK_X, (int)RED_TANK_Z, 80);
            }
            double sx, sz, sy;
            if (isNaval) {
                sx = 1500.0; sz = 2600.0; sy = 62.0;
            } else if (isAir) {
                sx = playerWest ? BLUE_PLANE_X : RED_PLANE_X;
                sz = playerWest ? BLUE_PLANE_Z : RED_PLANE_Z;
                sy = playerWest ? BLUE_PLANE_Y : RED_PLANE_Y;
                if (airportOccupied(level, sx, sy, sz)) {
                    p.m_213846_(net.minecraft.network.chat.Component.m_237113_("机场被占用，请等待飞机起飞"));
                    deployRequested = false; done = false; selectOpened = false; pendingUi = true;
                    return;
                }
            } else {
                double bx = playerWest ? BLUE_TANK_X : RED_TANK_X;
                double bz = playerWest ? BLUE_TANK_Z : RED_TANK_Z;
                java.util.Random rnd = new java.util.Random();
                sx = bx + rnd.nextInt(16) - 8;
                sz = bz + rnd.nextInt(16) - 8;
                loadChunk(level, (int)sx, (int)sz);
                sy = ground(level, sx, sz).m_7098_() + 2.0;
            }
            steel.client.BattleConfig.spawnX = sx;
            steel.client.BattleConfig.spawnZ = sz;
            Vec3 spawnPos = new Vec3(sx, sy, sz);
            float spawnYaw = 0f;
            net.minecraft.nbt.CompoundTag previewParts = null;
            ensureModsLoaded();
            if (previewVehicle != null && !previewVehicle.isDestroyed()) {
                try {
                    clearReadyAmmo(previewVehicle); // 预览车停在场上一会儿会自动装填几发，别把待发弹药带进改装数据
                    var m = org.ywzj.vehicle.entity.vehicle.AbstractVehicle.class.getDeclaredMethod("serializePartUnitsData");
                    m.setAccessible(true);
                    previewParts = (net.minecraft.nbt.CompoundTag) m.invoke(previewVehicle);
                } catch (Throwable ignored) {}
            }
            if (previewParts != null) {
                // 记住这次改装结果：自动重生/再次进入选择界面时继续生效
                modPartsByVehicle.put(steel.client.BattleConfig.vehicleId, (net.minecraft.nbt.CompoundTag) previewParts.m_6426_());
                saveMods();
            } else if (steel.client.BattleConfig.vehicleId != null) {
                var saved = modPartsByVehicle.get(steel.client.BattleConfig.vehicleId);
                if (saved != null) previewParts = (net.minecraft.nbt.CompoundTag) saved.m_6426_();
            }
            if (previewVehicle != null) { previewVehicle.m_146870_(); previewVehicle = null; }
            previewId = null;
            AbstractVehicle tank = spawn(level, steel.client.BattleConfig.vehicleId, spawnPos, spawnYaw);
            if (tank != null && previewParts != null) {
                try {
                    var m = org.ywzj.vehicle.entity.vehicle.AbstractVehicle.class.getDeclaredMethod("deserializePartUnitsData", net.minecraft.nbt.CompoundTag.class);
                    m.setAccessible(true);
                    m.invoke(tank, previewParts);
                    clearReadyAmmo(tank); // 待发弹药一律清空，靠创造模式弹药自动装填
                    for (var seat : tank.seats) seat.passengerId = -1;
                    tank.toggleEngine(true);
                } catch (Throwable t) { System.out.println("[steel] apply mods failed: " + t); }
            }
            System.out.println("[steel] spawn=" + sx + "," + sy + "," + sz + " player=" + p.m_20185_() + "," + p.m_20186_() + "," + p.m_20189_() + " veh=" + (tank == null ? "null" : tank.m_20185_() + "," + tank.m_20186_() + "," + tank.m_20189_()));
            if (tank != null) {
                playerTank = tank;
                try {
                    com.seavont.wtarmor.ArmorModel.protectSpawn(tank);
                    spawnProtectTicks.put(tank, 200);
                    System.out.println("[steel] spawn protection 10s -> " + tank.getVehicleId());
                } catch (Throwable ignored) {}
                p.f_8906_.m_9829_(new net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket(
                        net.minecraft.network.chat.Component.m_237113_("出生保护：10 秒内无敌")));
                p.m_150110_().f_35934_ = true; // 战斗中玩家本体不受伤/不死亡，载具照样会毁
                try {
                    String gname = steel.client.GzlGateway.username();
                    if (gname != null && !gname.isEmpty()) {
                        p.m_6593_(net.minecraft.network.chat.Component.m_237113_(gname));
                        p.m_20340_(true);
                    }
                } catch (Throwable ignored) {}
                p.m_8127_();
                // 不再把玩家传送到载具实体中心：站在载具碰撞箱里会触发 vehicleCollision 伤害，
                // 而 YWZJ 在载具受伤(hurtTime==1)时会把所有乘客踢下车。交给 startRiding 自动入座。
                p.m_146922_(spawnYaw);
                p.m_21120_(net.minecraft.world.InteractionHand.MAIN_HAND).m_41774_(0);
                pendingMount = tank;
                pendingMountTicks = 0;
                System.out.println("[steel] auto mount queued");
            }
            if (!battleStarted) {
                assignTeam(level, tank, true);
                battleStarted = true; gameOver = false; awaitingResult = false;
                blueTickets = 4; redTickets = 4; countedDeaths.clear();
                blueKills = 0; redKills = 0; playerDeaths = 0; playerKills = 0; playerTeamKills = 0; battleKillRp = 0; battleKillSl = 0; battlePenaltySl = 0; matchTicks = 0; aiSpawned = false;
            }
            enemies.clear();
            if (!aiSpawned) { spawnMatchAi(level); aiSpawned = true; }
            if (!respawnOnly) pruneOldVehicles(level);
            respawnOnly = false;
        } catch (Throwable t) {
            System.out.println("[steel] battle starter failed: " + t);
        }
    }

    private static net.minecraft.world.level.block.Block blk(String id) {
        net.minecraft.world.level.block.Block b = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new net.minecraft.resources.ResourceLocation(id));
        return b == null ? net.minecraft.world.level.block.Blocks.f_50016_ : b;
    }

    private static void buildAirport(net.minecraft.server.level.ServerLevel level) {
        if (airportBuilt) return;
        airportBuilt = true;
        // 自动机场已关闭：机场由地图提供或后续手动添加
        // 竞技场围墙会造成悬空巨型蓝墙，关闭
    }

    private static void buildBorderWall(net.minecraft.server.level.ServerLevel level) {
        try {
            var wall = blk("minecraft:light_blue_concrete");
            for (int i = 0; i <= 2000; i++) {
                for (int y = 60; y <= 180; y++) {
                    level.m_7731_(new net.minecraft.core.BlockPos(i, y, 0), wall.m_49966_(), 2);
                    level.m_7731_(new net.minecraft.core.BlockPos(i, y, 2000), wall.m_49966_(), 2);
                    level.m_7731_(new net.minecraft.core.BlockPos(0, y, i), wall.m_49966_(), 2);
                    level.m_7731_(new net.minecraft.core.BlockPos(2000, y, i), wall.m_49966_(), 2);
                }
            }
            System.out.println("[steel] border wall built");
        } catch (Throwable t) { System.out.println("[steel] border wall failed: " + t); }
    }

    private static void loadChunk(net.minecraft.server.level.ServerLevel level, int x, int z) {
        try {
            level.m_7726_().m_7587_(x >> 4, z >> 4, net.minecraft.world.level.chunk.ChunkStatus.f_62326_, true);
        } catch (Throwable ignored) {}
    }

    private static void buildAirportAt(net.minecraft.server.level.ServerLevel level, int cx, int cz) {
        try {
            loadChunk(level, cx, cz);
            int y = (int) ground(level, cx, cz).m_7098_() + 4;
            var runway = blk("minecraft:gray_concrete");
            var line = blk("minecraft:white_concrete");
            var asphalt = blk("minecraft:black_concrete");
            var wall = blk("minecraft:light_gray_concrete");
            var glass = blk("minecraft:glass");
            var air = blk("minecraft:air");
            var stone = blk("minecraft:stone");
            java.util.function.BiConsumer<net.minecraft.core.BlockPos, net.minecraft.world.level.block.Block> put =
                (pos, b) -> level.m_7731_(pos, b.m_49966_(), 2);
            // 跑道沿 Z：280 长，28 宽
            for (int dz = -140; dz <= 140; dz++) {
                for (int dx = -14; dx <= 14; dx++) {
                    for (int dy = -12; dy <= 8; dy++) {
                        var pos = new net.minecraft.core.BlockPos(cx + dx, y + dy, cz + dz);
                        put.accept(pos, dy < 0 ? stone : (dy == 0 ? ((Math.abs(dx) == 14) ? line : runway) : air));
                    }
                }
            }
            // 跑道中线
            for (int dz = -130; dz <= 130; dz += 12) {
                for (int dx = -1; dx <= 1; dx++) put.accept(new net.minecraft.core.BlockPos(cx + dx, y, cz + dz), line);
            }
            // 滑行道 + 停机坪
            for (int dx = 14; dx <= 80; dx++) {
                for (int dz = -30; dz <= 30; dz++) {
                    for (int dy = -2; dy <= 2; dy++) {
                        put.accept(new net.minecraft.core.BlockPos(cx + dx, y + dy, cz + dz), dy < 0 ? stone : (dy == 0 ? asphalt : air));
                    }
                }
            }
            // 机库
            for (int h = 0; h < 2; h++) {
                int hx = cx + 55, hz = cz - 45 + h * 90;
                for (int dx = 0; dx < 24; dx++) for (int dz = 0; dz < 34; dz++) {
                    for (int dy = 1; dy <= 9; dy++) {
                        boolean edge = dx == 0 || dx == 23 || dz == 0 || dz == 33 || dy == 9;
                        put.accept(new net.minecraft.core.BlockPos(hx + dx, y + dy, hz + dz), edge ? wall : air);
                    }
                    put.accept(new net.minecraft.core.BlockPos(hx + dx, y, hz + dz), wall);
                }
                for (int dz = 6; dz < 28; dz++) for (int dy = 1; dy <= 6; dy++) put.accept(new net.minecraft.core.BlockPos(hx, y + dy, hz + dz), glass);
            }
            // 塔台
            int tx = cx + 55, tz = cz;
            for (int dx = 0; dx < 10; dx++) for (int dz = 0; dz < 10; dz++) for (int dy = 1; dy <= 20; dy++) {
                boolean edge = dx == 0 || dx == 9 || dz == 0 || dz == 9;
                put.accept(new net.minecraft.core.BlockPos(tx + dx, y + dy, tz + dz), (dy > 15 || edge) ? wall : air);
            }
            for (int dx = -1; dx <= 10; dx++) for (int dz = -1; dz <= 10; dz++) put.accept(new net.minecraft.core.BlockPos(tx + dx, y + 21, tz + dz), wall);
            System.out.println("[steel] airport built at " + cx + "," + cz);
        } catch (Throwable t) {
            System.out.println("[steel] airport failed at " + cx + "," + cz + ": " + t);
        }
    }

    private static void buildNaval(net.minecraft.server.level.ServerLevel level) {
        try {
            int cx = 1500, cz = 2600;
            loadChunk(level, cx, cz);
            var water = blk("minecraft:water");
            var stone = blk("minecraft:stone");
            var air = blk("minecraft:air");
            for (int dx = -150; dx <= 150; dx++) for (int dz = -90; dz <= 90; dz++) {
                for (int y = 52; y <= 61; y++) {
                    level.m_7731_(new net.minecraft.core.BlockPos(cx + dx, y, cz + dz), y == 52 ? stone.m_49966_() : water.m_49966_(), 2);
                }
                for (int y = 62; y <= 72; y++) {
                    level.m_7731_(new net.minecraft.core.BlockPos(cx + dx, y, cz + dz), air.m_49966_(), 2);
                }
            }
            System.out.println("[steel] naval water built");
        } catch (Throwable t) {
            System.out.println("[steel] naval failed: " + t);
        }
    }

    private static void ensureMounted(MinecraftServer server) {
        if (playerTank == null || playerTank.isDestroyed()) return;
        for (ServerPlayer p : server.m_6846_().m_11314_()) {
            if (p.m_20202_() == playerTank) {
                p.m_7292_(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.f_19609_, 100, 0, false, false, false));
                continue;
            }
            if (p.m_20202_() instanceof AbstractVehicle) continue;
            for (var e : new java.util.ArrayList<>(playerTank.m_20197_())) {
                if (e != p) e.m_8127_();
            }
            for (var seat : playerTank.seats) seat.passengerId = -1;
            p.m_8127_();
            playerTank.m_6096_(p, net.minecraft.world.InteractionHand.MAIN_HAND);
            if (p.m_20202_() == playerTank) {
                if (!playerTank.seats.isEmpty()) playerTank.seats.get(0).passengerId = p.m_19879_();
                playerTank.onEnterVehicle(p);
                playerTank.controlUnit.setOperator(p);
                p.m_8999_((net.minecraft.server.level.ServerLevel) p.m_9236_(), playerTank.m_20185_(), playerTank.m_20186_() + 0.5, playerTank.m_20189_(), p.m_146908_(), p.m_146909_());
            }
            System.out.println("[steel] force mount: " + (p.m_20202_() == playerTank));
        }
    }

    private static boolean airportOccupied(ServerLevel level, double x, double y, double z) {
        for (net.minecraft.world.entity.Entity e : level.m_8583_()) {
            if (e instanceof AbstractVehicle av && !av.isDestroyed() && e.m_20275_(x, y, z) < 100.0) return true;
        }
        return false;
    }

    private static void assignTeam(ServerLevel level, net.minecraft.world.entity.Entity e, boolean blue) {
        try {
            var server = level.m_7654_();
            var commands = server.m_129892_();
            var src = server.m_129893_();
            src = src.m_81324_(); // 静默执行，不刷聊天栏/日志
            commands.m_230957_(src, "team add blue");
            commands.m_230957_(src, "team add red");
            commands.m_230957_(src, "team modify blue color aqua");
            commands.m_230957_(src, "team modify red color red");
            commands.m_230957_(src, "team join " + (blue ? "blue" : "red") + " " + e.m_20149_().toString());
        } catch (Throwable ignored) {}
    }

    private static void spawnMarker(ServerLevel level, AbstractVehicle v, boolean blue) {
        try {
            String tag = "vm" + v.m_20149_().toString().replace("-", "");
            String name = blue ? "§b▼" : "§c▼";
            var server = level.m_7654_();
            String cmd = "summon minecraft:armor_stand " + v.m_20185_() + " " + (v.m_20186_() + 4.0) + " " + v.m_20189_()
                + " {Tags:[\"" + tag + "\"],Marker:1b,Invisible:1b,NoGravity:1b,CustomNameVisible:1b,CustomName:'{\"text\":\"" + name + "\"}'}";
            server.m_129892_().m_230957_(server.m_129893_().m_81324_(), cmd);
            aiMarker.put(v, tag);
        } catch (Throwable t) { System.out.println("[steel] marker failed: " + t); }
    }

    private static double maxLineupBr() {
        double maxBr = 1.0;
        for (String n : steel.client.Lineup.NAMES) {
            if (n == null) continue;
            try { maxBr = Math.max(maxBr, Double.parseDouble(steel.client.Weights.of(n))); } catch (Throwable ignored) {}
        }
        return maxBr;
    }

    private static void spawnMatchAi(ServerLevel level) {
        double maxBr = maxLineupBr();
        var rnd = new java.util.Random();
        int players = level.m_7654_().m_6846_().m_11314_().size();
        blueAiTarget = Math.max(0, 5 - players); // 我方共 5 辆载具（1 名玩家 + 4 台友军 AI）
        int blueAi = blueAiTarget;
        // 现代分房（BR >= 11.0，含 11.7/12.0/12.3/12.7/13.x/14.0）都出 2 架 AH-1Z；
        // 只有二战/冷战早中期等低分房不出空中单位，改为红方多 1 台坦克（4→5 台）。
        // 之前只在 11.7/12.0 精确匹配，导致 14.0 分房（如 M1A2 SEPv2 / 顶级队列）完全没有直升机。
        enemyAirEnabled = maxBr >= 11.0 - 0.05;
        redAiTarget = enemyAirEnabled ? 5 : 6;
        int redAi = redAiTarget;
        double[][] bluePos = {
            {BLUE_TANK_X + 60, BLUE_TANK_Z + 40},
            {BLUE_TANK_X - 60, BLUE_TANK_Z + 40},
            {BLUE_TANK_X + 20, BLUE_TANK_Z + 70},
            {BLUE_TANK_X - 20, BLUE_TANK_Z + 70},
            {BLUE_TANK_X, BLUE_TANK_Z + 95}
        };
        double[][] redPos = {
            {RED_TANK_X + 60, RED_TANK_Z - 40},
            {RED_TANK_X - 60, RED_TANK_Z - 40},
            {RED_TANK_X + 20, RED_TANK_Z - 70},
            {RED_TANK_X - 20, RED_TANK_Z - 70},
            {RED_TANK_X, RED_TANK_Z - 95},
            {RED_TANK_X + 85, RED_TANK_Z - 75}
        };
        for (int i = 0; i < blueAi; i++) {
            spawnAiTank(level, steel.client.DragonriseTech.pickMbtNear(Math.max(1.0, maxBr - 1.5), rnd, true), bluePos[i][0], bluePos[i][1], true);
        }
        for (int i = 0; i < redAi; i++) {
            spawnAiTank(level, steel.client.DragonriseTech.pickMbtNear(maxBr, rnd, false), redPos[i][0], redPos[i][1], false);
        }
        System.out.println("[steel] matchmaking players=" + players + " blueAI=" + blueAi + " redAI=" + redAi + " br=" + maxBr + " air=" + (enemyAirEnabled ? "2xAH-1Z" : "none(+1 red tank)"));
    }

    /** AI 只用主炮：清空机枪/烟雾弹等副武器弹药，避免在装填间隙无限扫射 */
    private static void zeroSmallAmmo(AbstractVehicle v) {
        try {
            var seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<AbstractVehicleWeapon<?>, Boolean>());
            for (PartUnit<?> part : v.getPartUnits()) {
                if (!(part instanceof WeaponUnit w)) continue;
                for (var list : java.util.List.of(w.weapons, w.secondaryWeapons, w.fullSalvoWeapons, w.indexedWeapons, w.independentWeapons)) {
                    for (var weapon : list) zeroWeaponIfSmall(weapon, seen);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void zeroWeaponIfSmall(AbstractVehicleWeapon<?> weapon, java.util.Set<AbstractVehicleWeapon<?>> seen) {
        if (weapon == null || !seen.add(weapon)) return;
        float cal = weaponCaliber(weapon); // RVP 武器真实口径/类型（M197/2A42 机炮保留，火箭/导弹清空）
        if (weapon instanceof org.ywzj.vehicle.vehicle.weapon.VehicleMultiWeapons mw) {
            for (var sub : mw.getSubWeapons()) {
                float sc = weaponCaliber(sub);
                if (sc > cal) cal = sc;
            }
            if (cal < 20f) for (var sub : mw.getSubWeapons()) zeroWeaponIfSmall(sub, seen);
            if (cal < 20f) setAmmo(weapon, 0);
            return;
        }
        if (cal < 20f) setAmmo(weapon, 0);
    }

    /** 清空所有武器的待发弹药：创造模式弹药会自动装填，不需要预装（改装/预览数据里带过来的待发数也要清掉）。 */
    private static void clearReadyAmmo(AbstractVehicle v) {
        try {
            var seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<AbstractVehicleWeapon<?>, Boolean>());
            for (PartUnit<?> part : v.getPartUnits()) {
                if (!(part instanceof WeaponUnit w)) continue;
                for (var list : java.util.List.of(w.weapons, w.secondaryWeapons, w.fullSalvoWeapons, w.indexedWeapons, w.independentWeapons)) {
                    for (var weapon : list) zeroWeaponAll(weapon, seen);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void zeroWeaponAll(AbstractVehicleWeapon<?> weapon, java.util.Set<AbstractVehicleWeapon<?>> seen) {
        if (weapon == null || !seen.add(weapon)) return;
        if (weapon instanceof org.ywzj.vehicle.vehicle.weapon.VehicleMultiWeapons mw) {
            for (var sub : mw.getSubWeapons()) zeroWeaponAll(sub, seen);
        }
        setAmmo(weapon, 0);
    }

    private static void spawnAiTank(ServerLevel level, String vehicleId, double x, double z, boolean blue) {
        try {
            loadChunk(level, (int)x, (int)z);
            int y = (int) ground(level, x, z).m_7098_() + 3;
            AbstractVehicle v = spawn(level, vehicleId, new Vec3(x, y, z), blue ? 0f : 180f);
            if (v == null) {
                vehicleId = blue ? "rvp:m1a2sep" : "rvp:t90m";
                v = spawn(level, vehicleId, new Vec3(x, y, z), blue ? 0f : 180f);
            }
            if (v == null) { System.out.println("[steel] AI vehicle null " + vehicleId); return; }
            aiTanks.add(v); aiTeam.put(v, blue); assignTeam(level, v, blue); spawnMarker(level, v, blue);
            aiSpawnAnchor.put(v, new net.minecraft.world.phys.Vec3(x, y, z));
            if (!blue) { try { com.seavont.wtarmor.ArmorModel.protectSpawn(v); aiSpawnProtect.put(v, 80); } catch (Throwable ignored) {} }
            v.toggleEngine(true);
            zeroSmallAmmo(v);
            var gt = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(new net.minecraft.resources.ResourceLocation("ywzj_rvp:gunner"));
            if (gt != null) {
                var gunner = gt.m_20615_(level);
                if (gunner != null) {
                    gunner.m_6034_(x, y + 1.0, z);
                    // 友军炮手 / 敌军炮手：RVP 靠炮手 profile 的阵营判定敌我，不能全用默认(friendly)
                    if (gunner instanceof org.ywzj.rvp.entity.gunner.GunnerEntity ge) {
                        // 自定义最小档案：RVP 炮手只保留“被导弹/激光锁定时偶尔放烟”的行为；
                        // 不再自动放近距防炮烟、不参与开火/驾驶（目标选择、移动、主炮射击都由本模组控制）
                        ge.setProfileId(blue ? "ywzj_rvp:steel_friendly" : "ywzj_rvp:steel_enemy");
                        try {
                            var gm = org.ywzj.rvp.entity.gunner.ai.profile.GunnerProfileManager.INSTANCE;
                            if (profileLogged++ < 1) {
                                System.out.println("[steel] rvp profile ids=" + gm.getProfileIds());
                                for (String pid : java.util.List.of("ywzj_rvp:enemy", "rvp:enemy", "ywzj_rvp:steel_enemy", "rvp:steel_enemy")) {
                                    var r = gm.getProfile(new net.minecraft.resources.ResourceLocation(pid));
                                    System.out.println("[steel] profile lookup " + pid + " -> " + (r == org.ywzj.rvp.entity.gunner.ai.profile.GunnerProfileManager.DEFAULT_PROFILE ? "DEFAULT" : "FOUND"));
                                }
                            }
                            var r = gm.getProfile(new net.minecraft.resources.ResourceLocation(ge.getProfileId()));
                            System.out.println("[steel] gunner profile=" + ge.getProfileId() + " -> " + (r == org.ywzj.rvp.entity.gunner.ai.profile.GunnerProfileManager.DEFAULT_PROFILE ? "DEFAULT" : "FOUND"));
                        } catch (Throwable ignored) {}
                        ge.m_6593_(net.minecraft.network.chat.Component.m_237115_("entity.ywzj_rvp.gunner"));
                        ge.m_20340_(true);
                        ge.m_21530_();
                    }
                    level.m_7967_(gunner);
                    if (gunner instanceof net.minecraft.world.entity.LivingEntity le) {
                        le.m_7998_(v, true);
                        boolean seated = v.changeSeat(le, 0);
                        if (seated) v.onEnterVehicle(le);
                        v.controlUnit.setOperator(le);
                        assignTeam(level, le, blue);
                        System.out.println("[steel] gunner seat=" + seated + " operator=" + (v.controlUnit.getOperator() == le));
                    }
                }
            }
            System.out.println("[steel] AI " + vehicleId + " spawned at " + (int)x + "," + y + "," + (int)z);
        } catch (Throwable t) { System.out.println("[steel] AI spawn failed: " + t); }
    }

    private static int cactusScan = 0;

    /** 清理玩家周围的仙人掌（之前用错方块字段，根本没清到；现在只扫玩家附近已加载的区块，不加载全图）。 */
    private static void tickCactusCleanup(ServerLevel level) {
        try {
            var players = level.m_7654_().m_6846_().m_11314_();
            if (players.isEmpty()) return;
            var p = players.get(0);
            int pcx = ((int) p.m_20185_()) >> 4;
            int pcz = ((int) p.m_20189_()) >> 4;
            var air = net.minecraft.world.level.block.Blocks.f_50016_.m_49966_();
            var cactus = net.minecraft.world.level.block.Blocks.f_50128_;
            int r = 8;
            int side = r * 2 + 1;
            for (int n = 0; n < 2; n++) {
                int idx = cactusScan++;
                int ex = (idx % side) - r;
                int ez = ((idx / side) % side) - r;
                int bx = (pcx + ex) << 4, bz = (pcz + ez) << 4;
                if (isChunkOutsideArena(bx >> 4, bz >> 4)) continue;
                for (int dx = 0; dx < 16; dx++) {
                    for (int dz = 0; dz < 16; dz++) {
                        for (int y = 28; y <= 64; y++) {
                            var pos = new net.minecraft.core.BlockPos(bx + dx, y, bz + dz);
                            if (level.m_8055_(pos).m_60713_(cactus)) level.m_7731_(pos, air, 2);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void pruneOldVehicles(ServerLevel level) {
        try {
            var players = level.m_7654_().m_6846_().m_11314_();
            if (players.isEmpty()) return;
            var p = players.get(0);
            for (net.minecraft.world.entity.Entity e : level.m_8583_()) {
                if (!(e instanceof AbstractVehicle v) || v == playerTank || aiTanks.contains(v) || wrecks.contains(v) || isLinkedAux(v) || isPlayerOccupied(v)) continue;
                String vid = String.valueOf(v.getVehicleId());
                if (vid.equals("rvp:mi28") || vid.equals("rvp:ah64") || vid.equals("rvp:ah1z") || vid.equals("rvp:z10")) { v.m_146870_(); continue; } // 不在 aiTanks 里的 AI 直升机 = 旧遗留
                if (v.m_20275_(p.m_20185_(), p.m_20186_(), p.m_20189_()) > 6400.0) v.m_146870_();
            }
            while (aiTanks.size() > 9) {
                AbstractVehicle rm = null;
                for (int i = aiTanks.size() - 1; i >= 0; i--) {
                    AbstractVehicle t = aiTanks.get(i);
                    if (!aiHelis.contains(t)) { rm = t; break; }
                }
                if (rm == null) break;
                aiTanks.remove(rm); rm.m_146870_();
            }
        } catch (Throwable ignored) {}
    }

    private static void logScore(String reason) {
        System.out.println("[steel] SCORE " + reason + " -> 蓝=" + blueKills + " 红=" + redKills);
    }

    private static String victimName(AbstractVehicle v) {
        try {
            String id = String.valueOf(v.getVehicleId());
            int i = id.indexOf(':');
            return i >= 0 ? id.substring(i + 1) : id;
        } catch (Throwable t) { return "未知单位"; }
    }

    private static ServerPlayer matchPlayer(AbstractVehicle v) {
        try {
            if (v.m_9236_() instanceof ServerLevel slv) {
                var ps = slv.m_7654_().m_6846_().m_11314_();
                return ps.isEmpty() ? null : ps.get(0);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /** 该载具最近一次致命/有效攻击是否来自本局玩家（wtarmor 记录的开火玩家；12 秒内有效）。 */
    private static boolean killedByPlayer(AbstractVehicle v) {
        try {
            ServerPlayer p = matchPlayer(v);
            if (p == null) return false;
            java.util.UUID last = com.seavont.wtarmor.ArmorModel.lastPlayerAttacker(v);
            long at = com.seavont.wtarmor.ArmorModel.lastPlayerAttackTime(v);
            return last != null && last.equals(p.m_20148_()) && System.currentTimeMillis() - at <= 8000L;
        } catch (Throwable t) { return false; }
    }

    private static void localChat(String msg) {
        try {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.m_91087_();
            if (mc != null && mc.f_91074_ != null) mc.f_91074_.m_213846_(net.minecraft.network.chat.Component.m_237113_(msg));
        } catch (Throwable ignored) {}
    }

    /** 击毁敌方单位：记分条下方红色小字提示「摧毁单位」+ 服务端发放的研发点/银币。 */
    private static void announceKill(String n, int rp, int sl) {
        try {
            setNotice("摧毁单位   敌方 " + n + "   +" + rp + " 研发点  +" + sl + " 银币", 0xFFFF4D4D, 4500L);
            localChat("摧毁单位：敌方 " + n + " · 研发点 +" + rp + " / 银币 +" + sl + "（基础值，结算时按胜负 ×2 / ×1.2 增益；当前 " + Profile.ecoText() + "）");
        } catch (Throwable ignored) {}
    }

    /** 击毁友军：记分条下方红色小字提示（服务端扣银币）。 */
    private static void announceTeamKill(String n, int penalty) {
        try {
            setNotice("击毁友军！   误伤友军 " + n + "   -" + penalty + " 银币", 0xFFFF3B30, 4500L);
            localChat("友军误伤：击毁友军 " + n + " · 银币 -" + penalty + "（当前 " + Profile.ecoText() + "）");
        } catch (Throwable ignored) {}
    }

    /** AI 载具损失（被击毁、摔毁、掉虚空、被移除等任何死法）：对方 +1；玩家造成的按敌/友上报服务端结算 */
    private static void awardAiDeath(AbstractVehicle v) {
        if (v == null || !countedDeaths.add(v)) return;
        boolean blue = Boolean.TRUE.equals(aiTeam.get(v)); // 蓝方 AI = 友军
        boolean red = Boolean.FALSE.equals(aiTeam.get(v)); // 红方 AI = 敌方
        if (red) {
            blueKills++;
            if (killedByPlayer(v)) {
                final String n = victimName(v);
                playerKills++;
                com.google.gson.JsonObject payload = new com.google.gson.JsonObject();
                payload.addProperty("victim", n);
                GzlGateway.action("kill_enemy", payload, (result, err) -> {
                    if (err != null) { localChat("击毁单位同步失败：" + err); return; }
                    boolean ok = result != null && result.has("ok") && result.get("ok").getAsBoolean();
                    if (ok && result.has("reward")) {
                        com.google.gson.JsonObject rw = result.getAsJsonObject("reward");
                        announceKill(n, rw.get("rp").getAsInt(), rw.get("sl").getAsInt());
                    } else {
                        String e = result != null && result.has("error") ? result.get("error").getAsString() : "服务端未确认";
                        localChat("击毁单位未计入：" + e);
                    }
                });
            }
            logScore("红方AI损失 " + v.getVehicleId());
        } else if (blue) {
            redKills++;
            if (killedByPlayer(v)) {
                final String n = victimName(v);
                playerTeamKills++;
                com.google.gson.JsonObject payload = new com.google.gson.JsonObject();
                payload.addProperty("victim", n);
                GzlGateway.action("teamkill", payload, (result, err) -> {
                    if (err != null) { localChat("友军误伤同步失败：" + err); return; }
                    boolean ok = result != null && result.has("ok") && result.get("ok").getAsBoolean();
                    if (ok) {
                        int pen = result.has("penalty") ? result.get("penalty").getAsInt() : 0;
                        announceTeamKill(n, pen);
                    } else {
                        String e = result != null && result.has("error") ? result.get("error").getAsString() : "服务端未确认";
                        localChat("友军误伤未计入：" + e);
                    }
                });
            }
            logScore("蓝方AI损失 " + v.getVehicleId());
        }
    }

    private static int gi(com.google.gson.JsonObject o, String k, int d) {
        try { return o.has(k) ? o.get(k).getAsInt() : d; } catch (Throwable t) { return d; }
    }

    /** 用服务端 battle_end 返回的结算构造结果页文本（BR 缩放 + 胜负增益 +1.2 / ×2.0）。 */
    private static String buildEndResultText(String msg, int blueKills, int redKills, com.google.gson.JsonObject r) {
        int kills = gi(r, "kills", 0), tks = gi(r, "teamkills", 0), penSl = gi(r, "penaltySl", 0);
        int killRp = gi(r, "killRp", 0), killSl = gi(r, "killSl", 0);
        int baseRp = gi(r, "baseRp", 0), baseSl = gi(r, "baseSl", 0);
        int zeroRp = gi(r, "zeroRp", 0), zeroSl = gi(r, "zeroSl", 0);
        int subRp = gi(r, "subtotalRp", killRp + baseRp + zeroRp);
        int subSl = gi(r, "subtotalSl", killSl + baseSl + zeroSl);
        int gainRp = gi(r, "gainRp", subRp), gainSl = gi(r, "gainSl", subSl);
        int totalRp = gi(r, "totalRp", gainRp), totalSl = gi(r, "totalSl", gainSl - penSl);
        double mult = 2.0, br = 1.0;
        try { if (r.has("mult")) mult = r.get("mult").getAsDouble(); } catch (Throwable ignored) {}
        try { if (r.has("br")) br = r.get("br").getAsDouble(); } catch (Throwable ignored) {}
        String multStr = String.format(java.util.Locale.ROOT, "%.1f", mult);
        String brStr = String.format(java.util.Locale.ROOT, "%.1f", br);
        StringBuilder baseLine = new StringBuilder();
        baseLine.append("击杀×").append(kills).append(" +").append(killRp).append("/+").append(killSl);
        baseLine.append(" · 参战 +").append(baseRp).append("/+").append(baseSl);
        if (zeroRp > 0 || zeroSl > 0) baseLine.append(" · 零阵亡 +").append(zeroRp).append("/+").append(zeroSl);
        String line = msg + "   蓝方击毁 " + blueKills + " : " + redKills + " 红方   载具 BR " + brStr + "\n"
                + "基础收益   研发点 +" + Profile.fmt(subRp) + "   银币 +" + Profile.fmt(subSl) + "   （" + baseLine + "）\n"
                + "胜负增益   " + msg + " ×" + multStr + " →   研发点 +" + Profile.fmt(gainRp) + "   银币 +" + Profile.fmt(gainSl) + "\n"
                + "本局实得   研发点 +" + Profile.fmt(totalRp) + "   银币 " + (totalSl >= 0 ? "+" : "") + Profile.fmt(totalSl)
                + (penSl > 0 ? "   （已扣友军误伤×" + tks + " -" + Profile.fmt(penSl) + " 银币）" : "") + "\n"
                + "当前   " + Profile.ecoText() + "   （服务端已同步）";
        System.out.println("[steel] REWARD(server) " + msg + " teamKills=" + blueKills + " playerKills=" + kills
                + " teamDeaths=" + redKills + " playerDeaths=" + gi(r, "deaths", 0) + " teamKillsByPlayer=" + tks
                + " br=" + br + " mult=" + mult + " subtotal=" + subRp + "/" + subSl
                + " -> RP+" + totalRp + " SL+" + totalSl + " (RP=" + Profile.rp + " SL=" + Profile.sl + ")");
        return line;
    }

    /** 玩家载具损失：红方 +1 */
    private static void awardPlayerLoss(AbstractVehicle v, String why) {
        if (v == null || !countedDeaths.add(v)) return;
        redKills++;
        playerDeaths++;
        logScore("蓝方玩家损失(" + why + ") " + v.getVehicleId());
    }

    private static void startPlayerRespawn(ServerPlayer p, ServerLevel level, String msg) {
        if (p.m_20202_() != null) p.m_8127_();
        var sp = ground(level, BLUE_TANK_X, BLUE_TANK_Z);
        p.m_8999_(level, sp.m_7096_(), sp.m_7098_() + 2.5, sp.m_7094_(), 0f, 0f);
        p.m_20334_(0, 0, 0);
        p.m_21153_(p.m_21233_());
        p.m_150110_().f_35934_ = true; // 重生等待期间无敌
        respawnOnly = true;
        respawnCooldown = 70; // 3.5 秒重生冷却
        // 冷却期间保持 done=true，让 battleTick 继续跑 AI/倒计时；倒计时结束再置 done=false 触发 deploy
        deployRequested = false; selectOpened = true;
        p.m_213846_(net.minecraft.network.chat.Component.m_237113_(msg));
    }

    private static boolean solidAt(ServerLevel level, double x, double y, double z) {
        var b = new net.minecraft.core.BlockPos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        return !level.m_8055_(b).m_60795_();
    }

    /** 射线上是否有己方单位挡着（避免 AI 误伤友军/玩家）。 */
    private static boolean friendlyInLine(AbstractVehicle shooter, boolean blue, net.minecraft.world.phys.Vec3 from, net.minecraft.world.phys.Vec3 to) {
        try {
            java.util.List<AbstractVehicle> mates = new java.util.ArrayList<>();
            for (AbstractVehicle o : aiTanks) {
                if (o == shooter || !Boolean.valueOf(blue).equals(aiTeam.get(o)) || o.isDestroyed() || o.m_213877_()) continue;
                mates.add(o);
            }
            if (blue && playerTank != null && playerTank != shooter && !playerTank.isDestroyed()) mates.add(playerTank);
            double fx = from.f_82479_, fz = from.f_82481_, tx = to.f_82479_, tz = to.f_82481_;
            double sx = tx - fx, sz = tz - fz, l2 = sx * sx + sz * sz;
            if (l2 < 1.0) return false;
            for (AbstractVehicle o : mates) {
                double ox = o.m_20185_() - fx, oz = o.m_20189_() - fz;
                double proj = (ox * sx + oz * sz) / l2;
                if (proj <= 0.02 || proj >= 0.98) continue;
                double px = fx + sx * proj, pz = fz + sz * proj;
                double d2 = (o.m_20185_() - px) * (o.m_20185_() - px) + (o.m_20189_() - pz) * (o.m_20189_() - pz);
                if (d2 < 64.0) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static double heliHp(AbstractVehicle v) {
        double hp = 0;
        try { for (var part : v.getPartUnits()) hp += part.getHealth(); } catch (Throwable ignored) {}
        return hp;
    }

    /** 给 AI 直升机的机炮直接装满待发弹（创造模式弹药在 RVP 机炮上自动装填不稳定，直接补满保证它会开火）。 */
    private static void armHeliCannon(AbstractVehicle v) {
        try {
            for (PartUnit<?> part : v.getPartUnits()) {
                if (!(part instanceof WeaponUnit wu)) continue;
                for (var list : java.util.List.of(wu.weapons, wu.secondaryWeapons, wu.fullSalvoWeapons, wu.independentWeapons)) {
                    if (list == null) continue;
                    for (var wi : list) {
                        if (wi == null || wi.getData() == null) continue;
                        float c = weaponCaliber(wi);
                        boolean isHeavy = false;
                        try {
                            if (wi.getData() instanceof org.ywzj.rvp.weapon.data.RVP_WeaponData rd) {
                                var k = rd.getWeaponKind();
                                boolean fim = rd.getWeaponId() != null && rd.getWeaponId().toString().contains("fim92");
                                isHeavy = k == org.ywzj.rvp.weapon.data.RVP_EnumWeaponKind.ROCKET
                                        || (k == org.ywzj.rvp.weapon.data.RVP_EnumWeaponKind.MISSILE && !fim);
                            }
                        } catch (Throwable ignored) {}
                        if (!isHeavy && (c < 20f || c > 48f)) continue;
                        if (wi.hasAmmo()) continue;
                        try { if (wi instanceof org.ywzj.rvp.weapon.core.RVP_WeaponBase rb) rb.ywzj_rvp$clearReloadState(); } catch (Throwable ignored) {}
                        int cap = Math.max(1, wi.getMaxCapacity());
                        setAmmo(wi, cap);
                        System.out.println("[steel] heli " + (isHeavy ? "heavy" : "cannon") + " armed " + v.getVehicleId() + " " + (wi.getData() == null ? "?" : wi.getData().getWeaponId()) + " cap=" + cap);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    /** 红方 AI 直升机（AH-1Z）：5 秒重生一次，飞到目标附近盘旋并用 20mm 机炮扫射。 */
    private static void spawnAiHeli(ServerLevel level, int slot) {
        try {
            heliRespawnCooldown[slot] = 160; // 该架直升机 8 秒后重生（削弱压制）
            double x = RED_PLANE_X + (slot == 0 ? -38.0 : 30.0), z = RED_PLANE_Z - (slot == 0 ? 0.0 : 20.0);
            int y = (int) ground(level, x, z).m_7098_() + 2; // 地面出生，先原地起飞再飞过去
            // 用 AH-1Z（无 DIRCM 激光/红外干扰）：Mi-28 的 DIRCM 会把玩家的天燕-90/红外弹全部干扰掉，显得“打不死”
            AbstractVehicle v = spawn(level, "rvp:ah1z", new Vec3(x, y, z), 180f);
            if (v == null) v = spawn(level, "rvp:z10", new Vec3(x, y, z), 180f);
            if (v == null) { System.out.println("[steel] AI heli spawn failed"); return; }
            aiTanks.add(v); aiHelis.add(v); aiTeam.put(v, false); assignTeam(level, v, false); spawnMarker(level, v, false);
            try { com.seavont.wtarmor.ArmorModel.protectSpawn(v); aiSpawnProtect.put(v, 80); } catch (Throwable ignored) {}
            aiHeliAlt.put(v, v.m_20186_());
            zeroSmallAmmo(v);
            armHeliCannon(v);
            var gt = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(new net.minecraft.resources.ResourceLocation("ywzj_rvp:gunner"));
            if (gt != null) {
                var gunner = gt.m_20615_(level);
                if (gunner != null) {
                    gunner.m_6034_(x, y + 1.0, z);
                    if (gunner instanceof org.ywzj.rvp.entity.gunner.GunnerEntity ge) {
                        ge.setProfileId("ywzj_rvp:steel_enemy"); // 只留最小行为；飞行/开火由本模组直接控制
                        ge.m_6593_(net.minecraft.network.chat.Component.m_237115_("entity.ywzj_rvp.gunner"));
                        ge.m_20340_(true); ge.m_21530_();
                    }
                    level.m_7967_(gunner);
                    if (gunner instanceof net.minecraft.world.entity.LivingEntity le) {
                        le.m_7998_(v, true);
                        boolean seated = v.changeSeat(le, 0);
                        if (seated) v.onEnterVehicle(le);
                        v.controlUnit.setOperator(le);
                        assignTeam(level, le, false);
                    }
                }
            }
            v.toggleEngine(true);
            // AI 直升机血量压低到 360：wtarmor 的爆炸伤害上限是 35% 最大血量且按 0.6*scale 折算（约 140/发），
            // 原本 1200 血时 4 发天燕-90 近炸只有 ~560 伤害打不死；现在 3 发近炸或 1 发直接命中就死。
            try { v.setMaxHealth(360f); v.setHealth(360f); } catch (Throwable ignored) {}
            try { v.physicsEngine.lockZRot = true; } catch (Throwable ignored) {} // 防止横滚翻倒
            try { v.m_146926_(0f); } catch (Throwable ignored) {}
            aiInput.remove(v);
            System.out.println("[steel] AI heli[" + slot + "] " + v.getVehicleId() + " spawned at " + (int)x + "," + y + "," + (int)z + " (hover AI, respawn 5s)");
        } catch (Throwable t) { System.out.println("[steel] AI heli spawn failed: " + t); }
    }

    private static void tickAiHeli(ServerLevel level, AbstractVehicle v) {
        try {
            // 直升机：80 米内随机攻击任意目标（玩家 + 蓝方 AI 都算），不再分猎手/支援；两架都可能打玩家。
            // 80 米内没有目标时先飞向最近目标，进入 80 米后随机锁定一个，5 秒后重新随机（目标死亡/飞出 120 米也会重选）。
            AbstractVehicle target = null; double td = Double.MAX_VALUE;
            // AI 直升机不打玩家战斗机/电子战机（直升机、地面载具仍可被攻击）
            boolean playerValid = playerTank != null && playerTank != v && !playerTank.isDestroyed() && !playerTank.m_213877_() && !playerFighter;
            java.util.List<AbstractVehicle> allTargets = new java.util.ArrayList<>();
            if (playerValid) allTargets.add(playerTank);
            for (AbstractVehicle o : aiTanks) {
                if (o == v || Boolean.FALSE.equals(aiTeam.get(o)) || o.isDestroyed() || o.m_213877_()) continue;
                allTargets.add(o);
            }
            java.util.List<AbstractVehicle> nearTargets = new java.util.ArrayList<>();
            AbstractVehicle nearest = null; double nearestH = Double.MAX_VALUE;
            for (AbstractVehicle o : allTargets) {
                double dx = o.m_20185_() - v.m_20185_(), dz = o.m_20189_() - v.m_20189_();
                double h = Math.sqrt(dx * dx + dz * dz);
                if (h <= 80.0) nearTargets.add(o);
                if (h < nearestH) { nearestH = h; nearest = o; }
            }
            // 只有 1 架直升机可以盯玩家（优先 0 号；若 0 号已阵亡则另一架接替）；另一架只随机打蓝方 AI，不追玩家
            int hIdxSel = Math.max(0, aiHelis.indexOf(v));
            boolean otherHeliAlive = false;
            for (AbstractVehicle h : aiHelis) {
                if (h != null && h != v && !h.isDestroyed() && !h.m_213877_()) { otherHeliAlive = true; break; }
            }
            boolean canHuntPlayer = (hIdxSel == 0) || !otherHeliAlive;
            AbstractVehicle sticky = heliRandomTarget.get(v);
            Long stickyUntil = heliRandomUntil.get(v);
            if (sticky != null && !sticky.isDestroyed() && !sticky.m_213877_()
                    && (sticky == playerTank ? (playerValid && canHuntPlayer) : allTargets.contains(sticky))
                    && stickyUntil != null && matchTicks < stickyUntil) {
                double dx = sticky.m_20185_() - v.m_20185_(), dz = sticky.m_20189_() - v.m_20189_();
                if (Math.sqrt(dx * dx + dz * dz) <= 120.0) target = sticky;
            }
            if (target == null) {
                if (!nearTargets.isEmpty()) {
                    java.util.List<AbstractVehicle> pool = new java.util.ArrayList<>();
                    for (AbstractVehicle o : nearTargets) if (o != playerTank || canHuntPlayer) pool.add(o);
                    if (pool.isEmpty() && canHuntPlayer) pool.addAll(nearTargets);
                    target = pool.isEmpty() ? null : pool.get(heliRng.nextInt(pool.size()));
                } else if (nearest != null && (nearest != playerTank || canHuntPlayer)) {
                    target = nearest;
                }
                if (target != null) {
                    heliRandomTarget.put(v, target);
                    heliRandomUntil.put(v, matchTicks + 100L);
                } else {
                    heliRandomTarget.remove(v); heliRandomUntil.remove(v);
                }
            }
            if (target != null) td = v.m_20275_(target.m_20185_(), target.m_20186_(), target.m_20189_());
            else { heliRandomTarget.remove(v); heliRandomUntil.remove(v); }
            // 实时给直升机导弹提供激光指示点（目标 + 提前量），并持续更新到命中
            if (target != null && td < 430.0 * 430.0) updateHeliDesignation(v, target);
            else updateHeliDesignation(v, null);
            if (target == playerTank && playerHuntLogged.add(v.m_19879_()))
                System.out.println("[steel] AI heli hunting player at d=" + (int) Math.sqrt(td));
            double x = v.m_20185_(), y = v.m_20186_(), z = v.m_20189_();
            double gy = ground(level, (int) x, (int) z).m_7098_();
            double nx = x, nz = z, ny = y;
            double desiredY = gy + 32.0;
            float wantYaw = v.m_146908_();
            if (target != null) {
                double tx = target.m_20185_(), tz = target.m_20189_();
                double dx = tx - x, dz = tz - z;
                double hd = Math.sqrt(dx * dx + dz * dz);
                wantYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                double tgy = ground(level, (int) tx, (int) tz).m_7098_();
                desiredY = Math.max(gy + 26.0, tgy + 24.0);
                if (target.m_20186_() > tgy + 20.0) desiredY = Math.max(desiredY, target.m_20186_() + 12.0);
                // 两架直升机各偏一侧包抄/悬停，避免重叠；压到 60 米左右打近战，保证目标在 80 米随机攻击圈内
                int hIdx = Math.max(0, aiHelis.indexOf(v));
                double side = (hIdx % 2 == 0 ? 40.0 : -40.0);
                double mdx = dx, mdz = dz;
                if (hd > 72.0) {
                    double px = -dz / hd, pz = dx / hd;
                    mdx = dx + px * side; mdz = dz + pz * side;
                }
                double md = Math.sqrt(mdx * mdx + mdz * mdz);
                if (hd > 72.0 && md > 1.0) {
                    double sp = md > 160.0 ? 1.15 : 0.85;
                    nx = x + mdx / md * sp;
                    nz = z + mdz / md * sp;
                } else if (hd > 1.0) {
                    // 进入攻击距离后绕目标盘旋，别停在一个点当靶子
                    double px = -dz / hd, pz = dx / hd;
                    double dirn = (hIdx % 2 == 0 ? 1.0 : -1.0);
                    nx = x + px * dirn * 0.55;
                    nz = z + pz * dirn * 0.55;
                }
            }
            // 先原地垂直起飞：高度按 aiHeliAlt 逐 tick 爬升/下降到目标高度，再水平飞行
            desiredY = Math.min(desiredY, gy + 110.0);
            double alt = aiHeliAlt.getOrDefault(v, y);
            if (alt < desiredY) alt = Math.min(desiredY, alt + 0.45);
            else if (alt > desiredY) alt = Math.max(desiredY, alt - 0.35);
            alt = Math.max(alt, gy + 1.6);
            aiHeliAlt.put(v, alt);
            if (alt < gy + 14.0) { nx = x; nz = z; } // 还没离地够高，先别往前冲
            nx = Math.max(ARENA_MIN_X + 25.0, Math.min(ARENA_MAX_X - 25.0, nx));
            nz = Math.max(ARENA_MIN_Z + 25.0, Math.min(ARENA_MAX_Z - 25.0, nz));
            ny = alt;
            try {
                v.m_6034_(nx, ny, nz);
                v.m_20334_(0, 0, 0);
                v.f_19789_ = 0f;
            } catch (Throwable ignored) {}
            try {
                float cy = v.m_146908_();
                float step = net.minecraft.util.Mth.m_14036_(net.minecraft.util.Mth.m_14177_(wantYaw - cy), -4.0f, 4.0f);
                v.m_146922_(cy + step);
                v.m_146926_(0f);
            } catch (Throwable ignored) {}
            try { v.physicsEngine.lockZRot = true; } catch (Throwable ignored) {}
            if (target != null && td < 430.0 * 430.0) heliFire(v, target);
        } catch (Throwable ignored) {}
    }

    /** 直升机 AI 专用开火：直接按提前点给机炮方向并扣扳机，不走坦克那套“必须收敛到 0.8° 才开火”的严格判定。 */
    /** 取武器（含多联装组）里的最大口径：RVP 多联装组的 getData().getCaliber() 常是占位值 5.8，真实口径在子武器里。 */
    private static float weaponCaliber(AbstractVehicleWeapon<?> wi) {
        float cal = -1f;
        try { if (wi.getData() != null && wi.getData().getCaliber() != null) cal = wi.getData().getCaliber(); } catch (Throwable ignored) {}
        try {
            if (wi instanceof org.ywzj.vehicle.vehicle.weapon.VehicleMultiWeapons mw) {
                for (var sub : mw.getSubWeapons()) {
                    if (sub == null || sub.getData() == null || sub.getData().getCaliber() == null) continue;
                    cal = Math.max(cal, sub.getData().getCaliber());
                }
            }
        } catch (Throwable ignored) {}
        try {
            if (wi.getData() instanceof org.ywzj.rvp.weapon.data.RVP_WeaponData rd) {
                var kind = rd.getWeaponKind();
                if (kind == org.ywzj.rvp.weapon.data.RVP_EnumWeaponKind.MACHINEGUN) cal = Math.max(cal, 30f);
                else if (kind != null) cal = 0f; // 火箭/导弹/炸弹等：不要被当成机炮
            }
        } catch (Throwable ignored) {}
        return cal;
    }

    private static int heliFireDbg;
    private static final java.util.Map<Integer, Long> heliRocketNext = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<Integer, Long> heliCannonNext = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<Integer, Long> heliCannonBurstUntil = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<Integer, Long> heliCannonRestUntil = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<Integer> committedRocket = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static final java.util.Map<Integer, Integer> heliHeavyCycle = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<String> committedHeavy = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static int heavyRank(AbstractVehicleWeapon<?> wi) {
        try {
            String id = wi.getData() == null || wi.getData().getWeaponId() == null ? "" : wi.getData().getWeaponId().toString().toLowerCase();
            if (id.contains("agm") || id.contains("tow")) return 0; // 反坦克导弹优先
            if (id.contains("apkws")) return 1; // 激光制导火箭
            if (id.contains("mpsm")) return 2;  // 集束火箭
            return 1;
        } catch (Throwable ignored) { return 1; }
    }

    /** 跨全部武器单元收集 AI 直升机可对地重武器：对玩家只允许火箭弹；对 AI 目标允许火箭弹 + 非 FIM 导弹（全力输出）。 */
    private static java.util.List<Object[]> heliHeavyCandidates(AbstractVehicle v, boolean allowMissiles) {
        java.util.List<Object[]> cands = new java.util.ArrayList<>();
        java.util.Set<AbstractVehicleWeapon<?>> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (var part : v.getPartUnits()) {
            if (!(part instanceof org.ywzj.vehicle.vehicle.part.WeaponUnit wu)) continue;
            for (var list : java.util.List.of(wu.weapons, wu.secondaryWeapons, wu.fullSalvoWeapons, wu.independentWeapons)) {
                if (list == null) continue;
                for (var wi : list) {
                    if (wi == null || wi.getData() == null || !seen.add(wi)) continue;
                    try {
                        if (!(wi.getData() instanceof org.ywzj.rvp.weapon.data.RVP_WeaponData rd)) continue;
                        var k = rd.getWeaponKind();
                        // 对玩家只允许火箭弹 + 机炮（保持低威胁）；对 AI 目标允许火箭弹 + 非 FIM 导弹，全力输出
                        boolean fim = rd.getWeaponId() != null && rd.getWeaponId().toString().contains("fim92");
                        boolean allowed = k == org.ywzj.rvp.weapon.data.RVP_EnumWeaponKind.ROCKET
                                || (allowMissiles && k == org.ywzj.rvp.weapon.data.RVP_EnumWeaponKind.MISSILE && !fim);
                        if (!allowed) continue;
                        if (!wi.hasAmmo() || wi.isReloading() || wi.isCoolingDown()) continue;
                        cands.add(new Object[]{wu, wi});
                    } catch (Throwable ignored) {}
                }
            }
        }
        cands.sort((a, b) -> Integer.compare(heavyRank((AbstractVehicleWeapon<?>) a[1]), heavyRank((AbstractVehicleWeapon<?>) b[1])));
        return cands;
    }

    /** 取 AI 直升机的机炮（20–48mm 机炮/机枪，排除火箭/导弹）；只返回当前可开火的。 */
    private static Object[] pickHeliCannon(AbstractVehicle v) {
        try {
            for (var part : v.getPartUnits()) {
                if (!(part instanceof org.ywzj.vehicle.vehicle.part.WeaponUnit wu)) continue;
                for (var list : java.util.List.of(wu.weapons, wu.secondaryWeapons, wu.fullSalvoWeapons, wu.independentWeapons)) {
                    if (list == null) continue;
                    for (var wi : list) {
                        if (wi == null || wi.getData() == null) continue;
                        float c = weaponCaliber(wi);
                        if (c < 20f || c > 48f) continue;
                        try {
                            if (!wi.hasAmmo() || wi.isReloading() || wi.isCoolingDown()) continue;
                            return new Object[]{wu, wi};
                        } catch (Throwable ignored) {}
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static AbstractVehicleWeapon<?> pickHeliHeavy(AbstractVehicle v, int vehicleId, boolean allowMissiles) {
        java.util.List<Object[]> cands = heliHeavyCandidates(v, allowMissiles);
        if (cands.isEmpty()) return null;
        int start = Math.abs(heliHeavyCycle.getOrDefault(vehicleId, 0)) % cands.size();
        heliHeavyCycle.put(vehicleId, start + 1);
        return (AbstractVehicleWeapon<?>) cands.get(start)[1];
    }

    private static org.ywzj.vehicle.vehicle.part.WeaponUnit findWeaponUnit(AbstractVehicle v, AbstractVehicleWeapon<?> wi) {
        for (var part : v.getPartUnits()) {
            if (!(part instanceof org.ywzj.vehicle.vehicle.part.WeaponUnit wu)) continue;
            for (var list : java.util.List.of(wu.weapons, wu.secondaryWeapons, wu.fullSalvoWeapons, wu.independentWeapons)) {
                if (list != null && list.contains(wi)) return wu;
            }
        }
        return null;
    }

    /** 给玩家实时激光指示点：视线前方 1500 格；SALH/LBR/SACLOS 导弹会沿准星方向追踪（无需手动开激光）。 */
    private static void updatePlayerDesignation(net.minecraft.server.level.ServerPlayer p) {
        try {
            if (p.m_20202_() instanceof AbstractVehicle av) {
                net.minecraft.world.phys.Vec3 look = p.m_20154_();
                if (look == null) return;
                net.minecraft.world.phys.Vec3 origin = p.m_20182_().m_82549_(new net.minecraft.world.phys.Vec3(0.0, 1.6, 0.0));
                net.minecraft.world.phys.Vec3 dir = look.m_82541_();
                // 优先锁定准星前方最近的敌方载具，让导弹精确追到目标身上；没有瞄到载具就指到视线前方 1200 格
                AbstractVehicle aimed = null; double aimedDist = Double.MAX_VALUE;
                for (AbstractVehicle o : aiTanks) {
                    if (o == null || o.isDestroyed() || o.m_213877_() || !Boolean.FALSE.equals(aiTeam.get(o))) continue;
                    net.minecraft.world.phys.Vec3 tp = new net.minecraft.world.phys.Vec3(o.m_20185_(), o.m_20186_() + 1.0, o.m_20189_());
                    net.minecraft.world.phys.Vec3 dv = tp.m_82549_(origin.m_82490_(-1.0));
                    double d = dv.m_82556_();
                    if (d < 8.0 || d > 1600.0) continue;
                    if (dv.m_82541_().m_82526_(dir) > 0.992) { // 约 7.2° 锥角内
                        if (d < aimedDist) { aimedDist = d; aimed = o; }
                    }
                }
                net.minecraft.world.phys.Vec3 pt;
                if (aimed != null) pt = new net.minecraft.world.phys.Vec3(aimed.m_20185_(), aimed.m_20186_() + 1.0, aimed.m_20189_());
                else pt = origin.m_82549_(dir.m_82490_(1200.0));
                org.ywzj.rvp.guidance.saclos.RVP_SaclosOperatorSession.setDesignation(p.m_20148_(), true, pt);
                try { org.ywzj.rvp.guidance.saclos.RVP_SaclosOperatorSession.setDesignation(av.m_20148_(), true, pt); } catch (Throwable ignored) {}
            } else {
                org.ywzj.rvp.guidance.saclos.RVP_SaclosOperatorSession.setDesignation(p.m_20148_(), false, net.minecraft.world.phys.Vec3.f_82478_);
            }
        } catch (Throwable ignored) {}
    }

    /** 给 AI 直升机实时激光指示点：目标当前位置 + 提前量；导弹飞行中持续更新，不再直飞。 */
    private static void updateHeliDesignation(AbstractVehicle v, AbstractVehicle target) {
        try {
            net.minecraft.world.entity.LivingEntity shooter = null;
            if (!v.m_20197_().isEmpty() && v.m_20197_().get(0) instanceof net.minecraft.world.entity.LivingEntity le) shooter = le;
            if (shooter == null) shooter = v.controlUnit.getOperator();
            if (shooter == null) return;
            if (target == null || target.isDestroyed() || target.m_213877_()) {
                org.ywzj.rvp.guidance.saclos.RVP_SaclosOperatorSession.setDesignation(shooter.m_20148_(), false, net.minecraft.world.phys.Vec3.f_82478_);
                return;
            }
            double tvx = 0, tvz = 0;
            double[] tr = aiAimTrack.get(v);
            if (tr != null && (long) tr[0] == target.m_19879_()) { tvx = tr[4]; tvz = tr[5]; }
            double dx = target.m_20185_() - v.m_20185_(), dz = target.m_20189_() - v.m_20189_();
            double dist = Math.sqrt(dx * dx + dz * dz);
            double flight = Math.min(1.2, dist / 380.0);
            net.minecraft.world.phys.Vec3 pt = new net.minecraft.world.phys.Vec3(
                    target.m_20185_() + Math.max(-30, Math.min(30, tvx * flight)),
                    target.m_20186_() + 1.0,
                    target.m_20189_() + Math.max(-30, Math.min(30, tvz * flight)));
            org.ywzj.rvp.guidance.saclos.RVP_SaclosOperatorSession.setDesignation(shooter.m_20148_(), true, pt);
            try { org.ywzj.rvp.guidance.saclos.RVP_SaclosOperatorSession.setDesignation(v.m_20148_(), true, pt); } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
    }

    private static void heliFire(AbstractVehicle v, AbstractVehicle target) {
        try {
            net.minecraft.world.entity.LivingEntity shooter = null;
            if (!v.m_20197_().isEmpty() && v.m_20197_().get(0) instanceof net.minecraft.world.entity.LivingEntity le) shooter = le;
            if (shooter == null) shooter = v.controlUnit.getOperator();
            if (heliFireDbg < 12) { heliFireDbg++; System.out.println("[steel] heliFire dbg v=" + v.getVehicleId() + " shooter=" + (shooter == null ? "null" : shooter.m_6095_()) + " dist=" + (int) Math.sqrt(target.m_20275_(v.m_20185_(), v.m_20186_(), v.m_20189_()))); }
            if (shooter == null) return;
            long now = matchTicks;
            boolean vsPlayer = target == playerTank;
            double[] tr = aiAimTrack.get(v);
            double tvx = 0, tvz = 0;
            if (tr != null && (long) tr[0] == target.m_19879_()) {
                if (now > (long) tr[3]) {
                    double dt = (now - tr[3]) / 20.0;
                    if (dt > 0.02 && dt < 0.9) {
                        double nvx = (target.m_20185_() - tr[1]) / dt, nvz = (target.m_20189_() - tr[2]) / dt;
                        tvx = tr[4] * 0.5 + nvx * 0.5; tvz = tr[5] * 0.5 + nvz * 0.5;
                    } else { tvx = tr[4]; tvz = tr[5]; }
                } else { tvx = tr[4]; tvz = tr[5]; }
            }
            if (Math.abs(tvx) > 80 || Math.abs(tvz) > 80) { tvx = 0; tvz = 0; }
            double[] trk = aiAimTrack.get(v);
            if (trk == null) trk = new double[6];
            trk[0] = target.m_19879_(); trk[1] = target.m_20185_(); trk[2] = target.m_20189_(); trk[3] = now; trk[4] = tvx; trk[5] = tvz;
            aiAimTrack.put(v, trk);
            double dx = target.m_20185_() - v.m_20185_();
            double dy = (target.m_20186_() + 1.0) - (v.m_20186_() + 1.4);
            double dz = target.m_20189_() - v.m_20189_();
            double horiz = Math.sqrt(dx * dx + dz * dz);
            if (horiz < 2.0 || horiz > 460.0) return;
            double flight = Math.min(1.4, horiz / 950.0);
            double ax = target.m_20185_() + Math.max(-25, Math.min(25, tvx * flight * 0.9));
            double az = target.m_20189_() + Math.max(-25, Math.min(25, tvz * flight * 0.9));
            double ldx = ax - v.m_20185_(), ldz = az - v.m_20189_();
            float wantYaw = (float) Math.toDegrees(Math.atan2(-ldx, ldz));
            float wantPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(0.01, Math.sqrt(ldx * ldx + ldz * ldz))));
            var to = new net.minecraft.world.phys.Vec3(ax, target.m_20186_() + 1.0, az);
            // 机炮：对 AI 目标全力输出（不停火）；对玩家低射速（1.8 秒扫射 + 停 6.2 秒）
            try {
                long cs = heliCannonCycleStart.computeIfAbsent(v.m_19879_(), k -> now);
                boolean cannonWindow;
                if (vsPlayer) {
                    long phase = Math.floorMod(now - cs, 160L);
                    cannonWindow = phase < 36L;
                } else {
                    cannonWindow = true;
                }
                if (cannonWindow && horiz >= 15.0 && horiz <= 400.0) {
                    Object[] cp = pickHeliCannon(v);
                    if (cp != null) {
                        var cwu = (org.ywzj.vehicle.vehicle.part.WeaponUnit) cp[0];
                        @SuppressWarnings("unchecked") AbstractVehicleWeapon<?> cwi = (AbstractVehicleWeapon<?>) cp[1];
                        double cflight = Math.min(1.0, horiz / 300.0);
                        double cax = target.m_20185_() + Math.max(-20, Math.min(20, tvx * cflight * 0.9));
                        double caz = target.m_20189_() + Math.max(-20, Math.min(20, tvz * cflight * 0.9));
                        double cdy = (target.m_20186_() + 1.0) - (v.m_20186_() + 1.4);
                        double cldx = cax - v.m_20185_(), cldz = caz - v.m_20189_();
                        float cyaw = (float) Math.toDegrees(Math.atan2(-cldx, cldz));
                        float cpitch = (float) -Math.toDegrees(Math.atan2(cdy, Math.max(0.01, Math.sqrt(cldx * cldx + cldz * cldz))));
                        // AI 机炮瞄准漂移：不再指哪打哪，降低扫射命中率
                        cyaw += (float) (Math.sin(now * 0.31 + v.m_19879_() * 0.7) * 2.2 + Math.sin(now * 0.11 + 1.3) * 1.2);
                        cpitch += (float) (Math.sin(now * 0.23 + v.m_19879_() * 1.1) * 1.4);
                        aimWeapon(cwu, v, cyaw, cpitch);
                        net.minecraft.world.phys.Vec3 cfrom = new net.minecraft.world.phys.Vec3(v.m_20185_(), v.m_20186_() + 1.4, v.m_20189_());
                        try { var bc = cwu.aimContext(); if (bc != null && bc.from != null) cfrom = bc.from; } catch (Throwable ignored) {}
                        var cctx = new org.ywzj.vehicle.vehicle.pojo.AimContext();
                        cctx.from = cfrom;
                        cctx.position = new net.minecraft.world.phys.Vec3(cax, target.m_20186_() + 1.0, caz);
                        cctx.direction = new net.minecraft.world.phys.Vec2(cpitch, cyaw);
                        cwi.shoot(java.util.List.of(cctx), shooter);
                    } else if (now % 20 == 0) {
                        armHeliCannon(v);
                    }
                }
            } catch (Throwable ignored) {}
            // 对地面目标：除机炮外，重武器也火力全开，能打就打（实际射速由装填/间隔限制）
            boolean groundTarget = target.m_20186_() < v.m_20186_() - 8.0;
            if (groundTarget) {
                long next = heliRocketNext.getOrDefault(v.m_19879_(), 0L);
                if (now >= next) {
                    AbstractVehicleWeapon<?> heavy = pickHeliHeavy(v, v.m_19879_(), !vsPlayer);
                    var wu = heavy == null ? null : findWeaponUnit(v, heavy);
                    if (heavy != null && wu != null) {
                        String wid = heavy.getData() == null || heavy.getData().getWeaponId() == null ? "?" : heavy.getData().getWeaponId().toString();
                        try {
                            aimWeapon(wu, v, wantYaw, wantPitch);
                            net.minecraft.world.phys.Vec3 from = new net.minecraft.world.phys.Vec3(v.m_20185_(), v.m_20186_() + 1.4, v.m_20189_());
                            try { var bc = wu.aimContext(); if (bc != null && bc.from != null) from = bc.from; } catch (Throwable ignored) {}
                            var hctx = new org.ywzj.vehicle.vehicle.pojo.AimContext();
                            hctx.from = from; hctx.position = to;
                            hctx.direction = new net.minecraft.world.phys.Vec2(wantPitch, wantYaw);
                            if (committedRocket.add(v.m_19879_())) System.out.println("[steel] AI heli heavy attempt " + wid + " at ground target " + target.getVehicleId());
                            heavy.shoot(java.util.List.of(hctx), shooter);
                            heliRocketNext.put(v.m_19879_(), now + (vsPlayer ? 400L : 100L)); // 对玩家约 20 秒一发；对 AI 约 5 秒一发
                            if (committedHeavy.add(v.m_19879_() + ":" + wid)) System.out.println("[steel] AI heli heavy " + wid + " at ground target " + target.getVehicleId());
                        } catch (Throwable t) {
                            if (committedHeavy.add(v.m_19879_() + ":ERR:" + wid)) System.out.println("[steel] AI heli heavy FAIL " + wid + ": " + t);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void tickAiTanks(ServerLevel level) {
        boolean moveMarkers = (matchTicks % 20 == 0);
        for (AbstractVehicle v : aiTanks) {
            if (v.controlUnit.getOperator() == null && !v.m_20197_().isEmpty()
                    && v.m_20197_().get(0) instanceof net.minecraft.world.entity.LivingEntity le) {
                v.controlUnit.setOperator(le);
            }
            String tag = aiMarker.get(v);
            if (tag == null) continue;
            if (v.isDestroyed() || v.m_213877_()) {
                level.m_7654_().m_129892_().m_230957_(level.m_7654_().m_129893_().m_81324_(), "kill @e[tag=" + tag + "]");
                aiMarker.remove(v);
            } else if (moveMarkers) {
                level.m_7654_().m_129892_().m_230957_(level.m_7654_().m_129893_().m_81324_(), "tp @e[tag=" + tag + "] " + v.m_20185_() + " " + (v.m_20186_() + 4.0) + " " + v.m_20189_());
            }
        }
        for (AbstractVehicle v : aiTanks) {
            if (v != null && (v.isDestroyed() || v.m_213877_())) {
                awardAiDeath(v);
                if (v.isDestroyed()) trackWreck(v); // 残骸保留，等 YWZJ 60 秒后自己清理
            }
        }
        int redAlive = 0, blueAlive = 0;
        for (AbstractVehicle v : aiTanks) {
            if (v == null || v.isDestroyed() || v.m_213877_() || aiHelis.contains(v)) continue;
            if (Boolean.FALSE.equals(aiTeam.get(v))) redAlive++;
            else if (Boolean.TRUE.equals(aiTeam.get(v))) blueAlive++;
        }
        for (AbstractVehicle v : aiTanks) {
            if (v == null || (!v.isDestroyed() && !v.m_213877_())) continue;
            if (aiHelis.contains(v)) { aiHelis.remove(v); continue; } // 直升机不进坦克重生队列，走 5 秒独立重生
            if (Boolean.FALSE.equals(aiTeam.get(v)) && redAlive + redRespawnTimer.size() < redAiTarget) {
                redRespawnPos.add(new net.minecraft.world.phys.Vec3(v.m_20185_(), v.m_20186_(), v.m_20189_()));
                redRespawnTimer.add(50); // 敌方 AI 2.5 秒重生
            } else if (Boolean.TRUE.equals(aiTeam.get(v)) && blueAlive + blueRespawnTimer.size() < blueAiTarget) {
                blueRespawnPos.add(new net.minecraft.world.phys.Vec3(v.m_20185_(), v.m_20186_(), v.m_20189_()));
                blueRespawnTimer.add(70); // 友军 AI 3.5 秒重生
            }
        }
        aiTanks.removeIf(v -> v == null || v.isDestroyed() || v.m_213877_());
        aiHelis.removeIf(v -> v == null || v.isDestroyed() || v.m_213877_() || !aiTanks.contains(v));
        // 红方 2 架 AI 直升机：仅在分房存在同权重直升机时出现；每架死了之后各自 3 秒重生
        if (aiSpawned && enemyAirEnabled) {
            int aliveHelis = 0;
            for (AbstractVehicle hv : aiHelis) {
                if (hv != null && !hv.isDestroyed() && !hv.m_213877_()) aliveHelis++;
            }
            for (int hs = 0; hs < heliRespawnCooldown.length; hs++) {
                if (hs < aliveHelis) {
                    heliRespawnCooldown[hs] = 160; // 存活的那架：死了再从 8 秒开始算
                } else if (heliRespawnCooldown[hs] > 0) {
                    heliRespawnCooldown[hs]--;
                } else {
                    spawnAiHeli(level, hs);
                }
            }
        }
        for (AbstractVehicle v : aiTanks) {
            Boolean blue = aiTeam.get(v); if (blue == null) continue;
            Integer spt = aiSpawnProtect.get(v);
            if (spt != null) {
                if (spt <= 1) {
                    aiSpawnProtect.remove(v);
                    try { com.seavont.wtarmor.ArmorModel.clearSpawnProtect(v); } catch (Throwable ignored) {}
                } else {
                    aiSpawnProtect.put(v, spt - 1);
                }
            }
            if (aiHelis.contains(v)) {
                if (!v.isDestroyed() && !v.m_213877_()) tickAiHeli(level, v);
                continue;
            }
            // 性能 LOD：按“离最近敌人”的距离降频（不再按玩家距离）。这样红方在远处和蓝方 AI 交战时仍然全速思考/开火，
            // 不会出现“玩家不过来它们就不打”的情况；只有离所有敌人都很远（如刚出生推进途中）才降频。
            if (Boolean.FALSE.equals(blue)) {
                double refX = BLUE_TANK_X, refZ = BLUE_TANK_Z, refD2 = Double.MAX_VALUE;
                for (AbstractVehicle o : aiTanks) {
                    if (o == v || !Boolean.TRUE.equals(aiTeam.get(o)) || o.isDestroyed() || o.m_213877_()) continue;
                    double d2 = v.m_20275_(o.m_20185_(), o.m_20186_(), o.m_20189_());
                    if (d2 < refD2) { refD2 = d2; refX = o.m_20185_(); refZ = o.m_20189_(); }
                }
                if (playerTank != null && !playerTank.isDestroyed() && !playerTank.m_213877_() && !playerAir) {
                    double d2 = v.m_20275_(playerTank.m_20185_(), playerTank.m_20186_(), playerTank.m_20189_());
                    if (d2 < refD2) { refD2 = d2; refX = playerTank.m_20185_(); refZ = playerTank.m_20189_(); }
                }
                double rdx = v.m_20185_() - refX, rdz = v.m_20189_() - refZ;
                double rd2 = refD2 < 1e30 ? refD2 : (rdx * rdx + rdz * rdz);
                int period = rd2 < 180.0 * 180.0 ? 1 : (rd2 < 380.0 * 380.0 ? 2 : 3);
                if (period > 1 && (matchTicks % period) != (v.m_19879_() & 1)) continue;
            }
            // 出生点脱困兜底：红方 AI 出生 5 秒后还在出生点附近挪不动（可能卡在地图建筑/石头/互相顶住），
            // 直接传送到红方出生点前方的开阔地，避免整局站着不动。
            if (Boolean.FALSE.equals(blue) && matchTicks > 100) {
                var anchor = aiSpawnAnchor.get(v);
                if (anchor != null && aiUnstuckDone.add(v.m_19879_())) {
                    double moved = Math.sqrt(v.m_20275_(anchor.f_82479_, anchor.f_82480_, anchor.f_82481_));
                    if (moved < 8.0) {
                        int k = Math.floorMod(v.m_19879_(), 5) - 2;
                        double ux = RED_TANK_X + k * 30.0, uz = RED_TANK_Z - 140.0;
                        var usp = ground(level, ux, uz);
                        try {
                            v.m_6021_(ux, usp.m_7098_() + 3.0, uz);
                            try { v.m_146922_(180f); v.m_146926_(0f); } catch (Throwable ignored) {}
                            try { v.m_20334_(0.0, 0.0, 0.0); } catch (Throwable ignored) {}
                            aiInput.remove(v); aiMoveMode.put(v, 0); aiMoveHold.put(v, 0); aiStuck.put(v, 0);
                            System.out.println("[steel] red AI spawn-stuck teleported -> " + (int)ux + "," + (int)uz + " veh=" + v.getVehicleId());
                        } catch (Throwable ignored) {}
                    }
                }
            }
            AbstractVehicle best = null; double bd = Double.MAX_VALUE;
            boolean huntingPlayer = false;
            if (blue) {
                for (AbstractVehicle o : aiTanks) {
                    if (o == v || Boolean.TRUE.equals(aiTeam.get(o))) continue;
                    double d = v.m_20275_(o.m_20185_(), o.m_20186_(), o.m_20189_());
                    if (aiHelis.contains(o)) continue;
                    if (d < bd) { bd = d; best = o; }
                }
            } else {
                // 红方目标规则：优先集火蓝方 AI；仅当 75m 内没有蓝方 AI 且玩家进入 50m 时才追玩家，
                // 追玩家期间一旦 70m 内出现蓝方 AI，立刻回防打 AI（若蓝方 AI 全灭则继续追玩家）。
                boolean pValid = playerTank != null && playerTank != v && !playerTank.isDestroyed() && !playerTank.m_213877_();
                double pDist = pValid ? v.m_20275_(playerTank.m_20185_(), playerTank.m_20186_(), playerTank.m_20189_()) : Double.MAX_VALUE;
                AbstractVehicle weakest = null; double weakestHp = Double.MAX_VALUE; double weakestD = Double.MAX_VALUE;
                double nearestAiD = Double.MAX_VALUE;
                for (AbstractVehicle o : aiTanks) {
                    if (o == v || Boolean.FALSE.equals(aiTeam.get(o)) || aiHelis.contains(o) || o.isDestroyed() || o.m_213877_()) continue;
                    double d = v.m_20275_(o.m_20185_(), o.m_20186_(), o.m_20189_());
                    if (d < nearestAiD) nearestAiD = d;
                    double hp = 0; try { for (var part : o.getPartUnits()) hp += part.getHealth(); } catch (Throwable ignored) {}
                    if (hp < weakestHp - 5.0 || (Math.abs(hp - weakestHp) <= 5.0 && d < weakestD)) { weakest = o; weakestHp = hp; weakestD = d; }
                }
                boolean hasAi = weakest != null;
                boolean aiNear75 = hasAi && nearestAiD <= 75.0 * 75.0;
                boolean aiNear70 = hasAi && nearestAiD <= 70.0 * 70.0;
                boolean chasing = aiChasingPlayer.contains(v.m_19879_());
                if (pValid && !playerAir) {
                    // 玩家贴到 40m 内：无论蓝方 AI 在哪都先还击玩家（自卫），不再因为旁边有 AI 就无视贴脸玩家
                    if (pDist <= 40.0 * 40.0) {
                        best = playerTank; bd = pDist; huntingPlayer = true;
                    } else if (chasing) {
                        if (!hasAi || !aiNear70) { best = playerTank; bd = pDist; huntingPlayer = true; }
                        else aiChasingPlayer.remove(v.m_19879_());
                    }
                    if (!huntingPlayer) {
                        if (!hasAi) { best = playerTank; bd = pDist; huntingPlayer = true; }
                        else if (!aiNear75 && pDist <= 50.0 * 50.0) { best = playerTank; bd = pDist; huntingPlayer = true; }
                        else { best = weakest; bd = weakestD; }
                    }
                } else {
                    aiChasingPlayer.remove(v.m_19879_());
                    if (hasAi) { best = weakest; bd = weakestD; }
                    else if (pValid && !playerAir) { best = playerTank; bd = pDist; huntingPlayer = true; }
                }
                if (huntingPlayer) aiChasingPlayer.add(v.m_19879_());
                else aiChasingPlayer.remove(v.m_19879_());
            }
            // 目标粘性：蓝方 AI 保持旧目标避免来回切；红方由角色/残血逻辑统一分配，随时集火最虚弱目标
            AbstractVehicle prevT = aiTarget.get(v);
            if (blue && best != playerTank && prevT != null && prevT != best && prevT != playerTank && !prevT.isDestroyed() && !prevT.m_213877_()) {
                boolean valid = aiTanks.contains(prevT);
                if (valid) {
                    double pd = v.m_20275_(prevT.m_20185_(), prevT.m_20186_(), prevT.m_20189_());
                    if (pd < bd * 1.3) { best = prevT; bd = pd; huntingPlayer = false; }
                }
            }
            if (best != null) aiTarget.put(v, best);
            if (huntingPlayer && playerHuntLogged.add(v.m_19879_())) {
                System.out.println("[steel] AI " + v.getVehicleId() + " hunting player at d=" + (int) Math.sqrt(bd));
            }
            // 掉血 -> 倒车脱离 60 tick
            double hpNow = 0;
            for (var part : v.getPartUnits()) { try { hpNow += part.getHealth(); } catch (Throwable ignored) {} }
            double hpOld = aiLastHp.getOrDefault(v, hpNow);
            aiLastHp.put(v, hpNow);
            if (hpNow < hpOld - 1.0 && !aiRetreatTicks.containsKey(v)) {
                aiRetreatTicks.put(v, blue ? 60 : 80);
                aiRetreatStart.put(v, new net.minecraft.world.phys.Vec3(v.m_20185_(), v.m_20186_(), v.m_20189_()));
            }
            boolean retreating = false;
            Integer rt = aiRetreatTicks.get(v);
            if (rt != null) {
                var start = aiRetreatStart.get(v);
                double moved = start == null ? 0 : Math.sqrt(v.m_20275_(start.f_82479_, start.f_82480_, start.f_82481_));
                if (rt <= 0 || moved >= 6.0) {
                    aiRetreatTicks.remove(v); aiRetreatStart.remove(v);
                } else {
                    retreating = true;
                    aiRetreatTicks.put(v, rt - 1);
                }
            }
            // 开炮后倒车 3 米（或最多 22 tick），边倒边保持炮口指向
            boolean scooting = false;
            Integer st = aiScootTicks.get(v);
            if (st != null) {
                var sstart = aiScootStart.get(v);
                double smoved = sstart == null ? 0 : Math.sqrt(v.m_20275_(sstart.f_82479_, sstart.f_82480_, sstart.f_82481_));
                if (st <= 0 || smoved >= 3.0) {
                    aiScootTicks.remove(v); aiScootStart.remove(v);
                } else {
                    scooting = true;
                    aiScootTicks.put(v, st - 1);
                }
            }
            // 红方装填期间不静止：从开炮点后撤最多 8 米（蛇形规避），退到 8 米后立刻再前压靠近目标，
            // 接近开炮点后再次后撤——装填期间持续往返机动，装填完成后正常前压。
            boolean reloadEvade = false;
            boolean reloading = false;
            if (!blue && best != null) {
                int gun = mainGunState(v);
                if (gun == 1 && bd < 480.0 * 480.0) {
                    reloading = true;
                    var anchor = aiReloadAnchor.get(v);
                    double away = anchor == null ? 0 : Math.sqrt(v.m_20275_(anchor.f_82479_, anchor.f_82480_, anchor.f_82481_));
                    if (away < 10.0) reloadEvade = true;
                } else if (gun == 2) {
                    aiReloadAnchor.remove(v); // 装填完成：回到正常前压逻辑
                }
            }
            // 目标点：远距离按编队展开包抄，近了自己收拢直接压上去；靠边时回到中场
            int slot = aiTanks.indexOf(v);
            double tx = blue ? RED_TANK_X : BLUE_TANK_X, tz = blue ? RED_TANK_Z : BLUE_TANK_Z;
            if (best != null) {
                double offX, offZ;
                if (blue) {
                    offX = ((slot % 4) - 1.5) * 44.0; offZ = ((slot / 4) % 2) * 28.0;
                    double converge = Math.max(0.0, Math.min(1.0, (Math.sqrt(bd) - 70.0) / 170.0));
                    tx = best.m_20185_() + offX * converge;
                    tz = best.m_20189_() + offZ * converge;
                } else {
                    // 红方：相对“进攻轴线”分左翼 / 右翼 / 中路三路压上，避免所有车沿同一方向排成一条线
                    double bdx = best.m_20185_() - v.m_20185_(), bdz = best.m_20189_() - v.m_20189_();
                    double bl = Math.max(1.0, Math.sqrt(bdx * bdx + bdz * bdz));
                    double ux = bdx / bl, uz = bdz / bl;       // 指向目标
                    double px = -uz, pz = ux;                  // 目标方向左侧
                    int r = Math.max(0, slot) % 3;
                    double lat = r == 0 ? -150.0 : (r == 1 ? 150.0 : 0.0);
                    double depth = r == 2 ? -40.0 : 35.0;      // 两翼绕到目标侧后，中路正面牵制
                    double converge = Math.max(0.78, Math.min(1.0, (Math.sqrt(bd) - 70.0) / 150.0));
                    tx = best.m_20185_() + (px * lat + ux * depth) * converge;
                    tz = best.m_20189_() + (pz * lat + uz * depth) * converge;
                }
            }
            double bdReal0 = Math.sqrt(bd);
            double cx = (ARENA_MIN_X + ARENA_MAX_X) / 2, cz = (ARENA_MIN_Z + ARENA_MAX_Z) / 2;
            boolean nearEdge = v.m_20185_() < ARENA_MIN_X + 25 || v.m_20185_() > ARENA_MAX_X - 25
                            || v.m_20189_() < ARENA_MIN_Z + 25 || v.m_20189_() > ARENA_MAX_Z - 25;
            if (nearEdge) { tx = cx; tz = cz; }
            // 红方出生点脱困：还停在红方机场/出生点区域时，不给包抄偏移、不让行、不避友军，直接压向蓝方阵地
            boolean spawnPush = !blue && v.m_20185_() > RED_TANK_X - 140 && v.m_20185_() < RED_TANK_X + 140
                    && v.m_20189_() > RED_TANK_Z - 170 && v.m_20189_() < RED_TANK_Z + 30;
            if (spawnPush) { tx = BLUE_TANK_X; tz = BLUE_TANK_Z; }
            // 玩家贴脸(10格)或友军极近(7格)才倒车；友军 13 格内则侧向让开，不再整队互相顶死
            AbstractVehicle avoid = null;
            AbstractVehicle friendNear = null;
            if (playerTank != null && playerTank != v && v.m_20275_(playerTank.m_20185_(), playerTank.m_20186_(), playerTank.m_20189_()) < 100.0) avoid = playerTank;
            for (AbstractVehicle o : aiTanks) {
                if (o == v || !Boolean.valueOf(blue).equals(aiTeam.get(o))) continue;
                double fd = v.m_20275_(o.m_20185_(), o.m_20186_(), o.m_20189_());
                if (fd < 169.0) friendNear = o;
                if (fd < 49.0 && avoid == null) { avoid = o; break; }
            }
            if (spawnPush) { friendNear = null; avoid = null; }
            // 期望朝向（朝目标点）
            float curYaw = v.m_146908_();
            double dx0 = tx - v.m_20185_(), dz0 = tz - v.m_20189_();
            float wantYaw = (float) (Math.toDegrees(Math.atan2(-dx0, dz0)));
            // 友军在正前方/侧前方太近：先往反方向偏一点让路
            if (friendNear != null) {
                double fdx = friendNear.m_20185_() - v.m_20185_(), fdz = friendNear.m_20189_() - v.m_20189_();
                float fBear = (float) Math.toDegrees(Math.atan2(-fdx, fdz));
                float fRel = net.minecraft.util.Mth.m_14177_(fBear - curYaw);
                if (Math.abs(fRel) < 75f) wantYaw = curYaw + (fRel > 0 ? -34f : 34f);
            }
            // 车头前 6 格三向探测（正前 ±28°）：正前挡了就选空的一侧绕，全堵才原地转向；偏转方向每 ~16 tick 换一次
            boolean leftSteer = aiSteerLeft.getOrDefault(v, v.m_20183_().hashCode() % 2 == 0);
            double probe = 6.0, py = v.m_20186_();
            double yawC = Math.toRadians(curYaw), yawL = Math.toRadians(curYaw + 28.0), yawR = Math.toRadians(curYaw - 28.0);
            boolean cBlk = solidAt(level, v.m_20185_() - Math.sin(yawC) * probe, py + 1, v.m_20189_() + Math.cos(yawC) * probe)
                        || solidAt(level, v.m_20185_() - Math.sin(yawC) * probe, py + 2, v.m_20189_() + Math.cos(yawC) * probe);
            boolean lBlk = solidAt(level, v.m_20185_() - Math.sin(yawL) * probe, py + 1, v.m_20189_() + Math.cos(yawL) * probe)
                        || solidAt(level, v.m_20185_() - Math.sin(yawL) * probe, py + 2, v.m_20189_() + Math.cos(yawL) * probe);
            boolean rBlk = solidAt(level, v.m_20185_() - Math.sin(yawR) * probe, py + 1, v.m_20189_() + Math.cos(yawR) * probe)
                        || solidAt(level, v.m_20185_() - Math.sin(yawR) * probe, py + 2, v.m_20189_() + Math.cos(yawR) * probe);
            boolean blocked = cBlk;
            if (cBlk) {
                int bt = aiBlockedTicks.getOrDefault(v, 0) + 1;
                if (bt > 16) { leftSteer = !leftSteer; aiSteerLeft.put(v, leftSteer); bt = 0; }
                aiBlockedTicks.put(v, bt);
                if (!lBlk && !rBlk) { wantYaw = curYaw + (leftSteer ? 38f : -38f); blocked = false; }
                else if (!lBlk) { wantYaw = curYaw + 38f; blocked = false; }
                else if (!rBlk) { wantYaw = curYaw - 38f; blocked = false; }
                else { wantYaw = curYaw + (leftSteer ? 58f : -58f); }
            } else {
                aiBlockedTicks.put(v, 0);
            }
            if (scooting || reloadEvade || reloading) {
                // 后撤/装填机动时轻微蛇形（车头左右摆 8°），炮塔继续自动补偿瞄准，避免成为固定靶
                wantYaw += ((matchTicks / 14 + Math.max(0, slot)) % 2 == 0 ? 12.0f : -12.0f);
            }
            // 平滑转向：每 tick 最多转 3°（原地大角度掉头时 4°），不再一帧把车头扭过去
            float yawDiff = net.minecraft.util.Mth.m_14177_(wantYaw - curYaw);
            float maxTurn = blue ? (Math.abs(yawDiff) > 70f ? 4.0f : 3.0f) : (Math.abs(yawDiff) > 70f ? 5.0f : 4.0f);
            float step = net.minecraft.util.Mth.m_14036_(yawDiff, -maxTurn, maxTurn);
            float newYaw = curYaw + step;
            v.m_146922_(newYaw); v.m_146926_(0f);
            // 卡住/躲避检测：只在“本来就在加油门/倒车”时累计，原地转向/等待不算卡住
            int prevMode = aiMoveMode.getOrDefault(v, 0);
            int stuck = prevMode == 0 ? 0 : aiStuck.getOrDefault(v, 0) + 1;
            double[] last = aiLastPos.get(v);
            if (last == null || Math.abs(v.m_20185_() - last[0]) + Math.abs(v.m_20189_() - last[1]) > 0.12) stuck = 0;
            double[] lp2 = aiLastPos.get(v);
            if (lp2 == null) { lp2 = new double[2]; aiLastPos.put(v, lp2); }
            lp2[0] = v.m_20185_(); lp2[1] = v.m_20189_();
            aiStuck.put(v, stuck);
            int evade = Math.max(0, aiEvade.getOrDefault(v, 0) - 1);
            if (bd < 900.0 && aiTimer++ % 90 == 0) evade = 35;
            aiEvade.put(v, evade);
            double bdReal = Math.sqrt(bd);
            boolean aligned = Math.abs(yawDiff) < 55f;
            // 红方更懂保持炮击距离：友军 AI 在 78m 外就停车（不再贴脸抢人头），红方 70m 稳打、28m 倒车
            double stopDist = blue ? 78.0 : 70.0;
            boolean tooClose = best != null && bdReal < (blue ? 28.0 : 28.0);
            boolean reverse = retreating || scooting || reloadEvade || stuck > 35 || evade > 0 || avoid != null || tooClose;
            int wantMode;
            if (reverse) wantMode = -1;               // 倒车（装填期间退到 8 米后不再倒车）
            else if (blocked || !aligned) wantMode = 0; // 先原地转向对正，再走
            else if (bdReal > stopDist) wantMode = 1;  // 装填期间也会重新前压（贴近开炮点后再后撤），全程保持移动
            else wantMode = 0;
            // 前进/倒车切换时先停 0.5 秒，避免瞬间反向
            int curMode = aiMoveMode.getOrDefault(v, 0);
            int hold = aiMoveHold.getOrDefault(v, 0);
            if (wantMode != 0 && curMode != 0 && wantMode != curMode && hold <= 0) {
                aiMoveHold.put(v, 10); hold = 10;
            }
            int mode;
            if (hold > 0) {
                hold--; aiMoveHold.put(v, hold);
                if (hold == 0) aiMoveMode.put(v, wantMode); // 停够 0.5 秒后真正切到新方向（否则会永远卡在 hold）
                mode = 0;
            } else {
                curMode = wantMode;
                aiMoveMode.put(v, curMode);
                mode = curMode;
            }
            // 朝向由上面的平滑 yaw 直接控制；原地转向时给履带一点转向动画
            boolean steerL = yawDiff > 6f, steerR = yawDiff < -6f;
            v.controlUnit.forward = mode == 1;
            v.controlUnit.backward = mode == -1;
            v.controlUnit.left = steerL && mode == 0;
            v.controlUnit.right = steerR && mode == 0;
            if (best != null && bd < 40000.0 && !(playerAir && best == playerTank)) {
                tryFire(v, best);
            }
            putAiInput(v);
        }
    }

    public static boolean isChunkOutsideArena(int cx, int cz) {
        int x0 = Math.floorDiv((int) ARENA_MIN_X, 16), x1 = Math.floorDiv((int) ARENA_MAX_X, 16);
        int z0 = Math.floorDiv((int) ARENA_MIN_Z, 16), z1 = Math.floorDiv((int) ARENA_MAX_Z, 16);
        return cx < x0 || cx > x1 || cz < z0 || cz > z1;
    }

    private static void putAiInput(AbstractVehicle v) {
        var cu = v.controlUnit;
        aiInput.put(v, new float[]{
                cu.forward ? 1 : 0, cu.backward ? 1 : 0, cu.left ? 1 : 0, cu.right ? 1 : 0,
                cu.up ? 1 : 0, cu.down ? 1 : 0, cu.leftYaw ? 1 : 0, cu.rightYaw ? 1 : 0,
                cu.xRotKeep ? 1 : 0, cu.yRotKeep ? 1 : 0, cu.xRot, cu.yRot
        });
    }

    public static void applyAiInput(org.ywzj.vehicle.vehicle.control.ControlUnit cu, AbstractVehicle v) {
        float[] in = aiInput.get(v);
        if (in == null || cu.getOperator() instanceof net.minecraft.world.entity.player.Player) return;
        cu.forward = in[0] != 0; cu.backward = in[1] != 0; cu.left = in[2] != 0; cu.right = in[3] != 0;
        cu.up = in[4] != 0; cu.down = in[5] != 0; cu.leftYaw = in[6] != 0; cu.rightYaw = in[7] != 0;
        cu.xRotKeep = in[8] != 0; cu.yRotKeep = in[9] != 0; cu.xRot = in[10]; cu.yRot = in[11];
    }

    private static final java.util.Set<Integer> triedOnce = new java.util.HashSet<>();
    private static final java.util.Set<Integer> playerHuntLogged = new java.util.HashSet<>();
    private static int profileLogged;
    private static final java.util.Set<Integer> playerFireLogged = new java.util.HashSet<>();
    private static void tryFire(AbstractVehicle v, AbstractVehicle target) {
        try {
            net.minecraft.world.entity.LivingEntity shooter = null;
            if (!v.m_20197_().isEmpty() && v.m_20197_().get(0) instanceof net.minecraft.world.entity.LivingEntity le) shooter = le;
            if (shooter == null) { if (triedOnce.add(v.m_19879_())) System.out.println("[steel] tryfire no shooter " + v.m_20149_()); return; }
            if (triedOnce.add(v.m_19879_())) System.out.println("[steel] tryfire " + v.m_20149_() + " parts=" + v.getPartUnits().size() + " shooter=" + shooter.m_6095_());
            // 目标速度估计（提前量）：按射手记录上一次目标位置与 tick
            long now = matchTicks;
            double[] tr = aiAimTrack.get(v);
            double tvx = 0, tvz = 0;
            if (tr != null && (long) tr[0] == target.m_19879_()) {
                if (now > (long) tr[3]) {
                    double dt = (now - tr[3]) / 20.0;
                    if (dt > 0.02 && dt < 0.6) {
                        double nvx = (target.m_20185_() - tr[1]) / dt, nvz = (target.m_20189_() - tr[2]) / dt;
                        tvx = tr[4] * 0.6 + nvx * 0.4; tvz = tr[5] * 0.6 + nvz * 0.4;
                    } else { tvx = tr[4]; tvz = tr[5]; }
                } else { tvx = tr[4]; tvz = tr[5]; }
            }
            if (Math.abs(tvx) > 80 || Math.abs(tvz) > 80) { tvx = 0; tvz = 0; }
            double[] trk = aiAimTrack.get(v);
            if (trk == null) trk = new double[6];
            trk[0] = target.m_19879_(); trk[1] = target.m_20185_(); trk[2] = target.m_20189_(); trk[3] = now; trk[4] = tvx; trk[5] = tvz;
            aiAimTrack.put(v, trk);
            boolean blue = Boolean.TRUE.equals(aiTeam.get(v));
            if (blue) {
                int hold = aiBlueFireHold.getOrDefault(v, 0);
                if (hold > 0) { aiBlueFireHold.put(v, hold - 1); return; }
            }
            for (var part : v.getPartUnits()) {
                if (!(part instanceof org.ywzj.vehicle.vehicle.part.WeaponUnit wu)) continue;
                // 选主炮：口径最大、有弹且不在装填/冷却中的武器；机枪/烟雾不参与（有的车武器表里机枪排在主炮前面）
                int idx = -1; float bestCal = -1f;
                boolean heliShooter = aiHelis.contains(v);
                for (int i = 0; i < wu.indexedWeapons.size(); i++) {
                    var wi = wu.indexedWeapons.get(i);
                    if (wi == null || wi.getData() == null) continue;
                    float c = weaponCaliber(wi);
                    if (c < 20f) continue;
                    if (heliShooter && c > 48f) continue; // 直升机 AI 只用机炮，不拿火箭巢/导弹当主炮
                    if (!wi.hasAmmo() || wi.isReloading() || wi.isCoolingDown()) continue;
                    if (c > bestCal) { bestCal = c; idx = i; }
                }
                if (idx < 0) continue;
                var wi = wu.indexedWeapons.get(idx);
                float speed = 1000f;
                try { float sv = wi.getData().getVelocity(); if (sv > 150f) speed = sv; } catch (Throwable ignored) {}
                double dx = target.m_20185_() - v.m_20185_();
                double dy = (target.m_20186_() + 1.0) - (v.m_20186_() + 1.6);
                double dz = target.m_20189_() - v.m_20189_();
                double horiz = Math.sqrt(dx * dx + dz * dz);
                if (horiz > 480.0) continue;
                // 红方 AI：迭代求交提前量（3 次收敛，提前系数 1.0）；蓝方保持旧版 0.85 系数
                double leadFactor = blue ? 0.85 : 1.0;
                double leadClamp = blue ? 25.0 : 50.0;
                double estFlight = Math.min(1.3, horiz / speed);
                double leadX = 0.0, leadZ = 0.0;
                for (int it = 0; it < (blue ? 3 : 5); it++) {
                    leadX = Math.max(-leadClamp, Math.min(leadClamp, tvx * estFlight * leadFactor));
                    leadZ = Math.max(-leadClamp, Math.min(leadClamp, tvz * estFlight * leadFactor));
                    double ddx0 = target.m_20185_() + leadX - v.m_20185_(), ddz0 = target.m_20189_() + leadZ - v.m_20189_();
                    estFlight = Math.min(1.5, Math.sqrt(ddx0 * ddx0 + ddz0 * ddz0) / speed);
                }
                double ax = target.m_20185_() + leadX, az = target.m_20189_() + leadZ;
                double ldx = ax - v.m_20185_(), ldz = az - v.m_20189_();
                float wantYaw = (float) Math.toDegrees(Math.atan2(-ldx, ldz));
                float wantPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(0.01, Math.sqrt(ldx * ldx + ldz * ldz))));
                if (blue) {
                    // 友军 AI：瞄准带明显漂移，反应慢、打得散，不再百发百中
                    long seed = now * 31L + v.m_19879_() * 17L;
                    wantYaw += (float) (Math.sin(seed * 0.21) * 4.5);
                    wantPitch += (float) (Math.sin(seed * 0.13 + 1.7) * 2.5);
                }
                var from = new net.minecraft.world.phys.Vec3(v.m_20185_(), v.m_20186_() + 1.6, v.m_20189_());
                try {
                    // 用炮口真实位置当出膛点（原来从车体中心打，容易打到自己/地面）
                    var baseCtx = wu.aimContext();
                    if (baseCtx != null && baseCtx.from != null) from = baseCtx.from;
                } catch (Throwable ignored) {}
                var to = new net.minecraft.world.phys.Vec3(ax, target.m_20186_() + 1.0, az);
                var ctx = new org.ywzj.vehicle.vehicle.pojo.AimContext();
                ctx.from = from; ctx.position = to;
                // YWZJ 的 AimContext.direction 是 Vec2(xRot俯仰, yRot偏航)，之前写反了 → 炮弹乱飞；现在按正确顺序
                ctx.direction = new net.minecraft.world.phys.Vec2(wantPitch, wantYaw);
                var ctxs = java.util.List.of(ctx);
                float err = aimWeapon(wu, v, wantYaw, wantPitch, blue ? 4.0f : 10.0f, blue ? 3.0f : 9.0f);
                float pErr = 99f;
                try {
                    var cx = field(wu.getClass(), "xAimRot");
                    if (cx != null) pErr = wantPitch - cx.getFloat(wu);
                } catch (Throwable ignored) {}
                boolean onTarget = false;
                try {
                    if (wu.weaponHitPos != null) onTarget = wu.weaponHitPos.m_82554_(to) < 25.0; // 实际落点在 5m 内
                } catch (Throwable ignored) {}
                // 敌方 AI 保持高精度；友军 AI 放宽开火误差（打得更散），让对面更强
                boolean redShooter = Boolean.FALSE.equals(aiTeam.get(v));
                float yawTol = redShooter ? (horiz < 80.0 ? 0.45f : 0.25f) : (horiz < 80.0 ? 11.0f : 8.0f);
                float pitchTol = redShooter ? (horiz < 80.0 ? 0.7f : 0.4f) : 14.0f;
                boolean aimed = Math.abs(err) < yawTol && Math.abs(pErr) < pitchTol;
                // 开火前确认射线上没有己方单位，避免误伤友军/玩家
                if ((onTarget || aimed) && !friendlyInLine(v, blue, from, to)) {
                    try {
                        wu.shoot(idx, ctxs, shooter);
                        if (blue && !heliShooter) aiBlueFireHold.put(v, 35); // 友军 AI 每 1.75 秒最多尝试一次开火
                        if (!blue && !heliShooter) { // 红方坦克：开完炮倒车约 3 米；装填期间保持规避，装填完再前压
                            net.minecraft.world.phys.Vec3 shotPos = new net.minecraft.world.phys.Vec3(v.m_20185_(), v.m_20186_(), v.m_20189_());
                            aiScootTicks.put(v, 22);
                            aiScootStart.put(v, shotPos);
                            aiReloadAnchor.put(v, shotPos);
                        }
                        if (firedOnce.add(v.m_19879_())) System.out.println("[steel] AI fired " + v.m_20149_() + " err=" + err + " pErr=" + pErr + " lead=" + (int) leadX + "," + (int) leadZ);
                        if (target == playerTank && playerFireLogged.add(v.m_19879_())) {
                            System.out.println("[steel] AI " + v.getVehicleId() + " fires at player err=" + err + " pErr=" + pErr);
                        }
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {}
    }

    /** 0=没有主炮 1=主炮装填/冷却中 2=主炮可开火 */
    private static int mainGunState(AbstractVehicle v) {
        try {
            boolean has = false;
            for (var part : v.getPartUnits()) {
                if (!(part instanceof org.ywzj.vehicle.vehicle.part.WeaponUnit wu)) continue;
                for (var wi : wu.indexedWeapons) {
                    if (wi == null || wi.getData() == null) continue;
                    if (weaponCaliber(wi) < 20f) continue;
                    has = true;
                    try { if (wi.hasAmmo() && !wi.isReloading() && !wi.isCoolingDown()) return 2; } catch (Throwable ignored) {}
                }
            }
            return has ? 1 : 0;
        } catch (Throwable ignored) { return 2; }
    }

    private static float aimWeapon(org.ywzj.vehicle.vehicle.part.WeaponUnit wu, AbstractVehicle v, float wantYaw, float wantPitch) {
        return aimWeapon(wu, v, wantYaw, wantPitch, 4.0f, 3.0f);
    }

    private static float aimWeapon(org.ywzj.vehicle.vehicle.part.WeaponUnit wu, AbstractVehicle v, float wantYaw, float wantPitch, float yawStep, float pitchStep) {
        try {
            var cy = field(wu.getClass(), "yAimRot");
            var cx = field(wu.getClass(), "xAimRot");
            if (cy == null || cx == null) return 999f;
            float curY = cy.getFloat(wu);
            float curX = cx.getFloat(wu);
            float worldYaw = v.m_146908_() + curY;
            float err = net.minecraft.util.Mth.m_14177_(wantYaw - worldYaw);
            float step = net.minecraft.util.Mth.m_14036_(err, -yawStep, yawStep);
            cy.setFloat(wu, curY + step);
            float pitchErr = wantPitch - curX;
            cx.setFloat(wu, curX + net.minecraft.util.Mth.m_14036_(pitchErr, -pitchStep, pitchStep));
            return err;
        } catch (Throwable t) { return 999f; }
    }

    private static java.lang.reflect.Field field(Class<?> c, String name) {
        Class<?> k = c;
        while (k != null) {
            try { var f = k.getDeclaredField(name); f.setAccessible(true); return f; } catch (NoSuchFieldException e) { k = k.getSuperclass(); }
        }
        return null;
    }

    private static void clearCactiAround(ServerLevel level, int cx, int cz, int r) {
        var air = net.minecraft.world.level.block.Blocks.f_50016_.m_49966_();
        var cactus = net.minecraft.world.level.block.Blocks.f_50128_;
        var coalOre = net.minecraft.world.level.block.Blocks.f_49997_; // 旧代码把 air 写错成煤矿石留下的
        for (int x = cx - r; x <= cx + r; x += 16) {
            for (int z = cz - r; z <= cz + r; z += 16) loadChunk(level, x, z);
        }
        int removed = 0;
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                for (int y = 20; y <= 90; y++) {
                    var pos = new net.minecraft.core.BlockPos(x, y, z);
                    var st = level.m_8055_(pos);
                    if (st.m_60713_(cactus) || st.m_60713_(coalOre)) {
                        level.m_7731_(pos, air, 2);
                        removed++;
                    }
                }
            }
        }
        System.out.println("[steel] cacti/old-wrong-blocks removed=" + removed + " around " + cx + "," + cz);
    }

    private static void clearOldArenaWalls(ServerLevel level) {
        if (arenaBuilt) return;
        arenaBuilt = true;
        try {
            var air = net.minecraft.world.level.block.Blocks.f_50016_.m_49966_();
            var coal = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new net.minecraft.resources.ResourceLocation("minecraft:coal_ore"));
            var lb = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new net.minecraft.resources.ResourceLocation("minecraft:light_blue_concrete"));
            var bar = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new net.minecraft.resources.ResourceLocation("minecraft:barrier"));
            int cleared = 0;
            // 清掉旧地图边界墙/屏障（只替换边界方块，不动地形）：旧大战场四边 + 北侧 z≈766..780 旧墙
            int[][] bands = {
                    {-505, -495, -455, 745}, {445, 455, -455, 745},
                    {-505, 455, -455, -445}, {-505, 455, 735, 745},
                    {-505, 455, 764, 782}
            };
            for (int[] bd : bands) {
                for (int x = bd[0]; x <= bd[1]; x++) {
                    for (int z = bd[2]; z <= bd[3]; z++) {
                        for (int y = 15; y <= 110; y++) {
                            var bp = new net.minecraft.core.BlockPos(x, y, z);
                            var st = level.m_8055_(bp);
                            var blk = st.m_60734_();
                            if (!st.m_60795_() && (blk == coal || blk == lb || blk == bar)) {
                                level.m_46597_(bp, air);
                                cleared++;
                            }
                        }
                    }
                }
            }
            System.out.println("[steel] map boundary removed: cleared " + cleared + " old boundary blocks; no arena pull-back, full terrain renders");
        } catch (Throwable t) {
            System.out.println("[steel] map boundary clean failed: " + t);
        }
    }

    private static void buildArenaWalls(ServerLevel level) {
        var wall = blk("minecraft:light_blue_concrete").m_49966_();
        var barrier = blk("minecraft:barrier").m_49966_();
        int y0 = 20, y1 = 90;
        for (double x = ARENA_MIN_X; x <= ARENA_MAX_X; x += 2) {
            for (int y = y0; y <= y1; y++) {
                level.m_46597_(new net.minecraft.core.BlockPos((int)x, y, (int)ARENA_MIN_Z), wall);
                level.m_46597_(new net.minecraft.core.BlockPos((int)x, y, (int)ARENA_MAX_Z), wall);
                level.m_46597_(new net.minecraft.core.BlockPos((int)x, y, (int)ARENA_MIN_Z + 2), barrier);
                level.m_46597_(new net.minecraft.core.BlockPos((int)x, y, (int)ARENA_MAX_Z - 2), barrier);
            }
        }
        for (double z = ARENA_MIN_Z; z <= ARENA_MAX_Z; z += 2) {
            for (int y = y0; y <= y1; y++) {
                level.m_46597_(new net.minecraft.core.BlockPos((int)ARENA_MIN_X, y, (int)z), wall);
                level.m_46597_(new net.minecraft.core.BlockPos((int)ARENA_MAX_X, y, (int)z), wall);
                level.m_46597_(new net.minecraft.core.BlockPos((int)ARENA_MIN_X + 2, y, (int)z), barrier);
                level.m_46597_(new net.minecraft.core.BlockPos((int)ARENA_MAX_X - 2, y, (int)z), barrier);
            }
        }
    }

    private static void tryPendingMount(MinecraftServer server) {
        if (pendingMount == null) return;
        if (pendingMountTicks <= 5) System.out.println("[steel] mount pending ticks=" + pendingMountTicks + " destroyed=" + pendingMount.isDestroyed() + " removed=" + pendingMount.m_213877_() + " seats=" + pendingMount.seats.size() + " players=" + server.m_6846_().m_11314_().size());
        if (pendingMount.isDestroyed() || pendingMount.m_213877_()) { pendingMount = null; return; }
        if (++pendingMountTicks > 100) { pendingMount = null; return; }
        for (ServerPlayer p : server.m_6846_().m_11314_()) {
            if (p.m_20202_() != pendingMount) {
                if (p.m_20202_() != null) p.m_8127_();
                for (var seat : pendingMount.seats) seat.passengerId = -1;
                // 先同步到载具位置再上车，避免远端重生/虚空时客户端镜头留在死亡点
                p.m_8999_((ServerLevel) p.m_9236_(), pendingMount.m_20185_(), pendingMount.m_20186_() + 0.5, pendingMount.m_20189_(), pendingMount.m_146908_(), 0f);
                p.m_20334_(0, 0, 0);
                boolean sr = p.m_7998_(pendingMount, true);
                if (pendingMountTicks <= 3) System.out.println("[steel] startRiding=" + sr + " veh=" + p.m_20202_() + " seats=" + pendingMount.seats.size());
            }
            if (p.m_20202_() == pendingMount) {
                // 固定选择“主炮塔座”（如 ZTZ-99AH 有 5 个座位：炮塔/车长机枪/3 个乘员座，之前随机坐进车长机枪座会导致只有 12.7mm、主炮乱摆）
                int driverIdx = 0;
                boolean found = false;
                for (int i = 0; i < pendingMount.seats.size(); i++) {
                    var st = pendingMount.seats.get(i);
                    if (st.partUnit != null && "turret".equals(st.partUnit.getId())) { driverIdx = i; found = true; break; }
                }
                if (!found) for (int i = 0; i < pendingMount.seats.size(); i++) {
                    var st = pendingMount.seats.get(i);
                    if (st.partUnit != null && st.partUnit.getId() != null && st.partUnit.getId().startsWith("sighting")) { driverIdx = i; found = true; break; }
                }
                if (!found) for (int i = 0; i < pendingMount.seats.size(); i++) {
                    var st = pendingMount.seats.get(i);
                    if (st.partUnit != null && !(st.partUnit instanceof org.ywzj.vehicle.vehicle.part.WeaponUnit)) { driverIdx = i; found = true; break; }
                }
                if (!found) for (int i = 0; i < pendingMount.seats.size(); i++) {
                    var st = pendingMount.seats.get(i);
                    if (st.seatIndex != null && st.seatIndex == 0) { driverIdx = i; break; }
                }
                boolean seated = pendingMount.changeSeat(p, driverIdx);
                if (seated) pendingMount.onEnterVehicle(p);
                applyGzlIdentity(p, pendingMount, driverIdx);
                pendingMount.controlUnit.setOperator(p);
                pendingMount.toggleEngine(true);
                p.m_150110_().f_35934_ = true; // 全程无敌：避免载具爆炸/弃机/摔落把玩家炸出原版死亡界面
                p.f_8906_.m_9829_(new net.minecraft.network.protocol.game.ClientboundSetPassengersPacket(pendingMount));
                System.out.println("[steel] mounted after retry: true");
                pendingMount = null;
            }
        }
    }

    /** 连人带车传送：保持玩家骑乘，避免 ServerPlayer.teleportTo 把乘客踢下车。 */
    private static void teleportWithRider(ServerPlayer pl, AbstractVehicle av, double x, double y, double z, float yaw) {
        try {
            ServerLevel lv = (ServerLevel) pl.m_9236_();
            boolean riding = pl.m_20202_() == av;
            int seatIdx = 0;
            if (riding) {
                for (int i = 0; i < av.seats.size(); i++) {
                    var st = av.seats.get(i);
                    if (st.passengerId != null && st.passengerId == pl.m_19879_()) seatIdx = i;
                    st.passengerId = -1;
                }
                pl.m_8127_();
            }
            av.m_6034_(x, y, z);
            av.m_146922_(yaw);
            av.m_20334_(0, 0, 0);
            av.m_6853_(true);
            pl.m_8999_(lv, x, y + 1.0, z, yaw, 0f);
            pl.m_20334_(0, 0, 0);
            if (riding) {
                pl.m_7998_(av, true);
                av.changeSeat(pl, seatIdx);
                av.onEnterVehicle(pl);
                applyGzlIdentity(pl, av, seatIdx);
                av.controlUnit.setOperator(pl);
                av.toggleEngine(true);
                pl.f_8906_.m_9829_(new net.minecraft.network.protocol.game.ClientboundSetPassengersPacket(av));
            }
        } catch (Throwable ignored) {}
    }

    private static void battleTick(MinecraftServer server) {
        List<ServerPlayer> players = server.m_6846_().m_11314_();
        for (ServerPlayer pl0 : players) updatePlayerDesignation(pl0);
        if (respawnCooldown > 0) {
            respawnCooldown--;
            if (!players.isEmpty()) {
                ServerPlayer cp = players.get(0);
                if (respawnCooldown > 0 && respawnCooldown % 10 == 0) {
                    cp.f_8906_.m_9829_(new net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket(
                            net.minecraft.network.chat.Component.m_237113_("载具被击毁，" + String.format(java.util.Locale.ROOT, "%.1f", respawnCooldown / 20.0) + " 秒后重新选择载具")));
                }
                if (respawnCooldown == 0) {
                    // 3.5 秒冷却结束后进入载具选择页面（而不是直接重生）
                    done = false; deployRequested = false; selectOpened = true; pendingUi = true;
                    return;
                }
            } else if (respawnCooldown == 0) {
                done = false; deployRequested = false; selectOpened = true; pendingUi = true;
                return;
            }
            // 冷却期间不 return：AI、倒计时和战场继续运行
        }
        if (players.isEmpty()) return;
        ServerPlayer p = players.get(0);
        ServerLevel level = (ServerLevel) p.m_9236_();
        // 出生保护计时：10 秒后解除无敌
        if (!spawnProtectTicks.isEmpty()) {
            var it = spawnProtectTicks.entrySet().iterator();
            while (it.hasNext()) {
                var en = it.next();
                AbstractVehicle pv = en.getKey();
                int t = en.getValue() - 1;
                if (pv == null || pv != playerTank || pv.isDestroyed() || pv.m_213877_()) {
                    if (pv != null) { try { com.seavont.wtarmor.ArmorModel.clearSpawnProtect(pv); } catch (Throwable ignored) {} }
                    it.remove();
                    continue;
                }
                if (t <= 0) {
                    try { com.seavont.wtarmor.ArmorModel.clearSpawnProtect(pv); } catch (Throwable ignored) {}
                    it.remove();
                    System.out.println("[steel] spawn protection ended");
                    p.f_8906_.m_9829_(new net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket(
                            net.minecraft.network.chat.Component.m_237113_("出生保护已结束")));
                } else {
                    en.setValue(t);
                }
            }
        }
        if (playerTank != null && (playerTank.isDestroyed() || playerTank.m_213877_())) {
            awardPlayerLoss(playerTank, playerTank.isDestroyed() ? "载具被击毁" : "载具消失");
            trackWreck(playerTank);
            playerTank = null; spawnProtectTicks.clear(); playerHitAt = 0L; playerHitPower = 0f; playerHitVehId = -1; playerHitLastHp = -1f; playerHitLastDead = false;
            // 立刻把玩家拉回蓝方基地等待重生，避免留在死亡点/地图边缘/虚空里
            startPlayerRespawn(p, level, "载具被击毁，3.5 秒后重新选择载具");
            return;
        }
        if (playerTank == null && respawnCooldown <= 0 && (p.m_21223_() <= 0.0f || !p.m_6084_())) {
            // 玩家徒步状态下死亡（被炸/摔死等）也算蓝方损失一人
            redKills++;
            playerDeaths++;
            logScore("蓝方玩家阵亡(徒步)");
            startPlayerRespawn(p, level, "你已阵亡，3.5 秒后重新选择载具");
            return;
        }
        edgeCooldown--;
        for (ServerPlayer pl : players) {
            double py = pl.m_20186_();
            boolean below = py < 0.0;
            if (!below && pl.m_20202_() instanceof AbstractVehicle av0) below = av0.m_20186_() < 0.0;
            if (below) {
                if (playerAir && pl.m_20202_() instanceof AbstractVehicle av) {
                    var gp = ground((ServerLevel) pl.m_9236_(), BLUE_PLANE_X, BLUE_PLANE_Z);
                    teleportWithRider(pl, av, BLUE_PLANE_X, gp.m_7098_() + 80.0, BLUE_PLANE_Z, 0f);
                } else if (pl.m_20202_() instanceof AbstractVehicle av) {
                    var sp = ground((ServerLevel) pl.m_9236_(), BLUE_TANK_X, BLUE_TANK_Z);
                    teleportWithRider(pl, av, sp.m_7096_(), sp.m_7098_() + 2.5, sp.m_7094_(), 0f);
                } else {
                    var sp = ground((ServerLevel) pl.m_9236_(), BLUE_TANK_X, BLUE_TANK_Z);
                    pl.m_8999_((ServerLevel) pl.m_9236_(), sp.m_7096_(), sp.m_7098_() + 2.5, sp.m_7094_(), 0f, 0f);
                    pl.m_20334_(0, 0, 0);
                }
                pl.f_8906_.m_9829_(new net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket(
                        net.minecraft.network.chat.Component.m_237113_("已从虚空拉回出生点")));
                continue;
            }
            // 边界：不可见（没有墙块，所以飞机不会撞墙爆炸）；越界自动折返 + 边界外区块客户端丢弃不渲染
            double px = pl.m_20185_(), pz = pl.m_20189_();
            boolean outside = px < ARENA_MIN_X || px > ARENA_MAX_X || pz < ARENA_MIN_Z || pz > ARENA_MAX_Z;
            if (outside) {
                double nx = Math.max(ARENA_MIN_X + 20, Math.min(ARENA_MAX_X - 20, px));
                double nz = Math.max(ARENA_MIN_Z + 20, Math.min(ARENA_MAX_Z - 20, pz));
                ServerLevel sl = (ServerLevel) pl.m_9236_();
                if (playerAir && pl.m_20202_() instanceof AbstractVehicle av) {
                    // 折返时保留速度：只把机头掉 180°、速度方向转到新机头方向，速度大小不重置，避免固定翼失速坠机
                    var oldVel = av.m_20184_();
                    double hs = Math.sqrt(oldVel.m_7096_() * oldVel.m_7096_() + oldVel.m_7094_() * oldVel.m_7094_());
                    double vy = oldVel.m_7098_();
                    // 速度越快，折返点越往界内收，避免下 tick 又冲出边界来回抖
                    double margin = Math.min(92.0, 25.0 + hs * 4.0);
                    nx = Math.max(ARENA_MIN_X + margin, Math.min(ARENA_MAX_X - margin, px));
                    nz = Math.max(ARENA_MIN_Z + margin, Math.min(ARENA_MAX_Z - margin, pz));
                    double gy = ground(sl, nx, nz).m_7098_();
                    double ny = Math.max(av.m_20186_(), gy + 30.0);
                    float newYaw = av.m_146908_() + 180.0f;
                    teleportWithRider(pl, av, nx, ny, nz, newYaw);
                    double fx = -Math.sin(Math.toRadians(newYaw)), fz = Math.cos(Math.toRadians(newYaw));
                    double outHs = hs > 0.35 ? hs : 0.8; // 本来几乎悬停的也给一点点前进速度，避免掉下来；速度大小不重置
                    av.m_20334_(fx * outHs, vy, fz * outHs);
                    System.out.println("[steel] boundary bounce air speed=" + String.format("%.2f", hs) + " -> " + String.format("%.2f", outHs) + " yaw=" + (int) newYaw);
                    pl.f_8906_.m_9829_(new net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket(
                            net.minecraft.network.chat.Component.m_237113_("已到达战场边缘，已自动折返")));
                } else if (pl.m_20202_() instanceof AbstractVehicle av2) {
                    double gy = ground(sl, nx, nz).m_7098_();
                    teleportWithRider(pl, av2, nx, gy + 2.0, nz, av2.m_146908_());
                    pl.f_8906_.m_9829_(new net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket(
                            net.minecraft.network.chat.Component.m_237113_("已到达战场边缘，已自动返回")));
                } else {
                    double gy = ground(sl, nx, nz).m_7098_();
                    pl.m_8999_(sl, nx, gy + 2.5, nz, 0f, 0f);
                    pl.m_20334_(0, 0, 0);
                    pl.f_8906_.m_9829_(new net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket(
                            net.minecraft.network.chat.Component.m_237113_("已到达战场边缘，已自动返回")));
                }
                continue;
            }
            double edge = Math.min(Math.min(px - ARENA_MIN_X, ARENA_MAX_X - px),
                                   Math.min(pz - ARENA_MIN_Z, ARENA_MAX_Z - pz));
            if (edge < EDGE_WARN && edgeCooldown <= 0) {
                edgeCooldown = 40;
                pl.f_8906_.m_9829_(new net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket(
                        net.minecraft.network.chat.Component.m_237113_("已到达战场边缘，请立刻返回")));
            }
        }
        if (!gameOver) {
            matchTicks++;
            if (matchTicks >= 12000) {
                gameOver = true; done = true; deployRequested = false; awaitingResult = true;
                final boolean win = blueKills > redKills;
                final String msg = win ? "胜利" : (blueKills < redKills ? "战败" : "平局");
                final int fBlue = blueKills, fRed = redKills, fDeaths = playerDeaths;
                clearBattleEntities(level);
                p.f_8906_.m_9829_(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(
                        net.minecraft.network.chat.Component.m_237113_(msg)));
                com.google.gson.JsonObject payload = new com.google.gson.JsonObject();
                payload.addProperty("win", win);
                payload.addProperty("deaths", fDeaths);
                // 对局结束奖励由服务端计算并落库；客户端只展示服务端返回的结算
                GzlGateway.action("battle_end", payload, (result, err) -> {
                    awaitingResult = false;
                    GzlGateway.clearActiveBattle();
                    boolean ok = err == null && result != null && result.has("ok") && result.get("ok").getAsBoolean();
                    if (!ok) {
                        String e = err != null ? err : (result != null && result.has("error") ? result.get("error").getAsString() : "结算失败");
                        resultText = msg + "   蓝方击毁 " + fBlue + " : " + fRed + " 红方\n收益结算失败：" + e + "\n（服务端未确认，请检查网络后重新登录）";
                        pendingResult = true;
                        return;
                    }
                    resultText = buildEndResultText(msg, fBlue, fRed, result);
                    pendingResult = true;
                    localChat("对局结算完成：" + msg + " · 收益与资产已由服务端更新");
                });
                return;
            }
            // 顶部 HUD 每帧绘制，不再发 actionbar
        }
        for (int i = redRespawnTimer.size() - 1; i >= 0; i--) {
            int t = redRespawnTimer.get(i) - 1;
            redRespawnTimer.set(i, t);
            if (t <= 0) {
                redRespawnPos.remove(i);
                redRespawnTimer.remove(i);
                java.util.Random rnd = new java.util.Random();
                spawnAiTank(level, steel.client.DragonriseTech.pickMbtNear(maxLineupBr(), rnd, false),
                        RED_TANK_X + rnd.nextInt(80) - 40, RED_TANK_Z - 40 - rnd.nextInt(60), false);
            }
        }
        for (int i = blueRespawnTimer.size() - 1; i >= 0; i--) {
            int t = blueRespawnTimer.get(i) - 1;
            blueRespawnTimer.set(i, t);
            if (t <= 0) {
                blueRespawnPos.remove(i);
                blueRespawnTimer.remove(i);
                java.util.Random rnd = new java.util.Random();
                spawnAiTank(level, steel.client.DragonriseTech.pickMbtNear(Math.max(1.0, maxLineupBr() - 1.5), rnd, true),
                        BLUE_TANK_X + rnd.nextInt(80) - 40, BLUE_TANK_Z + 40 + rnd.nextInt(60), true);
            }
        }
        tickAiTanks(level);
        // 敌方 AI 统一由 tickAiTanks 处理，不能在这里重置 respawnCooldown，
        // 否则玩家一被击毁就被覆盖成 3 tick，重生流程只跑一次。
    }

    public static void clearBattleEntities(ServerLevel level) {
        try {
            for (net.minecraft.world.entity.Entity e : level.m_8583_()) {
                if (e instanceof AbstractVehicle || e instanceof net.minecraft.world.entity.item.FallingBlockEntity
                        || e instanceof net.minecraft.world.entity.decoration.ArmorStand) e.m_146870_();
            }
            if (previewVehicle != null) { try { previewVehicle.m_146870_(); } catch (Throwable ignored) {} }
            previewVehicle = null; previewId = null; previewSpawnedId = null; previewEntityId = -1;
            aiTanks.clear(); aiTeam.clear(); aiMarker.clear(); redRespawnPos.clear(); redRespawnTimer.clear();
            blueRespawnPos.clear(); blueRespawnTimer.clear(); respawnCooldown = 0; respawnOnly = false;
            wrecks.clear(); wreckBorn.clear(); lastWreckRemoveTick = 0;
            aiInput.clear(); aiLastHp.clear(); aiRetreatStart.clear(); aiRetreatTicks.clear(); aiScootStart.clear(); aiScootTicks.clear(); aiReloadAnchor.clear(); aiSpawnAnchor.clear(); aiUnstuckDone.clear(); aiChasingPlayer.clear(); aiBlueFireHold.clear(); aiSpawnProtect.clear(); heliCannonCycleStart.clear(); heliRandomTarget.clear(); heliRandomUntil.clear();
            aiStuck.clear(); aiSteerLeft.clear(); aiLastPos.clear(); aiEvade.clear();
            aiMoveMode.clear(); aiMoveHold.clear(); aiBlockedTicks.clear(); straySeen.clear(); auxKeptLogged.clear(); aiTarget.clear(); aiAimTrack.clear(); aiHelis.clear(); aiHeliAlt.clear(); java.util.Arrays.fill(heliRespawnCooldown, 0);
            playerTank = null; spawnProtectTicks.clear(); playerHitAt = 0L; playerHitPower = 0f; playerHitVehId = -1; playerHitLastHp = -1f; playerHitLastDead = false; pendingMount = null;
        } catch (Throwable ignored) {}
    }

    private static void setAmmo(AbstractVehicleWeapon<?> weapon, int n) {
        weapon.setRemainAmmo(n);
        try {
            var f = AbstractVehicleWeapon.class.getDeclaredField("remainAmmoHolder");
            f.setAccessible(true);
            Object holder = f.get(weapon);
            if (holder != null) {
                holder.getClass().getMethod("refresh").invoke(holder);
                java.lang.reflect.Field vf = holder.getClass().getDeclaredField("value");
                vf.setAccessible(true);
                vf.set(holder, n);
                holder.getClass().getMethod("setDirty", boolean.class).invoke(holder, true);
            }
        } catch (Throwable ignored) {}
    }

    /** 货舱照旧放创造模式弹药（打不完），但不再预装待发弹药：待发弹药从 0 开始，按 YWZJ 正常装填计时从弹药架装填。 */
    private static void fillVehicle(AbstractVehicle v) {
        try {
            int n = v.m_6643_();
            for (int i = 0; i < n; i++) v.m_6836_(i, new ItemStack(AllItems.AMMO_CREATIVE.get(), 64));
            // 注意：这里故意不调用 setRemainAmmo；remainAmmo 保持默认 0，由武器 tick 自动走 reload 流程
            System.out.println("[steel] fillVehicle: creative ammo x" + n + " slots; ready ammo left empty for normal reload");
        } catch (Throwable t) {
            System.out.println("[steel] fillVehicle failed: " + t);
        }
    }

    private static Vec3 ground(ServerLevel level, double x, double z) {
        double cx = x, cz = z;
        // 不用 heightmap，直接扫描真实方块，避免缓存/区块未更新导致出生在地下
        for (int y = 255; y >= 0; y--) {
            var bs = level.m_8055_(new net.minecraft.core.BlockPos((int) cx, y, (int) cz));
            if (!bs.m_60795_() && bs.m_60819_().m_76178_()) return new Vec3(cx, y + 1.1, cz);
        }
        return new Vec3(cx, 120.0, cz);
    }

    private static AbstractVehicle spawn(ServerLevel level, String id, Vec3 pos, float yaw) {
        ResourceLocation rl = new ResourceLocation(id);
        BaseVehicleData data = CommonAssetsManager.vehicleDataManager().getVehicleData(rl).orElse(null);
        if (data == null) { System.out.println("[steel] no vehicle data " + id); return null; }
        AbstractVehicle v = data.construct(level, pos, yaw, 0f);
        if (v == null) return null;
        // 实体原点在碰撞箱中心：按载具高度抬高，避免飞机/坦克沉进跑道
        double y = pos.m_7098_() + v.m_20206_() * 0.5 + 0.05;
        v.m_6034_(pos.m_7096_(), y, pos.m_7094_());
        v.m_146922_(yaw);
        level.m_7967_(v);
        fillVehicle(v); // 同步容器初始化后再补弹并标脏
        // 地面载具锁住侧倾（YWZJ 自带的 lockZRot，摩托车就是这么防翻的）：
        // 面包车/高重心轮式车高速转弯或撞到东西很容易侧翻，翻过来还能继续开；锁住 roll 就不会再侧翻
        try {
            if (v instanceof org.ywzj.vehicle.entity.vehicle.TrackedVehicle || v instanceof org.ywzj.vehicle.entity.vehicle.WheeledVehicle) {
                v.physicsEngine.lockZRot = true;
                System.out.println("[steel] roll lock on " + id);
            }
        } catch (Throwable ignored) {}
        return v;
    }
}
