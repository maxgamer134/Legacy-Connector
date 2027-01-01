package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory;
import legacyconnector.v1_7_10.net.minecraftforge.event.FuelBurnTimeEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSetAttackTargetEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.minecart.MinecartCollisionEvent;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.CartCollisions;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** Mobs, carts and furnaces of the game ask the old handlers what Forge 1.7.10 and 1.12.2 asked them. */
class GameAsks1710Test {
    private static BlocksLevel level;

    @BeforeAll
    static void game() throws ReflectiveOperationException {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        level = BlocksLevel.of(Map.of()).withWorldData();
    }

    public static class Listener {
        final List<LivingSetAttackTargetEvent> targets = new ArrayList<>();
        final List<MinecartCollisionEvent> touches = new ArrayList<>();
        Event.Result result;
        int burnTime;

        @SubscribeEvent
        public void target(LivingSetAttackTargetEvent event) {
            targets.add(event);
        }

        @SubscribeEvent
        public void touched(MinecartCollisionEvent event) {
            touches.add(event);
        }

        @SubscribeEvent
        public void fuel(FuelBurnTimeEvent event) {
            if (result != null) event.setResult(result);
            event.burnTime = burnTime;
        }
    }

    public static class Listener1122 {
        final List<legacyconnector.v1_12_2.net.minecraftforge.event.entity.minecart.MinecartCollisionEvent> touches = new ArrayList<>();

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void touched(legacyconnector.v1_12_2.net.minecraftforge.event.entity.minecart.MinecartCollisionEvent event) {
            touches.add(event);
        }
    }

    private final Listener listener = new Listener();
    private final Listener1122 later = new Listener1122();

    @BeforeEach
    void listen() {
        MinecraftForge.EVENT_BUS.register(listener);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(later);
    }

    @AfterEach
    void leave() {
        MinecraftForge.EVENT_BUS.unregister(listener);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(later);
    }

    @Test
    void whoHurtItIsATargetToo() {
        var pig = EntityType.PIG.create(level);
        var cow = EntityType.COW.create(level);
        GameAsks1710.revenge(pig, cow);
        GameAsks1710.revenge(pig, null);
        assertEquals(2, listener.targets.size());
        assertSame(EntityBridge.wrap(pig), listener.targets.get(0).entityLiving);
        assertSame(EntityBridge.wrap(cow), listener.targets.get(0).target);
        assertNull(listener.targets.get(1).target);
    }

    @Test
    void aCartOfTheGameTellsWhatItTouches() {
        var cart = EntityType.MINECART.create(level);
        var pig = EntityType.PIG.create(level);
        CartCollisions.touched(cart, pig);
        assertEquals(1, listener.touches.size());
        assertSame(EntityBridge.wrap(cart), listener.touches.get(0).minecart);
        assertSame(EntityBridge.wrap(pig), listener.touches.get(0).collider);
        assertEquals(1, later.touches.size());
        assertSame(EntityBridge1122.wrap(cart), later.touches.get(0).getMinecart());
        assertSame(EntityBridge1122.wrap(pig), later.touches.get(0).getCollider());
    }

    @Test
    void anyResultButTheDefaultDecidesTheBurnTime() {
        ItemStack stick = new ItemStack(Items.stick);
        listener.burnTime = 150;
        assertEquals(-1, ForgeEventFactory.getFuelBurnTime(stick));
        for (var result : List.of(Event.Result.ALLOW, Event.Result.DENY)) {
            listener.result = result;
            assertEquals(150, ForgeEventFactory.getFuelBurnTime(stick), result.toString());
        }
        listener.burnTime = 0;
        assertEquals(0, ForgeEventFactory.getFuelBurnTime(stick), "it does not burn");
    }
}
