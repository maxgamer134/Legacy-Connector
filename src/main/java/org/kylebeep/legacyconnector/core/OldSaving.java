package org.kylebeep.legacyconnector.core;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The bridge between Minecraft's saving through {@code ValueInput}/{@code ValueOutput} (since 1.21.6) and legacy code, which reads and writes
 * one {@code CompoundTag}.
 */
public final class OldSaving {
    /** The whole compound of an input or output, not one key of it. */
    private static final MapCodec<CompoundTag> WHOLE = MapCodec.assumeMapUnsafe(CompoundTag.CODEC);

    private OldSaving() {}

    /** Everything {@code in} holds; a copy, as the game keeps the original to itself. */
    public static CompoundTag tag(ValueInput in) {
        return in.read(WHOLE).map(CompoundTag::copy).orElseGet(CompoundTag::new);
    }

    /** Adds all entries of {@code tag} to {@code out}. */
    public static void put(ValueOutput out, CompoundTag tag) {
        if (!tag.isEmpty()) out.store(WHOLE, tag);
    }

    public static ValueInput input(HolderLookup.Provider registries, CompoundTag tag) {
        return TagValueInput.create(ProblemReporter.DISCARDING, registries, tag);
    }

    /** An empty output; its content comes from {@code buildResult()}. */
    public static TagValueOutput output(HolderLookup.Provider registries) {
        return TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
    }

    /** {@code ChunkAccess.setUnsaved(boolean)}, as it was until 1.21.2. */
    public static void unsaved(net.minecraft.world.level.chunk.ChunkAccess chunk, boolean unsaved) {
        if (unsaved) chunk.markUnsaved();
        else chunk.tryMarkSaved();
    }
}
