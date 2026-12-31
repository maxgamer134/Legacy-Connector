package legacyconnector.v1_12_2.net.minecraft.world.gen.structure;

import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 generator of villages, for the dimensions whose terrain a mod's chunk generator makes and for a mod's own generator that extends it. In an
 * overworld the modern game generates they are the modern game's: there this one starts none, and {@code getNearestStructurePos} and
 * {@code isInsideStructure} answer from the modern structures (see {@code Structures1122}).
 */
public class MapGenVillage extends MapGenStructure {
    /** The biomes villages may start in (plains, desert, savanna, taiga, and those mods add through {@code BiomeManager.addVillageBiome}). */
    public static java.util.List<legacyconnector.v1_12_2.net.minecraft.world.biome.Biome> VILLAGE_SPAWN_BIOMES =
            new java.util.ArrayList<>(java.util.Arrays.asList(legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS, legacyconnector.v1_12_2.net.minecraft.init.Biomes.DESERT,
                    legacyconnector.v1_12_2.net.minecraft.init.Biomes.SAVANNA, legacyconnector.v1_12_2.net.minecraft.init.Biomes.TAIGA));

    /** Mods write these three by reflection or a mixin; the distances reach the modern villages too (LegacyVillageGrid), the size only those made here. */
    private int size;
    private int distance;
    private int minTownSeparation;

    public MapGenVillage() {
        this.distance = 32;
        this.minTownSeparation = 8;
    }

    /** {@code size} (of the villages) and {@code distance} (between them, in chunks), as the superflat settings give them. */
    public MapGenVillage(java.util.Map<String, String> options) {
        this();
        if (options == null) return;
        this.size = number(options.get("size"), this.size, 0);
        this.distance = number(options.get("distance"), this.distance, this.minTownSeparation + 1);
    }

    private static int number(String value, int fallback, int least) {
        try {
            return value == null ? fallback : Math.max(least, Integer.parseInt(value.trim()));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Whether villages stand where the game's own rule puts them (no subclass with another one). */
    public final boolean mcc$gamesPlacement() {
        for (Class<?> c = getClass(); c != MapGenVillage.class; c = c.getSuperclass()) {
            for (var m : org.kylebeep.legacyconnector.util.Declared.methods(c)) if (m.getName().equals("canSpawnStructureAtCoords") || m.getName().equals("getStructureStart")) return false;
        }
        return true;
    }

    public final org.kylebeep.legacyconnector.core.worldgen.LegacyVillageGrid mcc$grid() {
        return org.kylebeep.legacyconnector.core.worldgen.LegacyVillageGrid.of(this.distance, this.minTownSeparation);
    }

    @Override
    public String getStructureName() {
        return "Village";
    }

    /** One village in every field of {@code distance} chunks, where its middle lies in a biome of villages. */
    @Override
    protected boolean canSpawnStructureAtCoords(int chunkX, int chunkZ) {
        if (mcc$gamesOwn(MapGenVillage.class, 0)) return false;
        int fieldX = mcc$field(chunkX, this.distance);
        int fieldZ = mcc$field(chunkZ, this.distance);
        java.util.Random random = this.world.setRandomSeed(fieldX, fieldZ, 10387312);
        int x = fieldX * this.distance + random.nextInt(this.distance - 8);
        int z = fieldZ * this.distance + random.nextInt(this.distance - 8);
        return chunkX == x && chunkZ == z && this.world.getBiomeProvider().areBiomesViable(chunkX * 16 + 8, chunkZ * 16 + 8, 0, VILLAGE_SPAWN_BIOMES);
    }

    @Override
    protected StructureStart getStructureStart(int chunkX, int chunkZ) {
        if (mcc$gamesOwn(MapGenVillage.class, 0)) return StructureStart.mcc$empty(chunkX, chunkZ);
        return new Start(this.world, this.rand, chunkX, chunkZ, this.size);
    }

    @Override
    public BlockPos getNearestStructurePos(World worldIn, BlockPos pos, boolean findUnexplored) {
        this.world = worldIn;
        if (mcc$gamesOwn(MapGenVillage.class, 0)) return org.kylebeep.legacyconnector.v1_12_2.bridge.Structures1122.nearest(worldIn, "Village", pos, findUnexplored);
        return findNearestStructurePosBySpacing(worldIn, this, pos, this.distance, 8, 10387312, false, 100, findUnexplored);
    }

    @Override
    public boolean isInsideStructure(BlockPos pos) {
        if (mcc$gamesOwn(MapGenVillage.class, 0)) return org.kylebeep.legacyconnector.v1_12_2.bridge.Structures1122.inside(this.world, "Village", pos);
        return super.isInsideStructure(pos);
    }

    /** A village: its well, the roads leaving it and what stands along them. One with no more than two houses is not built. */
    public static class Start extends StructureStart {
        private boolean hasMoreThanTwoComponents;

        public Start() {
        }

        public Start(World worldIn, java.util.Random rand, int x, int z, int size) {
            super(x, z);
            var weights = StructureVillagePieces.getStructureVillageWeightedPieceList(rand, size);
            var start = new StructureVillagePieces.Start(worldIn.getBiomeProvider(), 0, rand, (x << 4) + 2, (z << 4) + 2, weights, size);
            this.components.add(start);
            start.buildComponent(start, this.components, rand);
            var roads = start.pendingRoads;
            var houses = start.pendingHouses;
            while (!roads.isEmpty() || !houses.isEmpty()) {
                var next = roads.isEmpty() ? houses.remove(rand.nextInt(houses.size())) : roads.remove(rand.nextInt(roads.size()));
                next.buildComponent(start, this.components, rand);
            }
            this.updateBoundingBox();
            int count = 0;
            for (StructureComponent c : this.components) if (!(c instanceof StructureVillagePieces.Road)) ++count;
            this.hasMoreThanTwoComponents = count > 2;
        }

        @Override
        public boolean isSizeableStructure() {
            return this.hasMoreThanTwoComponents;
        }

        @Override
        public void writeToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tagCompound) {
            super.writeToNBT(tagCompound);
            tagCompound.setBoolean("Valid", this.hasMoreThanTwoComponents);
        }

        @Override
        public void readFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tagCompound) {
            super.readFromNBT(tagCompound);
            this.hasMoreThanTwoComponents = tagCompound.getBoolean("Valid");
        }
    }
}
