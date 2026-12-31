package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.entity.ForgottenEntities1710;

/** What 1.7.10 mods that stand in for the player's class call on it. */
class PlayerMembers1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    /** A player that notes what is asked, with no game behind it. */
    static final class Own extends EntityPlayerSP {
        float health;
        List<String> told;

        private Own() {
            super((net.minecraft.world.entity.player.Player) null);
        }

        @Override
        public float getHealth() {
            return health;
        }

        @Override
        public void setHealth(float value) {
            told.add("health " + value);
            health = value;
        }

        @Override
        public void damageEntity(DamageSource source, float amount) {
            told.add("hit " + (source == DamageSource.generic) + " " + amount);
        }

        @Override
        public float getBreakSpeed(Block block, boolean useTool, int meta, int x, int y, int z) {
            told.add(useTool + " " + meta + " " + x + " " + y + " " + z);
            return 2.5F;
        }
    }

    private static Own own(float health) throws ReflectiveOperationException {
        Own own = Allocated.of(Own.class);
        own.told = new ArrayList<>();
        own.health = health;
        Allocated.set(own, EntityLivingBase.class, "mcc$hurtWindow", 20);
        return own;
    }

    @Test
    void lessHealthFromTheServerIsAHit() throws ReflectiveOperationException {
        Own player = own(20);
        player.setPlayerSPHealth(17);
        assertEquals(List.of("health 20.0", "hit true 3.0"), player.told);
        assertEquals(20, Entity.mcc$get$hurtResistantTime(player));
    }

    @Test
    void moreHealthIsTakenOver() throws ReflectiveOperationException {
        Own player = own(10);
        player.setPlayerSPHealth(12);
        assertEquals(List.of("health 12.0"), player.told);
        assertEquals(10, Entity.mcc$get$hurtResistantTime(player));
        player = own(10);
        player.setPlayerSPHealth(10);
        assertEquals(List.of("health 10.0"), player.told);
        assertEquals(0, Entity.mcc$get$hurtResistantTime(player));
    }

    @Test
    void theBreakSpeedWithoutAPlace() throws ReflectiveOperationException {
        Own player = own(1);
        assertEquals(2.5F, player.getBreakSpeed(null, true, 4));
        assertEquals(List.of("true 4 0 -1 0"), player.told);
        assertDoesNotThrow(((EntityPlayer) player)::respawnPlayer);
    }

    static final class Rider extends EntityPlayerMP {
        List<Boolean> sneaks;

        private Rider() {
            super((net.minecraft.server.level.ServerPlayer) null);
        }

        @Override
        public void setSneaking(boolean sneaking) {
            sneaks.add(sneaking);
        }
    }

    @Test
    void onFootTheSteeringChangesNothing() throws ReflectiveOperationException {
        Rider rider = Allocated.of(Rider.class);
        rider.sneaks = new ArrayList<>();
        rider.setEntityActionState(0.5F, 0.5F, true, true);
        assertEquals(List.of(), rider.sneaks);
        assertEquals(0.0F, EntityLivingBase.mcc$get$moveForward(rider));
        assertFalse(EntityLivingBase.mcc$get$isJumping(rider));
    }

    @Test
    void forgottenEntitiesGoOutOnceATick() {
        List<Runnable> after = new ArrayList<>();
        List<List<Integer>> sent = new ArrayList<>();
        var cache = new ForgottenEntities1710(after::add, ids -> sent.add(java.util.Arrays.stream(ids).boxed().toList()));
        cache.add(5);
        cache.addAll(List.of(6, 7));
        assertEquals(1, after.size());
        assertEquals(List.of(5, 6, 7), cache);
        assertTrue(cache.remove((Object) 6));
        after.remove(0).run();
        assertEquals(List.of(List.of(5, 7)), sent);
        assertTrue(cache.isEmpty());
        cache.add(8);
        cache.clear();
        after.remove(0).run();
        assertEquals(1, sent.size(), "nothing left to send");
        cache.add(9);
        assertEquals(1, after.size());
    }
}
