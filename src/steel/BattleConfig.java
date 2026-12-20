package steel.client;

/** 机库/出生选择与服务端开局共享的选择。 */
public final class BattleConfig {
    public static final String[] QUEUE_IDS = {
        "rvp:m1a2sep", "rvp:t90m", "rvp_asia:ztz99b", "rvp_eu:t84bm", "rvp:ztz100"
    };
    public static int lineupIndex = 0;
    public static String vehicleId = QUEUE_IDS[0];
    public static double spawnX = 1000.5;
    public static double spawnY = 140.0;
    public static double spawnZ = 1000.5;
    private BattleConfig() {}
}
