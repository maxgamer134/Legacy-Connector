package legacyconnector.v1_7_10.net.minecraft.world.gen.structure;

import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair;
import legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.gen.MapGenBase;

/**
 * Structure generator: decides per chunk whether a structure starts there ({@link #canSpawnStructureAtCoords}), lays
 * its pieces out, and places the pieces that intersect each chunk as it is populated. The starts are saved with the
 * dimension under the structure's name, with what building changed in them (the ground a hut was set on, placed chests); one the save does not
 * have, or whose pieces have no saved name, is laid out again from the seed.
 */
public abstract class MapGenStructure extends MapGenBase {
    protected Map structureMap = new org.kylebeep.legacyconnector.core.worldgen.StartMap();

    /** The structure starts by chunk key, for the layer's helpers (the field is protected). */
    public static Map mcc$structureMap(MapGenStructure gen) {
        return gen.structureMap;
    }

    /** A loading-time generator survives the server, but its world and starts do not. */
    public static void mcc$releaseWorld(MapGenStructure generator) {
        synchronized (generator) {
            generator.worldObj = null;
            generator.field_143029_e = null;
            generator.structureMap.clear();
        }
    }

    {
        org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.add(this);
        org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyStructures.track(this);
    }

    /**
     * 1.7.10 made this abstract; 1.6.4 and older structure generators (Twilight Forest's major feature...) have no such method, so it has a
     * default naming the class (it only keys the saved structure data).
     */
    public String getStructureName() {
        String n = getClass().getSimpleName();
        return n.isEmpty() ? "Structure" : n;
    }

    @Override
    protected final void func_151538_a(World world, int cx, int cz, int p4, int p5, Block[] blocks) {
        func_143027_a(world);
        if (!this.structureMap.containsKey(ChunkCoordIntPair.chunkXZ2Int(cx, cz))) {
            this.rand.nextInt();
            if (this.canSpawnStructureAtCoords(cx, cz)) {
                StructureStart start = this.getStructureStart(cx, cz);
                this.structureMap.put(ChunkCoordIntPair.chunkXZ2Int(cx, cz), start);
                this.func_143026_a(cx, cz, start);
            }
        }
    }

    /**
     * In a dimension where this generator is a modern structure ({@code MapGenStructures1710}) the game lays out the starts: the
     * legacy pass over the neighbouring chunks is skipped (it would also reseed {@link #rand} under the game's lay-out).
     */
    /** The obfuscated name of {@link #getStructureName}. */
    public String func_143025_a() {
        return getStructureName();
    }

