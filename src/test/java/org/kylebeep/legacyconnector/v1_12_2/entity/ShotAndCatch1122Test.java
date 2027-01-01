package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.ArrowLooseEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameEvents;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** ForgeEventFactory.onArrowLoose hands the event the very stack it was given. */
class ShotAndCatch1122Test {
    public static final class Hears {
        final List<ItemStack> bows = new ArrayList<>();

        @SubscribeEvent
        public void shot(ArrowLooseEvent event) {
            bows.add(event.getBow());
            event.setCharge(event.getCharge() + 1);
        }
    }

    public static final class Refuses {
        @SubscribeEvent
        public void caught(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.ItemFishedEvent event) {
            event.damageRodBy(4);
            event.setCanceled(true);
        }
    }

    /** ItemFishedEvent: a mod that keeps the catch still says how much the rod wears. */
    @Test
    void aRefusedCatchWearsTheRodAsTheModSays() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        var hook = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.entity.projectile.FishingHook.class);
        org.kylebeep.legacyconnector.Allocated.set(hook, net.minecraft.world.entity.Entity.class, "level", level);
        org.kylebeep.legacyconnector.Allocated.set(hook, net.minecraft.world.entity.projectile.Projectile.class, "cachedOwner", AServerPlayer.source(level));
        var mod = new Refuses();
        MinecraftForge.EVENT_BUS.register(mod);
        try (var events = new GameEvents().through(ForgeEvents1122::register, net.neoforged.neoforge.event.entity.player.ItemFishedEvent.class)) {
            var fished = new net.neoforged.neoforge.event.entity.player.ItemFishedEvent(List.of(), 1, hook);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(fished);
            assertEquals(true, fished.isCanceled());
            assertEquals(4, fished.getRodDamage());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
    }

    public static final class Writes {
        @SubscribeEvent
        public void caught(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.ItemFishedEvent event) {
            for (ItemStack stack : event.getDrops()) write(stack, "caught");
        }

        @SubscribeEvent
        public void repaired(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.AnvilRepairEvent event) {
            write(event.getItemResult(), "result");
            write(event.getItemInput(), "input");
            write(event.getIngredientInput(), "ingredient");
            event.setBreakChance(0.5F);
        }

        private static void write(ItemStack stack, String word) {
            if (stack.isEmpty()) return;
            var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
            tag.setString("word", word);
            stack.setTagCompound(tag);
        }
    }

    private static String word(net.minecraft.world.item.ItemStack stack) {
        return stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag().getString("word");
    }

    /** ContainerRepair's result slot: the event has the stack the player takes and the two that lie in the anvil, not copies. */
    @Test
    void whatAModWritesOnTheItemFromTheAnvilStays() throws ReflectiveOperationException {
        var player = AServerPlayer.source(BlocksLevel.of(Map.of()).withServer().withWorldData());
        var left = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER);
        var right = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
        var output = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOOK);
        var mod = new Writes();
        MinecraftForge.EVENT_BUS.register(mod);
        try (var events = new GameEvents().through(ForgeEvents1122::register, net.neoforged.neoforge.event.entity.player.AnvilRepairEvent.class)) {
            assertEquals(0.5F, net.neoforged.neoforge.common.CommonHooks.onAnvilRepair(player, output, left, right));
            assertEquals("result", word(output));
            assertEquals("input", word(left));
            assertEquals("ingredient", word(right));
            // an item that is only renamed lies there alone
            var renamed = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOOK);
            net.neoforged.neoforge.common.CommonHooks.onAnvilRepair(player, renamed, left, net.minecraft.world.item.ItemStack.EMPTY);
            assertEquals("result", word(renamed));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
    }

    /** EntityFishHook.handleHookRetraction throws the stacks the event had. */
    @Test
    void whatAModWritesOnTheCatchStays() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        var hook = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.entity.projectile.FishingHook.class);
        org.kylebeep.legacyconnector.Allocated.set(hook, net.minecraft.world.entity.Entity.class, "level", level);
        org.kylebeep.legacyconnector.Allocated.set(hook, net.minecraft.world.entity.projectile.Projectile.class, "cachedOwner", AServerPlayer.source(level));
        var fish = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COD);
        var boot = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_BOOTS);
        var mod = new Writes();
        MinecraftForge.EVENT_BUS.register(mod);
        try (var events = new GameEvents().through(ForgeEvents1122::register, net.neoforged.neoforge.event.entity.player.ItemFishedEvent.class)) {
            var fished = new net.neoforged.neoforge.event.entity.player.ItemFishedEvent(List.of(fish, boot), 1, hook);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(fished);
            assertEquals(false, fished.isCanceled());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
        assertEquals("caught", word(fish));
        assertEquals("caught", word(boot));
    }

    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void theEventHasTheCallersBow() throws ReflectiveOperationException {
        var player = (EntityPlayer) EntityBridge1122.wrap(AServerPlayer.source(BlocksLevel.of(Map.of()).withServer().withWorldData()));
        var bow = new ItemStack(Items.BOW);
        var mod = new Hears();
        MinecraftForge.EVENT_BUS.register(mod);
        try (var events = new GameEvents().through(ForgeEvents1122::register, net.neoforged.neoforge.event.entity.player.ArrowLooseEvent.class)) {
            assertEquals(8, ForgeEventFactory.onArrowLoose(bow, player.getEntityWorld(), player, 7, true));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
        assertEquals(1, mod.bows.size());
        assertSame(bow, mod.bows.get(0));
    }
}
