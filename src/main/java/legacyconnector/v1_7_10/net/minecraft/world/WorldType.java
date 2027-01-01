package legacyconnector.v1_7_10.net.minecraft.world;

import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayer;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayerBiome;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayerBiomeEdge;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayerZoom;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager;

/**
 * 1.7.10 world type. Mods register their own (Biomes O' Plenty's "BIOMESOP") to supply a biome layer through
 * {@link #getBiomeLayer}; Legacy Connector uses the registered mod world type's layers to place legacy biomes.
 */
public class WorldType {
    /** Forge removed final: the table grows by 16 when full (see {@link #getNextID}). */
    public static WorldType[] worldTypes = new WorldType[16];
    public static final WorldType DEFAULT = new WorldType(0, "default", 1).setVersioned();
    public static final WorldType FLAT = new WorldType(1, "flat", 0);
    public static final WorldType LARGE_BIOMES = new WorldType(2, "largeBiomes", 0);
    public static final WorldType AMPLIFIED = new WorldType(3, "amplified", 0).setNotificationData();
    public static final WorldType DEFAULT_1_1 = new WorldType(8, "default_1_1", 0).setCanBeCreated(false);

    /** The terrain generator of worlds of this type (Forge: vanilla's overworld generator unless a mod type overrides it). */
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider getChunkGenerator(World world, String generatorOptions) {
        return new legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderGenerate(world, world.getSeed(), true);
    }

    /** Modern id of the legacy mod that registered this world type (null for vanilla types). */
    public final String mcc$owner;
    /** Before 1.7: the type's own list of biomes ({@code TypeBiomes}); null while it has none. */
    public BiomeGenBase[] mcc$biomes;
    private final int worldTypeId;
    private final String worldType;
    private final int generatorVersion;
    private boolean canBeCreated = true;
    private boolean isWorldTypeVersioned;
    private boolean hasNotificationData;

    /** 1.6.4 and earlier: a mod world type takes its own id (the id is only a slot of the table here, so a taken or out-of-range one moves to the next free). */
    protected WorldType(int id, String name) {
        this(id >= 0 && id < worldTypes.length && worldTypes[id] == null ? id : getNextID(), name, 0, mcc$activeMod());
        this.mcc$biomes = org.kylebeep.legacyconnector.v1_6_4.bridge.TypeBiomes.BASE_12;
    }

    /** Vanilla types (no owner, even when this class is first loaded while a legacy mod is initialising). */
    private WorldType(int id, String name, int version) {
        this(id, name, version, null);
    }

    private WorldType(int id, String name, int version, String owner) {
        this.worldType = name;
        this.generatorVersion = version;
        this.worldTypeId = id;
        this.mcc$owner = owner;
        worldTypes[id] = this;
    }

    /** Forge: mod world types take the next free id. */
    public WorldType(String name) {
        this(getNextID(), name, 0, mcc$activeMod());
    }

    private static String mcc$activeMod() {
        var owner = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
        return owner == null ? "legacyconnector" : owner.record().modernId;
    }

    /** Forge 1.7.10: the next free id, growing the table by 16 when it is full (mods build world types at run time too: Alfheim's Niflheim one per world). */
    public static synchronized int getNextID() {
        for (int i = 0; i < worldTypes.length; i++) if (worldTypes[i] == null) return i;
        int old = worldTypes.length;
        worldTypes = java.util.Arrays.copyOf(worldTypes, old + 16);
        return old;
    }

    /** Id of the world preset generated for a mod's world type. */
    public net.minecraft.resources.ResourceLocation mcc$presetId() {
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(mcc$owner == null ? "legacyconnector" : mcc$owner,
                org.kylebeep.legacyconnector.core.Ids.normalizePath(worldType).replace('/', '_'));
    }

    /** Whether a mod made a type at all. */
    public static boolean mcc$anyOfMods() {
        for (WorldType t : worldTypes) if (t != null && t.mcc$owner != null) return true;
        return false;
    }

    /** The type of the world the client's {@code level} is of: what its server calls it, as 1.7.10's join packet did. */
    public static WorldType mcc$onClient(net.minecraft.world.level.Level level) {
        String name = org.kylebeep.legacyconnector.core.worldgen.ToldWorldType.name("1.7.10", level);
        if (name == null) return org.kylebeep.legacyconnector.core.worldgen.ToldWorldType.flat(level) ? FLAT : DEFAULT; // a server without the layer
        WorldType type = parseWorldType(name);
        return type == null ? DEFAULT : type;
    }

