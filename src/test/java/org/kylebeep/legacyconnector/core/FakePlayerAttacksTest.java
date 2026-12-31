package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameEvents;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.perf.LegacySlot;

/** The games before 1.9 had no attack cooldown: a fake player, whose cooldown never runs down, hits with full strength for their mods; a real one as always. */
class FakePlayerAttacksTest {
    /** Notes how strong its hit is and whether it sweeps, when the game would let it. */
    private static final class Fake extends FakePlayer implements LegacySlot {
        private Object view;
        List<Float> hits;
        boolean swept;

        private Fake() {
            super(null, null);
        }

        @Override
        public void attack(Entity target) {
            hits.add(getAttackStrengthScale(0.5F));
            swept = CommonHooks.fireSweepAttack(this, target, true).isSweeping();
            resetAttackStrengthTicker();
        }

        @Override public Object legacyconnector$slot1710() { return view; }

        @Override public void legacyconnector$setSlot1710(Object value) { view = value; }
    }

    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static Fake fake(Level level) throws ReflectiveOperationException {
        var made = Allocated.of(Fake.class);
        var from = AServerPlayer.source(level);
        for (Class<?> c = Player.class; c != null && c != Object.class; c = c.getSuperclass()) {
            for (var f : c.getDeclaredFields()) if (!Modifier.isStatic(f.getModifiers())) Allocated.copy(from, made, f);
        }
        made.hits = new ArrayList<>();
        return made;
    }

    @Test
    void everyHitOfAFakePlayerHasFullStrengthAndOneTarget() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        var fake = fake(level);
        var target = AServerPlayer.source(level);
        try (var events = new GameEvents()) {
            var legacy = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(fake);
            var victim = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(target);
            legacy.attackTargetEntityWithCurrentItem(victim);
            legacy.attackTargetEntityWithCurrentItem(victim);
            assertEquals(List.of(1.0F, 1.0F), fake.hits);
            assertFalse(fake.swept);
            fake.attack(target);
            assertTrue(fake.hits.get(2) < 1.0F, "a modern mod's own attack is left alone");
            assertTrue(fake.swept);
        }
    }

    /** 1.8.9 was the last without a cooldown; 1.12.2 had the one of today, and a fake player there hit as weakly. */
    @Test
    void modsOf189HitTooThoseOf1122AsTheyDid() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        var fake = fake(level);
        var target = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(AServerPlayer.source(level));
        try (var events = new GameEvents()) {
            var legacy = (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(fake);
            org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.attackTargetEntityWithCurrentItem(legacy, target);
            legacy.attackTargetEntityWithCurrentItem(target);
            assertEquals(1.0F, fake.hits.get(0));
            assertTrue(fake.hits.get(1) < 1.0F);
        }
    }

    @Test
    void aRealPlayersCooldownIsNotTouched() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        float[] hit = {-1.0F};
        var real = new Player(level, net.minecraft.core.BlockPos.ZERO, 0.0F, new com.mojang.authlib.GameProfile(new java.util.UUID(3, 5), "Real")) {
            @Override public boolean isSpectator() { return false; }

            @Override public boolean isCreative() { return false; }

            @Override public void attack(Entity target) { hit[0] = getAttackStrengthScale(0.5F); }
        };
        real.resetAttackStrengthTicker();
        FakePlayerAttacks.attack(real, real);
        assertTrue(hit[0] >= 0.0F && hit[0] < 1.0F, "as weak as the click after a click: " + hit[0]);
    }
}
