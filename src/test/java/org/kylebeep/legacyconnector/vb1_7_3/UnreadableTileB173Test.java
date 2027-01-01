package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.vb1_7_3.net.minecraft.block.entity.BlockEntity;
import legacyconnector.vb1_7_3.net.minecraft.nbt.NbtCompound;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A tile entity whose class cannot read its saved data: the data stays, no new one is saved over it. */
class UnreadableTileB173Test {
    public static final class Broken extends BlockEntity {
        @Override public void readNbt(NbtCompound tag) {
            throw new IllegalStateException("cannot read");
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        BlockEntity.create(Broken.class, "unreadable_test_tile");
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @Test
    void theDataIsSavedAsItWas() throws ReflectiveOperationException {
        var type = TileEntitiesB173.class.getDeclaredField("type");
        type.setAccessible(true);
        Object before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(LegacyB173BlockEntity::new, Blocks.STONE).build(null));
        try {
            var host = new LegacyB173BlockEntity(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
            var data = new CompoundTag();
            data.putString("id", "unreadable_test_tile");
            data.putInt("stored", 41);
            var tag = new CompoundTag();
            tag.put("legacy", data);
            host.loadWithComponents(tag, RegistryAccess.EMPTY);
            assertNull(host.legacy());
            assertEquals(data, host.saveWithoutMetadata(RegistryAccess.EMPTY).getCompound("legacy"));
        } finally {
            type.set(null, before);
        }
    }

    public static final class Store extends BlockEntity {
        int stored;

        @Override public void readNbt(NbtCompound tag) {
            super.readNbt(tag);
            stored = tag.getInt("stored");
        }

        @Override public void writeNbt(NbtCompound tag) {
            super.writeNbt(tag);
            tag.putInt("stored", stored);
        }
    }

    /** Its mod is not there: the data wait for it. */
    @Test
    void dataOfAnUnknownIdStay() throws ReflectiveOperationException {
        var type = TileEntitiesB173.class.getDeclaredField("type");
        type.setAccessible(true);
        Object before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(LegacyB173BlockEntity::new, Blocks.STONE).build(null));
        try {
            var data = new CompoundTag();
            data.putString("id", "gone_test_tile");
            data.putInt("stored", 41);
            var tag = new CompoundTag();
            tag.put("legacy", data);
            for (int i = 0; i < 2; i++) {
                var host = new LegacyB173BlockEntity(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
                host.loadWithComponents(tag, RegistryAccess.EMPTY);
                assertNull(host.legacy());
                tag = host.saveWithoutMetadata(RegistryAccess.EMPTY).copy();
                assertEquals(data, tag.getCompound("legacy"));
            }
            BlockEntity.create(Store.class, "gone_test_tile");
            var host = new LegacyB173BlockEntity(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
            host.loadWithComponents(tag, RegistryAccess.EMPTY);
            assertEquals(41, ((Store) host.legacy()).stored);

            // the block made a new one meanwhile, which nobody used
            var fresh = new CompoundTag();
            for (String at : new String[] {"x", "y", "z"}) fresh.putInt(at, 0);
            fresh.putString("id", "gone_test_tile");
            fresh.putInt("stored", 0);
            tag.put("mcc$unknown", data);
            tag.put("legacy", fresh);
            host = new LegacyB173BlockEntity(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
            host.loadWithComponents(tag, RegistryAccess.EMPTY);
            assertEquals(41, ((Store) host.legacy()).stored);
            fresh.putInt("stored", 7); // somebody did
            tag.put("mcc$unknown", data);
            host = new LegacyB173BlockEntity(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
            host.loadWithComponents(tag, RegistryAccess.EMPTY);
            assertEquals(7, ((Store) host.legacy()).stored);
            assertEquals(data, host.saveWithoutMetadata(RegistryAccess.EMPTY).getCompound("mcc$unknown"));
        } finally {
            type.set(null, before);
        }
    }
}
