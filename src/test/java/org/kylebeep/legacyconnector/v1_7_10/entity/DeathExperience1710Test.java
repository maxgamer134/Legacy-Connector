package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's EntityLivingBase.onDeathUpdate gives the experience in the twentieth tick of dying, not the hit that kills. */
class DeathExperience1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Beast extends EntityCreature {
        public Beast(World world) {
            super(world);
        }

        @Override
        public int getExperiencePoints(EntityPlayer player) {
            return 7;
        }
    }

    private static int orbs(int ticks) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withDamage().withDrops(Blocks.STONE, net.minecraft.world.item.Items.STICK);
        var host = HostedMob1710.host(HostedMob1710.in(Beast.class, level));
        Allocated.set(host, LivingEntity.class, "lastHurtByPlayerTime", 100);
        var loot = LivingEntity.class.getDeclaredMethod("dropAllDeathLoot", net.minecraft.server.level.ServerLevel.class, net.minecraft.world.damagesource.DamageSource.class);
        loot.setAccessible(true);
        loot.invoke(host, level, level.damageSources().generic());
        for (int i = 0; i < ticks; i++) host.tickDeath();
        return level.added.stream().filter(ExperienceOrb.class::isInstance).mapToInt(e -> ((ExperienceOrb) e).getValue()).sum();
    }

    @Test
    void theExperienceComesWhenTheBodyGoes() throws ReflectiveOperationException {
        assertEquals(0, orbs(0));
        assertEquals(0, orbs(19));
        assertEquals(7, orbs(20));
    }
}
