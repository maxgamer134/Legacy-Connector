package testmod1710;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager;

/** What a 1.7.10 mod answers about its land and who lives there. */
public final class Landed1710 {
    private Landed1710() {}

    /** Tells only the generators its biomes: desert west of x=5, jungle from there on. */
    public static class Told extends WorldChunkManager {
        @Override
        public BiomeGenBase[] loadBlockGeneratorData(BiomeGenBase[] out, int x, int z, int width, int depth) {
            if (out == null || out.length < width * depth) out = new BiomeGenBase[width * depth];
            for (int i = 0; i < width * depth; i++) out[i] = x + i % width < 5 ? BiomeGenBase.desert : BiomeGenBase.jungle;
            return out;
        }

        /** What a question for one column comes to: plains, as no generator hears it. */
        @Override
        public BiomeGenBase[] getBiomeGenAt(BiomeGenBase[] out, int x, int z, int width, int depth, boolean cache) {
            if (out == null || out.length < width * depth) out = new BiomeGenBase[width * depth];
            java.util.Arrays.fill(out, 0, width * depth, BiomeGenBase.plains);
            return out;
        }
    }

    /** A living trunk, which is no log. */
    public static class Trunk extends Block {
        public final List<String> asked = new ArrayList<>();
        public boolean keeps = true;

        public Trunk() {
            super(Material.wood);
        }

        @Override
        public boolean canSustainLeaves(IBlockAccess world, int x, int y, int z) {
            asked.add(x + "," + y + "," + z);
            return keeps;
        }
    }

    /** Goes through a portal when its mod lets it. */
    public static class Stubborn extends Animals1710.Cow {
        public final List<Integer> asked = new ArrayList<>();
        public boolean goes;

        public Stubborn(World world) {
            super(world);
        }

        @Override
        public void travelToDimension(int dimension) {
            asked.add(dimension);
            if (goes) super.travelToDimension(dimension);
        }
    }

    /** Notes when it is told about its block, and whether it knew where it stands. */
    public static class Notes extends TileEntity {
        public final List<String> told = new ArrayList<>();

        @Override
        public void updateContainingBlockInfo() {
            super.updateContainingBlockInfo();
            told.add(hasWorldObj() + " " + xCoord + "," + yCoord + "," + zCoord);
        }
    }

    public static class NotesBlock extends Block {
        public NotesBlock() {
            super(Material.rock);
        }

        @Override
        public boolean hasTileEntity(int meta) {
            return true;
        }

        @Override
        public TileEntity createTileEntity(World world, int meta) {
            return new Notes();
        }
    }

    /** Its level 0 is the brightest. */
    public static class Inverted extends WorldProviderSurface {
        @Override
        public void generateLightBrightnessTable() {
            for (int i = 0; i < 16; i++) lightBrightnessTable[i] = 1.0F - i * 0.05F;
        }
    }

    public static class Bear extends EntityLiving {
        /** The group data each one got. */
        public static final List<IEntityLivingData> GOT = new ArrayList<>();

        public static final class Pack implements IEntityLivingData {}

        public Bear(World world) {
            super(world);
        }

        @Override
        public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
            GOT.add(data);
            return data == null ? new Pack() : data;
        }
    }

    /** A biome whose list and chance depend on the day. */
    public static class Meadow extends BiomeGenBase {
        public int chances;
        public final List<SpawnListEntry> today = new ArrayList<>(List.of(new SpawnListEntry(Bear.class, 1, 4, 4)));

        public Meadow() {
            super(77, false);
        }

        @Override
        public List getSpawnableList(EnumCreatureType type) {
            return type == EnumCreatureType.creature ? today : List.of();
        }

        /** One group, then none. */
        @Override
        public float getSpawningChance() {
            return chances++ == 0 ? 1.0F : 0.0F;
        }

        @Override
        public void decorate(World world, java.util.Random random, int x, int z) {}
    }
}
