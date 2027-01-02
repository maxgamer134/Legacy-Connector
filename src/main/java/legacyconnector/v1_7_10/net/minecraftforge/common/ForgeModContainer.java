package legacyconnector.v1_7_10.net.minecraftforge.common;

/** Forge's own settings that mods read. */
public class ForgeModContainer extends legacyconnector.v1_7_10.cpw.mods.fml.common.DummyModContainer
        implements legacyconnector.v1_7_10.cpw.mods.fml.common.WorldAccessContainer {
    public ForgeModContainer() {
        getMetadata().modId = "Forge";
        getMetadata().name = "Minecraft Forge";
        getMetadata().version = "10.13.4.1614";
    }

    /** Biome blend range of the sky colour by render distance: Forge 1.7.10's table for 2 to 34 (its class initializer). */
    public static int[] blendRanges = {2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 32, 34};
    public static float zombieBabyChance = 0.05F;
    /** Chance a zombie summons help (Forge default 0.1; ZombieEvent.SummonAidEvent). */
    public static double zombieSummonBaseChance = 0.1D;
    /** Number of orbs the experience-orb clumping merges at most (Forge default 40). */
    public static int clumpingThreshold = 40;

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

    /** Forge's own entry of level.dat: the game keeps what Forge kept there (dimensions, fluids, tickets), so it has nothing to add. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound getDataForWriting(legacyconnector.v1_7_10.net.minecraft.world.storage.SaveHandler handler,
            legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo info) {
        return new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
    }

    @Override
    public void readData(legacyconnector.v1_7_10.net.minecraft.world.storage.SaveHandler handler, legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo info,
            java.util.Map<String, legacyconnector.v1_7_10.net.minecraft.nbt.NBTBase> propertyMap, legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
    }
}
