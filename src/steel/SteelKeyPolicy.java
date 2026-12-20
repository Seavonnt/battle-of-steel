package steel.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 坦克/载具玩法按键策略：
 *  - 删除（隐藏且解绑）所有 Minecraft 原版玩法按键（移动/游戏/物品栏/多人游戏/杂项/创造模式）
 *  - 删除（隐藏且解绑）「打开载具容器」(ywzj_vehicle.open_inventory)
 *  - 保留 YWZJ / RVP 载具与武器按键，以及光影/UI 等非原版按键
 * 被删除的按键写入 options.txt 为未绑定，不再响应原版动作。
 */
public final class SteelKeyPolicy {
    private SteelKeyPolicy() {}

    private static List<KeyMapping> allMappings() {
        List<KeyMapping> out = new ArrayList<>();
        try {
            Field f = KeyMapping.class.getDeclaredField("f_90809_");
            f.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, KeyMapping> map = (Map<String, KeyMapping>) f.get(null);
            out.addAll(map.values());
        } catch (Throwable ignored) {}
        return out;
    }

    /** 自定义聊天键：复用原版 key.chat 槽位，但由我们的聊天界面接管，显示在「GZL 通用」分类下。 */
    public static boolean isCustomChat(KeyMapping km) {
        if (km == null) return false;
        try { return "key.chat".equals(km.m_90860_()); } catch (Throwable ignored) { return false; }
    }

    /** 是否属于被删除的按键：原版 key.categories.* 全部 + 打开载具容器 + Oculus/Iris 光影按键（自定义聊天键除外）。 */
    public static boolean isRemoved(KeyMapping km) {
        if (km == null) return false;
        try {
            if (isCustomChat(km)) return false; // 保留为我们的自定义聊天键
            String cat = km.m_90858_();
            if (cat != null && cat.startsWith("key.categories.")) return true;
            String name = km.m_90860_();
            if (name != null && (name.contains("open_inventory") || name.contains("ywzj_vehicle.open_inventory"))) return true;
            // 移除 Oculus/Iris 的光影开关、重新加载光影、光影包选择等按键
            if (name != null && (name.startsWith("iris.keybind.") || name.startsWith("oculus.keybind."))) return true;
        } catch (Throwable ignored) {}
        return false;
    }

    /** 应用策略：把被删除的按键全部解绑并保存。可重复调用。 */
    public static void apply() {
        try {
            Minecraft mc = Minecraft.m_91087_();
            if (mc == null) return;
            Options o = mc.f_91066_;
            boolean changed = false;
            for (KeyMapping km : allMappings()) {
                try {
                    if (isCustomChat(km)) {
                        // 自定义聊天键默认 T；若此前被解绑，则恢复为默认键
                        if (km.m_90862_()) {
                            km.m_90848_(km.m_90861_());
                            changed = true;
                        }
                        continue;
                    }
                } catch (Throwable ignored) {}
                if (!isRemoved(km)) continue;
                try {
                    if (!km.m_90862_()) { // 尚未解绑
                        km.m_90848_(InputConstants.f_84822_);
                        changed = true;
                    }
                } catch (Throwable ignored) {}
            }
            if (changed) {
                try { KeyMapping.m_90854_(); } catch (Throwable ignored) {} // 刷新 Forge 查找表
                o.m_92169_();
                System.out.println("[steel] vanilla gameplay / open_inventory keybinds unbound & hidden");
            }
        } catch (Throwable ignored) {}
    }
}
