package steel.client;
import java.util.HashMap;
import java.util.Map;
public final class DragonriseTech {
    public static final Map<String,String> BR = new HashMap<>();
    public static final Map<String,String> ID = new HashMap<>();
    public static final String[] MBT_NAMES = {"AMX-56","AMX-56 勒克莱尔(NATO)","挑战者DS 主战坦克","三式中战车 Chi-Nu","Churchill VII","Comet","IS-2","猎虎 坦克歼击车","KV-1","KV-2 重型坦克","豹2A4 主战坦克","M10 布克","M3斯图亚特","M4A2 谢尔曼","M4A2 (105mm)","M4A3E8 谢尔曼","M4 谢尔曼","马克5(雄性)","Maus","梅卡瓦 Mk.4M","豹 G型","Pz.Kpfw. IV","M26 Pershing","谢尔曼 萤火虫","Strv 103","T-26 1938型","T-34/76","T-34-85","T-72B3 主战坦克","T-80BVM","T-80B","虎王 H型","Tiger H1","特三式内火艇","九五式战车","九七式中战车","VT4B","ZTZ-59A","ZTZ-96A 主战坦克","ZTZ-99A","ZTZ-99AH 主战坦克"};
    public static final String[] SUPPORT_NAMES = {"2s25 章鱼","2S38","AAV7A1 两栖突击车","BM-13N 喀秋莎","BMD-4M","BMP-3","BRDM-2","CM-34","CSK-181","CV90","FAV-A","九五式轻战车 Ha-Go","悍马","陶悍马","猎豹 1A2 自行防空炮","LVT","M113","超级地狱猫","M270铁雨","M3A1 半履带车","M3A3 布雷德利","MV3 武装战术卡车","Sd.Kfz.234/2 美洲狮","Sd.Kfz.251 半履带车","SU-100 坦克歼击车","T-20 共青团员","ZBD-04A","ZBD-05","ZBL-08","ZLT-11","ZTD-05","ZTQ-15","BA-10 装甲车"};
    public static final String[] JET_NAMES = {"AV-8B","Camel","F-14","F-15E 攻击鹰","F-16C 战隼","F4U 海盗","F/A-18E 超级大黄蜂","J-10","J-11B","J-35","J-8B","JAS 39E","JF-17","Q-5","Su-24M"};
    public static final String[] HELI_NAMES = {};
    public static final String[] SPAA_NAMES = {"625E","罗兰3","2K22通古斯卡","乌拉尔-4320 ZU-23 自行高炮","五菱宏光ZU-23","ZSL-10 轮式装甲车","ZSU-23-4M"};
    public static final String[] MBT_IDS = {"amx56","amx56nato","challenger_ds","chinu","churchill_vii","comet","is2","jadtiger","kv1","kv2","leopard2a4","m10booker","m3stuart","m4a2","m4a2_105","m4a3e8f","m4sherman","markv","maus","merkava4m","pantherg_c","panzer4","pershing","sherman_firefly","strv103","t26b","t3476","t3485","t72b3","t80","t80b","tiger2h","tiger_h1","type3","type97","type97q","vt4b","ztz59a","ztz96a","ztz99a","ztz99ah"};
    public static final String[] SUPPORT_IDS = {"2s25m","2s38","aav7a1","bm13n","bmd4m","bmp3","brdm2","cm34","csk181","cv90","fav_a","hago","humvee","humveetow","l1a2","lvt","m113","m18_hellcat","m270","m3a1","m3a3","mv3_armed","sdkfz234_2","sdkfz251","su100","t20","zbd04a","zbd05","zbl08","zlt11","ztd05","ztq15","ba10"};
    public static final String[] JET_IDS = {"av8b","camel","f14","f15e","f16c","f4u","fa18e","j10","j11","j35","j8","jas39e","jf17","q5","su24m"};
    public static final String[] HELI_IDS = {};
    public static final String[] SPAA_IDS = {"625e","flarakpz1","tunguska","ural4320_zu23","wlhgzu23","zsl10","zsu234"};
    static {
        BR.put("2s25 章鱼", "10.0"); ID.put("2s25 章鱼", "dragonrise_reforge_ywzj:2s25m");
        BR.put("2S38", "10.0"); ID.put("2S38", "dragonrise_reforge_ywzj:2s38");
        BR.put("625E", "11.7"); ID.put("625E", "dragonrise_reforge_ywzj:625e");
        BR.put("AAV7A1 两栖突击车", "3.3"); ID.put("AAV7A1 两栖突击车", "dragonrise_reforge_ywzj:aav7a1");
        BR.put("AMX-56", "11.7"); ID.put("AMX-56", "dragonrise_reforge_ywzj:amx56");
        BR.put("AMX-56 勒克莱尔(NATO)", "11.7"); ID.put("AMX-56 勒克莱尔(NATO)", "dragonrise_reforge_ywzj:amx56nato");
        BR.put("AV-8B", "11.7"); ID.put("AV-8B", "dragonrise_reforge_ywzj:av8b");
        BR.put("BA-10 装甲车", "2.0"); ID.put("BA-10 装甲车", "dragonrise_reforge_ywzj:ba10");
        BR.put("BM-13N 喀秋莎", "2.0"); ID.put("BM-13N 喀秋莎", "dragonrise_reforge_ywzj:bm13n");
        BR.put("BMD-4M", "8.7"); ID.put("BMD-4M", "dragonrise_reforge_ywzj:bmd4m");
        BR.put("BMP-3", "8.7"); ID.put("BMP-3", "dragonrise_reforge_ywzj:bmp3");
        BR.put("BRDM-2", "5.0"); ID.put("BRDM-2", "dragonrise_reforge_ywzj:brdm2");
        BR.put("Camel", "1.0"); ID.put("Camel", "dragonrise_reforge_ywzj:camel");
        BR.put("挑战者DS 主战坦克", "11.0"); ID.put("挑战者DS 主战坦克", "dragonrise_reforge_ywzj:challenger_ds");
        BR.put("三式中战车 Chi-Nu", "2.3"); ID.put("三式中战车 Chi-Nu", "dragonrise_reforge_ywzj:chinu");
        BR.put("Churchill VII", "4.7"); ID.put("Churchill VII", "dragonrise_reforge_ywzj:churchill_vii");
        BR.put("CM-34", "8.3"); ID.put("CM-34", "dragonrise_reforge_ywzj:cm34");
        BR.put("Comet", "5.0"); ID.put("Comet", "dragonrise_reforge_ywzj:comet");
        BR.put("CSK-181", "2.0"); ID.put("CSK-181", "dragonrise_reforge_ywzj:csk181");
        BR.put("CV90", "9.3"); ID.put("CV90", "dragonrise_reforge_ywzj:cv90");
        BR.put("F-14", "12.3"); ID.put("F-14", "dragonrise_reforge_ywzj:f14");
        BR.put("F-15E 攻击鹰", "13.7"); ID.put("F-15E 攻击鹰", "dragonrise_reforge_ywzj:f15e");
        BR.put("F-16C 战隼", "13.7"); ID.put("F-16C 战隼", "dragonrise_reforge_ywzj:f16c");
        BR.put("F4U 海盗", "2.7"); ID.put("F4U 海盗", "dragonrise_reforge_ywzj:f4u");
        BR.put("F/A-18E 超级大黄蜂", "13.7"); ID.put("F/A-18E 超级大黄蜂", "dragonrise_reforge_ywzj:fa18e");
        BR.put("FAV-A", "1.0"); ID.put("FAV-A", "dragonrise_reforge_ywzj:fav_a");
        BR.put("罗兰3", "9.7"); ID.put("罗兰3", "dragonrise_reforge_ywzj:flarakpz1");
        BR.put("九五式轻战车 Ha-Go", "2.0"); ID.put("九五式轻战车 Ha-Go", "dragonrise_reforge_ywzj:hago");
        BR.put("悍马", "1.0"); ID.put("悍马", "dragonrise_reforge_ywzj:humvee");
        BR.put("陶悍马", "9.3"); ID.put("陶悍马", "dragonrise_reforge_ywzj:humveetow");
        BR.put("IS-2", "6.3"); ID.put("IS-2", "dragonrise_reforge_ywzj:is2");
        BR.put("J-10", "13.0"); ID.put("J-10", "dragonrise_reforge_ywzj:j10");
        BR.put("J-11B", "13.7"); ID.put("J-11B", "dragonrise_reforge_ywzj:j11");
        BR.put("J-35", "14.0"); ID.put("J-35", "dragonrise_reforge_ywzj:j35");
        BR.put("J-8B", "10.0"); ID.put("J-8B", "dragonrise_reforge_ywzj:j8");
        BR.put("猎虎 坦克歼击车", "6.7"); ID.put("猎虎 坦克歼击车", "dragonrise_reforge_ywzj:jadtiger");
        BR.put("JAS 39E", "13.7"); ID.put("JAS 39E", "dragonrise_reforge_ywzj:jas39e");
        BR.put("JF-17", "13.3"); ID.put("JF-17", "dragonrise_reforge_ywzj:jf17");
        BR.put("KV-1", "3.7"); ID.put("KV-1", "dragonrise_reforge_ywzj:kv1");
        BR.put("KV-2 重型坦克", "4.0"); ID.put("KV-2 重型坦克", "dragonrise_reforge_ywzj:kv2");
        BR.put("猎豹 1A2 自行防空炮", "9.7"); ID.put("猎豹 1A2 自行防空炮", "dragonrise_reforge_ywzj:l1a2");
        BR.put("豹2A4 主战坦克", "11.0"); ID.put("豹2A4 主战坦克", "dragonrise_reforge_ywzj:leopard2a4");
        BR.put("LVT", "1.3"); ID.put("LVT", "dragonrise_reforge_ywzj:lvt");
        BR.put("M10 布克", "9.3"); ID.put("M10 布克", "dragonrise_reforge_ywzj:m10booker");
        BR.put("M113", "3.0"); ID.put("M113", "dragonrise_reforge_ywzj:m113");
        BR.put("超级地狱猫", "5.0"); ID.put("超级地狱猫", "dragonrise_reforge_ywzj:m18_hellcat");
        BR.put("M270铁雨", "8.0"); ID.put("M270铁雨", "dragonrise_reforge_ywzj:m270");
        BR.put("M3A1 半履带车", "1.0"); ID.put("M3A1 半履带车", "dragonrise_reforge_ywzj:m3a1");
        BR.put("M3A3 布雷德利", "9.0"); ID.put("M3A3 布雷德利", "dragonrise_reforge_ywzj:m3a3");
        BR.put("M3斯图亚特", "1.0"); ID.put("M3斯图亚特", "dragonrise_reforge_ywzj:m3stuart");
        BR.put("M4A2 谢尔曼", "2.0"); ID.put("M4A2 谢尔曼", "dragonrise_reforge_ywzj:m4a2");
        BR.put("M4A2 (105mm)", "2.3"); ID.put("M4A2 (105mm)", "dragonrise_reforge_ywzj:m4a2_105");
        BR.put("M4A3E8 谢尔曼", "5.7"); ID.put("M4A3E8 谢尔曼", "dragonrise_reforge_ywzj:m4a3e8f");
        BR.put("M4 谢尔曼", "2.0"); ID.put("M4 谢尔曼", "dragonrise_reforge_ywzj:m4sherman");
        BR.put("马克5(雄性)", "1.0"); ID.put("马克5(雄性)", "dragonrise_reforge_ywzj:markv");
        BR.put("Maus", "7.7"); ID.put("Maus", "dragonrise_reforge_ywzj:maus");
        BR.put("梅卡瓦 Mk.4M", "12.0"); ID.put("梅卡瓦 Mk.4M", "dragonrise_reforge_ywzj:merkava4m");
        BR.put("MV3 武装战术卡车", "2.0"); ID.put("MV3 武装战术卡车", "dragonrise_reforge_ywzj:mv3_armed");
        BR.put("豹 G型", "5.7"); ID.put("豹 G型", "dragonrise_reforge_ywzj:pantherg_c");
        BR.put("Pz.Kpfw. IV", "2.0"); ID.put("Pz.Kpfw. IV", "dragonrise_reforge_ywzj:panzer4");
        BR.put("M26 Pershing", "6.0"); ID.put("M26 Pershing", "dragonrise_reforge_ywzj:pershing");
        BR.put("Q-5", "9.3"); ID.put("Q-5", "dragonrise_reforge_ywzj:q5");
        BR.put("Sd.Kfz.234/2 美洲狮", "3.0"); ID.put("Sd.Kfz.234/2 美洲狮", "dragonrise_reforge_ywzj:sdkfz234_2");
        BR.put("Sd.Kfz.251 半履带车", "1.3"); ID.put("Sd.Kfz.251 半履带车", "dragonrise_reforge_ywzj:sdkfz251");
        BR.put("谢尔曼 萤火虫", "5.7"); ID.put("谢尔曼 萤火虫", "dragonrise_reforge_ywzj:sherman_firefly");
        BR.put("Strv 103", "8.3"); ID.put("Strv 103", "dragonrise_reforge_ywzj:strv103");
        BR.put("SU-100 坦克歼击车", "6.0"); ID.put("SU-100 坦克歼击车", "dragonrise_reforge_ywzj:su100");
        BR.put("Su-24M", "11.7"); ID.put("Su-24M", "dragonrise_reforge_ywzj:su24m");
        BR.put("SYY-651", "12.0"); ID.put("SYY-651", "dragonrise_reforge_ywzj:syy651");
        BR.put("T-20 共青团员", "7.0"); ID.put("T-20 共青团员", "dragonrise_reforge_ywzj:t20");
        BR.put("T-26 1938型", "1.0"); ID.put("T-26 1938型", "dragonrise_reforge_ywzj:t26b");
        BR.put("T-34/76", "1.7"); ID.put("T-34/76", "dragonrise_reforge_ywzj:t3476");
        BR.put("T-34-85", "3.7"); ID.put("T-34-85", "dragonrise_reforge_ywzj:t3485");
        BR.put("T-72B3 主战坦克", "10.7"); ID.put("T-72B3 主战坦克", "dragonrise_reforge_ywzj:t72b3");
        BR.put("T-80BVM", "12.0"); ID.put("T-80BVM", "dragonrise_reforge_ywzj:t80");
        BR.put("T-80B", "10.7"); ID.put("T-80B", "dragonrise_reforge_ywzj:t80b");
        BR.put("虎王 H型", "6.7"); ID.put("虎王 H型", "dragonrise_reforge_ywzj:tiger2h");
        BR.put("Tiger H1", "5.3"); ID.put("Tiger H1", "dragonrise_reforge_ywzj:tiger_h1");
        BR.put("2K22通古斯卡", "11.0"); ID.put("2K22通古斯卡", "dragonrise_reforge_ywzj:tunguska");
        BR.put("特三式内火艇", "2.0"); ID.put("特三式内火艇", "dragonrise_reforge_ywzj:type3");
        BR.put("九五式战车", "1.7"); ID.put("九五式战车", "dragonrise_reforge_ywzj:type97");
        BR.put("九七式中战车", "1.7"); ID.put("九七式中战车", "dragonrise_reforge_ywzj:type97q");
        BR.put("乌拉尔-4320 ZU-23 自行高炮", "5.7"); ID.put("乌拉尔-4320 ZU-23 自行高炮", "dragonrise_reforge_ywzj:ural4320_zu23");
        BR.put("VT4B", "11.7"); ID.put("VT4B", "dragonrise_reforge_ywzj:vt4b");
        BR.put("五菱宏光ZU-23", "1.7"); ID.put("五菱宏光ZU-23", "dragonrise_reforge_ywzj:wlhgzu23");
        BR.put("ZBD-04A", "8.7"); ID.put("ZBD-04A", "dragonrise_reforge_ywzj:zbd04a");
        BR.put("ZBD-05", "8.3"); ID.put("ZBD-05", "dragonrise_reforge_ywzj:zbd05");
        BR.put("ZBL-08", "9.0"); ID.put("ZBL-08", "dragonrise_reforge_ywzj:zbl08");
        BR.put("ZLT-11", "9.3"); ID.put("ZLT-11", "dragonrise_reforge_ywzj:zlt11");
        BR.put("ZSL-10 轮式装甲车", "9.0"); ID.put("ZSL-10 轮式装甲车", "dragonrise_reforge_ywzj:zsl10");
        BR.put("ZSU-23-4M", "8.0"); ID.put("ZSU-23-4M", "dragonrise_reforge_ywzj:zsu234");
        BR.put("ZTD-05", "9.0"); ID.put("ZTD-05", "dragonrise_reforge_ywzj:ztd05");
        BR.put("ZTQ-15", "9.3"); ID.put("ZTQ-15", "dragonrise_reforge_ywzj:ztq15");
        BR.put("ZTZ-59A", "8.0"); ID.put("ZTZ-59A", "dragonrise_reforge_ywzj:ztz59a");
        BR.put("ZTZ-96A 主战坦克", "9.7"); ID.put("ZTZ-96A 主战坦克", "dragonrise_reforge_ywzj:ztz96a");
        BR.put("ZTZ-99A", "12.0"); ID.put("ZTZ-99A", "dragonrise_reforge_ywzj:ztz99a");
        BR.put("ZTZ-99AH 主战坦克", "11.7"); ID.put("ZTZ-99AH 主战坦克", "dragonrise_reforge_ywzj:ztz99ah");
    }
    public static String br(String n){return BR.get(n);}

