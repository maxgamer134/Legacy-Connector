package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.LootCart1122;

/** The loot of a mod's cart is rolled for the player who opens it. */
class OpenerLoot1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
    }

    @Test
    void theCartIsToldWhoOpensIt() throws Exception {
        var cart = Allocated.of(LootCart1122.class);
        EntityPlayer player = Allocated.of(EntityPlayerMP.class);
        PlayerGuis1122.rollLoot(cart, player);
        assertEquals(1, cart.openers == null ? 0 : cart.openers.size());
        assertSame(player, List.copyOf(cart.openers).get(0));
    }

    /** A chest of the game that notes for whom its loot is rolled. */
    private static final class Chest extends net.minecraft.world.level.block.entity.ChestBlockEntity {
        private final java.util.ArrayList<net.minecraft.world.entity.player.Player> openers = new java.util.ArrayList<>();

        Chest() {
            super(net.minecraft.core.BlockPos.ZERO, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        }

        @Override
        public void unpackLootTable(net.minecraft.world.entity.player.Player player) {
            openers.add(player);
        }
    }

    private static final class Cart extends net.minecraft.world.entity.vehicle.minecart.MinecartChest {
        private java.util.ArrayList<net.minecraft.world.entity.player.Player> openers;

        Cart() {
            super(null, null);
        }

        @Override
        public void unpackChestVehicleLootTable(net.minecraft.world.entity.player.Player player) {
            openers.add(player);
        }
    }

    private static EntityPlayer somebody(net.minecraft.server.level.ServerPlayer modern) throws Exception {
        EntityPlayer player = Allocated.of(EntityPlayerMP.class);
        player.mcc$entity = modern;
        return player;
    }

    @Test
    void theGamesChestIsToldWhoOpensIt() throws Exception {
        var modern = Allocated.of(net.minecraft.server.level.ServerPlayer.class);
        var chest = new Chest();
        var view = new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest(chest);
        view.mcc$bind(null, null, chest);
        PlayerGuis1122.rollLoot(view, somebody(modern));
        assertEquals(1, chest.openers.size());
        assertSame(modern, chest.openers.get(0));
    }

    @Test
    void theGamesCartIsToldWhoOpensIt() throws Exception {
        var modern = Allocated.of(net.minecraft.server.level.ServerPlayer.class);
        var chest = Allocated.of(Cart.class);
        chest.openers = new java.util.ArrayList<>();
        var cart = Allocated.of(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartChest.class);
        cart.mcc$entity = chest;
        PlayerGuis1122.rollLoot(cart, somebody(modern));
        assertEquals(1, chest.openers.size());
        assertSame(modern, chest.openers.get(0));
    }
}
