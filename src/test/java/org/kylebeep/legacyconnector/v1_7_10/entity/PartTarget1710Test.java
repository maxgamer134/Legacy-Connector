package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityMultiPart;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragonPart;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RecordingPlayer;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** A player who hits or uses a part of an old mod's mob hits the box the level has for it. */
class PartTarget1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Long extends legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMob implements IEntityMultiPart {
        private EntityDragonPart head, tail;

        public Long(World world) {
            super(world);
            head = new EntityDragonPart(this, "head", 1, 1);
            tail = new EntityDragonPart(this, "tail", 1, 1);
        }

        @Override
        public Entity[] getParts() {
            return new Entity[] {head, tail};
        }

        /** None: the parts have no modern entity of their own. */
        @Override
        public World func_82194_d() {
            return null;
        }

        @Override
        public boolean attackEntityFromPart(EntityDragonPart part, DamageSource source, float amount) {
            return true;
        }
    }

    @Test
    void aPartIsReachedThroughItsBox() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var mob = HostedMob1710.in(Long.class, level);
        var boxes = HostedMob1710.host(mob).getParts();
        assertEquals(2, boxes.length);
        var player = RecordingPlayer.in(level, net.minecraft.world.phys.Vec3.ZERO);
        var old = (EntityPlayer) EntityBridge.wrap(player);
        old.attackTargetEntityWithCurrentItem(mob.head);
        old.interactWith(mob.tail);
        assertEquals(List.of(boxes[0]), player.attacked);
        assertEquals(List.of(boxes[1]), player.used);
    }
}
