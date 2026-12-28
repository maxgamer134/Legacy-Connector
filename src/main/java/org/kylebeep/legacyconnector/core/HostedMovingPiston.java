package org.kylebeep.legacyconnector.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A moving block of a piston whose tile entity is an old mod's own: it ticks and is drawn with the mod's code, the game's move leaves it alone. Saved with
 * its chunk as the old versions saved it: the game's block entity of the moving block, with the mod's tile entity in it, which comes back from there.
 */
public abstract class HostedMovingPiston extends PistonMovingBlockEntity {
    private static final String KEY = "legacyconnector:moving";

    /** Makes the block entity of a version again from what the mod's tile entity wrote; null when nothing here has its class. */
    public interface Reader {
        HostedMovingPiston read(BlockPos pos, BlockState state, CompoundTag tileEntity);
    }

    private static final Map<String, Reader> READERS = new ConcurrentHashMap<>();

    /** {@code version}: what {@link #version} answers for the block entities {@code reader} makes. */
    public static void reads(String version, Reader reader) {
        READERS.put(version, reader);
    }

    protected HostedMovingPiston(BlockPos pos, BlockState state, BlockState moved, Direction direction, boolean extending, boolean source) {
        super(pos, state, moved, direction, extending, source);
    }

    /** One tick of the mod's tile entity, on both sides. */
    public abstract void legacyTick(Level level);

    protected abstract String version();

    /** What the mod's tile entity writes of itself; null when it failed (the old versions then saved nothing of it). */
    protected abstract CompoundTag write();

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        CompoundTag own = write();
        if (own == null) return;
        CompoundTag kept = new CompoundTag();
        kept.putString("version", version());
        kept.put("tile", own);
        tag.put(KEY, kept);
    }

    /** The mod's block entity saved in {@code tag}; null when there is none in it or its mod is gone (the game's then ends the move). */
    public static BlockEntity load(BlockPos pos, BlockState state, CompoundTag tag, HolderLookup.Provider registries) {
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(tag, KEY, 10) || !(state.getBlock() instanceof MovingPistonBlock)) return null;
        CompoundTag kept = tag.getCompoundOrEmpty(KEY);
        Reader reader = READERS.get(kept.getStringOr("version", ""));
        HostedMovingPiston made = reader == null ? null : reader.read(pos, state, kept.getCompoundOrEmpty("tile"));
        if (made != null) made.loadWithComponents(tag, registries);
        return made;
    }
}
