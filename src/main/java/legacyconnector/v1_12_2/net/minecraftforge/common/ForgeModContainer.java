package legacyconnector.v1_12_2.net.minecraftforge.common;

import java.io.File;
import legacyconnector.v1_12_2.net.minecraftforge.common.config.Configuration;

/** Forge's own mod container: its configuration and the public settings mods read. */
public class ForgeModContainer extends legacyconnector.v1_12_2.net.minecraftforge.fml.common.DummyModContainer
        implements legacyconnector.v1_12_2.net.minecraftforge.fml.common.WorldAccessContainer {
    public static boolean fullBoundingBoxLadders = false;
    public static double zombieSummonBaseChance = 0.1D;
    /** The chance a spawned zombie is a baby (the game spawns its zombies by its own rule; this is the value mods read). */
    public static float zombieBabyChance = 0.05F;
    public static boolean replaceVanillaBucketModel = true;
    public static boolean forgeLightPipelineEnabled = true;
    public static boolean selectiveResourceReloadEnabled = false;
    public static boolean disableStairSlabCulling = false;
    public static boolean alwaysSetupTerrainOffThread = false;
    /** Forge's config: its own (faster) cloud drawing instead of the game's, on by default; the game draws its clouds itself, this is the value mods read. */
    public static boolean forgeCloudsEnabled = true;
    public static int clumpingThreshold = 64;
    public static boolean removeErroringEntities = false;
    public static boolean removeErroringTileEntities = false;
    public static boolean fixVanillaCascading = false;
    public static boolean shouldSortRecipies = true;
    public static boolean disableVersionCheck = true;
    public static boolean logCascadingWorldGeneration = true;
    public static boolean zoomInMissingModelTextInGui = false;
    /** Forge config: whether items may render at full brightness through their model's emissive quads. */
    public static boolean allowEmissiveItems = true;

    /** The grass/foliage colour blend radii the video settings offered. */
    public static int[] blendRanges = {2, 4, 6, 8, 10, 12, 14};

    /** Phantom field: reads go to {@link #mcc$get$universalBucket} (made on first use). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraftforge.fluids.UniversalBucket universalBucket;
    private static legacyconnector.v1_12_2.net.minecraftforge.fluids.UniversalBucket mcc$universalBucket;

    /**
     * Forge's universal bucket: mods pass it to {@code UniversalBucket.getFilledBucket} (a vanilla bucket for water and lava) and compare
     * stacks' items against it. The legacy registry exposes it without registering a modern item.
     */
    public static synchronized legacyconnector.v1_12_2.net.minecraftforge.fluids.UniversalBucket mcc$get$universalBucket(ForgeModContainer container) {
        if (mcc$universalBucket == null) {
            // Its stacks become the modern bucket of the fluid in their tag (FluidBridge1122).
            mcc$universalBucket = new legacyconnector.v1_12_2.net.minecraftforge.fluids.UniversalBucket();
            mcc$universalBucket.setUnlocalizedName("forge.bucketFilled");
            org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.put("en_us", "item.forge.bucketFilled.name", "%s Bucket"); // Forge's own words
            mcc$universalBucket.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("forge", "bucketfilled"));
        }
        return mcc$universalBucket;
    }

    /** Forge's config: the ticks a dimension waits on the list before it is unloaded ({@code DimensionManager.unloadWorld}). */
    public static int dimensionUnloadQueueDelay = 0;

    private static Configuration config;

    static {
        try {
            dimensionUnloadQueueDelay = getConfig().get(Configuration.CATEGORY_GENERAL, "dimensionUnloadQueueDelay", 0).getInt(0);
        } catch (RuntimeException | LinkageError e) {
            // no config folder (tools, tests): Forge's default
        }
    }
    private static volatile ForgeModContainer instance;

    public ForgeModContainer() {
        super(mcc$metadata());
    }

    private static legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModMetadata mcc$metadata() {
        var md = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModMetadata();
        md.modId = "forge";
        md.name = "Minecraft Forge";
        md.version = "14.23.5.2860";
        return md;
    }

    /** Forge's own container (mods read its version and settings through it). */
    public static ForgeModContainer getInstance() {
        if (instance == null) {
            synchronized (ForgeModContainer.class) {
                if (instance == null) instance = new ForgeModContainer();
            }
        }
        return instance;
    }

    public static synchronized Configuration getConfig() {
        if (config == null) config = new Configuration(new File(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().toFile(), "forge.cfg"));
        return config;
    }

    /** Forge's own entry of level.dat: the game keeps what Forge kept there (dimensions, fluids, tickets), so it has nothing to add. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound getDataForWriting(legacyconnector.v1_12_2.net.minecraft.world.storage.SaveHandler handler,
            legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo info) {
        return new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
    }

    @Override
    public void readData(legacyconnector.v1_12_2.net.minecraft.world.storage.SaveHandler handler, legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo info,
            java.util.Map<String, legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase> propertyMap, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
    }
}
