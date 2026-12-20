package steel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** 玩家当前 5 格出战队列，持久化到 config/steel_lineup.txt。 */
public final class Lineup {
    public static final String[] NAMES = new String[5];
    public static final ResourceLocation[] ICONS = new ResourceLocation[5];
    public static final String[] TYPES = new String[5];
    public static final String[] IDS = new String[5];
    private static boolean loaded;

    static {
        set(0, "M1A2 SEPv2", "rvp", "m1a2sep", "主战坦克");
        set(1, "T-90M", "rvp", "t90m", "主战坦克");
        set(2, "ZTZ99B", "rvp_asia", "ztz99b", "主战坦克");
        set(3, "T-84BM", "rvp_eu", "t84bm", "主战坦克");
        set(4, "ZTZ100", "rvp", "ztz100", "主战坦克");
        loaded = true;
        load();
    }

    private Lineup() {}

    private static File file() {
        Minecraft mc = Minecraft.m_91087_();
        if (mc == null || mc.f_91069_ == null) return null;
        File dir = new File(mc.f_91069_, "config");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "steel_lineup.txt");
    }

    public static void save() {
        if (!loaded) return;
        File f = file();
        if (f == null) return;
        try (Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
            for (int i = 0; i < 5; i++) {
                if (NAMES[i] == null) { w.write("-\n"); continue; }
                w.write(NAMES[i] + "\t" + ICONS[i] + "\t" + TYPES[i] + "\t" + IDS[i] + "\n");
            }
        } catch (Exception ignored) {}
    }

    public static void load() {
        File f = file();
        if (f == null || !f.exists()) return;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            for (int i = 0; i < 5; i++) {
                String line = r.readLine();
                if (line == null || line.equals("-")) { NAMES[i] = null; ICONS[i] = null; TYPES[i] = null; IDS[i] = null; continue; }
                String[] p = line.split("\t", -1);
                if (p.length < 4) continue;
                NAMES[i] = p[0];
                ICONS[i] = new ResourceLocation(p[1]);
                TYPES[i] = p[2];
                IDS[i] = VehicleIds.of(p[0]);   // 按显示名重解析，避免存档里的旧 ID 错配
            }
        } catch (Exception ignored) {}
    }

    public static void set(int i, String name, String ns, String id, String type) {
        if (i < 0 || i > 4) return;
        NAMES[i] = name;
        ICONS[i] = new ResourceLocation("minecraft", "textures/gui/tech/" + ns + "_" + id + ".png");
        TYPES[i] = type;
        IDS[i] = ns + ":" + id;
    }

    public static void setSlot(int i, String name, ResourceLocation icon, String type) {
        if (i < 0 || i > 4) return;
        for (int j = 0; j < 5; j++) {
            if (j != i && name != null && name.equals(NAMES[j])) {
                NAMES[j] = null; ICONS[j] = null; TYPES[j] = null; IDS[j] = null;
            }
        }
        NAMES[i] = name;
        ICONS[i] = icon;
        TYPES[i] = type;
        IDS[i] = VehicleIds.of(name);
        save();
    }

    /** 清空某个成员组栏位（移除该栏位装配的载具）。 */
    public static void remove(int i) {
        if (i < 0 || i > 4) return;
        NAMES[i] = null;
        ICONS[i] = null;
        TYPES[i] = null;
        IDS[i] = null;
        if (BattleConfig.lineupIndex == i) {
            int next = -1;
            for (int j = 0; j < 5; j++) if (NAMES[j] != null) { next = j; break; }
            if (next >= 0) {
                BattleConfig.lineupIndex = next;
                BattleConfig.vehicleId = IDS[next];
            }
        }
        save();
    }

    /** 出战载具卡片右上角的红色小叉（12×12）。 */
    public static void drawRemoveX(net.minecraft.client.gui.GuiGraphics gg, int x, int y, boolean hover) {
        int s = 12;
        gg.m_280509_(x, y, x + s, y + s, hover ? 0xFFE24A3B : 0xCC7A1F1A);
        gg.m_280509_(x, y, x + s, y + 1, hover ? 0xFFFFD37A : 0x66FFFFFF);
        int c = 0xFFFFFFFF;
        for (int k = 0; k < 6; k++) {
            gg.m_280509_(x + 3 + k, y + 3 + k, x + 5 + k, y + 5 + k, c);
            gg.m_280509_(x + 8 - k, y + 3 + k, x + 10 - k, y + 5 + k, c);
        }
    }

    public static boolean inRemoveX(double mx, double my, int x, int y) {
        return mx >= x && mx <= x + 12 && my >= y && my <= y + 12;
    }

    /** 服务端资产刷新后：只保留已解锁载具，防止本地旧队列带着未解锁载具进入战斗。 */
    public static void syncWithServer() {
        boolean changed = false;
        for (int i = 0; i < 5; i++) {
            if (NAMES[i] != null && (IDS[i] == null || !Profile.isUnlockedById(IDS[i]))) {
                remove(i);
                changed = true;
            }
        }
        if (changed) save();
    }

    public static void add(String name, ResourceLocation icon, String type) {
        for (int j = 0; j < 5; j++) if (name != null && name.equals(NAMES[j])) return;
        for (int i = 0; i < 5; i++) if (NAMES[i] == null) {
            NAMES[i] = name;
            ICONS[i] = icon;
            TYPES[i] = type;
            IDS[i] = VehicleIds.of(name);
            save();
            return;
        }
    }
}
