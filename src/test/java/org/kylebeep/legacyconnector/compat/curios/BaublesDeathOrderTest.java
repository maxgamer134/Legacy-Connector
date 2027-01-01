package org.kylebeep.legacyconnector.compat.curios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_7_10.baubles.common.container.InventoryBaubles;
import legacyconnector.v1_7_10.baubles.common.lib.PlayerHandler;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Baubles dropped the worn baubles in its own handler of the death event: a mod asked before it finds them worn, one asked after it among the drops. */
class BaublesDeathOrderTest {
    private final List<Object> listeners = new ArrayList<>();

    @BeforeAll
    static void boot(@TempDir Path dir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(dir);
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void stop() {
        for (Object listener : listeners) {
            legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }

    // ------------------------------------------------------------------ what Curios leaves to the old event

    @Test
    void whatCuriosWouldDropWaitsInItsSlotOnce() {
        var waiting = new WaitingBaubles();
        var wearer = new Object();
        ItemStack ring = new ItemStack(Items.STICK), belt = new ItemStack(Items.STICK), modern = new ItemStack(Items.STICK), kept = new ItemStack(Items.BONE);
        assertNull(waiting.take(wearer), "Curios was not asked");
        waiting.dies(wearer, Map.of(1, ring, 3, belt, 0, kept));
        var drops = new ArrayList<>(List.of(ring, modern, belt));
        var back = new ArrayList<Integer>();
        waiting.dropped(wearer, drops, drop -> drop, (slot, stack) -> back.add(slot) && slot != 3);
        assertEquals(List.of(1, 3), back);
        assertEquals(2, drops.size());
        assertSame(modern, drops.get(0), "not an old mod's");
        assertSame(belt, drops.get(1), "its slot is taken: it drops as Curios dropped it");
        assertNull(waiting.take(new Object()));
        assertEquals(Set.of(1), waiting.take(wearer), "the one Curios keeps is not dropped either");
        assertEquals(Set.of(), waiting.take(wearer), "once");
        waiting.dropped(wearer, drops, drop -> drop, (slot, stack) -> true);
        assertEquals(2, drops.size());
    }

    // ------------------------------------------------------------------ 1.7.10

    public static class Before1710 {
        legacyconnector.v1_7_10.net.minecraft.item.Item worn;
        int drops = -1;
        boolean cancel;

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent(priority = legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.EventPriority.HIGHEST)
        public void dies(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerDropsEvent event) {
            InventoryBaubles baubles = PlayerHandler.getPlayerBaubles(event.entityPlayer);
            worn = baubles.stackList[0].getItem();
            drops = event.drops.size();
            baubles.stackList[1] = null; // soul bound: the mod takes it itself
            if (cancel) event.setCanceled(true);
        }
    }

    public static class After1710 {
        final List<Object> drops = new ArrayList<>();

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void dies(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerDropsEvent event) {
            for (var item : event.drops) drops.add(item.getEntityItem().getItem());
        }
    }

    private static <T> Function<T, Set<Integer>> once(Set<Integer> slots) {
        var left = new ArrayList<>(List.of(slots));
        return player -> left.isEmpty() ? Set.of() : left.remove(0);
    }

    private legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player1710() throws ReflectiveOperationException {
        var player = Allocated.of(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.class);
        Allocated.set(player, legacyconnector.v1_7_10.net.minecraft.entity.Entity.class, "mcc$world",
                legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(BlocksLevel.of(Map.of())));
        var baubles = PlayerHandler.getPlayerBaubles(player);
        baubles.stackList[0] = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.stick);
        baubles.stackList[1] = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.leather);
        baubles.stackList[3] = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.bone);
        baubles.mcc$refresh();
        return player;
    }

    private static boolean post(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        return legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerDropsEvent(
                player, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.generic, new ArrayList<>(), false));
    }

    private void listen1710(Object... all) {
        for (Object listener : all) {
            listeners.add(listener);
            legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(listener);
        }
    }

    @Test
    void theModsOf1710AreAskedInTheirOrder() throws Exception {
        var player = player1710();
        var before = new Before1710();
        var after = new After1710();
        listen1710(new DeadBaubles1710(once(Set.of(0, 1))), before, after);
        post(player);
        assertSame(legacyconnector.v1_7_10.net.minecraft.init.Items.stick, before.worn, "still worn");
        assertEquals(0, before.drops);
        assertEquals(List.of(legacyconnector.v1_7_10.net.minecraft.init.Items.stick), after.drops);
        var baubles = PlayerHandler.getPlayerBaubles(player);
        assertNull(baubles.getStackInSlot(0));
        assertNull(baubles.getStackInSlot(1));
        assertSame(legacyconnector.v1_7_10.net.minecraft.init.Items.bone, baubles.getStackInSlot(3).getItem(), "Curios keeps it");
    }

    @Test
    void aCancelledDeathOf1710LeavesThemWorn() throws Exception {
        var player = player1710();
        var before = new Before1710();
        before.cancel = true;
        listen1710(new DeadBaubles1710(once(Set.of(0, 1))), before);
        assertTrue(post(player));
        assertSame(legacyconnector.v1_7_10.net.minecraft.init.Items.stick, PlayerHandler.getPlayerBaubles(player).getStackInSlot(0).getItem());
    }

    // ------------------------------------------------------------------ 1.12.2

    public static class Before1122 {
        private final WornBaubles1122 baubles;
        legacyconnector.v1_12_2.net.minecraft.item.Item worn;
        int drops = -1;

        Before1122(WornBaubles1122 baubles) {
            this.baubles = baubles;
        }

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent(
                priority = legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
        public void dies(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerDropsEvent event) {
            worn = baubles.getStackInSlot(0).getItem();
            drops = event.getDrops().size();
            baubles.setStackInSlot(1, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        }
    }

    public static class After1122 {
        final List<Object> drops = new ArrayList<>();

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void dies(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerDropsEvent event) {
            for (var item : event.getDrops()) drops.add(item.getItem().getItem());
        }
    }

    @Test
    void theModsOf1122AreAskedInTheirOrder() throws Exception {
        var slots = new ItemStack[7];
        Arrays.fill(slots, ItemStack.EMPTY);
        slots[0] = new ItemStack(Items.STICK);
        slots[1] = new ItemStack(Items.LEATHER);
        slots[3] = new ItemStack(Items.BONE);
        var told = new WornTold();
        var wearer = new Object();
        var baubles = new WornBaubles1122(i -> new WornBaubles1122.Place(wearer, "bauble:" + i, () -> slots[i], stack -> slots[i] = stack, told));
        var player = Allocated.of(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.class);
        Allocated.set(player, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, "mcc$local_world",
                org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(BlocksLevel.of(Map.of())));
        var before = new Before1122(baubles);
        var after = new After1122();
        for (Object listener : List.of(new DeadBaubles1122(once(Set.of(0, 1)), p -> baubles), before, after)) {
            listeners.add(listener);
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(listener);
        }
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerDropsEvent(
                player, legacyconnector.v1_12_2.net.minecraft.util.DamageSource.GENERIC, new ArrayList<>(), false));
        assertSame(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK, before.worn, "still worn");
        assertEquals(0, before.drops);
        assertEquals(List.of(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK), after.drops);
        assertTrue(slots[0].isEmpty());
        assertEquals(Items.BONE, slots[3].getItem(), "Curios keeps it");
    }
}
