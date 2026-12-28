package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A tile entity whose class cannot read its saved data: the data stays, no new one is saved over it. */
class UnreadableTile1710Test {
    public static final class Broken extends TileEntity {
        @Override public void readFromNBT(NBTTagCompound tag) {
            throw new IllegalStateException("cannot read");
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TileEntity.addMapping(Broken.class, "unreadable_test_tile");
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @Test
    void theDataIsSavedAsItWas() throws ReflectiveOperationException {
        var type = org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        Object before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, Blocks.STONE).build(null));
        try {
            var host = new LegacyBlockEntity(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
            var data = new CompoundTag();
            data.putString("id", "unreadable_test_tile");
            data.putInt("stored", 41);
            var tag = new CompoundTag();
            tag.put("legacy", data);
            host.loadWithComponents(tag, RegistryAccess.EMPTY);
            assertNull(host.legacy());
            assertEquals(data, host.saveWithoutMetadata(RegistryAccess.EMPTY).getCompoundOrEmpty("legacy"));
        } finally {
            type.set(null, before);
        }
    }
}
