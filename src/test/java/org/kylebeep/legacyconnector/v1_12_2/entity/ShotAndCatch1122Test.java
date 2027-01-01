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

    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static final class Keeps {
        final List<ItemStack> bows = new ArrayList<>();

        @SubscribeEvent
        public void shot(ArrowLooseEvent event) {
            bows.add(event.getBow());
            event.setCanceled(true);
        }
    }

    /** A mod lets the game's own bow go: the game shoots with a stack of its own, and the event is about the one in the hand. */
    @Test
    void theGamesBowToo() throws ReflectiveOperationException {
        var source = AServerPlayer.source(BlocksLevel.of(Map.of()).withServer().withWorldData());
        var creative = new net.minecraft.world.entity.player.Abilities();
        creative.instabuild = true; // has an arrow without the item tags, which no test has
        org.kylebeep.legacyconnector.Allocated.set(source, net.minecraft.world.entity.player.Player.class, "abilities", creative);
        var player = (EntityPlayer) EntityBridge1122.wrap(source);
        var bow = new ItemStack(Items.BOW);
        var mod = new Keeps();
        MinecraftForge.EVENT_BUS.register(mod);
        try (var events = new GameEvents().through(ForgeEvents1122::register, net.neoforged.neoforge.event.entity.player.ArrowLooseEvent.class)) {
            bow.getItem().onPlayerStoppedUsing(bow, player.getEntityWorld(), player, bow.getMaxItemUseDuration() - 5);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
        assertEquals(1, mod.bows.size());
        assertSame(bow, mod.bows.get(0));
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
