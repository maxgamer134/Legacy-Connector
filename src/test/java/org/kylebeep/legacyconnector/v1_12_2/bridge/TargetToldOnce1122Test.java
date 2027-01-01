package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingSetAttackTargetEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.12.2 handler hears of a mob's new target once, whether a mod says it through Forge's hook or the game does. */
class TargetToldOnce1122Test {
    private static BlocksLevel level;

    @BeforeAll
    static void game() throws ReflectiveOperationException {
        GameForTests.living();
        level = BlocksLevel.of(Map.of()).withWorldData();
    }

    public static class Handler {
        final List<EntityLivingBase> told = new ArrayList<>();

        @SubscribeEvent
        public void target(LivingSetAttackTargetEvent event) {
            told.add(event.getTarget());
        }
    }

    @Test
    void theHandlerIsToldOnceEitherWay() throws ReflectiveOperationException {
        Mob zombie = EntityType.ZOMBIE.create(level), prey = EntityType.PIG.create(level);
        var hunter = (EntityLivingBase) EntityBridge1122.wrap(zombie);
        var hunted = (EntityLivingBase) EntityBridge1122.wrap(prey);
        // the layer's listeners are put on a bus of the test's own, so none stays behind
        IEventBus bridge = BusBuilder.builder().build();
        var register = EntityEvents1122.class.getDeclaredMethod("registerCombat", IEventBus.class);
        register.setAccessible(true);
        register.invoke(null, bridge);
        Consumer<LivingChangeTargetEvent> layer = bridge::post;
        List<LivingChangeTargetEvent> modern = new ArrayList<>();
        Consumer<LivingChangeTargetEvent> other = modern::add;
        var handler = new Handler();
        NeoForge.EVENT_BUS.addListener(LivingChangeTargetEvent.class, layer);
        NeoForge.EVENT_BUS.addListener(LivingChangeTargetEvent.class, other);
        MinecraftForge.EVENT_BUS.register(handler);
        try (var events = new org.kylebeep.legacyconnector.GameEvents()) {
            ForgeHooks.onLivingSetAttackTarget(hunter, hunted);
            assertEquals(1, handler.told.size(), "through Forge's hook");
            assertSame(hunted, handler.told.get(0));
            assertEquals(1, modern.size(), "a modern mod hears of it too");

            CommonHooks.onLivingChangeTarget(zombie, null, LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
            assertEquals(2, handler.told.size(), "a change the game makes afterwards");
            assertNull(handler.told.get(1));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(handler);
            NeoForge.EVENT_BUS.unregister(layer);
            NeoForge.EVENT_BUS.unregister(other);
        }
    }
}
