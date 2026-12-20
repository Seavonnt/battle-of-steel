package steel.client;

import java.util.HashMap;
import java.util.Map;

/** RVP/YWZJ 载具权重显示表（载具包本身没有 BR 字段）。 */
public final class Weights {
    private static final Map<String,String> W = new HashMap<>();
    static {
        put("M1A2 SEPv2","12.0"); put("M1A1 HC","11.3"); put("艾布拉姆斯X","12.0");
        put("T-90M","12.0"); put("ZTZ100","12.7"); put("VT4A1","12.0"); put("ZTZ99B","12.0");
        put("T-84BM","12.0"); put("天马-20","11.7");
        put("LAV-AD","10.3"); put("铠甲-S1SM","12.0"); put("山毛榉-M3","11.7"); put("CS/SA-5","11.7"); put("IRIS-T SLM 发射车","12.0");
        put("M1 AGDS","12.0"); put("BMPT-72","11.7"); put("ZBL-08A","9.3"); put("LAV-25","9.0");  put("96L6 雷达车","11.7");
        put("歼-16 潜龙","13.7"); put("歼-20A 威龙","14.0"); put("歼-10C 猛龙","13.7"); put("J-15T 飞鲨","13.7");
        put("F-22A 猛禽","14.0"); put("F-16V 蝰蛇","13.3"); put("F-14D 超级雄猫","12.7"); put("F-14A 波斯猫","12.3");
        put("阵风C F.3R","14.0"); put("Su-57 近卫","14.0"); put("EA-18G 咆哮者","13.3"); put("歼-16D","13.7");
        put("AH-1Z 武装直升机","11.7"); put("MI-28NE 夜间猎人","11.7"); put("直-10 武装直升机","11.7"); put("AH-64E 阿帕奇","12.0");
        put("DDG-51 阿利·伯克","7.0"); put("052D 昆明号","7.0");
    }
    /** 同权重时的先后次序（小的排前面=弱一点）；默认 100 保持原列表顺序。T-80BVM 不该排在 T-90M 后面。 */
    private static final Map<String,Integer> RANK = new HashMap<>();
    static {
        RANK.put("T-80BVM", 10);
    }
    public static int rank(String n) { return RANK.getOrDefault(n, 100); }
    private static void put(String n, String br) { W.put(n, br); }
    public static String of(String name) {
        String d = DragonriseTech.br(name);
        if (d != null) return d;
        return W.getOrDefault(name, "11.0");
    }
    private Weights() {}
}
