package legacyconnector.v1_12_2.net.minecraft.world.biome;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import org.kylebeep.legacyconnector.util.Declared;

/** 1.12.2 biome: its properties, surface blocks, decorator and spawn lists (mod biomes are data for the legacy world generators). */
public class Biome extends IForgeRegistryEntry.Impl<Biome> {
    public static final legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespaced<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, Biome> REGISTRY =
            org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.view(org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BIOMES, null);

    /**
     * 1.11.2: the biomes the "Adventuring Time" achievement asks a player to visit (1.12 turned it into the adventuring_time advancement,
     * with the same 36 biomes); mods compared a player's explored biomes with it. Filled with the vanilla biomes on first use (they are
     * wrapped when the registry is first read), mods may add their own.
     */
    public static final java.util.Set<Biome> EXPLORATION_BIOMES_LIST = new ExplorationBiomes();

    /** {@link #EXPLORATION_BIOMES_LIST}: filled once every vanilla exploration biome resolves (a named class: anonymous ones are numbered). */
    private static final class ExplorationBiomes extends java.util.AbstractSet<Biome> {
        private final java.util.Set<Biome> set = java.util.concurrent.ConcurrentHashMap.newKeySet();
        private volatile boolean filled;

        private java.util.Set<Biome> set() {
            if (!filled) {
                synchronized (this) {
                    if (!filled) {
                        int found = 0;
                        for (String name : EXPLORATION_NAMES) {
                            Biome b = REGISTRY.getObject(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", name));
                            if (b != null) {
                                set.add(b);
                                found++;
                            }
                        }
                        filled = found == EXPLORATION_NAMES.length;
                    }
                }
            }
            return set;
        }

        @Override
        public java.util.Iterator<Biome> iterator() {
            return set().iterator();
        }

        @Override
        public int size() {
            return set().size();
        }

        @Override
        public boolean add(Biome biome) {
            return set().add(biome);
        }

        @Override
        public boolean contains(Object o) {
            return set().contains(o);
        }

        @Override
        public boolean remove(Object o) {
            return set().remove(o);
        }
    }

    /** The 1.12 registry names of the exploration biomes (read from 1.11.2's Biome class; the 1.12.2 adventuring_time advancement lists the same). */
    private static final String[] EXPLORATION_NAMES = {"ocean", "plains", "desert", "extreme_hills", "forest", "taiga", "swampland", "river",
            "frozen_river", "ice_flats", "ice_mountains", "mushroom_island", "mushroom_island_shore", "beaches", "desert_hills", "forest_hills",
            "taiga_hills", "jungle", "jungle_hills", "jungle_edge", "deep_ocean", "stone_beach", "cold_beach", "birch_forest", "birch_forest_hills",
            "roofed_forest", "taiga_cold", "taiga_cold_hills", "redwood_taiga", "redwood_taiga_hills", "extreme_hills_with_trees", "savanna",
            "savanna_rock", "mesa", "mesa_rock", "mesa_clear_rock"};

    private String biomeName;
    private float baseHeight;
    private float heightVariation;
    private float temperature;
    private float rainfall;
    private int waterColor;
    private boolean enableSnow;
    private boolean enableRain;
    public IBlockState topBlock;
    public IBlockState fillerBlock;
    public BiomeDecorator decorator;
    protected List<SpawnListEntry> spawnableMonsterList = new ArrayList<>();
    protected List<SpawnListEntry> spawnableCreatureList = new ArrayList<>();
    protected List<SpawnListEntry> spawnableWaterCreatureList = new ArrayList<>();
    protected List<SpawnListEntry> spawnableCaveCreatureList = new ArrayList<>();
    /** Not an EnumMap: EnumHelper.addCreatureType appends constants after the map was built (AVP), which an EnumMap rejects with an index error. */
    private final Map<EnumCreatureType, List<SpawnListEntry>> spawnLists = new java.util.concurrent.ConcurrentHashMap<>();
    private final String baseBiomeRegName;
    /** Forge: the flowers bonemeal and the decorator pick from. */
    protected List<Object> flowers = new ArrayList<>();

    protected static final IBlockState STONE = mcc$state("stone");
    protected static final IBlockState AIR = mcc$state("air");
    protected static final IBlockState BEDROCK = mcc$state("bedrock");
    protected static final IBlockState GRAVEL = mcc$state("gravel");
    protected static final IBlockState RED_SANDSTONE = mcc$state("red_sandstone");
    protected static final IBlockState SANDSTONE = mcc$state("sandstone");
    protected static final IBlockState ICE = mcc$state("ice");
    protected static final IBlockState WATER = mcc$state("water");
    protected static final legacyconnector.v1_12_2.net.minecraft.world.gen.NoiseGeneratorPerlin TEMPERATURE_NOISE =
            new legacyconnector.v1_12_2.net.minecraft.world.gen.NoiseGeneratorPerlin(new java.util.Random(1234L), 1);
    protected static final legacyconnector.v1_12_2.net.minecraft.world.gen.NoiseGeneratorPerlin GRASS_COLOR_NOISE =
            new legacyconnector.v1_12_2.net.minecraft.world.gen.NoiseGeneratorPerlin(new java.util.Random(2345L), 1);

    /** The block of {@code Blocks} by its 1.12 name: mods compare a biome's blocks with the constants ({@code Vanilla1122.blockByName} makes a new object). */
    static legacyconnector.v1_12_2.net.minecraft.block.Block mcc$block(String name) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BLOCKS.find(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", name));
    }

