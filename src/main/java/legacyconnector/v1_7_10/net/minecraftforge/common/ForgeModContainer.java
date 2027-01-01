package legacyconnector.v1_7_10.net.minecraftforge.common;

/** Forge's own settings that mods read. */
public class ForgeModContainer {
    /** Biome blend range of the sky colour by render distance: Forge 1.7.10's table for 2 to 34 (its class initializer). */
    public static int[] blendRanges = {2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 32, 34};
    public static float zombieBabyChance = 0.05F;
    /** Chance a zombie summons help (Forge default 0.1; ZombieEvent.SummonAidEvent). */
    public static double zombieSummonBaseChance = 0.1D;
    /** Number of orbs the experience-orb clumping merges at most (Forge default 64). */
    public static int clumpingThreshold = 64;

    private static legacyconnector.v1_7_10.net.minecraftforge.common.config.Configuration mcc$config;

    /** Forge's own configuration (forge.cfg); held in memory, its settings are the fields above. */
    public static synchronized legacyconnector.v1_7_10.net.minecraftforge.common.config.Configuration getConfig() {
        if (mcc$config == null) mcc$config = new legacyconnector.v1_7_10.net.minecraftforge.common.config.Configuration();
        return mcc$config;
    }
    public static boolean removeErroringEntities = false;
    public static boolean removeErroringTileEntities = false;
    public static boolean fullBoundingBoxLadders = false;
    /** Forge config "sortRecipies": sort shaped recipes before shapeless ones in the recipe list. */
    public static boolean shouldSortRecipies = true;
}
