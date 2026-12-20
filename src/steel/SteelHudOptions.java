package steel.client;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** 本地 HUD 选项（目前：右上角实时帧率显示），保存在 config/steel_hud.txt。 */
public final class SteelHudOptions {
    private SteelHudOptions() {}
    private static final String FILE = "config/steel_hud.txt";
    private static Boolean fps;
    private static long lastSave;

    private static void load() {
        if (fps != null) return;
        fps = true; // 默认开启
        try {
            File f = new File(FILE);
            if (f.isFile()) {
                String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                fps = !s.contains("fps=0");
            }
        } catch (Throwable ignored) {}
    }

    public static boolean fpsVisible() { load(); return Boolean.TRUE.equals(fps); }

    public static void setFpsVisible(boolean on) {
        load();
        fps = on;
        try {
            File f = new File(FILE);
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            Files.write(f.toPath(), ("fps=" + (on ? "1" : "0") + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable ignored) {}
    }
}
