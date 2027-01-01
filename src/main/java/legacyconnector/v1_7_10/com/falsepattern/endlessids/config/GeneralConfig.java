package legacyconnector.v1_7_10.com.falsepattern.endlessids.config;

/** EndlessIDs' settings with their default values, for the mods that ask which limits are raised. */
public class GeneralConfig {
    public static boolean catchUnregisteredBlocks = false;
    public static boolean removeInvalidBlocks = false;
    public static boolean extendBiome = true;
    public static boolean extendBlockItem = true;
    public static boolean extendDataWatcher = true;
    public static boolean extendEnchantment = true;
    public static boolean extendPotion = true;
    public static boolean extendEntity = true;
    public static boolean enableRegistryPerformanceTweak = true;
    public static boolean extendRedstone = false;
    public static int maxRedstone = 15;
    public static int extraBlockIDBits = 3;
    public static int extraItemIDBits = 1;
    public static boolean biomeConflictAvoidancePlaceholders = false;
}
