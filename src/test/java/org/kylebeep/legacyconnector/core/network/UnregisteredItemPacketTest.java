package org.kylebeep.legacyconnector.core.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's own packet with a stack of an item it never registered: the reader takes no item, and what the mod wrote after it is read as written. */
class UnregisteredItemPacketTest {
    @BeforeAll
    static void game(@TempDir Path gameDir) {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void whatFollowsItIn1710IsKept() throws Exception {
        var never = new legacyconnector.v1_7_10.net.minecraft.item.Item() {};
        var buffer = new legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer(Unpooled.buffer());
        buffer.writeItemStackToBuffer(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(never, 2, 3));
        assertEquals(2, buffer.readableBytes());
        assertEquals(-1, buffer.getShort(0));
        buffer.writeInt(1234);
        assertNull(buffer.readItemStackFromBuffer());
        assertEquals(1234, buffer.readInt());
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    void whatFollowsItIn1122IsKept() throws Exception {
        var never = new legacyconnector.v1_12_2.net.minecraft.item.Item() {};
        var buffer = new legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer(Unpooled.buffer());
        buffer.writeItemStack(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(never, 2, 3));
        assertEquals(2, buffer.readableBytes());
        assertEquals(-1, buffer.getShort(0));
        buffer.writeInt(1234);
        assertTrue(buffer.readItemStack().isEmpty());
        assertEquals(1234, buffer.readInt());
        assertEquals(0, buffer.readableBytes());
    }
}
