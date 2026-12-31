package legacyconnector.v1_7_10.net.minecraft.world.gen.structure;

import java.util.Map;
import java.util.Random;

/**
 * The village generator: 1.7.10's villages for the dimensions whose terrain a mod's chunk provider makes, with the modern village's buildings on
 * the plots (see {@link StructureVillagePieces}). The overworld's villages are the modern game's, so there this places none.
 */
public class MapGenVillage extends MapGenStructure {
    public static java.util.List<legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase> villageSpawnBiomes = new java.util.ArrayList<>(java.util.List.of(
            legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains, legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.desert,
            legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.savanna));
    private int terrainType;

    public MapGenVillage() {
    }

    /** {@code size} (of the villages) and {@code distance} (between them, in chunks), as the superflat settings give them. */
    public MapGenVillage(Map options) {
        if (options == null) return;
        this.terrainType = Math.max(0, number(options.get("size"), this.terrainType));
        this.field_82665_g = Math.max(this.field_82666_h + 1, number(options.get("distance"), this.field_82665_g));
    }

    private static int number(Object value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(value.toString().trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** 1.2.5 and 1.3: {@code new MapGenVillage(terrainType)} (0 normal, 1 superflat villages). */
    public MapGenVillage(int terrainType) {
        this.terrainType = terrainType;
    }

    private int field_82665_g = 32;
    private int field_82666_h = 8;

    /** Whether villages stand where the game's own rule puts them (no subclass with another one). */
    public final boolean mcc$gamesPlacement() {
        for (Class<?> c = getClass(); c != MapGenVillage.class; c = c.getSuperclass()) {
            for (var m : org.kylebeep.legacyconnector.util.Declared.methods(c)) if (m.getName().equals("canSpawnStructureAtCoords") || m.getName().equals("getStructureStart")) return false;
        }
        return true;
    }

    public final org.kylebeep.legacyconnector.core.worldgen.LegacyVillageGrid mcc$grid() {
        return org.kylebeep.legacyconnector.core.worldgen.LegacyVillageGrid.of(this.field_82665_g, this.field_82666_h);
    }

    @Override
    public String getStructureName() {
        return "Village";
    }

    /** One village per 32 by 32 chunks, where the biomes allow it (1.7.10's own rule; mods' generators override it). */
    @Override
    protected boolean canSpawnStructureAtCoords(int x, int z) {
        if (this.worldObj == null || mcc$gamesOwn(MapGenVillage.class, 0)) return false; // the overworld has the modern game's villages
        int cx = x, cz = z;
        if (x < 0) x -= this.field_82665_g - 1;
        if (z < 0) z -= this.field_82665_g - 1;
        int gx = x / this.field_82665_g;
        int gz = z / this.field_82665_g;
        Random random = this.worldObj.setRandomSeed(gx, gz, 10387312);
        gx *= this.field_82665_g;
        gz *= this.field_82665_g;
        gx += random.nextInt(this.field_82665_g - this.field_82666_h);
        gz += random.nextInt(this.field_82665_g - this.field_82666_h);
        return cx == gx && cz == gz && this.worldObj.getWorldChunkManager().areBiomesViable(cx * 16 + 8, cz * 16 + 8, 0, villageSpawnBiomes);
    }

    @Override
    protected StructureStart getStructureStart(int x, int z) {
        return new Start(this.worldObj, this.rand, x, z, this.terrainType);
    }

    /**
     * A village: the well, its streets and the buildings along them, laid out as 1.7.10 did. Made without a world it stands for a modern village (its start
     * chunk) where legacy code asks about the village it builds in, and holds no pieces.
     */
    public static class Start extends StructureStart {
        private boolean hasMoreThanTwoComponents = true;

        public Start() {
        }

        public Start(legacyconnector.v1_7_10.net.minecraft.world.World world, Random rand, int chunkX, int chunkZ, int terrainType) {
            super(chunkX, chunkZ);
            if (world == null || world.getWorldChunkManager() == null) return;
            mcc$layout(world.getWorldChunkManager(), rand, chunkX, chunkZ, terrainType, this.components);
            this.updateBoundingBox();
            int n = 0;
            for (Object o : this.components) if (!(o instanceof StructureVillagePieces.Road)) n++;
            this.hasMoreThanTwoComponents = n > 2;
        }

        /** Lays a village out into {@code pieces}. */
        static void mcc$layout(legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager manager, Random rand, int chunkX, int chunkZ, int terrainType,
                java.util.List pieces) {
            java.util.List weights = StructureVillagePieces.getStructureVillageWeightedPieceList(rand, terrainType);
            StructureVillagePieces.Start start = new StructureVillagePieces.Start(manager, 0, rand, (chunkX << 4) + 2, (chunkZ << 4) + 2, weights, terrainType);
            pieces.add(start);
            start.buildComponent(start, pieces, rand);
            java.util.List paths = start.field_74930_j;
            java.util.List houses = start.field_74932_i;
            for (int guard = 0; (!paths.isEmpty() || !houses.isEmpty()) && guard < 512; guard++) {
                StructureComponent next;
                if (paths.isEmpty()) next = (StructureComponent) houses.remove(rand.nextInt(houses.size()));
                else next = (StructureComponent) paths.remove(rand.nextInt(paths.size()));
                next.buildComponent(start, pieces, rand);
            }
        }

        @Override
        public boolean isSizeableStructure() {
            return this.hasMoreThanTwoComponents;
        }

        @Override
        public void func_143022_a(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
            super.func_143022_a(tag);
            tag.setBoolean("Valid", this.hasMoreThanTwoComponents);
        }

        /** The pieces build by their start, which is saved as one of them. */
        @Override
        public void func_143020_a(legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
            super.func_143020_a(world, tag);
            if (world == null) return;
            for (Object o : this.components) {
                if (!(o instanceof StructureVillagePieces.Start start) || start.getBoundingBox() == null) continue;
                start.mcc$resume(world.getWorldChunkManager());
                for (Object piece : this.components) if (piece instanceof StructureVillagePieces.Village v) v.mcc$rejoin(start);
                return;
            }
        }

        @Override
        public void func_143017_b(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
            super.func_143017_b(tag);
            // villages saved before the layer wrote the flag are counted; one without pieces stands for a modern village
            if (tag.hasKey("Valid")) {
                this.hasMoreThanTwoComponents = tag.getBoolean("Valid");
                return;
            }
            if (this.components.isEmpty()) return;
            int n = 0;
            for (Object o : this.components) if (!(o instanceof StructureVillagePieces.Road)) n++;
            this.hasMoreThanTwoComponents = n > 2;
        }
    }
}
