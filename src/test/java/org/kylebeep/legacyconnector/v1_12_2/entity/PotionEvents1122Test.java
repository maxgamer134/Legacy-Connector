package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityCow;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.PotionEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.animal.cow.Cow;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** Forge 1.12.2's PotionEvents reach its handlers, and what they answer reaches the game. */
class PotionEvents1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static final class Listener {
        final List<String> seen = new ArrayList<>();
        Event.Result applicable = Event.Result.DEFAULT;
        boolean keep;

        private static String name(PotionEffect effect) {
            return effect == null ? "none" : (effect.getPotion() == MobEffects.SPEED ? "speed" : "?") + effect.getAmplifier() + "/" + effect.getDuration();
        }

        @SubscribeEvent
        public void applicable(PotionEvent.PotionApplicableEvent e) {
            seen.add("applicable " + name(e.getPotionEffect()));
            e.setResult(applicable);
        }

        @SubscribeEvent
        public void added(PotionEvent.PotionAddedEvent e) {
            seen.add("added " + name(e.getPotionEffect()) + " over " + name(e.getOldPotionEffect()));
        }

        @SubscribeEvent
        public void expired(PotionEvent.PotionExpiryEvent e) {
            seen.add("expired " + name(e.getPotionEffect()));
        }

        @SubscribeEvent
        public void removed(PotionEvent.PotionRemoveEvent e) {
            seen.add("removed " + name(e.getPotionEffect()) + (e.getPotion() == MobEffects.SPEED ? " of speed" : ""));
            if (keep) e.setCanceled(true);
        }
    }

    private final Listener listener = new Listener();
    private final IEventBus bus = BusBuilder.builder().build();
    private final Map<Object, Object> active = new HashMap<>();
    private Cow cow;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void listen() throws Exception {
        cow = Allocated.of(Cow.class);
        Allocated.set(cow, net.minecraft.world.entity.LivingEntity.class, "activeEffects", active);
        var legacy = Allocated.of(EntityCow.class);
        legacy.mcc$entity = cow;
        var views = EntityBridge1122.class.getDeclaredField("ENTITIES");
        views.setAccessible(true);
        ((Map<Object, Object>) views.get(null)).put(cow, legacy);
        PotionEvents1122.register(bus);
        MinecraftForge.EVENT_BUS.register(listener);
    }

    @AfterEach
    void stop() {
        MinecraftForge.EVENT_BUS.unregister(listener);
    }

    private static MobEffectInstance speed(int duration, int amplifier) {
        return new MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, duration, amplifier);
    }

    private MobEffectEvent.Applicable.Result asked(Event.Result answer) {
        listener.applicable = answer;
        return bus.post(new MobEffectEvent.Applicable(cow, speed(200, 1), null)).getResult();
    }

    @Test
    void theHandlerDecidesWhetherTheEffectApplies() {
        assertEquals(MobEffectEvent.Applicable.Result.DEFAULT, asked(Event.Result.DEFAULT));
        assertEquals(MobEffectEvent.Applicable.Result.APPLY, asked(Event.Result.ALLOW));
        assertEquals(MobEffectEvent.Applicable.Result.DO_NOT_APPLY, asked(Event.Result.DENY));
        assertEquals(List.of("applicable speed1/200", "applicable speed1/200", "applicable speed1/200"), listener.seen);
    }

    @Test
    void addedAndExpiredEffectsAreTold() {
        bus.post(new MobEffectEvent.Added(cow, null, speed(200, 1), null));
        bus.post(new MobEffectEvent.Added(cow, speed(200, 1), speed(300, 2), null));
        assertFalse(bus.post(new MobEffectEvent.Expired(cow, speed(0, 2))).isCanceled());
        assertEquals(List.of("added speed1/200 over none", "added speed2/300 over speed1/200", "expired speed2/0"), listener.seen);
    }

    @Test
    void aRemovalCanBeRefused() {
        assertFalse(bus.post(new MobEffectEvent.Remove(cow, speed(40, 0), null)).isCanceled());
        listener.keep = true;
        assertTrue(bus.post(new MobEffectEvent.Remove(cow, speed(40, 0), null)).isCanceled());
        // an effect the cow does not have
        bus.post(new MobEffectEvent.Remove(cow, net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, null));
        assertEquals(List.of("removed speed0/40 of speed", "removed speed0/40 of speed", "removed none of speed"), listener.seen);
    }
}
