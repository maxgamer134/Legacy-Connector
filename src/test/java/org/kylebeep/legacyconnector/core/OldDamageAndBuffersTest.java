package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jdk.LibraryCompat;

/** What old mods' own damage does to its victim, what netty 4.0 gave for readBytes(int), and the one hand of 1.8. */
class OldDamageAndBuffersTest {
    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void onlyAnAttackerThrowsTheVictimBack() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer().withDamage();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        var of1710 = legacyconnector.v1_7_10.net.minecraft.util.DamageSource.class;
        assertSame(of1710, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.anvil.getClass());
        for (var nobody : List.of(legacyconnector.v1_7_10.net.minecraft.util.DamageSource.anvil, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.fallingBlock,
                new legacyconnector.v1_7_10.net.minecraft.util.DamageSource("current"))) {
            var now = nobody.mcc$modern(level);
            assertTrue(now.is(DamageTypeTags.NO_KNOCKBACK), nobody.damageType);
            assertSame(nobody, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(now));
        }
        var old = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(player);
        assertFalse(new legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSource("current", old).mcc$modern(level).is(DamageTypeTags.NO_KNOCKBACK));

        for (var nobody : List.of(legacyconnector.v1_12_2.net.minecraft.util.DamageSource.ANVIL, new legacyconnector.v1_12_2.net.minecraft.util.DamageSource("current"))) {
            var now = nobody.mcc$modern(level);
            assertTrue(now.is(DamageTypeTags.NO_KNOCKBACK), nobody.damageType);
            assertSame(nobody, legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$of(now));
        }
        var newer = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(player);
        assertFalse(new legacyconnector.v1_12_2.net.minecraft.util.EntityDamageSource("current", newer).mcc$modern(level).is(DamageTypeTags.NO_KNOCKBACK));
    }

    private static ByteBuf five() {
        return Unpooled.buffer().writeBytes(new byte[] {1, 2, 3, 4, 5});
    }

    @Test
    void aPartOfABufferHasAnArray() {
        for (ByteBuf from : List.of(five(), new legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer(five()), new legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer(five()))) {
            ByteBuf part = from instanceof legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer || from instanceof legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer
                    ? from.readBytes(3) : LibraryCompat.readBytes(from, 3);
            assertArrayEquals(new byte[] {1, 2, 3}, java.util.Arrays.copyOf(part.array(), part.readableBytes()));
            assertEquals(2, from.readableBytes());
            assertEquals(4, from.readByte());
        }
        assertEquals(0, LibraryCompat.readBytes(five(), 0).readableBytes());
        assertThrows(IndexOutOfBoundsException.class, () -> LibraryCompat.readBytes(five(), 6));
    }

    /** What was used from the off hand breaks there; the main hand keeps what it holds. */
    @Test
    void theOneHandOf18IsTheOneThatUsedTheItem() throws Exception {
        var player = AServerPlayer.of(BlocksLevel.of(Map.of()).withWorldData().withServer(), GameType.SURVIVAL);
        var old = (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND, 3));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STICK));
        player.getOffhandItem().shrink(1);
        old.destroyCurrentEquippedItem();
        assertEquals(3, player.getMainHandItem().getCount());
        old.destroyCurrentEquippedItem();
        assertTrue(player.getMainHandItem().isEmpty());
    }
}