    /** A vanilla block's default state by its 1.12 name (air when it cannot be made yet). */
    private static IBlockState mcc$state(String name) {
        try {
            var block = mcc$block(name);
            if (block != null) return block.getDefaultState();
        } catch (RuntimeException | LinkageError e) {
            // below
        }
        try {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** 1.8's {@code BiomeGenBase(int id)}: the biome starts unnamed and the mod's setters fill it in (the numeric id is not kept: registration is by name). */
    public Biome(int id) {
        this(id, true);
    }

    /** 1.8's constructor claimed the numeric id ({@code biomeList[id] = this}); getBiomeForId and getIdForBiome answer it. */
    public Biome(int id, boolean register) {
        this(new BiomeProperties("Unnamed"));
        this.mcc$owner18 = legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId();
        if (register) mcc$claim(id);
    }

    /** The mod whose code ran a 1.8-style constructor (the namespace of the name {@link #mcc$registerNumbered} makes), null for a 1.9+ biome. */
    private String mcc$owner18;

    /**
     * 1.8 had no biome registry by name: a biome was registered once {@code biomeList[id]} held it. After every mod's postInit those biomes get a
     * registry name made of the mod's id and their biome name, so they are generated, placed and looked up like any 1.12 biome. A biome that never
     * got a number stays unregistered (its mod turned it off), one a mod named itself is left alone.
     */
    public static void mcc$registerNumbered() {
        java.util.Map<Biome, Integer> numbered = new java.util.LinkedHashMap<>();
        synchronized (MCC_BY_ID) {
            mcc$syncArray();
            for (int i = 0; i < 256; i++) {
                Biome b = MCC_CLAIMED[i] != null ? MCC_CLAIMED[i] : mcc$arrayOut ? MCC_ARRAY[i] : null;
                if (b != null && b.mcc$owner18 != null && b.getRegistryName() == null) numbered.putIfAbsent(b, i);
            }
        }
        int done = 0;
        for (var e : numbered.entrySet()) {
            Biome b = e.getKey();
            var registry = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BIOMES;
            var name = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(b.mcc$owner18.toLowerCase(java.util.Locale.ROOT), mcc$path18(b.biomeName, e.getValue()));
            if (registry.containsKey(name)) name = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name.getNamespace(), name.getPath() + "_" + e.getValue());
            try {
                b.setRegistryName(name);
                registry.register(b);
                getIdForBiome(b);
                done++;
            } catch (RuntimeException | LinkageError ex) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Biomes").warn("The 1.8 biome {} (id {}) could not be registered: {}", name, e.getValue(), ex.toString());
            }
        }
        if (done > 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Biomes").info("1.8 biomes registered by name: {}", done);
    }

    /** "Cherry Blossom Grove" as {@code cherry_blossom_grove}; a biome without a name goes by its number. */
    static String mcc$path18(String biomeName, int id) {
        String path = biomeName == null ? "" : biomeName.toLowerCase(java.util.Locale.ROOT).replace("'", "").replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        return path.isEmpty() || path.equals("unnamed") ? "biome_" + id : path;
    }

    /** The numeric id a 1.8-style constructor asked for. */
    protected final void mcc$claim(int id) {
        if (id >= 0 && id < 256) {
            synchronized (MCC_BY_ID) {
                MCC_CLAIMED[id] = this;
            }
        }
    }

    /**
     * 1.8's {@code biome.biomeID = id} (a field write; 1.8 mods that build their biomes with id -1 set the id afterwards, Biomes O' Plenty): the
     * id is claimed as the constructor would have, unless the biome has a number already.
     */
    public static void mcc$claimId(Biome biome, int id) {
        if (biome == null || id < 0 || id >= 256) return;
        synchronized (MCC_BY_ID) {
            if (!MCC_IDS.containsKey(biome)) MCC_CLAIMED[id] = biome;
        }
    }

    /**
     * 1.8's {@code BiomeGenBase.getBiomeGenArray()}: ONE array, as 1.8's {@code biomeList} was, so a mod that registers by writing into it
     * ({@code getBiomeGenArray()[id] = biome}) is heard: what was written claims that id when the ids are next asked for.
     */
    public static Biome[] mcc$biomeArray() {
        synchronized (MCC_BY_ID) {
            mcc$arrayOut = true;
            mcc$syncArray();
            mcc$vanillaIds();
            for (Biome r : REGISTRY) getIdForBiome(r);
            for (int i = 0; i < 256; i++) if (MCC_ARRAY[i] == null) MCC_ARRAY[i] = MCC_BY_ID[i] != null ? MCC_BY_ID[i] : MCC_CLAIMED[i];
            return MCC_ARRAY;
        }
    }

    /** Biomes a mod wrote into the array of {@link #mcc$biomeArray} claim their slots (the caller holds the lock). */
    private static void mcc$syncArray() {
        if (!mcc$arrayOut) return;
        for (int i = 0; i < 256; i++) {
            Biome b = MCC_ARRAY[i];
            if (b != null && MCC_BY_ID[i] != b && MCC_CLAIMED[i] == null && !MCC_IDS.containsKey(b)) MCC_CLAIMED[i] = b;
        }
    }

    /** 1.8's setters, chained by the mod's constructor. */
    public Biome setBiomeName(String name) {
        this.biomeName = name;
        return this;
    }

    public Biome setHeight(BiomeProperties height) {
        this.baseHeight = height.baseHeight;
        this.heightVariation = height.heightVariation;
        return this;
    }

    public Biome setTemperatureRainfall(float temperature, float rainfall) {
        this.temperature = temperature;
        this.rainfall = rainfall;
        return this;
    }

    /** Phantom, 1.8: the biome's colour on biome maps; redirected to {@link #mcc$get$color}. */
    @Deprecated
    public int color;
    private int mcc$color = -1;

    public static int mcc$get$color(Biome b) {
        return b.mcc$color != -1 ? b.mcc$color : org.kylebeep.legacyconnector.v1_8_9.bridge.BiomeColors189.vanilla(b);
    }

    public static void mcc$set$color(Biome b, int color) {
        b.mcc$color = color;
    }

    public Biome setColor(int color) {
        this.mcc$color = color;
        return this;
    }

    public Biome setEnableSnow() {
        this.enableSnow = true;
        return this;
    }

    public Biome setDisableRain() {
        this.enableRain = false;
        return this;
    }

    public Biome(BiomeProperties properties) {
        this.biomeName = properties.biomeName;
        this.baseHeight = properties.baseHeight;
        this.heightVariation = properties.heightVariation;
        this.temperature = properties.temperature;
        this.rainfall = properties.rainfall;
        this.waterColor = properties.waterColor;
        this.enableSnow = properties.enableSnow;
        this.enableRain = properties.enableRain;
        this.baseBiomeRegName = properties.baseBiome;
        try {
            this.topBlock = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BLOCKS.find(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", "grass")).getDefaultState();
            this.fillerBlock = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BLOCKS.find(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", "dirt")).getDefaultState();
        } catch (RuntimeException | LinkageError e) {
            // vanilla constants not available yet: mods set their own blocks
        }
        this.decorator = createBiomeDecorator();
        spawnLists.put(EnumCreatureType.MONSTER, spawnableMonsterList);
        spawnLists.put(EnumCreatureType.CREATURE, spawnableCreatureList);
        spawnLists.put(EnumCreatureType.WATER_CREATURE, spawnableWaterCreatureList);
        spawnLists.put(EnumCreatureType.AMBIENT, spawnableCaveCreatureList);
        // 1.12's Biome constructor gave every biome the vanilla mob lists; a mod biome keeps the monsters (and whatever it does not clear or replace)
        // from there. The vanilla biomes (classes of this shim) take their lists from the modern biomes instead (Spawns1122.ensureVanilla).
        if (!getClass().getName().startsWith("legacyconnector.v1_12_2.")) {
            spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySpider.class, 100, 4, 4));
            spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie.class, 100, 4, 4));
            spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombieVillager.class, 5, 1, 1));
            spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySkeleton.class, 100, 4, 4));
            spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityCreeper.class, 100, 4, 4));
            spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySlime.class, 100, 4, 4));
            spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityEnderman.class, 10, 1, 4));
            spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityWitch.class, 5, 1, 1));
            spawnableCreatureList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntitySheep.class, 12, 4, 4));
            spawnableCreatureList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityPig.class, 10, 4, 4));
            spawnableCreatureList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityChicken.class, 10, 4, 4));
            spawnableCreatureList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityCow.class, 8, 4, 4));
            spawnableCaveCreatureList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityBat.class, 10, 8, 8));
            spawnableWaterCreatureList.add(new SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntitySquid.class, 10, 4, 4));
        }
        addDefaultFlowers();
    }

    /**
     * 1.12's registration of a biome under a numeric id and a name ({@code Biome.registerBiome(id, "name", biome)}): the biome is registered
     * with the layer's biome registry under that name (the numeric id is the legacy world format's and is not needed by the modern game).
     */
    public static void registerBiome(int id, String name, Biome biome) {
        if (biome == null || name == null) return;
        var key = name.indexOf(':') >= 0 ? new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name)
                : new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", name);
        if (biome.getRegistryName() == null) biome.setRegistryName(key);
        var registry = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries.BIOMES;
        if (!registry.containsKey(key)) registry.register(biome);
    }

    /** A vanilla biome's climate as 1.12.2 made it (null for a mod's biome), to tell what a mod changed later. */
    private org.kylebeep.legacyconnector.core.worldgen.LegacyClimate mcc$climateBase;

    /** Gives a vanilla biome its 1.12.2 climate. */
    public void mcc$vanillaClimate(org.kylebeep.legacyconnector.core.worldgen.LegacyClimate climate) {
        this.temperature = climate.temperature();
        this.rainfall = climate.rainfall();
        this.enableSnow = climate.snow();
        this.enableRain = climate.rain();
        this.waterColor = climate.water();
        this.mcc$climateBase = climate;
    }

    /**
     * What mods wrote into the climate fields of this vanilla biome (1.8.9's public fields and setters; reflection or an access transformer later), or null.
     */
    public org.kylebeep.legacyconnector.core.worldgen.LegacyClimate.Change mcc$climateChange() {
        return mcc$climateBase == null ? null : mcc$climateBase.changeTo(
                new org.kylebeep.legacyconnector.core.worldgen.LegacyClimate(temperature, rainfall, enableSnow, enableRain, waterColor));
    }

    public BiomeDecorator createBiomeDecorator() {
        return getModdedBiomeDecorator(new BiomeDecorator());
    }

    public List<SpawnListEntry> getSpawnableList(EnumCreatureType creatureType) {
        // a 1.12 vanilla biome's lists start as its modern biome's spawns (area F)
        org.kylebeep.legacyconnector.v1_12_2.bridge.Spawns1122.ensureVanilla(this);
        return spawnLists.computeIfAbsent(creatureType, t -> new ArrayList<>());
    }

    public String getBiomeName() {
        return biomeName;
    }

    public float getBaseHeight() {
        return baseHeight;
    }

    public float getHeightVariation() {
        return heightVariation;
    }

    public float getDefaultTemperature() {
        return temperature;
    }

    public float getRainfall() {
        return rainfall;
    }

    /** As Forge patched it: through {@link #getWaterColorMultiplier}. */
    public int getWaterColor() {
        return getWaterColorMultiplier();
    }

    public boolean getEnableSnow() {
        return enableSnow;
    }

    public boolean canRain() {
        return !enableSnow && enableRain;
    }

    public boolean isSnowyBiome() {
        return enableSnow;
    }

    /**
     * The 1.12 numeric id of a biome: vanilla's own ids for the vanilla biomes (ocean 0, plains 1, ... void 127, mutated 129-167;
     * biome layers and mods compare against them), and for every other biome the first free id below 256 in the order they are
     * first asked for (1.12 kept biome ids in a byte per column).
     */
    public static int getIdForBiome(Biome biome) {
        if (biome == null) return -1;
        Integer hooked = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.biomeId(biome); // coremod hook site (no-op unless listed)
        if (hooked != null) return hooked;
        Integer id = MCC_IDS.get(biome);
        if (id != null) return id;
        synchronized (MCC_BY_ID) {
            mcc$vanillaIds();
            mcc$syncArray();
            id = MCC_IDS.get(biome);
            if (id != null) return id;
            if (MCC_NAMED_ONLY.contains(biome)) return -1;
            int free = -1;
            for (int i = 0; i < 256 && free < 0; i++) if (MCC_CLAIMED[i] == biome && MCC_BY_ID[i] == null) free = i;
            for (int i = 40; i < 256 && free < 0; i++) if (MCC_BY_ID[i] == null && MCC_CLAIMED[i] == null && !MCC_TAKEN.get(i)) free = i;
            for (int i = 40; i < 256 && free < 0; i++) if (MCC_BY_ID[i] == null) free = i;
            if (free < 0) return org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BIOMES.mcc$place(biome);
            MCC_BY_ID[free] = biome;
            MCC_IDS.put(biome, free);
            MCC_TAKEN.set(free);
            return free;
        }
    }

    /** Biomes a mod wrote into the registry's names alone (a biome that stands for another in the world): 1.12 had no number for them. */
    private static final java.util.Set<Biome> MCC_NAMED_ONLY = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    /** Forge's bits of the numbers in use: mods free a number by clearing its bit. */
    private static final java.util.BitSet MCC_TAKEN = new java.util.BitSet(256);

    /** The biome comes into the registry without a number (the registry's {@code names} table was written). */
    public static void mcc$nameOnly(Biome biome) {
        synchronized (MCC_BY_ID) {
            if (!MCC_IDS.containsKey(biome)) MCC_NAMED_ONLY.add(biome);
        }
    }

    /** The biome was registered: it gets a number again, also after it was taken out (Forge gave one with every registration). */
    public static void mcc$registered(Biome biome) {
        synchronized (MCC_BY_ID) {
            MCC_NAMED_ONLY.remove(biome);
        }
    }

    /** A mod gives the biome this number (the registry's {@code ids} table was written): whoever had it has none from now on, as in 1.12. */
    public static void mcc$setId(int id, Biome biome) {
        if (id < 0 || id >= 256) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Biomes").warn("The biome {} was given the number {}: 1.12 keeps 0 to 255", biome.getRegistryName(), id);
            return;
        }
        synchronized (MCC_BY_ID) {
            mcc$vanillaIds();
            Biome before = MCC_BY_ID[id];
            if (before != null && before != biome) {
                MCC_IDS.remove(before);
                MCC_NAMED_ONLY.add(before);
            }
            Integer had = MCC_IDS.get(biome);
            if (had != null && had != id) MCC_BY_ID[had] = null;
            MCC_NAMED_ONLY.remove(biome);
            MCC_CLAIMED[id] = null;
            MCC_BY_ID[id] = biome;
            MCC_IDS.put(biome, id);
            MCC_TAKEN.set(id);
        }
    }

    /** The number is nobody's any more. Its bit in {@link #mcc$takenIds} stays, as in 1.12: a mod clears that itself. */
    public static void mcc$dropId(int id) {
        if (id < 0 || id >= 256) return;
        synchronized (MCC_BY_ID) {
            Biome biome = MCC_BY_ID[id];
            if (biome == null) return;
            MCC_BY_ID[id] = null;
            MCC_IDS.remove(biome);
            if (MCC_CLAIMED[id] == biome) MCC_CLAIMED[id] = null;
            MCC_NAMED_ONLY.add(biome);
        }
    }

    /** The number the biome has now, null for none; gives none. */
    public static Integer mcc$knownId(Biome biome) {
        return MCC_IDS.get(biome);
    }

    /** The biomes by number: every registered one has its number by then, unless it came in by name alone. */
    public static com.google.common.collect.BiMap<Integer, Biome> mcc$idTable() {
        synchronized (MCC_BY_ID) {
            mcc$vanillaIds();
            for (Biome r : REGISTRY) getIdForBiome(r);
            com.google.common.collect.BiMap<Integer, Biome> out = com.google.common.collect.HashBiMap.create();
            for (int i = 0; i < 256; i++) if (MCC_BY_ID[i] != null) out.forcePut(i, MCC_BY_ID[i]);
            return out;
        }
    }

    /** The bits of the numbers in use, themselves: a mod reads and writes them. */
    public static java.util.BitSet mcc$takenIds() {
        mcc$idTable();
        return MCC_TAKEN;
    }

    public static Biome getBiomeForId(int id) {
        if (id >= 0 && id < 256) {
            Biome b = MCC_BY_ID[id];
            if (b != null) return b;
            synchronized (MCC_BY_ID) {
                if (mcc$vanillaIds()) {
                    b = MCC_BY_ID[id];
                    if (b != null) return b;
                }
            }
            if (id >= 40) {
                Biome claimed;
                synchronized (MCC_BY_ID) {
                    mcc$syncArray();
                    claimed = MCC_CLAIMED[id];
                }
                if (claimed != null) {
                    getIdForBiome(claimed);
                    return MCC_BY_ID[id] != null ? MCC_BY_ID[id] : claimed;
                }
                // a mod biome nobody numbered yet: number the registered biomes in registration order, again only after another was registered (the
                // hills layer asks for the variant of every place it reads, and most biomes have none)
                synchronized (MCC_BY_ID) {
                    var registered = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.BIOMES.getValues();
                    if (registered != mcc$numberedOf) {
                        for (Biome r : REGISTRY) getIdForBiome(r);
                        mcc$numberedOf = registered;
                    }
                    if (MCC_BY_ID[id] == null && MCC_MISSING_LOGGED.add(id) && MCC_MISSING_LOGGED.size() <= 20) {
                        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Biomes").info("No biome has the numeric id {} (asked for it; claimed ids: {})", id, java.util.Arrays.stream(MCC_CLAIMED).filter(java.util.Objects::nonNull).count());
                    }
                    return MCC_BY_ID[id];
                }
            }
            return null;
        }
        return null;
    }

    private static final Biome[] MCC_BY_ID = new Biome[256];
    /** The ids 1.8-style constructors claimed ({@code new BiomeGenBase(id)}). */
    private static final Biome[] MCC_CLAIMED = new Biome[256];
    /** The array {@link #mcc$biomeArray} hands out, once it has been asked for. */
    private static final Biome[] MCC_ARRAY = new Biome[256];
    private static boolean mcc$arrayOut;
    private static final java.util.Set<Integer> MCC_MISSING_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Map<Biome, Integer> MCC_IDS = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private static boolean mcc$numbered;
    /** The registry's list of biomes when all of them last got numbers; it makes another list after a change. */
    private static java.util.Collection<Biome> mcc$numberedOf;
    private static final String[] MCC_VANILLA = {
            "OCEAN 0", "PLAINS 1", "DESERT 2", "EXTREME_HILLS 3", "FOREST 4", "TAIGA 5", "SWAMPLAND 6", "RIVER 7", "HELL 8", "SKY 9",
            "FROZEN_OCEAN 10", "FROZEN_RIVER 11", "ICE_PLAINS 12", "ICE_MOUNTAINS 13", "MUSHROOM_ISLAND 14", "MUSHROOM_ISLAND_SHORE 15", "BEACH 16",
            "DESERT_HILLS 17", "FOREST_HILLS 18", "TAIGA_HILLS 19", "EXTREME_HILLS_EDGE 20", "JUNGLE 21", "JUNGLE_HILLS 22", "JUNGLE_EDGE 23",
            "DEEP_OCEAN 24", "STONE_BEACH 25", "COLD_BEACH 26", "BIRCH_FOREST 27", "BIRCH_FOREST_HILLS 28", "ROOFED_FOREST 29", "COLD_TAIGA 30",
            "COLD_TAIGA_HILLS 31", "REDWOOD_TAIGA 32", "REDWOOD_TAIGA_HILLS 33", "EXTREME_HILLS_WITH_TREES 34", "SAVANNA 35", "SAVANNA_PLATEAU 36",
            "MESA 37", "MESA_ROCK 38", "MESA_CLEAR_ROCK 39", "VOID 127", "MUTATED_PLAINS 129", "MUTATED_DESERT 130", "MUTATED_EXTREME_HILLS 131",
            "MUTATED_FOREST 132", "MUTATED_TAIGA 133", "MUTATED_SWAMPLAND 134", "MUTATED_ICE_FLATS 140", "MUTATED_JUNGLE 149",
            "MUTATED_JUNGLE_EDGE 151", "MUTATED_BIRCH_FOREST 155", "MUTATED_BIRCH_FOREST_HILLS 156", "MUTATED_ROOFED_FOREST 157",
            "MUTATED_TAIGA_COLD 158", "MUTATED_REDWOOD_TAIGA 160", "MUTATED_REDWOOD_TAIGA_HILLS 161", "MUTATED_EXTREME_HILLS_WITH_TREES 162",
            "MUTATED_SAVANNA 163", "MUTATED_SAVANNA_ROCK 164", "MUTATED_MESA 165", "MUTATED_MESA_ROCK 166", "MUTATED_MESA_CLEAR_ROCK 167"};

    /** Puts the vanilla biomes at their 1.12 ids (once); true when it ran now. */
    private static boolean mcc$vanillaIds() {
        if (mcc$numbered) return false;
        mcc$numbered = true;
        for (String e : MCC_VANILLA) {
            String[] p = e.split(" ");
            try {
                Biome b = (Biome) legacyconnector.v1_12_2.net.minecraft.init.Biomes.class.getField(p[0]).get(null);
                if (b != null && !MCC_IDS.containsKey(b)) {
                    int id = Integer.parseInt(p[1]);
                    MCC_BY_ID[id] = b;
                    MCC_IDS.put(b, id);
                    MCC_TAKEN.set(id);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                // a constant that cannot be made yet keeps no id
            }
        }
        return true;
    }

    public static Biome getBiome(int id) {
        return getBiomeForId(id);
    }

    // ------------------------------------------------------------------ decoration and terrain

    /** Decorates a chunk: the decorator's own pass (vanilla features are placed by the modern game). */
    public void decorate(legacyconnector.v1_12_2.net.minecraft.world.World worldIn, java.util.Random rand, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (decorator != null) decorator.decorate(worldIn, rand, this, pos);
    }

    public void genTerrainBlocks(legacyconnector.v1_12_2.net.minecraft.world.World worldIn, java.util.Random rand,
            legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer chunkPrimerIn, int x, int z, double noiseVal) {
        generateBiomeTerrain(worldIn, rand, chunkPrimerIn, x, z, noiseVal);
    }

    private static boolean is(IBlockState state, String name) {
        if (state == null || state.getBlock() == null) return false;
        var id = state.getBlock().getRegistryName();
        return id != null && "minecraft".equals(id.getNamespace()) && name.equals(id.getPath());
    }

    private static boolean isAir(IBlockState state) {
        return state == null || state.getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR;
    }

    /** Vanilla's surface pass over a primer column: top and filler blocks over stone, water or ice below sea level, bedrock floor. */
    public final void generateBiomeTerrain(legacyconnector.v1_12_2.net.minecraft.world.World worldIn, java.util.Random rand,
            legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer chunkPrimerIn, int x, int z, double noiseVal) {
        mcc$terrain(worldIn, rand, chunkPrimerIn, x, z, noiseVal, topBlock, fillerBlock);
    }

    /** The same with the blocks given: the hills, the mega taigas and the savannas M wrote theirs into the biome's fields for each column, which no other thread may see. */
    final void mcc$terrain(legacyconnector.v1_12_2.net.minecraft.world.World worldIn, java.util.Random rand,
            legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer chunkPrimerIn, int x, int z, double noiseVal, IBlockState topBlock, IBlockState fillerBlock) {
        int sea = worldIn.getSeaLevel();
        IBlockState top = topBlock;
        IBlockState filler = fillerBlock;
        int j = -1;
        int k = (int) (noiseVal / 3.0D + 3.0D + rand.nextDouble() * 0.25D);
        int l = x & 15;
        int i1 = z & 15;
        legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.MutableBlockPos pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.MutableBlockPos();
        for (int y = 255; y >= 0; --y) {
            if (y <= rand.nextInt(5)) {
                chunkPrimerIn.setBlockState(i1, y, l, BEDROCK);
                continue;
            }
            IBlockState current = chunkPrimerIn.getBlockState(i1, y, l);
            if (isAir(current)) {
                j = -1;
            } else if (is(current, "stone")) {
                if (j == -1) {
                    if (k <= 0) {
                        top = AIR;
                        filler = STONE;
                    } else if (y >= sea - 4 && y <= sea + 1) {
                        top = topBlock;
                        filler = fillerBlock;
                    }
                    if (y < sea && isAir(top)) top = getTemperature(pos.setPos(x, y, z)) < 0.15F ? ICE : WATER;
                    j = k;
                    if (y >= sea - 1) {
                        chunkPrimerIn.setBlockState(i1, y, l, top);
                    } else if (y < sea - 7 - k) {
                        top = AIR;
                        filler = STONE;
                        chunkPrimerIn.setBlockState(i1, y, l, GRAVEL);
                    } else {
                        chunkPrimerIn.setBlockState(i1, y, l, filler);
                    }
                } else if (j > 0) {
                    --j;
                    chunkPrimerIn.setBlockState(i1, y, l, filler);
                    if (j == 0 && is(filler, "sand") && k > 1) {
                        j = rand.nextInt(4) + Math.max(0, y - 63);
                        filler = filler.getBlock().getMetaFromState(filler) == 1 ? RED_SANDSTONE : SANDSTONE;
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ climate and colours

    /** The temperature at a height: it falls above y=64, varied by noise, as in 1.12. */
    public final float getTemperature(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        var asked = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodAsked1122.TEMPERATURE;
        float own = mcc$temperature(pos);
        return asked.listed() && asked.answer(own, this, pos) instanceof Float f && Float.isFinite(f) ? f : own;
    }

    private float mcc$temperature(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (pos.getY() > 64) {
            float f = (float) (TEMPERATURE_NOISE.getValue((double) ((float) pos.getX() / 8.0F), (double) ((float) pos.getZ() / 8.0F)) * 4.0D);
            return getDefaultTemperature() - (f + (float) pos.getY() - 64.0F) * 0.05F / 30.0F;
        }
        return getDefaultTemperature();
    }

    public TempCategory getTempCategory() {
        if (getDefaultTemperature() < 0.2D) return TempCategory.COLD;
        return getDefaultTemperature() < 1.0D ? TempCategory.MEDIUM : TempCategory.WARM;
    }

    public boolean isHighHumidity() {
        return getRainfall() > 0.85F;
    }

    public float getSpawningChance() {
        return 0.1F;
    }

    public boolean ignorePlayerSpawnSuitability() {
        return false;
    }

    public int getSkyColorByTemp(float currentTemperature) {
        float f = currentTemperature / 3.0F;
        f = Math.max(-1.0F, Math.min(1.0F, f));
        return legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.hsvToRGB(0.62222224F - f * 0.05F, 0.5F + f * 0.1F, 1.0F);
    }

    public int getGrassColorAtPos(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        double t = Math.max(0.0D, Math.min(1.0D, getTemperature(pos)));
        double r = Math.max(0.0D, Math.min(1.0D, getRainfall()));
        int color = legacyconnector.v1_12_2.net.minecraft.world.ColorizerGrass.getGrassColor(t, r);
        return getModdedBiomeGrassColor(color);
    }

    /** The modern grass modifier that does per block what this biome's 1.12.2 class did, or null; {@code own}: the mod's class answers the colour itself. */
    public String mcc$grassModifier(boolean own) {
        return null;
    }

    public int getFoliageColorAtPos(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        double t = Math.max(0.0D, Math.min(1.0D, getTemperature(pos)));
        double r = Math.max(0.0D, Math.min(1.0D, getRainfall()));
        int color = legacyconnector.v1_12_2.net.minecraft.world.ColorizerFoliage.getFoliageColor(t, r);
        return getModdedBiomeFoliageColor(color);
    }

    /** Forge: the grass colour after {@code BiomeEvent.GetGrassColor} handlers. */
    public int getModdedBiomeGrassColor(int original) {
        if (org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.probing()) return original;
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.BiomeEvent.GetGrassColor(this, original);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event.getNewColor();
    }

    /** Forge: the foliage colour after {@code BiomeEvent.GetFoliageColor} handlers. */
    public int getModdedBiomeFoliageColor(int original) {
        if (org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.probing()) return original;
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.BiomeEvent.GetFoliageColor(this, original);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event.getNewColor();
    }

    /** Forge: the water tint after {@code BiomeEvent.GetWaterColor} handlers. */
    public int getWaterColorMultiplier() {
        if (org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.probing()) return waterColor;
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.BiomeEvent.GetWaterColor(this, waterColor);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event.getNewColor();
    }

    /** Forge: the decorator after {@code BiomeEvent.CreateDecorator}, whose listeners may give the biome one of their own. */
    public BiomeDecorator getModdedBiomeDecorator(BiomeDecorator original) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.BiomeEvent.CreateDecorator(this, original);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.TERRAIN_GEN_BUS.post(event);
        return event.getNewBiomeDecorator() == null ? original : event.getNewBiomeDecorator();
    }

    // ------------------------------------------------------------------ identity

    public Class<? extends Biome> getBiomeClass() {
        return getClass();
    }

    public boolean isMutation() {
        return baseBiomeRegName != null;
    }

    public static Biome getBiome(int id, Biome fallback) {
        Biome b = getBiomeForId(id);
        return b == null ? fallback : b;
    }

    /** The mutated biome made of this one ({@code setBaseBiome}), the last registered when there are several, else null. */
    public static Biome getMutationForBiome(Biome biome) {
        if (biome == null || biome.getRegistryName() == null) return null;
        Biome found = null;
        for (Biome b : REGISTRY) {
            if (b.baseBiomeRegName != null && biome.getRegistryName().equals(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(b.baseBiomeRegName))) found = b;
        }
        return found;
    }

    /** Tall plants (the generator's current kind) at this many places of the chunk. */
    static void mcc$doublePlants(legacyconnector.v1_12_2.net.minecraft.world.World world, java.util.Random rand, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int count) {
        for (int i = 0; i < count; ++i) {
            int x = rand.nextInt(16) + 8;
            int z = rand.nextInt(16) + 8;
            int y = rand.nextInt(world.getHeight(pos.add(x, 0, z)).getY() + 32);
            DOUBLE_PLANT_GENERATOR.generate(world, rand, pos.add(x, y, z));
        }
    }

    /** One of the game's own biomes by its field in {@code Biomes}: its class, heights and base biome (read in 1.12.2's {@code registerBiomes}); its mobs come from today's biome. */
    public static Biome mcc$game(String field) {
        BiomeProperties p = new BiomeProperties(org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaBiomeNames1122.display(field));
        Biome b = switch (field) {
            case "OCEAN" -> new BiomeOcean(p.setBaseHeight(-1.0F).setHeightVariation(0.1F));
            case "PLAINS" -> new BiomePlains(false, p.setBaseHeight(0.125F).setHeightVariation(0.05F));
            case "DESERT" -> new BiomeDesert(p.setBaseHeight(0.125F).setHeightVariation(0.05F));
            case "EXTREME_HILLS" -> new BiomeHills(BiomeHills.Type.NORMAL, p.setBaseHeight(1.0F).setHeightVariation(0.5F));
            case "FOREST" -> new BiomeForest(BiomeForest.Type.NORMAL, p);
            case "TAIGA" -> new BiomeTaiga(BiomeTaiga.Type.NORMAL, p.setBaseHeight(0.2F).setHeightVariation(0.2F));
            case "SWAMPLAND" -> new BiomeSwamp(p.setBaseHeight(-0.2F).setHeightVariation(0.1F));
            case "RIVER" -> new BiomeRiver(p.setBaseHeight(-0.5F).setHeightVariation(0.0F));
            case "HELL" -> new BiomeHell(p);
            case "SKY" -> new BiomeEnd(p);
            case "FROZEN_OCEAN" -> new BiomeOcean(p.setBaseHeight(-1.0F).setHeightVariation(0.1F));
            case "FROZEN_RIVER" -> new BiomeRiver(p.setBaseHeight(-0.5F).setHeightVariation(0.0F));
            case "ICE_PLAINS" -> new BiomeSnow(false, p.setBaseHeight(0.125F).setHeightVariation(0.05F));
            case "ICE_MOUNTAINS" -> new BiomeSnow(false, p.setBaseHeight(0.45F).setHeightVariation(0.3F));
            case "MUSHROOM_ISLAND" -> new BiomeMushroomIsland(p.setBaseHeight(0.2F).setHeightVariation(0.3F));
            case "MUSHROOM_ISLAND_SHORE" -> new BiomeMushroomIsland(p.setBaseHeight(0.0F).setHeightVariation(0.025F));
            case "BEACH" -> new BiomeBeach(p.setBaseHeight(0.0F).setHeightVariation(0.025F));
            case "DESERT_HILLS" -> new BiomeDesert(p.setBaseHeight(0.45F).setHeightVariation(0.3F));
            case "FOREST_HILLS" -> new BiomeForest(BiomeForest.Type.NORMAL, p.setBaseHeight(0.45F).setHeightVariation(0.3F));
            case "TAIGA_HILLS" -> new BiomeTaiga(BiomeTaiga.Type.NORMAL, p.setBaseHeight(0.45F).setHeightVariation(0.3F));
            case "EXTREME_HILLS_EDGE" -> new BiomeHills(BiomeHills.Type.EXTRA_TREES, p.setBaseHeight(0.8F).setHeightVariation(0.3F));
            case "JUNGLE" -> new BiomeJungle(false, p);
            case "JUNGLE_HILLS" -> new BiomeJungle(false, p.setBaseHeight(0.45F).setHeightVariation(0.3F));
            case "JUNGLE_EDGE" -> new BiomeJungle(true, p);
            case "DEEP_OCEAN" -> new BiomeOcean(p.setBaseHeight(-1.8F).setHeightVariation(0.1F));
            case "STONE_BEACH" -> new BiomeStoneBeach(p.setBaseHeight(0.1F).setHeightVariation(0.8F));
            case "COLD_BEACH" -> new BiomeBeach(p.setBaseHeight(0.0F).setHeightVariation(0.025F));
            case "BIRCH_FOREST" -> new BiomeForest(BiomeForest.Type.BIRCH, p);
            case "BIRCH_FOREST_HILLS" -> new BiomeForest(BiomeForest.Type.BIRCH, p.setBaseHeight(0.45F).setHeightVariation(0.3F));
            case "ROOFED_FOREST" -> new BiomeForest(BiomeForest.Type.ROOFED, p);
            case "COLD_TAIGA" -> new BiomeTaiga(BiomeTaiga.Type.NORMAL, p.setBaseHeight(0.2F).setHeightVariation(0.2F));
            case "COLD_TAIGA_HILLS" -> new BiomeTaiga(BiomeTaiga.Type.NORMAL, p.setBaseHeight(0.45F).setHeightVariation(0.3F));
            case "REDWOOD_TAIGA" -> new BiomeTaiga(BiomeTaiga.Type.MEGA, p.setBaseHeight(0.2F).setHeightVariation(0.2F));
            case "REDWOOD_TAIGA_HILLS" -> new BiomeTaiga(BiomeTaiga.Type.MEGA, p.setBaseHeight(0.45F).setHeightVariation(0.3F));
            case "EXTREME_HILLS_WITH_TREES" -> new BiomeHills(BiomeHills.Type.EXTRA_TREES, p.setBaseHeight(1.0F).setHeightVariation(0.5F));
            case "SAVANNA" -> new BiomeSavanna(p.setBaseHeight(0.125F).setHeightVariation(0.05F));
            case "SAVANNA_PLATEAU" -> new BiomeSavanna(p.setBaseHeight(1.5F).setHeightVariation(0.025F));
            case "MESA" -> new BiomeMesa(false, false, p);
            case "MESA_ROCK" -> new BiomeMesa(false, true, p.setBaseHeight(1.5F).setHeightVariation(0.025F));
            case "MESA_CLEAR_ROCK" -> new BiomeMesa(false, false, p.setBaseHeight(1.5F).setHeightVariation(0.025F));
            case "VOID" -> new BiomeVoid(p);
            case "MUTATED_PLAINS" -> new BiomePlains(true, p.setBaseHeight(0.125F).setHeightVariation(0.05F).setBaseBiome("plains"));
            case "MUTATED_DESERT" -> new BiomeDesert(p.setBaseHeight(0.225F).setHeightVariation(0.25F).setBaseBiome("desert"));
            case "MUTATED_EXTREME_HILLS" -> new BiomeHills(BiomeHills.Type.MUTATED, p.setBaseHeight(1.0F).setHeightVariation(0.5F).setBaseBiome("extreme_hills"));
            case "MUTATED_FOREST" -> new BiomeForest(BiomeForest.Type.FLOWER, p.setHeightVariation(0.4F).setBaseBiome("forest"));
            case "MUTATED_TAIGA" -> new BiomeTaiga(BiomeTaiga.Type.NORMAL, p.setBaseHeight(0.3F).setHeightVariation(0.4F).setBaseBiome("taiga"));
            case "MUTATED_SWAMPLAND" -> new BiomeSwamp(p.setBaseHeight(-0.1F).setHeightVariation(0.3F).setBaseBiome("swampland"));
            case "MUTATED_ICE_FLATS" -> new BiomeSnow(true, p.setBaseHeight(0.425F).setHeightVariation(0.45000002F).setBaseBiome("ice_flats"));
            case "MUTATED_JUNGLE" -> new BiomeJungle(false, p.setBaseHeight(0.2F).setHeightVariation(0.4F).setBaseBiome("jungle"));
            case "MUTATED_JUNGLE_EDGE" -> new BiomeJungle(true, p.setBaseHeight(0.2F).setHeightVariation(0.4F).setBaseBiome("jungle_edge"));
            case "MUTATED_BIRCH_FOREST" -> new BiomeForestMutated(p.setBaseHeight(0.2F).setHeightVariation(0.4F).setBaseBiome("birch_forest"));
            case "MUTATED_BIRCH_FOREST_HILLS" -> new BiomeForestMutated(p.setBaseHeight(0.55F).setHeightVariation(0.5F).setBaseBiome("birch_forest_hills"));
            case "MUTATED_ROOFED_FOREST" -> new BiomeForest(BiomeForest.Type.ROOFED, p.setBaseHeight(0.2F).setHeightVariation(0.4F).setBaseBiome("roofed_forest"));
            case "MUTATED_TAIGA_COLD" -> new BiomeTaiga(BiomeTaiga.Type.NORMAL, p.setBaseHeight(0.3F).setHeightVariation(0.4F).setBaseBiome("taiga_cold"));
            case "MUTATED_REDWOOD_TAIGA" -> new BiomeTaiga(BiomeTaiga.Type.MEGA_SPRUCE, p.setBaseHeight(0.2F).setHeightVariation(0.2F).setBaseBiome("redwood_taiga"));
            case "MUTATED_REDWOOD_TAIGA_HILLS" -> new BiomeTaiga(BiomeTaiga.Type.MEGA_SPRUCE, p.setBaseHeight(0.2F).setHeightVariation(0.2F).setBaseBiome("redwood_taiga_hills"));
            case "MUTATED_EXTREME_HILLS_WITH_TREES" -> new BiomeHills(BiomeHills.Type.MUTATED, p.setBaseHeight(1.0F).setHeightVariation(0.5F).setBaseBiome("extreme_hills_with_trees"));
            case "MUTATED_SAVANNA" -> new BiomeSavannaMutated(p.setBaseHeight(0.3625F).setHeightVariation(1.225F).setBaseBiome("savanna"));
            case "MUTATED_SAVANNA_ROCK" -> new BiomeSavannaMutated(p.setBaseHeight(1.05F).setHeightVariation(1.2125001F).setBaseBiome("savanna_rock"));
            case "MUTATED_MESA" -> new BiomeMesa(true, false, p.setBaseBiome("mesa"));
            case "MUTATED_MESA_ROCK" -> new BiomeMesa(false, true, p.setBaseHeight(0.45F).setHeightVariation(0.3F).setBaseBiome("mesa_rock"));
            case "MUTATED_MESA_CLEAR_ROCK" -> new BiomeMesa(false, false, p.setBaseHeight(0.45F).setHeightVariation(0.3F).setBaseBiome("mesa_clear_rock"));
            default -> new Biome(p);
        };
        b.spawnableMonsterList.clear();
        b.spawnableCreatureList.clear();
        b.spawnableWaterCreatureList.clear();
        b.spawnableCaveCreatureList.clear();
        return b;
    }

    // ------------------------------------------------------------------ flowers

    /** The flowers a biome starts with; a subclass answers its own (the constructor asks last). */
    public void addDefaultFlowers() {
        addFlower(mcc$flower(net.minecraft.world.level.block.Blocks.DANDELION), 20);
        addFlower(mcc$flower(net.minecraft.world.level.block.Blocks.POPPY), 10);
    }

    static IBlockState mcc$flower(net.minecraft.world.level.block.Block flower) {
        try {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(flower.defaultBlockState());
        } catch (RuntimeException | LinkageError e) {
            return null; // a biome made before the blocks can be: planting skips the entry
        }
    }

    public void addFlower(IBlockState state, int weight) {
        flowers.add(new FlowerEntry(state, weight));
    }

    /** A biome of the game: its flowers before any mod touched them, else null. */
    private List<Object> mcc$firstFlowers;

    /** Called once for each of the game's biomes, when it is made. */
    public void mcc$noteFlowers() {
        mcc$firstFlowers = List.copyOf(flowers);
    }

    public boolean mcc$flowersChanged() {
        return mcc$firstFlowers != null && !mcc$firstFlowers.equals(flowers);
    }

    /**
     * {@link #plantFlower} in a biome of the game: false, and nothing planted, when the flower drawn is one of the game's own and
     * the game may choose for itself. A biome a mod took one of them from gets the drawn one.
     */
    public boolean mcc$plantAdded(legacyconnector.v1_12_2.net.minecraft.world.World world, java.util.Random rand, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (!mcc$flowersChanged()) return false;
        FlowerEntry f = mcc$drawFlower(rand);
        if (f != null && mcc$firstFlowers.contains(f) && flowers.containsAll(mcc$firstFlowers)) return false;
        mcc$plant(f, world, pos);
        return true;
    }

    /** Places a flower (bonemeal on grass): a weighted pick from {@link #flowers}, where it can stay; a biome without flowers has none to place. */
    public void plantFlower(legacyconnector.v1_12_2.net.minecraft.world.World world, java.util.Random rand, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        mcc$plant(mcc$drawFlower(rand), world, pos);
    }

    private FlowerEntry mcc$drawFlower(java.util.Random rand) {
        List<FlowerEntry> entries = new ArrayList<>();
        for (Object o : flowers) if (o instanceof FlowerEntry f) entries.add(f);
        return entries.isEmpty() ? null : legacyconnector.v1_12_2.net.minecraft.util.WeightedRandom.getRandomItem(rand, entries);
    }

    private static void mcc$plant(FlowerEntry flower, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        IBlockState state = flower == null ? null : flower.state;
        if (state == null || state.getBlock() instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockBush b && !b.canBlockStay(world, pos, state)) return;
        world.setBlockState(pos, state, 3);
    }

    /** Forge's weighted flower entry. */
    public static class FlowerEntry extends legacyconnector.v1_12_2.net.minecraft.util.WeightedRandom.Item {
        public final IBlockState state;

        public FlowerEntry(IBlockState state, int weight) {
            super(weight);
            this.state = state;
        }
    }

    /** Coarse climate class of a biome. */
    public enum TempCategory {
        OCEAN,
        COLD,
        MEDIUM,
        WARM
    }

    /** The properties a biome is built from. */
    public static class BiomeProperties {
        private final String biomeName;
        private float baseHeight = 0.1F;
        private float heightVariation = 0.2F;
        private float temperature = 0.5F;
        private float rainfall = 0.5F;
        private int waterColor = 16777215;
        private boolean enableSnow;
        private boolean enableRain = true;
        private String baseBiome;

        /** 1.8's {@code BiomeGenBase.Height(rootHeight, variation)}. */
        public BiomeProperties(float rootHeight, float variation) {
            this.biomeName = "Unnamed";
            this.baseHeight = rootHeight;
            this.heightVariation = variation;
        }

        public BiomeProperties(String name) {
            this.biomeName = name;
        }

        public BiomeProperties setTemperature(float temperature) {
            this.temperature = temperature;
            return this;
        }

        public BiomeProperties setRainfall(float rainfall) {
            this.rainfall = rainfall;
            return this;
        }

        public BiomeProperties setBaseHeight(float baseHeight) {
            this.baseHeight = baseHeight;
            return this;
        }

        public BiomeProperties setHeightVariation(float heightVariation) {
            this.heightVariation = heightVariation;
            return this;
        }

        public BiomeProperties setRainDisabled() {
            this.enableRain = false;
            return this;
        }

        public BiomeProperties setSnowEnabled() {
            this.enableSnow = true;
            return this;
        }

        public BiomeProperties setWaterColor(int color) {
            this.waterColor = color;
            return this;
        }

        public BiomeProperties setBaseBiome(String name) {
            this.baseBiome = name;
            return this;
        }
    }

    /** A mob a biome can spawn. */
    public static class SpawnListEntry extends legacyconnector.v1_12_2.net.minecraft.util.WeightedRandom.Item {
        public Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity> entityClass;
        public int minGroupCount;
        public int maxGroupCount;

        public SpawnListEntry(Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity> entityClass, int weight, int min, int max) {
            super(weight);
            this.entityClass = entityClass;
            this.minGroupCount = min;
            this.maxGroupCount = max;
        }

        /** A new entity of the entry's class, made with its (World) constructor as 1.12 did (Forge's factory hook). */
        public legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving newInstance(legacyconnector.v1_12_2.net.minecraft.world.World world) throws Exception {
            var make = mcc$constructor;
            // a mod may put another class into the entry
            if (make == null || make.getDeclaringClass() != entityClass) {
                mcc$constructor = make = Declared.publicConstructor(entityClass, legacyconnector.v1_12_2.net.minecraft.world.World.class);
            }
            return (legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving) make.newInstance(world);
        }

        /** Found once: a spawner makes a mob for every position it tries. */
        private java.lang.reflect.Constructor<?> mcc$constructor;

        @Override
        public String toString() {
            return (entityClass == null ? "null" : entityClass.getSimpleName()) + "*(" + minGroupCount + "-" + maxGroupCount + "):" + itemWeight;
        }
    }

    // ------------------------------------------------------------------ area W: vanilla feature generators

    protected static final legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenTrees TREE_FEATURE = new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenTrees(false);
    /** The swamp oak (vines hanging, roots in water) swamp biomes grow. */
    protected static final legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenSwamp SWAMP_FEATURE = new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenSwamp();
    protected static final legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenBigTree BIG_TREE_FEATURE = new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenBigTree(false);
    protected static final legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenDoublePlant DOUBLE_PLANT_GENERATOR = legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenDoublePlant.mcc$shared();

    /** A random tree generator: big oaks one time in ten, else small oaks (vanilla's default). */
    public legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenAbstractTree getRandomTreeFeature(java.util.Random rand) {
        return rand.nextInt(10) == 0 ? BIG_TREE_FEATURE : TREE_FEATURE;
    }

    /** The grass generator of this biome: 1.12.2's patch of tall grass, 128 tries on the ground below the place. */
    public legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenerator getRandomWorldGenForGrass(java.util.Random rand) {
        return new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenTallGrass(legacyconnector.v1_12_2.net.minecraft.block.BlockTallGrass.EnumType.GRASS);
    }

    /** Vanilla's flower pick: a poppy one time in three, else a dandelion. */
    public legacyconnector.v1_12_2.net.minecraft.block.BlockFlower.EnumFlowerType pickRandomFlower(java.util.Random rand, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        return rand.nextInt(3) > 0 ? legacyconnector.v1_12_2.net.minecraft.block.BlockFlower.EnumFlowerType.DANDELION : legacyconnector.v1_12_2.net.minecraft.block.BlockFlower.EnumFlowerType.POPPY;
    }
}
