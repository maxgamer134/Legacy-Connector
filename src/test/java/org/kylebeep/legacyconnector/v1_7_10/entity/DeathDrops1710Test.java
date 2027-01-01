package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMob;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraft.world.entity.item.ItemEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameEvents;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710;

/** Forge 1.7.10's {@code LivingDropsEvent}: one for a death, with what the mob drops, before that enters the world. */
class DeathDrops1710Test {
    public static class Dropper extends EntityMob {
        boolean collecting;

        public Dropper(World world) {
            super(world);
        }

        @Override
        public void dropFewItems(boolean recentlyHit, int looting) {
            collecting = captureDrops;
            entityDropItem(new ItemStack(Items.bone, 2), 0.0F);
            dropItem(Items.leather, 3);
            capturedDrops.add(new EntityItem(worldObj, 0, 70, 0, new ItemStack(Items.string, 1)));
        }

        @Override
        public void dropRareDrop(int level) {}
    }

    public static class Listener {
        final List<List<Integer>> seen = new ArrayList<>();
        int inWorld = -1;
        boolean cancel;
        BlocksLevel level;

        @SubscribeEvent
        public void drops(LivingDropsEvent e) {
            var sizes = new ArrayList<Integer>();
            for (var item : e.drops) sizes.add(ItemStack.mcc$get$stackSize(item.getEntityItem()));
            seen.add(sizes);
            inWorld = items(level).size();
            if (cancel) e.setCanceled(true);
            else e.drops.remove(0);
        }
    }

    private final Listener listener = new Listener();
    private GameEvents events;

    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void listen() throws Exception {
        listener.level = BlocksLevel.of(Map.of()).withDrops(net.minecraft.world.level.block.Blocks.DIRT, net.minecraft.world.item.Items.DIRT).withWorldData().withDamage();
        events = new GameEvents().through(EventBridge1710::register, net.neoforged.neoforge.event.entity.living.LivingDropsEvent.class);
        MinecraftForge.EVENT_BUS.register(listener);
    }

    @AfterEach
    void stop() throws Exception {
        MinecraftForge.EVENT_BUS.unregister(listener);
        events.close();
    }

    private static List<Integer> items(BlocksLevel level) {
        return level.entities.stream().filter(ItemEntity.class::isInstance).map(e -> ((ItemEntity) e).getItem().getCount()).toList();
    }

    private Dropper die() throws ReflectiveOperationException {
        var mob = HostedMob1710.in(Dropper.class, listener.level);
        var death = net.minecraft.world.entity.LivingEntity.class.getDeclaredMethod("dropAllDeathLoot", net.minecraft.server.level.ServerLevel.class,
                net.minecraft.world.damagesource.DamageSource.class);
        death.setAccessible(true);
        death.invoke(HostedMob1710.host(mob), listener.level, listener.level.damageSources().generic());
        return mob;
    }

    @Test
    void theListenersSeeTheDropsOnceAndDecide() throws Exception {
        var mob = die();
        assertEquals(1, listener.seen.size(), "one event");
        assertEquals(List.of(1, 2, 3), listener.seen.get(0).stream().sorted().toList());
        assertEquals(0, listener.inWorld, "nothing is in the world yet");
        assertEquals(2, items(listener.level).size(), "one was taken out");
        assertTrue(mob.collecting, "the mod sees that its drops are collected");
        assertFalse(mob.captureDrops);
        assertTrue(mob.capturedDrops.isEmpty());
    }

    @Test
    void aCanceledEventDropsNothing() throws Exception {
        listener.cancel = true;
        die();
        assertEquals(1, listener.seen.size());
        assertEquals(List.of(), items(listener.level));
    }

    /** Outside a death it enters the world at once. */
    @Test
    void aDropOfALivingMobIsNotCollected() throws Exception {
        var mob = HostedMob1710.in(Dropper.class, listener.level);
        mob.entityDropItem(new ItemStack(Items.bone, 5), 0.0F);
        assertEquals(List.of(5), items(listener.level));
        assertEquals(0, listener.seen.size());
    }
}
