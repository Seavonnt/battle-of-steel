package steel.client;

import java.util.HashMap;
import java.util.Map;

/** 科技树显示名 → YWZJ 载具 ID。 */
public final class VehicleIds {
    private static final Map<String,String> M = new HashMap<>();
    static {
        p("M1A2 SEPv2","rvp:m1a2sep"); p("M1A1 HC","rvp:m1a1hc"); p("艾布拉姆斯X","rvp:abramsx");
        p("T-90M","rvp:t90m"); p("ZTZ100","rvp:ztz100"); p("VT4A1","rvp:vt4"); p("ZTZ99B","rvp_asia:ztz99b");
        p("T-84BM","rvp_eu:t84bm"); p("天马-20","rvp_asia:cheonma20");
        p("LAV-AD","rvp:lavad"); p("铠甲-S1SM","rvp:ps1sm"); p("山毛榉-M3","rvp:bukm3");
        p("CS/SA-5","rvp:cssa5"); p("IRIS-T SLM 发射车","rvp_eu:irist_slm_tel");
        p("M1 AGDS","rvp:m1agds"); p("BMPT-72","rvp:bmpt72"); p("ZBL-08A","rvp:zbl08a");
        p("LAV-25","rvp:lav25");  p("96L6 雷达车","rvp:96l6");
        p("歼-16 潜龙","rvp:j16"); p("歼-20A 威龙","rvp:j20a"); p("歼-10C 猛龙","rvp:j10c");
        p("J-15T 飞鲨","rvp:j15"); p("F-22A 猛禽","rvp:f22a"); p("F-16V 蝰蛇","rvp_america:f16v");
        p("F-14D 超级雄猫","rvp:f14d"); p("F-14A 波斯猫","rvp:f14a_iriaf"); p("阵风C F.3R","rvp:rafale");
        p("Su-57 近卫","rvp_eu:su57"); p("EA-18G 咆哮者","rvp:ea18g"); p("歼-16D","rvp:j16d");
        p("AH-1Z 武装直升机","rvp:ah1z"); p("MI-28NE 夜间猎人","rvp:mi28"); p("直-10 武装直升机","rvp:z10"); p("AH-64E 阿帕奇","rvp:ah64");
        p("DDG-51 阿利·伯克","rvp:ddg51"); p("052D 昆明号","rvp:052d");
    }
    private static void p(String n,String id){M.put(n,id);}
    public static String of(String name){
        String d = DragonriseTech.id(name);
        if (d != null) return d;
        return M.getOrDefault(name,"rvp:m1a2sep");
    }
    private VehicleIds(){}
}
