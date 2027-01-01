package testmod1122;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockContainer;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider;

/** The worlds 1.12.2 mods make themselves to draw or measure a building in. */
public final class OwnWorld1122 {
    private OwnWorld1122() {}

    public static final class Chunks implements IChunkProvider {
        final World world;
        public final Map<Long, Chunk> made = new HashMap<>();

        Chunks(World world) {
            this.world = world;
        }

        private static long key(int x, int z) {
            return (long) x << 32 | z & 0xFFFFFFFFL;
        }

        @Override
        public Chunk getLoadedChunk(int x, int z) {
            return made.get(key(x, z));
        }

        @Override
        public Chunk provideChunk(int x, int z) {
            return made.computeIfAbsent(key(x, z), k -> new Chunk(world, x, z));
        }

        @Override
        public boolean tick() {
            return false;
        }

        @Override
        public String makeString() {
            return "Dummy";
        }

        @Override
        public boolean isChunkGeneratedAt(int x, int z) {
            return true;
        }
    }

    /** Makes its provider in its constructor, as 1.12.2's own World did not. */
    public static final class Building extends World {
        public Building() {
            super(null, null, new WorldProviderSurface(), null, false);
            World.mcc$set$chunkProvider(this, createChunkProvider()); // what the translated write to the field is
        }

        public IChunkProvider createChunkProvider() {
            return new Chunks(this);
        }
    }

    /** Lets no light spread. */
    public static final class Unlit extends World {
        public int asked;

        public Unlit() {
            super(null, null, new WorldProviderSurface(), null, false);
            World.mcc$set$chunkProvider(this, createChunkProvider());
        }

        public IChunkProvider createChunkProvider() {
            return new Chunks(this);
        }

        @Override
        public boolean checkLightFor(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock type, BlockPos pos) {
            asked++;
            return false;
        }
    }

    /** Has no chunks; answers one block itself. */
    public static final class Fake extends World {
        public final BlockPos at = new BlockPos(1, 2, 3);
        public IBlockState there;

        public Fake() {
            super(null, null, new WorldProviderSurface(), null, true);
        }

        public IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return pos.equals(at) ? there : super.getBlockState(pos);
        }
    }

    /** A server world made by a mod: 1.12.2's constructor asks for the provider. */
    public static final class Simulation extends WorldServer {
        public int asked;

        public Simulation() {
            super(null, null, null, 0, null);
        }

        public IChunkProvider createChunkProvider() {
            asked++;
            return new Chunks(this);
        }
    }

    public static final class Machine extends BlockContainer {
        public final List<String> told = new ArrayList<>();

        public Machine() {
            super(Material.ROCK);
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return new Part();
        }

        @Override
        public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
            told.add("added " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
        }

        @Override
        public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
            told.add("beside " + from.getY());
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            told.add("broken");
            super.breakBlock(world, pos, state);
        }
    }

    public static final class Part extends TileEntity {
        public int loads;

        @Override
        public void onLoad() {
            loads++;
        }
    }

    /** A mod's own entity, as it stands in such a world: a door on a door, a picture of a machine's part. */
    public static class Thing extends Entity {
        public int note, updates;
        public final List<String> told = new ArrayList<>();

        public Thing(World world) {
            super(world);
        }

        @Override
        public void entityInit() {}

        @Override
        public void onUpdate() {
            updates++;
        }

        @Override
        public String getEntityString() {
            return "testmod:thing";
        }

        @Override
        public void onAddedToWorld() {
            super.onAddedToWorld();
            told.add("added");
        }

        @Override
        public void onRemovedFromWorld() {
            super.onRemovedFromWorld();
            told.add("removed");
        }

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {
            note = tag.getInteger("note");
        }

        @Override
        public void writeEntityToNBT(NBTTagCompound tag) {
            tag.setInteger("note", note);
        }
    }

    public static final class Rider extends EntityZombie {
        public final List<Object> left = new ArrayList<>();

        public Rider(World world) {
            super(world);
        }

        public void dismountEntity(Entity vehicle) {
            left.add(vehicle);
        }
    }
}
