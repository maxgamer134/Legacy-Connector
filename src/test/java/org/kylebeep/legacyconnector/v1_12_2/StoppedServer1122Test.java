package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketUseEntity;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.v1_12_2.adapter.LegacyRecipes1122;

/** What the server's view keeps, and what a mod's packets and recipes say on a server. */
class StoppedServer1122Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static Object held(String field) throws ReflectiveOperationException {
        var f = MinecraftServer.class.getDeclaredField(field);
        f.setAccessible(true);
        return f.get(MinecraftServer.INSTANCE);
    }

    @Test
    void aStoppedServerIsNotHeld() throws ReflectiveOperationException {
        Allocated.set(MinecraftServer.INSTANCE, MinecraftServer.class, "mcc$ticking", Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class));
        Allocated.set(MinecraftServer.INSTANCE, MinecraftServer.class, "mcc$tickables", new java.util.concurrent.CopyOnWriteArrayList<>());
        MinecraftServer.mcc$stopped();
        assertNull(held("mcc$ticking"));
        assertNull(held("mcc$tickables"));
        assertNull(held("mcc$network"));
    }

    @Test
    void whatWaitsForTheFirstServerStays() throws ReflectiveOperationException {
        var waiting = new java.util.concurrent.CopyOnWriteArrayList<>();
        Allocated.set(MinecraftServer.INSTANCE, MinecraftServer.class, "mcc$tickables", waiting);
        try {
            MinecraftServer.mcc$stopped();
            assertSame(waiting, held("mcc$tickables"));
        } finally {
            Allocated.set(MinecraftServer.INSTANCE, MinecraftServer.class, "mcc$tickables", null);
        }
    }

    @Test
    void anAttackSaysWhetherItsOwnPlayerSneaks() throws ReflectiveOperationException {
        CPacketUseEntity attack = new CPacketUseEntity();
        Allocated.set(attack, CPacketUseEntity.class, "action", CPacketUseEntity.Action.ATTACK);
        assertTrue(attack.mcc$modern(true).usingSecondaryAction());
        assertFalse(attack.mcc$modern(false).usingSecondaryAction());
    }

    @Test
    void aRecipeThatHandsOnTheTagIsAsked() {
        ShapedRecipes recipe = new ShapedRecipes("", 1, 1, NonNullList.create(), legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        assertFalse(LegacyRecipes1122.overridesLogic(recipe));
        recipe.copyIngredientNBT = true;
        assertTrue(LegacyRecipes1122.overridesLogic(recipe));
    }
}
