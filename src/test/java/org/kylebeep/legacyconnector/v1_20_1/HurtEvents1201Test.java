package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingDamageEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingHurtEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DamageHooks1201;

/** The answers of mods to Forge 1.20.1's hurt, damage and shield events, at the places Forge's patch of {@code LivingEntity} posted them. */
class HurtEvents1201Test {
    private static Zombie zombie;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        NeoForge.EVENT_BUS.start();
        zombie = Allocated.of(Zombie.class);
    }

    private static <T extends Event> void with(Class<T> type, Consumer<T> handler, Runnable body) {
        NeoForge.EVENT_BUS.addListener(type, handler);
        try {
            body.run();
        } finally {
            NeoForge.EVENT_BUS.unregister(handler);
        }
    }

    @Test
    void theHurtEventHoldsWhatIsLeftOfTheHit() {
        var container = new DamageContainer(null, 7);
        container.setReduction(DamageContainer.Reduction.INVULNERABILITY, 3); // a hit inside the hurt time of one of 3
        with(LivingHurtEvent.class, e -> {
            assertEquals(4, e.getAmount());
            e.setAmount(10);
        }, () -> assertEquals(10, DamageHooks1201.hurt(zombie, null, container, 4)));
        assertEquals(10, container.getNewDamage());
    }

    @Test
    void aCancelledOrEmptiedHurtEventStopsThereOnly() {
        var container = new DamageContainer(null, 7);
        with(LivingHurtEvent.class, e -> e.setCanceled(true), () -> assertEquals(0, DamageHooks1201.hurt(zombie, null, container, 7)));
        assertEquals(7, container.getNewDamage()); // hurt() reads it again: a hit all the same
        with(LivingHurtEvent.class, e -> e.setAmount(0), () -> assertEquals(0, DamageHooks1201.hurt(zombie, null, container, 7)));
        assertEquals(7, container.getNewDamage());
        assertEquals(7, DamageHooks1201.hurt(zombie, null, container, 7));
    }

    @Test
    void theDamageEventHoldsWhatTheAbsorptionLeft() {
        var container = new DamageContainer(null, 6);
        container.setReduction(DamageContainer.Reduction.ABSORPTION, 4);
        with(LivingDamageEvent.class, e -> {
            assertEquals(2, e.getAmount());
            e.setAmount(5);
        }, () -> assertEquals(5, DamageHooks1201.damage(zombie, null, container)));
        assertEquals(5, container.getNewDamage());
        with(LivingDamageEvent.class, e -> e.setCanceled(true), () -> assertEquals(0, DamageHooks1201.damage(zombie, null, container)));
        assertEquals(4, container.getReduction(DamageContainer.Reduction.ABSORPTION)); // used up in every case
    }

    private static LivingShieldBlockEvent shield(boolean blocks) {
        var event = new LivingShieldBlockEvent(zombie, new DamageContainer(null, 8), blocks);
        Forge1201Events.onShieldBlock(event);
        return event;
    }

    @Test
    void theShieldEventIsForHitsAShieldTakes() {
        var asked = new AtomicInteger();
        with(ShieldBlockEvent.class, e -> asked.incrementAndGet(), () -> {
            assertFalse(shield(false).getBlocked());
            assertEquals(0, asked.get());
            assertEquals(8, shield(true).getBlockedDamage());
            assertEquals(1, asked.get());
        });
    }

    @Test
    void theShieldWearsByTheWholeHit() {
        with(ShieldBlockEvent.class, e -> e.setBlockedDamage(3), () -> {
            var event = shield(true);
            assertEquals(3, event.getBlockedDamage());
            assertEquals(8, event.shieldDamage());
        });
        with(ShieldBlockEvent.class, e -> e.setShieldTakesDamage(false), () -> assertEquals(0, shield(true).shieldDamage()));
        with(ShieldBlockEvent.class, e -> e.setCanceled(true), () -> assertFalse(shield(true).getBlocked()));
        with(ShieldBlockEvent.class, e -> {
            e.setBlockedDamage(20);
            assertEquals(8, e.getBlockedDamage()); // Forge's setter keeps it between nothing and the hit
        }, () -> shield(true));
    }
}
