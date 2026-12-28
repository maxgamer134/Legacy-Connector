package legacyconnector.v1_12_2.net.minecraft.world.gen.structure;

import legacyconnector.v1_12_2.net.minecraft.init.Biomes;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 generator of temples (desert and jungle pyramids, swamp huts, igloos), for the dimensions whose terrain a mod's chunk generator makes and for a mod's own generator that extends it. In an overworld
 * the modern game generates they are the modern game's: there this one starts none, and {@code getNearestStructurePos} and
 * {@code isInsideStructure} answer from the modern structures (see {@code Structures1122}).
 */
public class MapGenScatteredFeature extends MapGenStructure {
    public MapGenScatteredFeature() {
    }

    private int maxDistanceBetweenScatteredFeatures = 32;
    private final int minDistanceBetweenScatteredFeatures = 8;

    /** {@code distance} (between them, in chunks), as the superflat settings give it. */
    public MapGenScatteredFeature(java.util.Map<String, String> options) {
        if (options != null && options.get("distance") != null) {
            maxDistanceBetweenScatteredFeatures = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.getInt(options.get("distance"),
                    maxDistanceBetweenScatteredFeatures, 9);
        }
    }

    @Override
    public String getStructureName() {
        return "Temple";
    }

    @Override
    protected boolean canSpawnStructureAtCoords(int chunkX, int chunkZ) {
        if (mcc$gamesOwn(MapGenScatteredFeature.class, 0)) return false;
        int apart = maxDistanceBetweenScatteredFeatures;
        int fieldX = mcc$field(chunkX, apart);
        int fieldZ = mcc$field(chunkZ, apart);
        java.util.Random random = this.world.setRandomSeed(fieldX, fieldZ, 14357617);
        if (chunkX != fieldX * apart + random.nextInt(apart - 8) | chunkZ != fieldZ * apart + random.nextInt(apart - 8)) return false;
        var biome = this.world.getBiomeProvider().getBiome(new BlockPos(chunkX * 16 + 8, 0, chunkZ * 16 + 8));
        return biome != null && (biome == Biomes.DESERT || biome == Biomes.DESERT_HILLS || biome == Biomes.JUNGLE || biome == Biomes.JUNGLE_HILLS
                || biome == Biomes.SWAMPLAND || biome == Biomes.ICE_PLAINS || biome == Biomes.COLD_TAIGA);
    }

    @Override
    protected StructureStart getStructureStart(int chunkX, int chunkZ) {
        if (mcc$gamesOwn(MapGenScatteredFeature.class, 0)) return StructureStart.mcc$empty(chunkX, chunkZ);
        return new Start(this.world, this.rand, chunkX, chunkZ);
    }

    @Override
    public BlockPos getNearestStructurePos(World worldIn, BlockPos pos, boolean findUnexplored) {
        this.world = worldIn;
        if (mcc$gamesOwn(MapGenScatteredFeature.class, 0)) return org.kylebeep.legacyconnector.v1_12_2.bridge.Structures1122.nearest(worldIn, "Temple", pos, findUnexplored);
        return findNearestStructurePosBySpacing(worldIn, this, pos, maxDistanceBetweenScatteredFeatures, 8, 14357617, false, 100, findUnexplored);
    }

    @Override
    public boolean isInsideStructure(BlockPos pos) {
        if (mcc$gamesOwn(MapGenScatteredFeature.class, 0)) return org.kylebeep.legacyconnector.v1_12_2.bridge.Structures1122.inside(this.world, "Temple", pos);
        return super.isInsideStructure(pos);
    }

    /** One temple by the biome of the chunk's middle; none in any other biome than those of the temples. */
    public static class Start extends StructureStart {
        public Start() {
        }

        public Start(World worldIn, java.util.Random random, int chunkX, int chunkZ) {
            this(worldIn, random, chunkX, chunkZ, worldIn.getBiome(new BlockPos(chunkX * 16 + 8, 0, chunkZ * 16 + 8)));
        }

        public Start(World worldIn, java.util.Random random, int chunkX, int chunkZ, legacyconnector.v1_12_2.net.minecraft.world.biome.Biome biome) {
            super(chunkX, chunkZ);
            int x = chunkX * 16;
            int z = chunkZ * 16;
            if (biome == Biomes.JUNGLE || biome == Biomes.JUNGLE_HILLS) this.components.add(new ComponentScatteredFeaturePieces.JunglePyramid(random, x, z));
            else if (biome == Biomes.SWAMPLAND) this.components.add(new ComponentScatteredFeaturePieces.SwampHut(random, x, z));
            else if (biome == Biomes.DESERT || biome == Biomes.DESERT_HILLS) this.components.add(new ComponentScatteredFeaturePieces.DesertPyramid(random, x, z));
            else if (biome == Biomes.ICE_PLAINS || biome == Biomes.COLD_TAIGA) this.components.add(new ComponentScatteredFeaturePieces.Igloo(random, x, z));
            this.updateBoundingBox();
        }
    }

    /** The mobs of a swamp hut (witches) when the position is in one. */
    public java.util.List<legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.SpawnListEntry> getMonsters() {
        return monsters;
    }

    private final java.util.List<legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.SpawnListEntry> monsters = new java.util.ArrayList<>(java.util.List.of(new legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.SpawnListEntry(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityWitch.class, 1, 1, 1)));

    public boolean isSwampHut(BlockPos pos) {
        if (!mcc$gamesOwn(MapGenScatteredFeature.class, 0)) {
            StructureStart start = this.getStructureAt(pos);
            return start instanceof Start && !start.components.isEmpty() && start.components.get(0) instanceof ComponentScatteredFeaturePieces.SwampHut;
        }
        var level = this.world == null ? null : this.world.mcc$liveLevel();
        if (!(level instanceof net.minecraft.server.level.ServerLevel s)) return false;
        var holder = s.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .get(net.minecraft.world.level.levelgen.structure.BuiltinStructures.SWAMP_HUT);
        return holder.isPresent() && s.structureManager().getStructureWithPieceAt(pos.mcc$modern(), holder.get().value()).isValid();
    }
}
