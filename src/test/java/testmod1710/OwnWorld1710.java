package testmod1710;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface;
import legacyconnector.v1_7_10.net.minecraft.world.WorldSettings;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;

/** The worlds 1.7.10 mods make themselves to draw or measure a building in: a provider of their own keeps the chunks, or there is none. */
public final class OwnWorld1710 {
    private OwnWorld1710() {}

    /** Chunks in a map, as a mod's dummy provider keeps them. */
    public static final class Chunks implements IChunkProvider {
        public final World world;
        public final Map<Long, Chunk> made = new HashMap<>();

        public Chunks(World world) {
            this.world = world;
        }

        @Override
        public boolean chunkExists(int x, int z) {
            return made.containsKey((long) x << 32 | z & 0xFFFFFFFFL);
        }

        @Override
        public Chunk provideChunk(int x, int z) {
            return made.computeIfAbsent((long) x << 32 | z & 0xFFFFFFFFL, k -> new Chunk(world, x, z));
        }

        @Override
        public Chunk loadChunk(int x, int z) {
            return provideChunk(x, z);
        }

        @Override
        public String makeString() {
            return "Dummy";
        }

        @Override
        public int getLoadedChunkCount() {
            return made.size();
        }
    }

    /** With a provider of its own. */
    public static final class Building extends World {
        public int asked;

        public Building() {
            super(null, "Dummy", new WorldSettings(), new WorldProviderSurface(), null);
        }

        public IChunkProvider createChunkProvider() {
            asked++;
            return new Chunks(this);
        }
    }

    /** With chunks, and the light update answered by the class: nothing spreads. */
    public static final class Unlit extends World {
        public int asked;

        public Unlit() {
            super(null, "Dummy", new WorldSettings(), new WorldProviderSurface(), null);
        }

        public IChunkProvider createChunkProvider() {
            return new Chunks(this);
        }

        @Override
        public boolean updateLightByType(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock type, int x, int y, int z) {
            asked++;
            return true;
        }
    }

    /** The commoner kind: it answers every block itself and has no chunks. */
    public static final class Fake extends World {
        public Fake() {
            super(null, "Fake", new WorldSettings(), new WorldProviderSurface(), null);
        }

        public IChunkProvider createChunkProvider() {
            return null;
        }
    }

    /** One whose provider cannot be made. */
    public static final class Broken extends World {
        public Broken() {
            super(null, "Broken", new WorldSettings(), new WorldProviderSurface(), null);
        }

        public IChunkProvider createChunkProvider() {
            throw new IllegalStateException("no save folder");
        }
    }

    /** A block that keeps a tile entity and writes down what happens to it. */
    public static final class Machine extends legacyconnector.v1_7_10.net.minecraft.block.BlockContainer {
        public final java.util.List<String> told = new java.util.ArrayList<>();

        public Machine() {
            super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(World world, int meta) {
            return new Part();
        }

        @Override
        public void onBlockAdded(World world, int x, int y, int z) {
            told.add("added " + x + " " + y + " " + z);
        }

        @Override
        public void onNeighborBlockChange(World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
            told.add("beside " + block.getClass().getSimpleName());
        }

        @Override
        public void breakBlock(World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block, int meta) {
            told.add("broken " + meta);
            super.breakBlock(world, x, y, z, block, meta);
        }
    }

    /** A mod's plain entity that falls. */
    public static final class Crate extends legacyconnector.v1_7_10.net.minecraft.entity.Entity {
        public int ticks;
        public float fell;

        public Crate(World world) {
            super(world);
            setSize(0.5F, 0.5F);
        }

        @Override
        public void entityInit() {}

        @Override
        public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {}

        @Override
        public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {}

        @Override
        public void onUpdate() {
            ticks++;
            super.onUpdate();
            mcc$set$motionY(this, mcc$get$motionY(this) - 0.1);
            moveEntity(mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
        }

        @Override
        public void fall(float distance) {
            fell = distance;
        }
    }

    /** Gives 12 by itself and 9 through a block. */
    public static final class Source extends legacyconnector.v1_7_10.net.minecraft.block.Block {
        public final java.util.List<Integer> sides = new java.util.ArrayList<>();

        public Source() {
            super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits);
        }

        @Override
        public int isProvidingWeakPower(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
            sides.add(side);
            return 12;
        }

        @Override
        public int isProvidingStrongPower(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
            sides.add(side);
            return 9;
        }

        @Override
        public boolean canProvidePower() {
            return true;
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }

        @Override
        public boolean renderAsNormalBlock() {
            return false;
        }
    }

    public static final class Part extends legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity {}

    /** A rider that says itself where it gets off. */
    public static final class Rider extends legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie {
        public final java.util.List<Object> left = new java.util.ArrayList<>();

        public Rider(World world) {
            super(world);
        }

        public void dismountEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity vehicle) {
            left.add(vehicle);
        }
    }
}
