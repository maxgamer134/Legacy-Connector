package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Round 10 (fork B): 1.16's entity data lists, item parser and move packet position codec. */
class ServerNetData1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static RegistryFriendlyByteBuf buffer() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
    }

    @Test
    void entityDataItemsRoundTripInSixteensWireFormat() {
        EntityDataAccessor<Integer> count = EntityDataSerializers.INT.createAccessor(3);
        EntityDataAccessor<Boolean> flag = EntityDataSerializers.BOOLEAN.createAccessor(7);
        List<SynchedEntityData.DataItem<?>> items = List.of(new SynchedEntityData.DataItem<>(count, 42), new SynchedEntityData.DataItem<>(flag, true));
        FriendlyByteBuf buf = buffer();
        SyncedData1165.pack(items, buf);
        // 1.16: id byte, serializer id, value per item, then 255
        assertEquals(3, buf.getUnsignedByte(0));
        assertEquals(255, buf.getUnsignedByte(buf.writerIndex() - 1));
        List<SynchedEntityData.DataItem<?>> read = SyncedData1165.unpack(buf);
        assertEquals(2, read.size());
        assertEquals(3, read.get(0).getAccessor().id());
        assertEquals(42, read.get(0).getValue());
        assertSame(EntityDataSerializers.BOOLEAN, read.get(1).getAccessor().serializer());
        assertEquals(true, read.get(1).getValue());
    }

    @Test
    void anEmptyPackReadsAsNullAsInSixteen() {
        FriendlyByteBuf buf = buffer();
        SyncedData1165.pack(null, buf);
        assertEquals(1, buf.writerIndex());
        assertNull(SyncedData1165.unpack(buf));
    }

    @Test
    void copyKeepsTheAccessorAndValue() {
        EntityDataAccessor<Integer> count = EntityDataSerializers.INT.createAccessor(2);
        SynchedEntityData.DataItem<Integer> item = new SynchedEntityData.DataItem<>(count, 5);
        SynchedEntityData.DataItem<Integer> copy = SyncedData1165.copy(item);
        assertNotSame(item, copy);
        assertSame(count, copy.getAccessor());
        assertEquals(5, copy.getValue());
    }

    @Test
    void itemParserReadsSixteensSyntax() throws CommandSyntaxException {
        ItemParser1165 parser = new ItemParser1165(new StringReader("minecraft:diamond_sword{Damage:3}"), false).parse();
        assertSame(Items.DIAMOND_SWORD, parser.getItem());
        assertEquals(3, parser.getNbt().getIntOr("Damage", 0));
        ItemParser1165 plain = new ItemParser1165(new StringReader("stick"), false).parse();
        assertSame(Items.STICK, plain.getItem());
        assertNull(plain.getNbt());
        assertThrows(CommandSyntaxException.class, () -> new ItemParser1165(new StringReader("minecraft:no_such_item"), false).parse());
    }

    @Test
    void itemParserReadsATagWhenTestingAllowsIt() throws CommandSyntaxException {
        // tags bind with data packs: before that any tag name is accepted; once bound (another test may have bound some), only bound ones
        var registry = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        boolean bound = registry.listTagIds().findAny().isPresent();
        boolean logsBound = registry.get(net.minecraft.tags.ItemTags.LOGS).isPresent();
        if (bound && !logsBound) {
            assertThrows(CommandSyntaxException.class, () -> new ItemParser1165(new StringReader("#minecraft:logs"), true).parse());
            return;
        }
        ItemParser1165 parser = new ItemParser1165(new StringReader("#minecraft:logs"), true).parse();
        assertNull(parser.getItem());
        assertEquals("minecraft:logs", parser.getTagId().toString());
    }

    @Test
    void movePacketPositionsUseSixteensFixedPoint() {
        assertEquals(4096L * 3 + 2048, Packets1165.entityToPacket(3.5));
        assertEquals(3.5, Packets1165.packetToEntity(4096L * 3 + 2048));
    }
}
