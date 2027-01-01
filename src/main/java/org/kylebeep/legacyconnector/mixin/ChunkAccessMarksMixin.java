package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.chunk.ChunkAccess;
import org.kylebeep.legacyconnector.core.worldgen.ChunkMarks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Where {@link ChunkMarks} are kept. Volatile: another worker asks than the one that generated the chunk. */
@Mixin(ChunkAccess.class)
public abstract class ChunkAccessMarksMixin implements ChunkMarks {
    @Unique
    private volatile boolean legacyconnector$decorated;
    @Unique
    private volatile boolean legacyconnector$populated;
    @Unique
    private volatile boolean legacyconnector$populating;

    @Override
    public boolean legacyconnector$decorated() {
        return legacyconnector$decorated;
    }

    @Override
    public void legacyconnector$setDecorated() {
        legacyconnector$decorated = true;
    }

    @Override
    public boolean legacyconnector$populated() {
        return legacyconnector$populated;
    }

    @Override
    public void legacyconnector$setPopulated() {
        legacyconnector$populated = true;
    }

    @Override
    public boolean legacyconnector$populating() {
        return legacyconnector$populating;
    }

    @Override
    public void legacyconnector$setPopulating(boolean now) {
        legacyconnector$populating = now;
    }
}