    // 红方/轴心/苏中德日系（蓝方=北约/西方）
    private static final java.util.Set<String> RED_MBT = java.util.Set.of(
        "chinu","is2","jadtiger","kv1","kv2","maus","pantherg_c","panzer4","t26b","t3476","t3485",
        "t72b3","t80","t80b","tiger2h","tiger_h1","type3","type97","type97q","vt4b","ztz59a","ztz96a","ztz99a","ztz99ah");

    public static String pickMbtNear(double target, java.util.Random rnd) {
        return pickMbtNear(target, rnd, true);
    }

    public static String pickMbtNear(double target, java.util.Random rnd, boolean blue) {
        String best = null; double bd = 999;
        for (int i = 0; i < MBT_NAMES.length; i++) {
            String b = BR.get(MBT_NAMES[i]);
            if (b == null) continue;
            // 龙腾包里这两辆车只配了机枪、没有主炮，AI 选到就只会打机枪，因此排除出 AI 池（科技树仍可选）
            if ("m3stuart".equals(MBT_IDS[i]) || "type3".equals(MBT_IDS[i])) continue;
            boolean isRed = RED_MBT.contains(MBT_IDS[i]);
            if (blue == isRed) continue;   // 蓝方只出北约，红方只出苏/中/德/日
            double v = Double.parseDouble(b);
            double d = Math.abs(v - target);
            if (d < bd) { bd = d; best = MBT_IDS[i]; }
            if (d <= 1.001 && rnd.nextInt(4) == 0) best = MBT_IDS[i];
        }
        return best == null ? (blue ? "rvp:m1a2sep" : "rvp:t90m") : "dragonrise_reforge_ywzj:" + best;
    }

