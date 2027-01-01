package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The tile entities of old mods' blocks that run in a vanilla block (a mod registered its furnace as {@code minecraft:furnace}). The vanilla block stays in
 * the world and holds the mod's tile entity instead of its own block entity, or holds one although it has none itself. The game asks for a
 * block's entity at few places ({@code mixin/SwappedTiles*Mixin}); each asks here first. One field read for every other block.
 */
public final class SwappedTiles {
    private SwappedTiles() {}

    /** What a vanilla block holds for the mods' blocks that run in it. */
    public interface Maker {
        /** Whether the block in this state holds a mod's tile entity. */
        boolean holds(BlockState state);

        /** The host of the mod's tile entity, or null when the mod makes none for that state. */
        BlockEntity make(BlockPos pos, BlockState state);

        BlockEntityType<?> type();

        <T extends BlockEntity> BlockEntityTicker<T> ticker();

        /** Whether a comparator reads the block in this state. */
        boolean comparator(BlockState state);

        /** What it reads. */
        int comparator(BlockState state, Level level, BlockPos pos);

        /** The outline of a block the mod draws itself, or null for the vanilla block's. */
        default VoxelShape shape(BlockState state, BlockGetter level, BlockPos pos) {
            return null;
        }

        /** Its collision boxes, or null for the vanilla block's. */
        default VoxelShape collision(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return null;
        }
    }

    /** Mixed into {@link Block}. */
    public interface Target {
        Maker legacyconnector$tiles();

        void legacyconnector$setTiles(Maker maker);
    }

    /** Makers of blocks without the mixin's field (the game's blocks all have it; unit tests run without mixins). */
    private static final java.util.Map<Block, Maker> UNMIXED = new java.util.concurrent.ConcurrentHashMap<>();

    /** The vanilla block holds what {@code maker} makes from here on; null undoes it (tests). */
    public static void set(Block block, Maker maker) {
        if (maker != null && !(block instanceof EntityBlock)) fillLoadedChunks();
        if (block instanceof Target t) t.legacyconnector$setTiles(maker);
        else if (maker == null) UNMIXED.remove(block);
        else UNMIXED.put(block, maker);
    }

    private static boolean filling;

    /** A vanilla block without a block entity of its own stands in saved worlds without one: a chunk that is loaded gets them, else nothing would draw the block. */
    private static synchronized void fillLoadedChunks() {
        if (filling) return;
        filling = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load e) -> {
            if (e.getChunk() instanceof LevelChunk chunk && !chunk.getLevel().isClientSide) fill(chunk);
        });
    }

    static void fill(LevelChunk chunk) {
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            var section = sections[i];
            if (section.hasOnlyAir() || !section.maybeHas(SwappedTiles::lacksItsOwn)) continue;
            int bottom = net.minecraft.core.SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            for (int n = 0; n < 4096; n++) {
                BlockState state = section.getBlockState(n & 15, n >> 8, n >> 4 & 15);
                if (!lacksItsOwn(state)) continue;
                BlockPos pos = chunk.getPos().getBlockAt(n & 15, bottom + (n >> 8), n >> 4 & 15);
                if (chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK) != null || chunk.getBlockEntityNbt(pos) != null) continue;
                BlockEntity made = of(state).make(pos, state);
                if (made != null) chunk.addAndRegisterBlockEntity(made);
            }
        }
    }

    private static boolean lacksItsOwn(BlockState state) {
        return !(state.getBlock() instanceof EntityBlock) && of(state) != null;
    }

    /** What the block makes in some state, or null. */
    public static Maker in(Block block) {
        return block instanceof Target t ? t.legacyconnector$tiles() : UNMIXED.isEmpty() ? null : UNMIXED.get(block);
    }

    /** The maker of a state that holds a mod's tile entity, or null. */
    public static Maker of(BlockState state) {
        Maker m = in(state.getBlock());
        return m != null && m.holds(state) ? m : null;
    }

    /** The block entity of a state: the mod's, else what the block itself makes; null for a block without one. */
    public static BlockEntity make(BlockPos pos, BlockState state) {
        Maker m = of(state);
        if (m != null) return m.make(pos, state);
        return state.getBlock() instanceof EntityBlock b ? b.newBlockEntity(pos, state) : null;
    }

    /**
     * {@code LevelChunk.setBlockState}'s part for the block entity, for a vanilla block that holds a mod's tile entity: the one there takes the new state when
     * it is valid for it, else a new one is made.
     */
    public static void placed(LevelChunk chunk, Maker maker, BlockPos pos, BlockState state) {
        BlockEntity there = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
        if (there != null && there.getType() != maker.type()) {
            chunk.removeBlockEntity(pos);
            there = null;
        }
        if (there == null) {
            BlockEntity made = maker.make(pos, state);
            if (made != null) chunk.addAndRegisterBlockEntity(made);
        } else {
            there.setBlockState(state);
            chunk.updateBlockEntityTicker(there);
        }
    }

    /**
     * The saved block entity of a vanilla block that holds a mod's tile entity: a stub of world generation, or the data of the game's own block entity, saved
     * before the mod was there or carried by a structure. Null when the data are the host's own and load as ever.
     */
    public static BlockEntity load(Maker maker, BlockPos pos, BlockState state, net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        String id = tag.getString("id");
        if (id.equals(String.valueOf(BlockEntityType.getKey(maker.type())))) return null;
        BlockEntity made = maker.make(pos, state);
        if (made != null && !id.equals("DUMMY")) made.loadWithComponents(tag, registries);
        return made;
    }
}