    public String getWorldTypeName() {
        return worldType;
    }

    public String getTranslateName() {
        return "generator." + worldType;
    }

    public String func_151359_c() {
        return getTranslateName() + ".info";
    }

    public int getGeneratorVersion() {
        return generatorVersion;
    }

    public WorldType getWorldTypeForGeneratorVersion(int version) {
        return this == DEFAULT && version == 0 ? DEFAULT_1_1 : this;
    }

    public WorldType setCanBeCreated(boolean enable) {
        this.canBeCreated = enable;
        return this;
    }

    public boolean getCanBeCreated() {
        return canBeCreated;
    }

    public WorldType setVersioned() {
        this.isWorldTypeVersioned = true;
        return this;
    }

    public boolean isVersioned() {
        return isWorldTypeVersioned;
    }

    public WorldType setNotificationData() {
        this.hasNotificationData = true;
        return this;
    }

    public boolean showWorldInfoNotice() {
        return hasNotificationData;
    }

    public int getWorldTypeID() {
        return worldTypeId;
    }

    public static WorldType parseWorldType(String name) {
        for (WorldType t : worldTypes) if (t != null && t.worldType.equalsIgnoreCase(name)) return t;
        return null;
    }

    // Forge additions

    public WorldChunkManager getChunkManager(World world) {
        if (this == FLAT) {
            var flat = legacyconnector.v1_7_10.net.minecraft.world.gen.FlatGeneratorInfo.createFlatGeneratorFromString(world.getWorldInfo().getGeneratorOptions());
            return new legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManagerHell(legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.getBiome(flat.getBiome()), 0.5F);
        }
        return new WorldChunkManager(world);
    }

    public int getMinimumSpawnHeight(World world) {
        return this == FLAT ? 4 : 64;
    }

    public double getHorizon(World world) {
        return this == FLAT ? 0.0D : 63.0D;
    }

    public boolean hasVoidParticles(boolean flag) {
        if (this == FLAT || flag) return false;
        var site = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.VOID_PARTICLES; // coremod place: the constant a hook answers instead
        if (!site.listed() || !site.active()) return true;
        Object[] answer = site.answer();
        return answer == null || !Boolean.FALSE.equals(answer[0]);
    }

    public double voidFadeMagnitude() {
        return this == FLAT ? 1.0D : 0.03125D;
    }

    public boolean handleSlimeSpawnReduction(java.util.Random random, World world) {
        return this == FLAT && random.nextInt(4) != 1;
    }

    public int getSpawnFuzz() {
        return 20;
    }

    /** The create-world screen's "customize" button of a customizable type. (The game's own superflat type has the modern screen.) */
    public void onCustomizeButton(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc, legacyconnector.v1_7_10.net.minecraft.client.gui.GuiCreateWorld guiCreateWorld) {
    }

    /** Forge: a world of the type is about to be made from the create-world screen. */
    public void onGUICreateWorldPress() {
    }

    public boolean isCustomizable() {
        return this == FLAT;
    }

    public float getCloudHeight() {
        return 128.0F;
    }

    public void addNewBiome(BiomeGenBase biome) {
        BiomeManager.addBiome(BiomeManager.BiomeType.WARM, new BiomeManager.BiomeEntry(biome, 10));
    }

    public void removeBiome(BiomeGenBase biome) {
        BiomeManager.mcc$notInDesert(biome);
        for (BiomeManager.BiomeType type : BiomeManager.BiomeType.values()) {
            for (BiomeManager.BiomeEntry entry : BiomeManager.getBiomes(type)) {
                if (entry.biome == biome) BiomeManager.removeBiome(type, entry);
            }
        }
    }

    /** Biome selection on top of the land/climate layers; mods return their own layer chain here. */
    public GenLayer getBiomeLayer(long seed, GenLayer parent) {
        GenLayer ret = new GenLayerBiome(200L, parent, this);
        ret = GenLayerZoom.magnify(1000L, ret, 2);
        return new GenLayerBiomeEdge(1000L, ret);
    }

    @Override
    public String toString() {
        return "LegacyWorldType{" + worldType + "}";
    }
}