    @Override
    public void generate(legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider provider, World world, int chunkX, int chunkZ, Block[] blocks) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.MapGenStructures1710.modern(this, world, false)) return;
        org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyGeneration.withGenerator(world, this, () -> super.generate(provider, world, chunkX, chunkZ, blocks));
    }

    public boolean generateStructuresInChunk(World world, Random rand, int cx, int cz) {
        // a modern structure: the game places its pieces in this chunk, now that the mod asked for them
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.MapGenStructures1710.modern(this, world, true)) return false;
        func_143027_a(world);
        int k = (cx << 4) + 8;
        int l = (cz << 4) + 8;
        boolean flag = false;
        for (Object o : this.structureMap.entrySet().toArray()) {
            var entry = (Map.Entry<?, ?>) o;
            StructureStart start = (StructureStart) entry.getValue();
            if (start != null && start.isSizeableStructure() && start.getBoundingBox().intersectsWith(k, l, k + 15, l + 15)) {
                start.mcc$whole(() -> start.generateStructure(world, rand, new StructureBoundingBox(k, l, k + 15, l + 15))); // a mod's start may build its pieces itself
                flag = true;
                // by the chunk it is kept under: starts of mods from before 1.7 do not know theirs
                if (entry.getKey() instanceof Long key) this.func_143026_a((int) (long) key, (int) (key >> 32), start);
            }
        }
        return flag;
    }

    public boolean hasStructureAt(int x, int y, int z) {
        mcc$loadKnown();
        return this.func_143028_c(x, y, z) != null || mcc$gamesHere() && org.kylebeep.legacyconnector.v1_7_10.bridge.GameStructures1710.inPiece(this.worldObj,
                org.kylebeep.legacyconnector.v1_7_10.bridge.GameStructures1710.kinds(getStructureName()), new net.minecraft.core.BlockPos(x, y, z));
    }

    /** The saved starts, once the generator knows its world (without one they would be looked for nowhere, for good). */
    private void mcc$loadKnown() {
        if (this.worldObj != null) func_143027_a(this.worldObj);
    }

    protected StructureStart func_143028_c(int x, int y, int z) {
        for (Object o : this.structureMap.values()) {
            StructureStart start = (StructureStart) o;
            if (start != null && start.isSizeableStructure() && start.getBoundingBox().intersectsWith(x, z, x, z)) {
                for (Object c : start.getComponents()) {
                    if (((StructureComponent) c).getBoundingBox().isVecInside(x, y, z)) return start;
                }
            }
        }
        return null;
    }

    public boolean func_142038_b(int x, int y, int z) {
        mcc$loadKnown();
        for (Object o : this.structureMap.values()) {
            StructureStart start = (StructureStart) o;
            if (start != null && start.isSizeableStructure() && start.getBoundingBox().intersectsWith(x, z, x, z)) return true;
        }
        return mcc$gamesHere() && org.kylebeep.legacyconnector.v1_7_10.bridge.GameStructures1710.inBox(this.worldObj,
                org.kylebeep.legacyconnector.v1_7_10.bridge.GameStructures1710.kinds(getStructureName()), new net.minecraft.core.BlockPos(x, y, z));
    }

    public ChunkPosition getNearestInstance(World world, int x, int y, int z) {
        org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyGeneration.withGenerator(world, this, () -> mcc$layOutNear(world, x, z));
        return mcc$nearestKnown(x, y, z);
    }

    private void mcc$layOutNear(World world, int x, int z) {
        this.worldObj = world;
        this.rand.setSeed(world.getSeed());
        long l = this.rand.nextLong();
        long i1 = this.rand.nextLong();
        long j1 = (long) (x >> 4) * l;
        long k1 = (long) (z >> 4) * i1;
        this.rand.setSeed(j1 ^ k1 ^ world.getSeed());
        this.func_151538_a(world, x >> 4, z >> 4, 0, 0, null);
    }

    /**
     * The nearest structure among those laid out and those whose places are known in advance ({@link #getCoordList}). It lays nothing out and draws no
     * number, so the server thread may ask while chunks are generated.
     */
    public final ChunkPosition mcc$nearestKnown(int x, int y, int z) {
        double best = Double.MAX_VALUE;
        ChunkPosition found = null;
        for (Object o : this.structureMap.values()) {
            StructureStart start = (StructureStart) o;
            if (start != null && start.isSizeableStructure() && !start.getComponents().isEmpty()) {
                ChunkPosition p = ((StructureComponent) start.getComponents().get(0)).func_151553_a();
                int dx = p.chunkPosX - x;
                int dy = p.chunkPosY - y;
                int dz = p.chunkPosZ - z;
                double d = dx * dx + dy * dy + dz * dz;
                if (d < best) {
                    best = d;
                    found = p;
                }
            }
        }
        if (found != null) return found;
        if (mcc$gamesHere()) {
            var at = org.kylebeep.legacyconnector.v1_7_10.bridge.GameStructures1710.nearest(this.worldObj, getStructureName(), x, y, z);
            if (at != null) return new ChunkPosition(at.getX(), at.getY(), at.getZ());
        }
        List list = this.getCoordList();
        if (list != null) {
            ChunkPosition nearest = null;
            for (Object o : list) {
                ChunkPosition p = (ChunkPosition) o;
                int dx = p.chunkPosX - x;
                int dy = p.chunkPosY - y;
                int dz = p.chunkPosZ - z;
                double d = dx * dx + dy * dy + dz * dz;
                if (d < best) {
                    best = d;
                    nearest = p;
                }
            }
            return nearest;
        }
        return null;
    }

    protected List getCoordList() {
        return null;
    }

    /**
     * The saved starts of this generator (mods read it by reflection to update a start, Twilight Forest marks conquered
     * strongholds in it): the dimension's saved data, in memory only where there is no level.
     */
    private volatile MapGenStructureData field_143029_e;

    /** Loads the saved starts of the dimension, once. */
    protected void func_143027_a(World world) {
        if (field_143029_e != null) return;
        boolean saved = world != null && world.mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel;
        mcc$load(world, saved ? World.mcc$get$perWorldStorage(world) : null);
    }

    /** A saved piece may ask the world for its biomes, as laying out does: the same monitors in the same order. */
    final void mcc$load(World world, legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage storage) {
        org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyGeneration.withGenerator(world, this, () -> mcc$read(world, storage));
    }

    private void mcc$read(World world, legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage storage) {
        if (field_143029_e != null) return;
        String name = getStructureName();
        MapGenStructureData data = null;
        if (storage != null) {
            // one data object per dimension and name, also when two generators start at once
            data = storage.mcc$one(name, () -> {
                MapGenStructureData saved = null;
                try {
                    saved = (MapGenStructureData) storage.loadData(MapGenStructureData.class, name);
                } catch (RuntimeException e) {
                    org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("saved structures " + name, this, e);
                }
                if (saved == null) {
                    saved = new MapGenStructureData(name);
                    storage.setData(name, saved);
                }
                return saved;
            });
            synchronized (data) {
                NBTTagCompound all = data.func_143041_a();
                for (Object key : new java.util.ArrayList<>(all.getKeySet())) {
                    if (!(all.getTag((String) key) instanceof NBTTagCompound tag) || !tag.hasKey("ChunkX") || !tag.hasKey("ChunkZ")) continue;
                    try {
                        StructureStart start = MapGenStructureIO.func_143035_a(tag, world);
                        // a piece of a mod that is gone: laid out again rather than built with a hole
                        if (start == null || start.getComponents().size() != tag.getTagList("Children", 10).tagCount()) continue;
                        this.structureMap.put(ChunkCoordIntPair.chunkXZ2Int(tag.getInteger("ChunkX"), tag.getInteger("ChunkZ")), start);
                    } catch (RuntimeException | LinkageError e) {
                        org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("saved structure " + name, this, e);
                    }
                }
            }
        }
        field_143029_e = data != null ? data : new MapGenStructureData(name);
    }

    /** Whether a start and all its pieces have a name to be read back by. */
    private static boolean named(StructureStart start) {
        if (start.getBoundingBox() == null || MapGenStructureIO.func_143033_a(start) == null) return false;
        for (Object piece : start.getComponents()) {
            if (((StructureComponent) piece).getBoundingBox() == null || MapGenStructureIO.func_143036_a((StructureComponent) piece) == null) return false;
        }
        return true;
    }

    /** Records a start's current state (its pieces and the mod's own NBT) in the structure data. */
    protected void func_143026_a(int x, int z, StructureStart start) {
        func_143027_a(worldObj);
        if (start == null || !named(start)) return;
        try {
            field_143029_e.func_143043_a(start.func_143021_a(x, z), x, z);
            field_143029_e.markDirty();
        } catch (RuntimeException e) {
            // a start that cannot write itself is just not recorded
        }
    }

    /**
     * The start this generator lays out at a chunk, or null: what 1.7.10's {@code generate} pass did for that chunk (same seeding,
     * the generator's own {@link #canSpawnStructureAtCoords} and {@link #getStructureStart}), for the modern structure. The caller
     * holds the mod's generation lock.
     */
    public StructureStart mcc$startAt(World world, int cx, int cz) {
        StructureStart[] start = new StructureStart[1];
        org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyGeneration.withGenerator(world, this, () -> {
            this.worldObj = world;
            func_143027_a(world);
            long seed = world.getSeed();
            this.rand.setSeed(seed);
            long l = this.rand.nextLong();
            long i1 = this.rand.nextLong();
            this.rand.setSeed((long) cx * l ^ (long) cz * i1 ^ seed);
            this.rand.nextInt();
            // /place structure asks for a start here whatever the generator's own spacing says (LegacyPlace)
            if (!org.kylebeep.legacyconnector.core.worldgen.LegacyPlace.forced() && !this.canSpawnStructureAtCoords(cx, cz)) return;
            start[0] = this.getStructureStart(cx, cz);
        });
        return start[0];
    }

    /**
     * Whether the modern game places these structures itself: this is the game's generator, not a mod's that extends it, in the dimension that has them
     * ({@code home}) or in no world yet. A world type or provider whose own chunk generator makes that dimension has none of the modern game's.
     */
    protected final boolean mcc$gamesOwn(Class<? extends MapGenStructure> generator, int home) {
        if (getClass() != generator) return false;
        var provider = this.worldObj == null ? null : World.mcc$get$provider(this.worldObj);
        if (provider == null) return true;
        return provider.dimensionId == home && !org.kylebeep.legacyconnector.core.worldgen.OldStructures.in(this.worldObj.mcc$levelObject());
    }

    /** The dimension in which the modern game builds what this class built; null for a generator that is not the old game's own. */
    private static Integer mcc$home(Class<?> generator) {
        if (generator == MapGenNetherBridge.class) return -1;
        return generator == MapGenScatteredFeature.class || generator == MapGenVillage.class || generator == MapGenMineshaft.class || generator == MapGenStronghold.class
                ? 0 : null;
    }

    /** Whether the modern game's structures answer for this generator in the world it was given. */
    protected final boolean mcc$gamesHere() {
        Integer home = this.worldObj == null ? null : mcc$home(getClass());
        return home != null && mcc$gamesOwn(getClass(), home);
    }

    /** The old game's own generators of a chunk provider knew their world from its first chunk on; here the modern game makes the chunks. */
    public static void mcc$of(World world, MapGenBase... generators) {
        for (MapGenBase g : generators) if (g instanceof MapGenStructure s && s.worldObj == null && mcc$home(s.getClass()) != null) s.worldObj = world;
    }

    protected abstract boolean canSpawnStructureAtCoords(int x, int z);

    protected abstract StructureStart getStructureStart(int x, int z);
}
