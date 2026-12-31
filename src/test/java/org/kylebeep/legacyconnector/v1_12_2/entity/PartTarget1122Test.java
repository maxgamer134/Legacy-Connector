package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.IEntityMultiPart;
import legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.host.LegacyPartEntity;

/** A player who hits or uses a part of an old mod's mob hits the box the level has for it. */
class PartTarget1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Long extends legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityMob implements IEntityMultiPart {
        private MultiPartEntityPart head, tail;

        public Long(World world) {
            super(world);
            head = new MultiPartEntityPart(this, "head", 1, 1);
            tail = new MultiPartEntityPart(this, "tail", 1, 1);
        }

        @Override
        public Entity[] getParts() {
            return new Entity[] {head, tail};
        }

        @Override
        public World getWorld() {
            return getEntityWorld();
        }

        @Override
        public boolean attackEntityFromPart(MultiPartEntityPart part, DamageSource source, float amount) {
            return true;
        }
    }

    @Test
    void aPartIsReachedThroughItsBox() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var mob = HostedMob1122.in(Long.class, level);
        var boxes = HostedMob1122.host(mob).getParts();
        assertEquals(2, boxes.length);
        var player = org.kylebeep.legacyconnector.RecordingPlayer.in(level, net.minecraft.world.phys.Vec3.ZERO);
        var old = (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(player);
        old.attackTargetEntityWithCurrentItem(mob.head);
        old.attackTargetEntityWithCurrentItem(mob);
        old.interactOn(mob.tail, legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND);
        assertEquals(java.util.List.of(boxes[0], HostedMob1122.host(mob)), player.attacked);
        assertEquals(java.util.List.of(boxes[1]), player.used);
        assertSame(mob.tail, ((LegacyPartEntity) boxes[1]).legacy());
        assertEquals(boxes[1].getId(), mob.tail.getEntityId());
    }
}