    public static String id(String n){return ID.get(n);}
    public static void append(String[][][] names,String[][][] subs,net.minecraft.resources.ResourceLocation[][][] icons){
        names[0][0]=cat(names[0][0],MBT_NAMES);names[0][1]=cat(names[0][1],SPAA_NAMES);names[0][2]=cat(names[0][2],SUPPORT_NAMES);
        names[1][0]=cat(names[1][0],JET_NAMES);names[1][1]=cat(names[1][1],HELI_NAMES);
        subs[0][0]=cat(subs[0][0],fill(MBT_NAMES.length,"主战坦克"));subs[0][1]=cat(subs[0][1],fill(SPAA_NAMES.length,"防空"));subs[0][2]=cat(subs[0][2],fill(SUPPORT_NAMES.length,"支援车"));
        subs[1][0]=cat(subs[1][0],fill(JET_NAMES.length,"战斗机"));subs[1][1]=cat(subs[1][1],fill(HELI_NAMES.length,"直升机"));
        icons[0][0]=cat(icons[0][0],icons(MBT_IDS));icons[0][1]=cat(icons[0][1],icons(SPAA_IDS));icons[0][2]=cat(icons[0][2],icons(SUPPORT_IDS));
        icons[1][0]=cat(icons[1][0],icons(JET_IDS));icons[1][1]=cat(icons[1][1],icons(HELI_IDS));
    }
    private static String[] cat(String[] a,String[] b){var r=java.util.Arrays.copyOf(a,a.length+b.length);System.arraycopy(b,0,r,a.length,b.length);return r;}
    private static net.minecraft.resources.ResourceLocation[] cat(net.minecraft.resources.ResourceLocation[] a,net.minecraft.resources.ResourceLocation[] b){var r=java.util.Arrays.copyOf(a,a.length+b.length);System.arraycopy(b,0,r,a.length,b.length);return r;}
    private static String[] fill(int n,String v){var a=new String[n];java.util.Arrays.fill(a,v);return a;}
    private static net.minecraft.resources.ResourceLocation[] icons(String[] ids){var a=new net.minecraft.resources.ResourceLocation[ids.length];for(int i=0;i<ids.length;i++)a[i]=new net.minecraft.resources.ResourceLocation("dragonrise_reforge_ywzj","textures/slot/"+ids[i]+".png");return a;}
}