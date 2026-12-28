package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A hosted Beta entity whose mod cannot write or read its data loses nothing that was saved, and the chunk save goes on. */
class EntityNbtB173Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static CompoundTag entityTag(int stored) {
        var data = new CompoundTag();
        data.putInt("stored", stored);
        var tag = new CompoundTag();
        tag.put("beta", data);
        return tag;
    }

    @Test
    void aWriterThatThrowsSavesWhatWasReadLast() {
        var saved = new EntityNbtB173();
        saved.read(entityTag(41), EntityType.ITEM, BlockPos.ZERO, this, () -> {});
        var out = new CompoundTag();
        saved.write(out, EntityType.ITEM, BlockPos.ZERO, this, data -> {
            throw new IllegalStateException("cannot write");
        });
        assertEquals(41, out.getCompoundOrEmpty("beta").getIntOr("stored", 0));
    }

    @Test
    void afterAReaderThatThrewTheReadDataIsSaved() {
        var saved = new EntityNbtB173();
        saved.read(entityTag(41), EntityType.ITEM, BlockPos.ZERO, this, () -> {
            throw new IllegalStateException("cannot read");
        });
        var out = new CompoundTag();
        saved.write(out, EntityType.ITEM, BlockPos.ZERO, this, data -> data.putInt("stored", 0));
        assertEquals(41, out.getCompoundOrEmpty("beta").getIntOr("stored", 0));
    }
}
