package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.network.protocol.Packet;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** 1.12.2's rule for which item on the ground a mob takes in place of what it holds. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class MobPickup1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Taker extends EntityCreature {
        public Taker(World world) {
            super(world);
        }

        void take(EntityItem item) {
            updateEquipmentIfNeeded(item);
        }
    }

    private static final class Lying extends ItemEntity implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Lying(Level level) {
            super(EntityType.ITEM, level);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    /** Nobody is told of the pick-up animation. */
    private static final class Silent extends net.minecraft.server.level.ServerChunkCache {
        private Silent() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        @Override
        public void broadcast(net.minecraft.world.entity.Entity entity, Packet<?> packet) {
        }
    }

    /**
     * 1.12.2: in the hand only a sword replaces something that is no sword; a better pickaxe does not replace a worse one. An empty
     * or beaten hand takes the whole item.
     */
    @Test
    void aToolIsKeptAndASwordTakesItsPlace() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "chunkSource", Allocated.of(Silent.class));
        var taker = HostedMob1122.in(Taker.class, level);
        Mob mob = HostedMob1122.host(taker);
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_PICKAXE));
        mob.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        var better = new Lying(level);
        better.setItem(new ItemStack(Items.IRON_PICKAXE));
        taker.take((EntityItem) EntityBridge1122.wrap(better));
        assertSame(Items.WOODEN_PICKAXE, mob.getMainHandItem().getItem());
        var sword = new Lying(level);
        sword.setItem(new ItemStack(Items.IRON_SWORD));
        taker.take((EntityItem) EntityBridge1122.wrap(sword));
        assertSame(Items.IRON_SWORD, mob.getMainHandItem().getItem());
        assertTrue(sword.isRemoved());
    }

    /** A mod's own item entity stays in the world until the end of the tick when it is dead: a second mob beside it finds nothing left to take. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aModsOwnItemIsTakenOnce() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "chunkSource", Allocated.of(Silent.class));
        var server = BlocksLevel.of(Map.of()).withServer().getServer();
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "server", server);
        Allocated.set(level, BlocksLevel.class, "server", server); // the one getServer answers: a dead item leaves at the end of its tick
        var sword = new testmod1122.OwnItem1122(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_SWORD));
        var host = new ItemHost1122((EntityType) EntityType.ITEM, level, sword);
        sword.mcc$markHosted();
        var first = HostedMob1122.in(Taker.class, level);
        var second = HostedMob1122.in(Taker.class, level);
        first.mcc$pickUp(sword);
        assertSame(Items.IRON_SWORD, HostedMob1122.host(first).getMainHandItem().getItem());
        assertTrue(legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$isDead(sword));
        assertTrue(host.getItem().isEmpty(), "nothing for a hopper either");
        second.mcc$pickUp(sword);
        second.take(sword);
        assertTrue(HostedMob1122.host(second).getMainHandItem().isEmpty());
    }

    /** A dead item is passed over, whoever killed it. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aDeadItemIsLeftAlone() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "chunkSource", Allocated.of(Silent.class));
        var server = BlocksLevel.of(Map.of()).withServer().getServer();
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "server", server);
        Allocated.set(level, BlocksLevel.class, "server", server); // the one getServer answers: a dead item leaves at the end of its tick
        var sword = new testmod1122.OwnItem1122(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_SWORD));
        new ItemHost1122((EntityType) EntityType.ITEM, level, sword);
        sword.mcc$markHosted();
        sword.setDead();
        var taker = HostedMob1122.in(Taker.class, level);
        taker.mcc$pickUp(sword);
        assertTrue(HostedMob1122.host(taker).getMainHandItem().isEmpty());
    }
}
