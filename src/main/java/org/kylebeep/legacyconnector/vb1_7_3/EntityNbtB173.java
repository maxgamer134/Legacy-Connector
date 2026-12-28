package org.kylebeep.legacyconnector.vb1_7_3;

import legacyconnector.vb1_7_3.net.minecraft.nbt.NbtCompound;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import org.kylebeep.legacyconnector.core.NbtSaveGuard;
import org.slf4j.LoggerFactory;

/**
 * The Beta data of one hosted entity (under {@code beta}) with the mod's reader and writer kept from costing anything: a writer that throws saves
 * what was written or read last (the exception would fail the whole chunk save), and after a reader that threw the data is saved as it was read,
 * not overwritten by the half-read entity's.
 */
final class EntityNbtB173 {
    private CompoundTag lastGood;
    private boolean unread;

    void read(CompoundTag tag, EntityType<?> type, BlockPos at, Object original, Runnable reader) {
        if (!tag.contains("beta")) return;
        lastGood = tag.getCompoundOrEmpty("beta").copy();
        unread = false;
        try {
            reader.run();
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            unread = true;
            LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("{} at {} could not read its saved data, which is kept as it is: {}",
                    original.getClass().getName(), at.toShortString(), e.toString());
        }
    }

    void write(CompoundTag tag, EntityType<?> type, BlockPos at, Object original, java.util.function.Consumer<NbtCompound> writer) {
        if (!unread) {
            CompoundTag fresh = NbtSaveGuard.attempt(() -> {
                var data = new NbtCompound();
                writer.accept(data);
                return NbtB173.toModern(data);
            }, original, BuiltInRegistries.ENTITY_TYPE.getKey(type), at.toShortString());
            if (fresh != null) lastGood = fresh;
        }
        if (lastGood != null) tag.put("beta", lastGood.copy());
    }
}
