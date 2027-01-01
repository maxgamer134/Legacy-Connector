package legacyconnector.v1_7_10.net.minecraft.world.biome;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * Legacy biome. Vanilla biomes keep their 1.7.10 ids, names and climate; mod biomes register themselves in
 * {@link #getBiomeGenArray()} like before. Mod biomes are not generated in the modern world (yet); their data and
 * logic are available to the mods that query them.
 */
public class BiomeGenBase {
    /** field_150605_ac / field_150606_ad: vanilla's shared biome noises (same seeds as 1.7.10), read by mod biomes' genTerrainBlocks. */
    protected static final legacyconnector.v1_7_10.net.minecraft.world.gen.NoiseGeneratorPerlin temperatureNoise =
            new legacyconnector.v1_7_10.net.minecraft.world.gen.NoiseGeneratorPerlin(new Random(1234L), 1);
    protected static final legacyconnector.v1_7_10.net.minecraft.world.gen.NoiseGeneratorPerlin plantNoise =
            new legacyconnector.v1_7_10.net.minecraft.world.gen.NoiseGeneratorPerlin(new Random(2345L), 1);
    private static final BiomeGenBase[] biomeList = new BiomeGenBase[org.kylebeep.legacyconnector.v1_7_10.compat.ids.WideIds1710.BIOMES];
    public static final Set<BiomeGenBase> explorationBiomesList = new HashSet<>();
    public static final Height height_Default = new Height(0.1F, 0.2F);
    public static final Height height_ShallowWaters = new Height(-0.5F, 0.0F);
    public static final Height height_Oceans = new Height(-1.0F, 0.1F);
    public static final Height height_DeepOceans = new Height(-1.8F, 0.1F);
    public static final Height height_LowPlains = new Height(0.125F, 0.05F);
    public static final Height height_MidPlains = new Height(0.2F, 0.2F);
    public static final Height height_LowHills = new Height(0.45F, 0.3F);
    public static final Height height_HighPlateaus = new Height(1.5F, 0.025F);
    public static final Height height_MidHills = new Height(1.0F, 0.5F);
    public static final Height height_Shores = new Height(0.0F, 0.025F);
    public static final Height height_RockyWaters = new Height(0.1F, 0.8F);
    public static final Height height_LowIslands = new Height(0.2F, 0.3F);
    public static final Height height_PartiallySubmerged = new Height(-0.2F, 0.1F);
    /**
     * While this class initialises: the biomes made are the game's (no owning mod), also when a mod's own init is what first touches the class. They were
     * filed under that mod, so what it wrote into them was not seen as an edit of a vanilla biome. Declared before the biomes; the static block after
     * them ends it.
     */
    private static boolean mcc$vanillaInit = true;

    // Each is an object of its 1.7.10 class: mods ask "biome instanceof BiomeGenPlains" before they build there.
    public static final BiomeGenBase ocean = new BiomeGenOcean(0).setHeight(height_Oceans).setBiomeName("Ocean").setTemperatureRainfall(0.5F, 0.5F).setColor(112);
    public static final BiomeGenBase plains = new BiomeGenPlains(1).setHeight(height_LowPlains).setBiomeName("Plains").setTemperatureRainfall(0.8F, 0.4F).setColor(9286496);
    public static final BiomeGenBase desert = new BiomeGenDesert(2).setHeight(height_LowPlains).setBiomeName("Desert").setTemperatureRainfall(2.0F, 0.0F).setDisableRain().setColor(16421912);
    public static final BiomeGenBase extremeHills = new BiomeGenHills(3, false).setHeight(height_MidHills).setBiomeName("Extreme Hills").setTemperatureRainfall(0.2F, 0.3F).setColor(6316128);
    public static final BiomeGenBase forest = new BiomeGenForest(4, 0).setBiomeName("Forest").setTemperatureRainfall(0.7F, 0.8F).setColor(353825);
    public static final BiomeGenBase taiga = new BiomeGenTaiga(5, 0).setHeight(height_MidPlains).setBiomeName("Taiga").setTemperatureRainfall(0.25F, 0.8F).setColor(747097).func_76733_a(5159473);
    public static final BiomeGenBase swampland = new BiomeGenSwamp(6).setHeight(height_PartiallySubmerged).setBiomeName("Swampland").setTemperatureRainfall(0.8F, 0.9F).setColor(522674).func_76733_a(9154376);
    public static final BiomeGenBase river = new BiomeGenRiver(7).setHeight(height_ShallowWaters).setBiomeName("River").setTemperatureRainfall(0.5F, 0.5F).setColor(255);
    public static final BiomeGenBase hell = new BiomeGenHell(8).setBiomeName("Hell").setTemperatureRainfall(2.0F, 0.0F).setDisableRain().setColor(16711680);
    public static final BiomeGenBase sky = new BiomeGenEnd(9).setBiomeName("Sky").setTemperatureRainfall(0.5F, 0.5F).setDisableRain().setColor(8421631);
    public static final BiomeGenBase frozenOcean = new BiomeGenOcean(10).setHeight(height_Oceans).setBiomeName("FrozenOcean").setTemperatureRainfall(0.0F, 0.5F).setEnableSnow().setColor(9474208);
    public static final BiomeGenBase frozenRiver = new BiomeGenRiver(11).setHeight(height_ShallowWaters).setBiomeName("FrozenRiver").setTemperatureRainfall(0.0F, 0.5F).setEnableSnow().setColor(10526975);
    public static final BiomeGenBase icePlains = new BiomeGenSnow(12, false).setHeight(height_LowPlains).setBiomeName("Ice Plains").setTemperatureRainfall(0.0F, 0.5F).setEnableSnow().setColor(16777215);
    public static final BiomeGenBase iceMountains = new BiomeGenSnow(13, false).setHeight(height_LowHills).setBiomeName("Ice Mountains").setTemperatureRainfall(0.0F, 0.5F).setEnableSnow().setColor(10526880);
    public static final BiomeGenBase mushroomIsland = new BiomeGenMushroomIsland(14).setHeight(height_LowIslands).setBiomeName("MushroomIsland").setTemperatureRainfall(0.9F, 1.0F).setColor(16711935);
    public static final BiomeGenBase mushroomIslandShore = new BiomeGenMushroomIsland(15).setHeight(height_Shores).setBiomeName("MushroomIslandShore").setTemperatureRainfall(0.9F, 1.0F).setColor(10486015);
    public static final BiomeGenBase beach = new BiomeGenBeach(16).setHeight(height_Shores).setBiomeName("Beach").setTemperatureRainfall(0.8F, 0.4F).setColor(16440917);
    public static final BiomeGenBase desertHills = new BiomeGenDesert(17).setHeight(height_LowHills).setBiomeName("DesertHills").setTemperatureRainfall(2.0F, 0.0F).setDisableRain().setColor(13786898);
    public static final BiomeGenBase forestHills = new BiomeGenForest(18, 0).setHeight(height_LowHills).setBiomeName("ForestHills").setTemperatureRainfall(0.7F, 0.8F).setColor(2250012);
    public static final BiomeGenBase taigaHills = new BiomeGenTaiga(19, 0).setHeight(height_LowHills).setBiomeName("TaigaHills").setTemperatureRainfall(0.25F, 0.8F).setColor(1456435).func_76733_a(5159473);
    public static final BiomeGenBase extremeHillsEdge = new BiomeGenHills(20, true).setHeight(height_MidHills.attenuate()).setBiomeName("Extreme Hills Edge").setTemperatureRainfall(0.2F, 0.3F).setColor(7501978);
    public static final BiomeGenBase jungle = new BiomeGenJungle(21, false).setBiomeName("Jungle").setTemperatureRainfall(0.95F, 0.9F).setColor(5470985).func_76733_a(5470985);
    public static final BiomeGenBase jungleHills = new BiomeGenJungle(22, false).setHeight(height_LowHills).setBiomeName("JungleHills").setTemperatureRainfall(0.95F, 0.9F).setColor(2900485).func_76733_a(5470985);
    public static final BiomeGenBase jungleEdge = new BiomeGenJungle(23, true).setBiomeName("JungleEdge").setTemperatureRainfall(0.95F, 0.8F).setColor(6458135).func_76733_a(5470985);
    public static final BiomeGenBase deepOcean = new BiomeGenOcean(24).setHeight(height_DeepOceans).setBiomeName("Deep Ocean").setTemperatureRainfall(0.5F, 0.5F).setColor(48);
    public static final BiomeGenBase stoneBeach = new BiomeGenStoneBeach(25).setHeight(height_RockyWaters).setBiomeName("Stone Beach").setTemperatureRainfall(0.2F, 0.3F).setColor(10658436);
    public static final BiomeGenBase coldBeach = new BiomeGenBeach(26).setHeight(height_Shores).setBiomeName("Cold Beach").setTemperatureRainfall(0.05F, 0.3F).setEnableSnow().setColor(16445632);
    public static final BiomeGenBase birchForest = new BiomeGenForest(27, 2).setBiomeName("Birch Forest").setTemperatureRainfall(0.6F, 0.6F).setColor(3175492);
    public static final BiomeGenBase birchForestHills = new BiomeGenForest(28, 2).setHeight(height_LowHills).setBiomeName("Birch Forest Hills").setTemperatureRainfall(0.6F, 0.6F).setColor(2055986);
    public static final BiomeGenBase roofedForest = new BiomeGenForest(29, 3).setBiomeName("Roofed Forest").setTemperatureRainfall(0.7F, 0.8F).setColor(4215066);
    public static final BiomeGenBase coldTaiga = new BiomeGenTaiga(30, 0).setHeight(height_MidPlains).setBiomeName("Cold Taiga").setTemperatureRainfall(-0.5F, 0.4F).setEnableSnow().setColor(3233098).func_76733_a(5159473).func_150563_c(16777215);
    public static final BiomeGenBase coldTaigaHills = new BiomeGenTaiga(31, 0).setHeight(height_LowHills).setBiomeName("Cold Taiga Hills").setTemperatureRainfall(-0.5F, 0.4F).setEnableSnow().setColor(2375478).func_76733_a(5159473).func_150563_c(16777215);
    public static final BiomeGenBase megaTaiga = new BiomeGenTaiga(32, 1).setHeight(height_MidPlains).setBiomeName("Mega Taiga").setTemperatureRainfall(0.3F, 0.8F).setColor(5858897).func_76733_a(5159473);
    public static final BiomeGenBase megaTaigaHills = new BiomeGenTaiga(33, 1).setHeight(height_LowHills).setBiomeName("Mega Taiga Hills").setTemperatureRainfall(0.3F, 0.8F).setColor(4542270).func_76733_a(5159473);
    public static final BiomeGenBase extremeHillsPlus = new BiomeGenHills(34, true).setHeight(height_MidHills).setBiomeName("Extreme Hills+").setTemperatureRainfall(0.2F, 0.3F).setColor(5271632);
    public static final BiomeGenBase savanna = new BiomeGenSavanna(35).setHeight(height_LowPlains).setBiomeName("Savanna").setTemperatureRainfall(1.2F, 0.0F).setDisableRain().setColor(12431967);
    public static final BiomeGenBase savannaPlateau = new BiomeGenSavanna(36).setHeight(height_HighPlateaus).setBiomeName("Savanna Plateau").setTemperatureRainfall(1.0F, 0.0F).setDisableRain().setColor(10984804);
    public static final BiomeGenBase mesa = new BiomeGenMesa(37, false, false).setBiomeName("Mesa").setTemperatureRainfall(2.0F, 0.0F).setDisableRain().setColor(14238997);
    public static final BiomeGenBase mesaPlateau_F = new BiomeGenMesa(38, false, true).setHeight(height_HighPlateaus).setBiomeName("Mesa Plateau F").setTemperatureRainfall(2.0F, 0.0F).setDisableRain().setColor(11573093);
    public static final BiomeGenBase mesaPlateau = new BiomeGenMesa(39, false, false).setHeight(height_HighPlateaus).setBiomeName("Mesa Plateau").setTemperatureRainfall(2.0F, 0.0F).setDisableRain().setColor(13274213);

    static {
        mcc$addVanillaMutations();
        for (BiomeGenBase b : biomeList) if (b != null) {
            b.mcc$noteSpawns();
            b.mcc$firstFlowers = List.copyOf(b.flowers);
        }
        mcc$vanillaInit = false;
    }

    /** A biome of the game: its spawn lists before any mod touched them (monster, creature, water, ambient), else null. */
    private List<List<SpawnListEntry>> mcc$firstSpawns;

    private void mcc$noteSpawns() {
        List<List<SpawnListEntry>> lists = new ArrayList<>();
        for (List<SpawnListEntry> list : List.of(spawnableMonsterList, spawnableCreatureList, spawnableWaterCreatureList, spawnableCaveCreatureList)) {
            List<SpawnListEntry> copy = new ArrayList<>(); // of the entries too: mods write into them
            for (SpawnListEntry e : list) copy.add(new SpawnListEntry(e.entityClass, e.itemWeight, e.minGroupCount, e.maxGroupCount));
            lists.add(copy);
        }
        mcc$firstSpawns = lists;
    }

    /** {@link #getSpawnableList} of a biome of the game as it was before any mod touched it; null for a mod's biome and for a type a mod added. */
    public List<SpawnListEntry> mcc$firstSpawnableList(legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType type) {
        if (mcc$firstSpawns == null) return null;
        if (type == legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.monster) return mcc$firstSpawns.get(0);
        if (type == legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.creature) return mcc$firstSpawns.get(1);
        if (type == legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.waterCreature) return mcc$firstSpawns.get(2);
        return type == legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.ambient ? mcc$firstSpawns.get(3) : null;
    }

    /** The climate of each vanilla biome as the game made it, to tell what a mod changed later (see {@link #mcc$climateChanges}). */
    private static final org.kylebeep.legacyconnector.core.worldgen.LegacyClimate[] MCC_CLIMATE_BASE =
            new org.kylebeep.legacyconnector.core.worldgen.LegacyClimate[256];

    static {
        for (int i = 0; i < MCC_CLIMATE_BASE.length; i++) if (biomeList[i] != null) MCC_CLIMATE_BASE[i] = biomeList[i].mcc$climate();
    }

    private org.kylebeep.legacyconnector.core.worldgen.LegacyClimate mcc$climate() {
        return new org.kylebeep.legacyconnector.core.worldgen.LegacyClimate(temperature, rainfall, enableSnow, enableRain, waterColorMultiplier);
    }

    /** What mods wrote into the climate fields of the game's own biomes ({@code temperature}, {@code setEnableSnow()}, ...), by biome. */
    public static java.util.Map<BiomeGenBase, org.kylebeep.legacyconnector.core.worldgen.LegacyClimate.Change> mcc$climateChanges() {
        var out = new java.util.LinkedHashMap<BiomeGenBase, org.kylebeep.legacyconnector.core.worldgen.LegacyClimate.Change>();
        for (int i = 0; i < MCC_CLIMATE_BASE.length; i++) {
            BiomeGenBase b = biomeList[i];
            // a mod's own biome in the place of the game's: its climate is the vanilla biome's now
            if (MCC_CLIMATE_BASE[i] == null || b == null || b.mcc$owner != null && !b.mcc$replacesVanilla()) continue;
            var change = MCC_CLIMATE_BASE[i].changeTo(b.mcc$climate());
            if (change != null) out.put(b, change);
        }
        return out;
    }

    /**
     * 1.7.10's mutated variants (Sunflower Plains, Flower Forest, Ice Plains Spikes, ...) at base id + 128, as its static initialiser made them: the
     * hills layer turns a biome into its variant where one is registered ({@code getBiome(id + 128) != null}), mods test those ids, and a mod biome
     * built on one of them takes it over as in 1.7.10. Each generates as the 1.21 biome its id maps to.
     */
    private static void mcc$addVanillaMutations() {
        plains.createMutation();
        desert.createMutation();
        forest.createMutation();
        taiga.createMutation();
        swampland.createMutation();
        icePlains.createMutation();
        jungle.createMutation();
        jungleEdge.createMutation();
        coldTaiga.createMutation();
        savanna.createMutation();
        savannaPlateau.createMutation();
        mesa.createMutation();
        mesaPlateau_F.createMutation();
        mesaPlateau.createMutation();
        birchForest.createMutation();
        birchForestHills.createMutation();
        roofedForest.createMutation();
        megaTaiga.createMutation();
        extremeHills.createMutation();
        extremeHillsPlus.createMutation();
        // the mega taiga hills share the mega taiga's
        biomeList[megaTaigaHills.biomeID + 128] = biomeList[megaTaiga.biomeID + 128];
        for (BiomeGenBase b : biomeList) if (b != null && b.biomeID < 128) explorationBiomesList.add(b);
        explorationBiomesList.removeAll(List.of(hell, sky, frozenOcean, extremeHillsEdge));
    }

    /** The vanilla biome statics as they were created, to restore one that a mod left null (see {@link #mcc$restoreVanillaStatics}). */
    private static final java.util.Map<java.lang.reflect.Field, BiomeGenBase> VANILLA = new java.util.LinkedHashMap<>();

    static {
        for (java.lang.reflect.Field f : BiomeGenBase.class.getDeclaredFields()) {
            if (f.getType() != BiomeGenBase.class || !java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            try {
                f.setAccessible(true);
                BiomeGenBase value = (BiomeGenBase) f.get(null);
                if (value == null) continue;
                VANILLA.put(f, value);
            } catch (ReflectiveOperationException | RuntimeException e) {
                // not readable: not restored
            }
        }
    }

    /**
     * Biomes O' Plenty (and mods like it) replace the vanilla biome statics ({@code BiomeGenBase.plains}) by reflection with biomes
     * they create; when that creation fails the static is left null, which breaks every generator that reads it. Called once loading
     * is done: any vanilla static that is null is set back to the vanilla instance.
     */
    public static void mcc$restoreVanillaStatics() {
        int restored = 0;
        for (var e : VANILLA.entrySet()) {
            try {
                if (e.getKey().get(null) != null) continue;
                e.getKey().set(null, e.getValue());
                if (e.getValue().biomeID >= 0 && e.getValue().biomeID < biomeList.length && biomeList[e.getValue().biomeID] == null) biomeList[e.getValue().biomeID] = e.getValue();
                restored++;
            } catch (ReflectiveOperationException | RuntimeException ex) {
                // keep going with the others
            }
        }
        if (restored > 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Biomes").warn("{} vanilla biome statics were left null by mods (Biomes O' Plenty overrides them); restored", restored);
    }

    public String biomeName;
    public int color;
    public int field_150609_ah;
    public Block topBlock = Blocks.grass;
    public int topBlockMetadata;
    public Block fillerBlock = Blocks.dirt;
    public int fillerBlockMetadata = 5169201;
    public float rootHeight;
    public float heightVariation;
    public float temperature;
    public float rainfall;
    public int waterColorMultiplier = 16777215;
    public BiomeDecorator theBiomeDecorator;
    protected List<SpawnListEntry> spawnableMonsterList = new ArrayList<>();
    protected List<SpawnListEntry> spawnableCreatureList = new ArrayList<>();
    protected List<SpawnListEntry> spawnableWaterCreatureList = new ArrayList<>();
    protected List<SpawnListEntry> spawnableCaveCreatureList = new ArrayList<>();
    protected boolean enableSnow;
    protected boolean enableRain = true;
    public final int biomeID;
    /** Modern id of the legacy mod that created this biome (null for the vanilla biomes). */
    public final String mcc$owner;
    /** The namespace earlier builds gave the biome when it was another one ({@link #mcc$ownerOf}), else null. */
    private final String mcc$formerNamespace;
    /** While the layer runs a mod's biome class: the namespace earlier builds gave the biomes it makes. */
    private static String mcc$formerMod;

    /** Initializes a biome class, whose biomes earlier builds named after {@code former}. */
    public static void mcc$initialize(Class<?> type, String former) throws ClassNotFoundException {
        String outer = mcc$formerMod;
        mcc$formerMod = former;
        try {
            Class.forName(type.getName(), true, type.getClassLoader());
        } finally {
            mcc$formerMod = outer;
        }
    }

    public BiomeGenBase(int id) {
        this(id, true);
    }

    /**
     * A mod's biomes can be built outside its lifecycle events (a static initializer that runs when the world's chunk manager first touches the
     * class): the owner is then the mod whose classes made the call, found by the module of the first non-shim class on the stack.
     */
    private static String mcc$ownerByCaller() {
        return mcc$ownerOf(mcc$callingClass(), false);
    }

    private static Class<?> mcc$callingClass() {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames.map(StackWalker.StackFrame::getDeclaringClass)
                .filter(c -> !c.getName().startsWith("legacyconnector.") && !c.getName().startsWith("java.") && !c.getName().startsWith("jdk.")).findFirst()).orElse(null);
    }

    /** {@code former}: as earlier builds found it, by the module of the main class ({@link org.kylebeep.legacyconnector.core.LegacyModRecord#formerOwner}). */
    private static String mcc$ownerOf(Class<?> caller, boolean former) {
        if (caller == null) return null;
        String root = caller.getName().contains(".") ? caller.getName().substring(0, caller.getName().indexOf('.')) : "";
        String best = null;
        int bestScore = -1;
        for (var record : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
            if (record.mainClass == null || !(former ? record.mainClass.getModule() == caller.getModule() : record.holds(caller))
                    || !org.kylebeep.legacyconnector.core.LegacyMods.family(record.version).equals("1.7.10")) continue;
            // a jar can hold several mods: the one named like the package the biome class sits in (tropicraft.Tropicraft for tropicraft.world.biomes) owns it
            int score = record.mainClass.getSimpleName().equalsIgnoreCase(root) ? 2 : record.mainClass.getName().startsWith(root + ".") ? 1 : 0;
            if (score > bestScore) {
                bestScore = score;
                best = record.modernId;
            }
        }
        if (best != null) return best;
        return null;
    }

    public BiomeGenBase(int id, boolean register) {
        var owner = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
        boolean byCaller = !mcc$vanillaInit && owner == null;
        this.mcc$owner = mcc$vanillaInit ? null : owner == null ? mcc$ownerByCaller() : owner.record().modernId;
        String former = byCaller ? mcc$ownerOf(mcc$callingClass(), true) : owner != null && mcc$formerMod != null ? mcc$formerMod : mcc$owner;
        this.mcc$formerNamespace = java.util.Objects.equals(former, mcc$owner) ? null : former == null ? "legacyconnector" : former;
        if (register) id = mcc$resolveIdConflict(id, mcc$owner, getClass());
        this.biomeID = id;
        this.rootHeight = height_Default.rootHeight;
        // up to 1.6.4 a biome that sets no height had 0.1 and 0.3
        this.heightVariation = legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(getClass()) ? 0.3F : height_Default.variation;
        this.temperature = 0.5F;
        this.rainfall = 0.5F;
        this.theBiomeDecorator = createBiomeDecorator();
        addDefaultSpawns();
        if (register && id >= 0 && id < biomeList.length) biomeList[id] = this;
        this.mcc$offList = !register && this.mcc$owner != null;
        if (mcc$offList) {
            synchronized (Unlisted.BIOMES) {
                Unlisted.BIOMES.add(this);
            }
        }
        try {
            addDefaultFlowers();
        } catch (RuntimeException e) {
            // a subclass's flowers that need its own fields: it adds them itself
        }
    }

    /**
     * Two mods configured for the same biome id (ChromatiCraft and Eternal Frost both default to 47-49). 1.7.10 let the later one
     * overwrite the slot, and the player had to edit a config (DragonAPI refuses to load on the collision). The game here has no biome
     * id limit and generates every legacy biome by name, so the later mod's biome takes a free id instead: the first mod's id lookups
     * still find its own biome, and the later mod reads its biome's id from the instance ({@code biomeID}), as its generators do.
     */
    private static int mcc$resolveIdConflict(int id, String owner, Class<?> cls) {
        if (owner == null || id < 0 || id >= biomeList.length) return id;
        BiomeGenBase taken = biomeList[id];
        if (taken == null || taken.mcc$owner != null && taken.mcc$owner.equals(owner)) return id;
        // a vanilla biome: 1.7.10 mods overwrote the slot. For a 1.6.4/1.5.2/1.4.7 mod the slots above 1.6.4's last vanilla biome were free
        // (a 1.5.2 mod's oil biomes default to 160/161, 1.7.10's mutated Mega Taiga ones): such a biome moves to a free id like a clash
        // between two mods, and the vanilla biome stays.
        if (taken.mcc$owner == null && (id <= mcc$lastIdEraVanillaBiome() || !legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(cls))) return id;
        // from the top down: mods' configs default to low ids (ASJCore's Helheim to 40), and a biome built later checks that its
        // configured id still holds its own biome, so a moved biome must not take an id another mod has yet to fill
        int free = mcc$freeId(255);
        if (free < 0) free = mcc$freeId(biomeList.length - 2); // the raised limit of a pack; its last id stands for "none"
        if (free < 0) return id;
        RESERVED_IDS.add(free);
        MOVED.put(cls.getName() + "@" + id, free);
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Biomes").warn("Biome id {} of {} ({}) is already used by {} ({}); it gets the free id {} instead",
                id, owner, cls.getSimpleName(), taken.mcc$owner == null ? "minecraft" : taken.mcc$owner, taken.getClass().getSimpleName(), free);
        return free;
    }

    /** The highest free id from {@code top} down, or -1. */
    private static int mcc$freeId(int top) {
        for (int i = top; i >= 40; i--) {
            if (i >= 128 && i <= 167) continue; // vanilla's mutated variants
            if (biomeList[i] == null && !RESERVED_IDS.contains(i)) return i;
        }
        return -1;
    }

    private static int mcc$lastIdEraVanilla = -1;

    /** The highest vanilla biome id of 1.6.4 (22, Jungle Hills); 1.5.2 and 1.4.7 had the same list. */
    public static int mcc$lastIdEraVanillaBiome() {
        if (mcc$lastIdEraVanilla < 0) {
            int max = 0;
            for (var e : legacyconnector.v1_6_4.net.minecraft.util.VanillaIds.get().biomes) max = Math.max(max, e.id());
            mcc$lastIdEraVanilla = max;
        }
        return mcc$lastIdEraVanilla;
    }

    /** Ids handed out by {@link #mcc$resolveIdConflict} (the slot is filled at the end of the constructor). */
    private static final Set<Integer> RESERVED_IDS = new HashSet<>();

    /** Biomes {@link #mcc$resolveIdConflict} moved: "class@configured id" to the id they got. */
    private static final java.util.Map<String, Integer> MOVED = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The id a biome of {@code cls} that its mod configured for {@code configured} holds now: the configured id, or the free id it got
     * when another mod's biome already held that one. For id registries of library mods that record the config value next to the class
     * and later check the slot (DragonAPI's collision tracker), so they see where the biome really is.
     */
    public static int mcc$idNow(int configured, Class<?> cls) {
        if (cls == null || configured < 0 || configured >= biomeList.length) return configured;
        BiomeGenBase at = biomeList[configured];
        if (at != null && at.getClass() == cls) return configured;
        Integer moved = MOVED.get(cls.getName() + "@" + configured);
        return moved != null ? moved : configured;
    }

    /**
     * 1.7.10's constructor gave every biome the vanilla creature lists (biomes and mods then clear or extend them). Mods read them:
     * Thaumcraft adds its angry zombies only to biomes whose monster list is not empty.
     */
    private void addDefaultSpawns() {
        spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySpider.class, 100, 4, 4));
        spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie.class, 100, 4, 4));
        spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySkeleton.class, 100, 4, 4));
        spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCreeper.class, 100, 4, 4));
        spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySlime.class, 100, 4, 4));
        spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityEnderman.class, 10, 1, 4));
        // read in 1.7.10; a mod for 1.6.4 or older keeps the list it had here
        if (!legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(getClass())) {
            spawnableMonsterList.add(new SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityWitch.class, 5, 1, 1));
        }
        spawnableCreatureList.add(new SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySheep.class, 12, 4, 4));
        spawnableCreatureList.add(new SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig.class, 10, 4, 4));
        spawnableCreatureList.add(new SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityChicken.class, 10, 4, 4));
        spawnableCreatureList.add(new SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityCow.class, 8, 4, 4));
        spawnableWaterCreatureList.add(new SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySquid.class, 10, 4, 4));
        spawnableCaveCreatureList.add(new SpawnListEntry(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityBat.class, 10, 8, 8));
    }

    /** Forge: the decorator after {@code BiomeEvent.CreateDecorator}, whose listeners may give the biome one of their own. */
    public BiomeDecorator getModdedBiomeDecorator(BiomeDecorator original) {
        var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.TERRAIN_GEN_BUS;
        if (!bus.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.BiomeEvent.CreateDecorator.class)) return original;
        var event = new legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.BiomeEvent.CreateDecorator(this, original);
        bus.post(event);
        return event.newBiomeDecorator == null ? original : event.newBiomeDecorator;
    }

    public BiomeDecorator createBiomeDecorator() {
        return getModdedBiomeDecorator(new BiomeDecorator());
    }

    public BiomeGenBase setTemperatureRainfall(float temperature, float rainfall) {
        this.temperature = temperature;
        this.rainfall = rainfall;
        return this;
    }

    public final BiomeGenBase setHeight(Height height) {
        this.rootHeight = height.rootHeight;
        this.heightVariation = height.variation;
        return this;
    }

    public BiomeGenBase setDisableRain() {
        this.enableRain = false;
        return this;
    }

    public BiomeGenBase setEnableSnow() {
        this.enableSnow = true;
        return this;
    }

    public BiomeGenBase setBiomeName(String name) {
        this.biomeName = name;
        return this;
    }

    public BiomeGenBase setColor(int color) {
        return func_150557_a(color, false);
    }

    /** The biome's colour; {@code darkerMap} draws it half as bright on maps (field_150609_ah), as the variants did. */
    public BiomeGenBase func_150557_a(int color, boolean darkerMap) {
        this.color = color;
        this.field_150609_ah = darkerMap ? (color & 16711422) >> 1 : color;
        return this;
    }

    /** Sets the colour the biome has on maps (field_150609_ah) without touching its main colour. */
    public BiomeGenBase func_150563_c(int color) {
        this.field_150609_ah = color;
        return this;
    }

    public BiomeGenBase func_76733_a(int color) {
        this.fillerBlockMetadata = color;
        return this;
    }

    /** Makes this biome's mutated variant, at its id + 128. */
    public BiomeGenBase createMutation() {
        return new BiomeGenMutated(this.biomeID + 128, this);
    }

    public boolean getEnableSnow() {
        return func_150559_j();
    }

    /** Whether the biome is snowy (shores next to it become cold beaches). */
    public boolean func_150559_j() {
        return enableSnow;
    }

    public List<SpawnListEntry> getSpawnableList(legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType type) {
        // no switch: mods add constants to the enum, perhaps after this class was loaded; 1.7.10 had no list for those
        if (type == legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.monster) return spawnableMonsterList;
        if (type == legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.creature) return spawnableCreatureList;
        if (type == legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.waterCreature) return spawnableWaterCreatureList;
        return type == legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.ambient ? spawnableCaveCreatureList : null;
    }

    /** Forge: the flowers bonemeal and the generator may place in the biome (mods clear and refill it). */
    public List<FlowerEntry> flowers = new ArrayList<>();

    public void addFlower(legacyconnector.v1_7_10.net.minecraft.block.Block block, int meta, int weight) {
        flowers.add(new FlowerEntry(block, meta, weight));
    }

    public void addDefaultFlowers() {
        addFlower(legacyconnector.v1_7_10.net.minecraft.init.Blocks.yellow_flower, 0, 20);
        addFlower(legacyconnector.v1_7_10.net.minecraft.init.Blocks.red_flower, 0, 10);
    }

    /** Forge: one flower a biome may grow (block, metadata and weight). */
    public static class FlowerEntry extends legacyconnector.v1_7_10.net.minecraft.util.WeightedRandom.Item {
        public final legacyconnector.v1_7_10.net.minecraft.block.Block block;
        public final int metadata;

        public FlowerEntry(legacyconnector.v1_7_10.net.minecraft.block.Block block, int metadata, int weight) {
            super(weight);
            this.block = block;
            this.metadata = metadata;
        }
    }

    /** The flower bonemeal names for grass in this biome: a dandelion twice as often as a poppy. */
    public String func_150572_a(Random rand, int x, int y, int z) {
        return rand.nextInt(3) > 0 ? "dandelion" : "poppy";
    }

    /** Forge: the grass colour after {@code BiomeEvent.GetGrassColor} handlers. */
    public int getModdedBiomeGrassColor(int original) {
        if (org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.probing()) return original;
        var event = new legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.BiomeEvent.GetGrassColor(this, original);
        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event.newColor;
    }

    /** Forge: the foliage colour after {@code BiomeEvent.GetFoliageColor} handlers. */
    public int getModdedBiomeFoliageColor(int original) {
        if (org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.probing()) return original;
        var event = new legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.BiomeEvent.GetFoliageColor(this, original);
        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event.newColor;
    }

    /** Forge: the water tint after {@code BiomeEvent.GetWaterColor} handlers. */
    public int getWaterColorMultiplier() {
        if (org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.probing()) return waterColorMultiplier;
        var event = new legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.BiomeEvent.GetWaterColor(this, waterColorMultiplier);
        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event.newColor;
    }

    public boolean canSpawnLightningBolt() {
        return !enableSnow && enableRain;
    }

    public boolean isHighHumidity() {
        return rainfall > 0.85F;
    }

    public float getSpawningChance() {
        return 0.1F;
    }

    public final int getIntRainfall() {
        return (int) (rainfall * 65536.0F);
    }

    public final float getFloatRainfall() {
        return rainfall;
    }

    /** The temperature as a 16.16 fixed point number (1.7.10: used by the temperature-to-colour maps and by mods comparing biomes). */
    public final int getIntTemperature() {
        return (int) (temperature * 65536.0F);
    }

    public final float getFloatTemperature(int x, int y, int z) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.TEMPERATURE.listed() || org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.TEMPERATURE_RESULT.listed()) return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.temperature(this, x, y, z, () -> mcc$temperatureAt(x, y, z));
        return mcc$temperatureAt(x, y, z);
    }

    private float mcc$temperatureAt(int x, int y, int z) {
        if (y <= 64) return temperature;
        float noise = (float) temperatureNoise.func_151601_a(x * 1.0D / 8.0D, z * 1.0D / 8.0D) * 4.0F;
        return temperature - (noise + y - 64.0F) * 0.05F / 30.0F;
    }

    /** Vanilla's surface pass for one column of freshly generated terrain (mods override it for their own layering). */
    public void genTerrainBlocks(World world, Random rand, Block[] blocks, byte[] meta, int x, int z, double noise) {
        genBiomeTerrain(world, rand, blocks, meta, x, z, noise);
    }

    public final void genBiomeTerrain(World world, Random rand, Block[] blocks, byte[] meta, int x, int z, double noise) {
        mcc$terrain(world, rand, blocks, meta, x, z, noise, this.topBlock, this.topBlockMetadata, this.fillerBlock);
    }

    /**
     * {@link #genBiomeTerrain} with the ground given: the biomes that choose it per column wrote it into their fields first, which other threads read here.
     */
    final void mcc$terrain(World world, Random rand, Block[] blocks, byte[] meta, int x, int z, double noise, Block topBlock, int topBlockMetadata, Block fillerBlock) {
        Block top = topBlock;
        byte topMeta = (byte) (topBlockMetadata & 255);
        Block filler = fillerBlock;
        int depth = -1;
        int layer = (int) (noise / 3.0D + 3.0D + rand.nextDouble() * 0.25D);
        int cx = x & 15;
        int cz = z & 15;
        int height = blocks.length / 256;
        for (int y = height - 1; y >= 0; --y) {
            int i = (cz * 16 + cx) * height + y;
            if (y <= rand.nextInt(5)) {
                blocks[i] = Blocks.bedrock;
                continue;
            }
            Block b = blocks[i];
            if (b == null || b == Blocks.air) {
                depth = -1;
            } else if (b == Blocks.stone) {
                if (depth == -1) {
                    if (layer <= 0) {
                        top = null;
                        topMeta = 0;
                        filler = Blocks.stone;
                    } else if (y >= 59 && y <= 64) {
                        top = topBlock;
                        topMeta = (byte) (topBlockMetadata & 255);
                        filler = fillerBlock;
                    }
                    if (y < 63 && (top == null || top == Blocks.air)) {
                        top = getFloatTemperature(x, y, z) < 0.15F ? Blocks.ice : Blocks.water;
                        topMeta = 0;
                    }
                    depth = layer;
                    if (y >= 62) {
                        blocks[i] = top;
                        meta[i] = topMeta;
                    } else if (y < 56 - layer) {
                        top = null;
                        filler = Blocks.stone;
                        blocks[i] = Blocks.gravel;
                    } else {
                        blocks[i] = filler;
                    }
                } else if (depth > 0) {
                    --depth;
                    blocks[i] = filler;
                    if (depth == 0 && filler == Blocks.sand) {
                        depth = rand.nextInt(4) + Math.max(0, y - 63);
                        filler = Blocks.sandstone;
                    }
                }
            }
        }
    }

    public void decorate(World world, Random rand, int chunkX, int chunkZ) {
        if (theBiomeDecorator.biome == null) theBiomeDecorator.biome = this;
        theBiomeDecorator.decorate(world, rand, chunkX, chunkZ);
    }

    /** Whether everything a biome class adds beside its decorator is made here; elsewhere the modern biome makes the plants, wells, melons and vines. */
    static boolean mcc$own(World world) {
        return BiomeDecorator.mcc$own(world);
    }

    /** The same for what the modern biome a mod's biome is made from may lack (dark oaks, emeralds, boulders): also made for a mod's biome in the overworld. */
    final boolean mcc$byClass(World world) {
        return mcc$owner != null || mcc$own(world);
    }

    /** Tries double plants of the type ({@code WorldGenDoublePlant}) in the chunk. A generator of its own: the shared one keeps the type in a field. */
    static void mcc$doublePlants(World world, Random rand, int chunkX, int chunkZ, int type, int tries) {
        var plants = new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenDoublePlant();
        plants.func_150548_a(type);
        for (int i = 0; i < tries; i++) {
            int x = chunkX + rand.nextInt(16) + 8, z = chunkZ + rand.nextInt(16) + 8;
            plants.generate(world, rand, x, rand.nextInt(world.getHeightValue(x, z) + 32), z);
        }
    }

    protected static final legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenDoublePlant genTallFlowers =
            legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenDoublePlant.mcc$shared();
    protected legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenTrees worldGeneratorTrees =
            new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenTrees(false);
    protected legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenBigTree worldGeneratorBigTree =
            new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenBigTree(false);
    protected legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenSwamp worldGeneratorSwamp =
            new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenSwamp();

    /** The tree generator for one tree of this biome (mods override this to grow their own trees). */
    public legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenAbstractTree func_150567_a(Random rand) {
        return rand.nextInt(10) == 0 ? worldGeneratorBigTree : worldGeneratorTrees;
    }

    /** 1.6.4's name (and result type) of the tree choice; mods override it. The default is the 1.7.10 choice. */
    public legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenerator getRandomWorldGenForTrees(Random rand) {
        return func_150567_a(rand);
    }

    /** 1.6.4's birch generator field (the forest biomes used it). */
    protected legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenForest worldGeneratorForest =
            new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenForest(false, false);

    /** The plant generator for one grass patch of this biome. */
    public legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenerator getRandomWorldGenForGrass(Random rand) {
        return new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenTallGrass(
                legacyconnector.v1_7_10.net.minecraft.init.Blocks.tallgrass, 1);
    }

    /** The colour map's grass for the climate at the position. */
    public int getBiomeGrassColor(int x, int y, int z) {
        return getModdedBiomeGrassColor(mcc$mapGrass(x, y, z));
    }

    /** The leaves of this climate, as the game's colour map has them. */
    public int getBiomeFoliageColor(int x, int y, int z) {
        return getModdedBiomeFoliageColor(mcc$mapFoliage(x, y, z));
    }

    /** {@code ColorizerGrass} for the climate at the position, before the event and before a biome's own colour. */
    public final int mcc$mapGrass(int x, int y, int z) {
        return legacyconnector.v1_7_10.net.minecraft.world.ColorizerGrass.getGrassColor(mcc$unit(getFloatTemperature(x, y, z)), mcc$unit(getFloatRainfall()));
    }

    /** {@code ColorizerFoliage} for the climate at the position. */
    public final int mcc$mapFoliage(int x, int y, int z) {
        return legacyconnector.v1_7_10.net.minecraft.world.ColorizerFoliage.getFoliageColor(mcc$unit(getFloatTemperature(x, y, z)), mcc$unit(getFloatRainfall()));
    }

    private static float mcc$unit(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    /**
     * The modern grass modifier that does per block what this biome's 1.7.10 class did, or null: {@code swamp}, {@code dark_forest}. Only when the
     * colour is that class's and not the mod's own ({@code own}: a class of the mod declares {@code getBiomeGrassColor}).
     */
    public String mcc$grassModifier(java.util.function.Predicate<BiomeGenBase> own) {
        return null;
    }

    public int getSkyColorByTemp(float temp) {
        temp /= 3.0F;
        temp = Math.max(-1.0F, Math.min(1.0F, temp));
        return java.awt.Color.HSBtoRGB(0.62222224F - temp * 0.05F, 0.5F + temp * 0.1F, 1.0F);
    }

    public boolean isEqualTo(BiomeGenBase other) {
        return other == this || other != null && getBiomeClass() == other.getBiomeClass();
    }

    public Class<? extends BiomeGenBase> getBiomeClass() {
        return getClass();
    }

    public TempCategory getTempCategory() {
        if (temperature < 0.2F) return TempCategory.COLD;
        if (temperature < 1.0F) return TempCategory.MEDIUM;
        return TempCategory.WARM;
    }

    public static BiomeGenBase[] getBiomeGenArray() {
        return biomeList;
    }

    /** As in 1.7.10: null for an unused id (mods check it to find free biome ids). */
    public static BiomeGenBase getBiome(int id) {
        return id >= 0 && id < biomeList.length ? biomeList[id] : ocean;
    }

    /** The biome of an id as the world generator uses it: unused ids are oceans. */
    public static BiomeGenBase mcc$biomeOrOcean(int id) {
        return id >= 0 && id < biomeList.length && biomeList[id] != null ? biomeList[id] : ocean;
    }

    /** True for biomes created by legacy mods (generated as modern biomes by Legacy Connector). */
    public boolean mcc$isModBiome() {
        // a free id between the vanilla mutated ones is the mod's too (Shadow World's Labyrinth at 138 generated as plains), and so is a
        // mutated vanilla id that a mod's own biome class took over (its Shadow Taiga at 130 and 132 generated as desert and flower forest);
        // a mod class in a base vanilla id (0-39) replaces that vanilla biome and stays it
        if (mcc$owner == null) return false;
        if (mcc$isUnlisted() || !org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.isVanillaBiomeId(biomeID)) return true;
        return biomeID >= 128 && !getClass().getName().startsWith("legacyconnector.");
    }

    /**
     * Whether a mod put this biome of its own in the place of one of the game's ({@code getBiomeGenArray()[forest.biomeID] = mine}). It generates as that
     * vanilla biome, which keeps its modern id; what the mod's biome adds comes on top (LegacyBiomes).
     */
    public boolean mcc$replacesVanilla() {
        return mcc$owner != null && biomeID >= 0 && biomeID < biomeList.length && biomeList[biomeID] == this && !mcc$isModBiome();
    }

    /** The game's own biome this one was built around (a field of the mod's class holds it, and the mod decorates with it first), or null. */
    public BiomeGenBase mcc$gameBiomeWithin() {
        for (Class<?> c = getClass(); c != null && c != BiomeGenBase.class && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !BiomeGenBase.class.isAssignableFrom(f.getType())) continue;
                try {
                    f.setAccessible(true);
                    if (!(f.get(this) instanceof BiomeGenBase held) || held == this) continue;
                    // around another mod's replacement, which is around the game's
                    BiomeGenBase game = held.mcc$owner == null ? held : held.mcc$gameBiomeWithin();
                    if (game != null) return game;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    // not readable: as if it were not there
                }
            }
        }
        return null;
    }

    private final boolean mcc$offList;

    /**
     * Mod biomes kept out of the global list (Forge's {@code register = false}): a mod with its own biome array per dimension
     * numbers them from 0, so their ids say nothing and only the instance does.
     */
    private static final class Unlisted {
        static final List<BiomeGenBase> BIOMES = new ArrayList<>();
    }

    public boolean mcc$isUnlisted() {
        return mcc$offList && !(biomeID >= 0 && biomeID < biomeList.length && biomeList[biomeID] == this);
    }

    /** The named unlisted biomes of the mods. */
    public static List<BiomeGenBase> mcc$unlistedBiomes() {
        List<BiomeGenBase> out = new ArrayList<>();
        synchronized (Unlisted.BIOMES) {
            for (BiomeGenBase b : Unlisted.BIOMES) if (b.biomeName != null && !b.biomeName.isBlank() && b.mcc$isUnlisted()) out.add(b);
        }
        return out;
    }

    /**
     * Id of the modern biome generated for this legacy biome: {@code <owner>:<biome name>}, or the name a mapping list gives it
     * ({@code biomes.names}, keyed by the biome's id or name; the derived id stays an alias, core/NameMappings).
     */
    public net.minecraft.resources.ResourceLocation mcc$modernId() {
        String name = biomeName == null || biomeName.isBlank() ? "biome_" + biomeID : biomeName;
        var derived = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(mcc$owner == null ? "legacyconnector" : mcc$owner,
                org.kylebeep.legacyconnector.core.Ids.normalizePath(name).replace('/', '_'));
        var now = mcc$owner == null ? derived : org.kylebeep.legacyconnector.core.NameMappings.mapped(org.kylebeep.legacyconnector.core.NameMappings.Kind.BIOME,
                derived, null, biomeID, biomeName);
        if (mcc$formerNamespace != null) org.kylebeep.legacyconnector.core.NameMappings.formerly(org.kylebeep.legacyconnector.core.NameMappings.Kind.BIOME,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(mcc$formerNamespace, derived.getPath()), now);
        return now;
    }

    @Override
    public String toString() {
        return "LegacyBiome{" + biomeID + " " + biomeName + "}";
    }

    public static class Height {
        public float rootHeight;
        public float variation;

        public Height(float rootHeight, float variation) {
            this.rootHeight = rootHeight;
            this.variation = variation;
        }

        public Height attenuate() {
            return new Height(rootHeight * 0.8F, variation * 0.6F);
        }
    }

    public static class SpawnListEntry extends legacyconnector.v1_7_10.net.minecraft.util.WeightedRandom.Item {
        public Class<?> entityClass;
        public int minGroupCount;
        public int maxGroupCount;
        /** The biome {@code EntityRegistry.addSpawn} put this entry of a mod's mob into: it spawns there through a biome modifier, not from the list. */
        public transient BiomeGenBase mcc$registered;

        public SpawnListEntry(Class<?> entityClass, int weight, int min, int max) {
            super(weight);
            this.entityClass = entityClass;
            this.minGroupCount = min;
            this.maxGroupCount = max;
        }

        @Override
        public String toString() {
            return entityClass.getSimpleName() + "*(" + minGroupCount + "-" + maxGroupCount + "):" + itemWeight;
        }
    }

    public enum TempCategory {
        OCEAN, COLD, MEDIUM, WARM
    }

    /** A biome of the game: its flowers before any mod touched them, else null. */
    private List<FlowerEntry> mcc$firstFlowers;

    /** Whether a mod changed the flowers of a biome of the game. */
    public static boolean mcc$flowersChanged() {
        for (BiomeGenBase b : biomeList) if (b != null && b.mcc$firstFlowers != null && !b.mcc$firstFlowers.equals(b.flowers)) return true;
        return false;
    }

    /**
     * Bone meal's flower in a mod's biome; false in one of the game's. Before 1.7 no biome had a list, every flower came from Forge's one, and it was one of
     * ten plants, not of eight: one in five of these is tall grass.
     */
    public boolean mcc$boneMealFlower(legacyconnector.v1_7_10.net.minecraft.world.World world, Random rand, int x, int y, int z) {
        if (mcc$owner == null) return false;
        if (!legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(getClass())) {
            plantFlower(world, rand, x, y, z);
        } else if (rand.nextInt(5) != 0) {
            legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.plantGrass(world, x, y, z);
        } else if (legacyconnector.v1_7_10.net.minecraft.init.Blocks.tallgrass.canBlockStay(world, x, y, z)) {
            world.setBlock(x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.tallgrass, 1, 3);
        }
        return true;
    }

    /**
     * {@link #plantFlower} in a biome of the game: false, and nothing planted, when the flower drawn is one of the game's own and
     * the game may choose for itself. A biome a mod took one of them from gets the drawn one.
     */
    public boolean mcc$plantAdded(legacyconnector.v1_7_10.net.minecraft.world.World world, Random rand, int x, int y, int z) {
        if (mcc$firstFlowers == null || mcc$firstFlowers.equals(flowers)) return false;
        FlowerEntry f = mcc$drawFlower(rand);
        if (f != null && mcc$firstFlowers.contains(f) && flowers.containsAll(mcc$firstFlowers)) return false;
        mcc$plant(f, world, x, y, z);
        return true;
    }

    /** Forge: grows one of the biome's flowers (by weight) where it can stay. */
    public void plantFlower(legacyconnector.v1_7_10.net.minecraft.world.World world, Random rand, int x, int y, int z) {
        mcc$plant(mcc$drawFlower(rand), world, x, y, z);
    }

    private FlowerEntry mcc$drawFlower(Random rand) {
        if (flowers == null || flowers.isEmpty()) return null;
        int total = 0;
        for (FlowerEntry f : flowers) total += Math.max(0, f.itemWeight);
        if (total <= 0) return null;
        int pick = rand.nextInt(total);
        for (FlowerEntry f : flowers) {
            pick -= Math.max(0, f.itemWeight);
            if (pick < 0) return f;
        }
        return null;
    }

    private static void mcc$plant(FlowerEntry f, legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (f != null && f.block != null && f.block.canBlockStay(world, x, y, z)) world.setBlock(x, y, z, f.block, f.metadata, 3);
    }

}
