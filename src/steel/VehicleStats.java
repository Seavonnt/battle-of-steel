package steel.client;

import java.util.HashMap;
import java.util.Map;

/** 从 RVP 载具 JSON 生成的数据卡。 */
public final class VehicleStats {
    private static final Map<String,String[]> S = new HashMap<>();
    static {
        S.put("M1A2 SEPv2", new String[]{"战斗全重    65.5 t", "耐久        1200", "最大速度    50 km/h", "乘员        2 人", "主要武器    rvp:m1a2sep m829a2 / rvp:m1a2sep m829a4 / rvp:m1a2sep lahat"});
        S.put("M1A1 HC", new String[]{"战斗全重    62.7 t", "耐久        1200", "最大速度    50 km/h", "乘员        2 人", "主要武器    rvp:m1a2sep m829a2 / rvp:m1a2sep m829a4 / rvp:m1a2sep lahat"});
        S.put("艾布拉姆斯X", new String[]{"战斗全重    55.0 t", "耐久        1200", "最大速度    50 km/h", "乘员        2 人", "主要武器    rvp:mbt 762 / rvp:abramsx xm914 / rvp:call fire strike nato"});
        S.put("T-90M", new String[]{"战斗全重    48.0 t", "耐久        1200", "最大速度    50 km/h", "乘员        2 人", "主要武器    rvp:t90m 3bm59 / rvp:t90m 9m119m1 / rvp:t90m 3of26"});
        S.put("ZTZ100", new String[]{"战斗全重    45.0 t", "耐久        1200", "最大速度    50 km/h", "乘员        2 人", "主要武器    rvp:mbt 762 / rvp:mbt 127 / rvp:call fire strike cn"});
        S.put("VT4A1", new String[]{"战斗全重    52.0 t", "耐久        1200", "最大速度    50 km/h", "乘员        2 人", "主要武器    rvp:vt4 dtc10 / rvp:vt4 gp125 / rvp:vt4 bts8"});
        S.put("LAV-AD", new String[]{"战斗全重    13.4 t", "耐久        800", "最大速度    60 km/h", "乘员        1 人", "主要武器    rvp:lavad gau12 / rvp:lavad hydra70 / rvp:lavad fim92"});
        S.put("铠甲-S1SM", new String[]{"战斗全重    35.0 t", "耐久        800", "最大速度    50 km/h", "乘员        1 人", "主要武器    rvp:ps1 2a38 / rvp:ps1 2a38 he / rvp:ps1 tkb1055"});
        S.put("山毛榉-M3", new String[]{"战斗全重    35.0 t", "耐久        800", "最大速度    50 km/h", "乘员        1 人", "主要武器    rvp:bukm3 9m317m / rvp:bukm3 9m317ma"});
        S.put("CS/SA-5", new String[]{"战斗全重    20.0 t", "耐久        800", "最大速度    60 km/h", "乘员        1 人", "主要武器    rvp:cssa5 ahead / rvp:cssa5 hq13 / rvp:cssa5 hq13 saclos ir"});
        S.put("M1 AGDS", new String[]{"战斗全重    63.0 t", "耐久        1000", "最大速度    50 km/h", "乘员        1 人", "主要武器    rvp:m1agds kda35 / rvp:m1agds kda35 he / rvp:m1agds mim146"});
        S.put("BMPT-72", new String[]{"战斗全重    50.0 t", "耐久        1000", "最大速度    50 km/h", "乘员        1 人", "主要武器    rvp:bmpt 2a42 / rvp:bmpt 2a42 he / rvp:bmpt 9m120 1"});
        S.put("ZBL-08A", new String[]{"战斗全重    22.0 t", "耐久        900", "最大速度    60 km/h", "乘员        2 人", "主要武器    rvp:zbl08a apfsds / rvp:zbl08a bts10 / rvp:zbl08a hei"});
        S.put("LAV-25", new String[]{"战斗全重    12.8 t", "耐久        900", "最大速度    60 km/h", "乘员        2 人", "主要武器    rvp:lav25 apfsds / rvp:lav25 pele / rvp:lav25 hei"});
        S.put("龙吼卫", new String[]{"战斗全重    2.5 t", "耐久        100", "最大速度    36 km/h", "乘员        1 人", "主要武器    rvp:mbt 762 / rvp:rawr agl"});
        S.put("96L6 雷达车", new String[]{"战斗全重    30.0 t", "耐久        800", "最大速度    50 km/h", "乘员        1 人"});
        S.put("歼-16 潜龙", new String[]{"战斗全重    21.6 t", "耐久        500", "实用升限    1024 m", "乘员        2 人", "主要武器    rvp:gsh 30 1 / rvp:gsh 30 1 he / rvp:pl 12"});
        S.put("歼-20A 威龙", new String[]{"战斗全重    19.4 t", "耐久        500", "实用升限    1024 m", "乘员        1 人", "主要武器    rvp:j20a targeting pod block / rvp:j20a pl15 / rvp:j20a pl10"});
        S.put("歼-10C 猛龙", new String[]{"战斗全重    9.8 t", "耐久        500", "实用升限    1024 m", "乘员        1 人", "主要武器    rvp:j10c gsh 23 / rvp:j10c gsh 23 he / rvp:pl 12"});
        S.put("J-15T 飞鲨", new String[]{"战斗全重    17.5 t", "耐久        500", "实用升限    1024 m", "乘员        1 人", "主要武器    rvp:gsh 30 1 / rvp:gsh 30 1 he / rvp:pl 12"});
        S.put("F-22A 猛禽", new String[]{"战斗全重    19.7 t", "耐久        500", "实用升限    1024 m", "乘员        1 人", "主要武器    rvp:f22a m61a1 / rvp:f22a m61a1 he / rvp:f22a aim9m"});
        S.put("F-14D 超级雄猫", new String[]{"战斗全重    19.8 t", "耐久        500", "实用升限    1024 m", "乘员        1 人", "主要武器    rvp:f14d m61a1 / rvp:f14d m61a1 he / rvp:f14d aim54c"});
        S.put("F-14A 波斯猫", new String[]{"战斗全重    19.8 t", "耐久        500", "实用升限    1024 m", "乘员        1 人", "主要武器    rvp:f14d m61a1 / rvp:f14d m61a1 he / rvp:f14a iriaf aim23b"});
        S.put("阵风C F.3R", new String[]{"战斗全重    10.0 t", "耐久        500", "实用升限    1024 m", "乘员        1 人", "主要武器    rvp:rafale m791 / rvp:rafale m791 he / rvp:rafale mica em"});
        S.put("EA-18G 咆哮者", new String[]{"战斗全重    14.6 t", "耐久        500", "实用升限    1024 m", "乘员        2 人", "主要武器    rvp:ea18g m61a1 / rvp:ea18g m61a1 he / rvp:ea18g targeting pod block"});
        S.put("歼-16D", new String[]{"战斗全重    21.6 t", "耐久        500", "实用升限    1024 m", "乘员        2 人", "主要武器    rvp:j16d targeting pod block / rvp:call fire strike cn air / rvp:j16d pl10"});
        S.put("AH-1Z 武装直升机", new String[]{"战斗全重    5.6 t", "耐久        400", "最大速度    108 km/h", "乘员        2 人", "主要武器    rvp:ah1z m197 / rvp:ah1z apkws / rvp:ah1z mpsm"});
        S.put("MI-28NE 夜间猎人", new String[]{"战斗全重    8.2 t", "耐久        500", "最大速度    108 km/h", "乘员        2 人", "主要武器    rvp:mi28 2a42 / rvp:mi28 s13 / rvp:mi28 s8ko"});
        S.put("直-10 武装直升机", new String[]{"战斗全重    5.1 t", "耐久        400", "最大速度    108 km/h", "乘员        2 人", "主要武器    rvp:z10 23l / rvp:z10 fs70b / rvp:z10 fs70a"});
        S.put("AH-64E 阿帕奇", new String[]{"战斗全重    5.2 t", "耐久        500", "最大速度    108 km/h", "乘员        2 人", "主要武器    rvp:ah64 m230 / rvp:ah64 agm179 ir / rvp:ah64 agm179 arh"});
        S.put("DDG-51 阿利·伯克", new String[]{"战斗全重    8700.0 t", "耐久        15000", "最大速度    54 km/h", "乘员        5 人", "主要武器    rvp:ddg51 mk15 / rvp:ddg51 mk45 / rvp:ddg51 rgm84 stbd"});
        S.put("052D 昆明号", new String[]{"战斗全重    7000.0 t", "耐久        12500", "最大速度    54 km/h", "乘员        4 人", "主要武器    rvp:052d hpj12 / rvp:052d hq10 / rvp:052d hpj38"});
    }
    public static String[] lines(String name) {
        return S.getOrDefault(name, new String[]{"数据", "来自 RVP 载具包"});
    }
    private VehicleStats() {}
}
