package legacyconnector.v1_7_10.net.minecraft.world.gen.structure;

import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;

/**
 * The stronghold generator: 1.7.10's three strongholds around the middle of the world for the dimensions whose terrain a mod's chunk provider makes, and
 * for a mod's own generator that extends it. The overworld's strongholds are the modern game's, so there this one places none.
 */
public class MapGenStronghold extends MapGenStructure {
    private boolean ranBiomeCheck;
    private legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair[] structureCoords = new legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair[3];
    private double field_82671_h = 32.0D;
    private int field_82672_i = 3;

    public MapGenStronghold() {
    }

    /** {@code distance}, {@code count} and {@code spread}, as the superflat settings give them. */
    public MapGenStronghold(java.util.Map options) {
        if (options == null) return;
        if (options.get("distance") instanceof String s) field_82671_h = MathHelper.parseDoubleWithDefaultAndMax(s, field_82671_h, 1.0D);
        if (options.get("count") instanceof String s) {
            structureCoords = new legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair[MathHelper.parseIntWithDefaultAndMax(s, structureCoords.length, 1)];
        }
        if (options.get("spread") instanceof String s) field_82672_i = MathHelper.parseIntWithDefaultAndMax(s, field_82672_i, 1);
    }

    /** The biomes a stronghold is moved to when one is near: land of every kind but what mods took out, and those mods named. */
    static java.util.List<legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase> mcc$biomes() {
        java.util.List<legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase> out = new java.util.ArrayList<>();
        for (var biome : legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.getBiomeGenArray()) {
            if (biome != null && biome.rootHeight > 0.0F && !legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager.strongHoldBiomesBlackList.contains(biome)) out.add(biome);
        }
        for (var biome : legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager.strongHoldBiomes) if (!out.contains(biome)) out.add(biome);
        return out;
    }

    @Override
    public String getStructureName() {
        return "Stronghold";
    }

    @Override
    protected boolean canSpawnStructureAtCoords(int x, int z) {
        if (mcc$gamesOwn(MapGenStronghold.class, 0)) return false;
        if (!ranBiomeCheck) {
            java.util.Random random = new java.util.Random();
            random.setSeed(this.worldObj.getSeed());
            double angle = random.nextDouble() * Math.PI * 2.0D;
            int ring = 1;
            var biomes = mcc$biomes();
            for (int i = 0; i < structureCoords.length; ++i) {
                double distance = (1.25D * ring + random.nextDouble()) * (field_82671_h * ring);
                int cx = (int) Math.round(Math.cos(angle) * distance);
                int cz = (int) Math.round(Math.sin(angle) * distance);
                var found = this.worldObj.getWorldChunkManager().findBiomePosition((cx << 4) + 8, (cz << 4) + 8, 112, biomes, random);
                if (found != null) {
                    cx = found.chunkPosX >> 4;
                    cz = found.chunkPosZ >> 4;
                }
                structureCoords[i] = new legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair(cx, cz);
                angle += Math.PI * 2.0D * ring / field_82672_i;
                if (i == field_82672_i) {
                    ring += 2 + random.nextInt(5);
                    field_82672_i += 1 + random.nextInt(2);
                }
            }
            ranBiomeCheck = true;
        }
        for (var at : structureCoords) if (x == at.chunkXPos && z == at.chunkZPos) return true;
        return false;
    }

    @Override
    protected StructureStart getStructureStart(int x, int z) {
        if (mcc$gamesOwn(MapGenStronghold.class, 0)) return null;
        Start start = new Start(this.worldObj, this.rand, x, z);
        while (start.getComponents().isEmpty() || ((StructureStrongholdPieces.Stairs2) start.getComponents().get(0)).strongholdPortalRoom == null) {
            start = new Start(this.worldObj, this.rand, x, z);
        }
        return start;
    }

    /** A stronghold of 1.7.10's layout, for a mod's own generator (which decides where): from the first stairs on, below the sea. */
    public static class Start extends StructureStart {
        public Start() {
        }

        public Start(legacyconnector.v1_7_10.net.minecraft.world.World world, java.util.Random rand, int chunkX, int chunkZ) {
            super(chunkX, chunkZ);
            StructureStrongholdPieces.prepareStructurePieces();
            StructureStrongholdPieces.Stairs2 stairs = new StructureStrongholdPieces.Stairs2(0, rand, (chunkX << 4) + 2, (chunkZ << 4) + 2);
            this.components.add(stairs);
            stairs.buildComponent(stairs, this.components, rand);
            java.util.List open = stairs.field_75026_c;
            while (!open.isEmpty()) ((StructureComponent) open.remove(rand.nextInt(open.size()))).buildComponent(stairs, this.components, rand);
            this.updateBoundingBox();
            this.markAvailableHeight(world, rand, 10);
        }
    }

    /** The places this generator chose; in the overworld the strongholds of the modern world it was given (1.7.10 listed each ring position's chunk centre at y 64). */
    @Override
    protected java.util.List getCoordList() {
        if (ranBiomeCheck) {
            java.util.List<legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition> chosen = new java.util.ArrayList<>();
            for (var at : structureCoords) if (at != null) chosen.add(at.func_151349_a(64));
            return chosen;
        }
        if (!(worldObj != null && worldObj.mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel level)) return null;
        try {
            var sets = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
            var set = sets.getValue(net.minecraft.world.level.levelgen.structure.BuiltinStructureSets.STRONGHOLDS);
            if (set == null || !(set.placement() instanceof net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement rings)) return null;
            var positions = level.getChunkSource().getGeneratorState().getRingPositionsFor(rings);
            if (positions == null) return null;
            java.util.List<legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition> out = new java.util.ArrayList<>(positions.size());
            for (var p : positions) out.add(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition((p.x() << 4) + 8, 64, (p.z() << 4) + 8));
            return out;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
