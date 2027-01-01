package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's /setblock gave the tag to the tile entity as it was written: {@code {color:5}} is a field of the mod's tile entity. */
class CommandTileData1710Test {
    public static class Painted extends TileEntity {
        int color;
        String owner = "";

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            color = tag.getInteger("color");
            owner = tag.getString("owner");
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("color", color);
            tag.setString("owner", owner);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TileEntity.addMapping(Painted.class, "painted_test_tile");
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @Test
    void aCommandsFieldsReachTheTile() throws Exception {
        var type = org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        Object before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, Blocks.STONE).build(null));
        try {
            var host = new LegacyBlockEntity(new BlockPos(3, 64, -5), Blocks.STONE.defaultBlockState());
            var tile = new Painted();
            host.replaceLegacy(tile);
            host.loadWithComponents(TagParser.parseTag("{color:5,owner:\"a\"}"), RegistryAccess.EMPTY);
            assertSame(tile, host.legacy());
            assertEquals(5, tile.color);
            // /data merge: the tile's saved tag with the command's fields beside it
            var saved = host.saveWithoutMetadata(RegistryAccess.EMPTY);
            saved.putInt("color", 9);
            host.loadWithComponents(saved, RegistryAccess.EMPTY);
            assertEquals(9, tile.color);
            assertEquals("a", tile.owner);
            assertEquals(3, tile.xCoord);
        } finally {
            type.set(null, before);
        }
    }

    public static class Described extends Painted {
        @Override
        public legacyconnector.v1_7_10.net.minecraft.network.Packet getDescriptionPacket() {
            var tag = new NBTTagCompound();
            tag.setInteger("facing", 3);
            return new legacyconnector.v1_7_10.net.minecraft.network.play.server.S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
        }
    }

    /** The tag for the client holds a packet. Loaded into a host (a moving contraption's copy), it is none of the tile's own data. */
    @Test
    void anUpdateTagIsNotTheTilesData() throws Exception {
        TileEntity.addMapping(Described.class, "described_test_tile");
        var type = org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        Object before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, Blocks.STONE).build(null));
        try {
            var host = new LegacyBlockEntity(new BlockPos(3, 64, -5), Blocks.STONE.defaultBlockState());
            var tile = new Described();
            tile.color = 5;
            host.replaceLegacy(tile);
            var update = host.getUpdateTag(RegistryAccess.EMPTY);
            assertEquals(3, update.getInt("facing"), "the packet's data stands at the top level");
            host.loadWithComponents(update, RegistryAccess.EMPTY);
            assertEquals(5, tile.color);
        } finally {
            type.set(null, before);
        }
    }
}
