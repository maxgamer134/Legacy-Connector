package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** What 1.16.5 asked a mod's bucket and a mod's entity itself: how it pours, and to end when the client's level lost it. */
class BucketsAndRemoval1165Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class Pail extends BucketItem {
        Pail() {
            super(null, null);
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean emptyContents(Player player, Level level, BlockPos pos, BlockHitResult hit) {
            return true;
        }
    }

    static class SmallPail extends Pail {
    }

    static class NewPail extends Pail {
        @Override
        public boolean emptyContents(Player player, Level level, BlockPos pos, BlockHitResult hit, ItemStack container) {
            return false;
        }
    }

    @Test
    void aBucketsOwnPouringIsFound() {
        assertEquals(Pail.class, Buckets1165.pourer(Pail.class));
        assertEquals(Pail.class, Buckets1165.pourer(SmallPail.class));
        assertNull(Buckets1165.pourer(NewPail.class));
        assertNull(Buckets1165.pourer(BucketItem.class));
        assertNull(Buckets1165.pourer(net.minecraft.world.item.MobBucketItem.class));
        assertTrue(Buckets1165.old("1.16.5") && Buckets1165.old("1.17.1"));
        assertFalse(Buckets1165.old("1.18.2") || Buckets1165.old("1.20.1") || Buckets1165.old("") || Buckets1165.old(null));
    }

    static class Singer extends Zombie implements Hooks1165.Remove {
        boolean silent;

        Singer() {
            super((Level) null);
        }

        @Override
        public void remove() {
            silent = true;
        }

        /** The bridge the loader writes into such a class. */
        @Override
        public void remove(RemovalReason reason) {
            Entities1165.remove(this, reason);
        }
    }

    @Test
    void theClientsLevelEndsAnOldEntityItself() throws Exception {
        Singer singer = Allocated.of(Singer.class);
        Allocated.set(singer, Entity.class, "passengers", com.google.common.collect.ImmutableList.of());
        Allocated.set(singer, Entity.class, "levelCallback", net.minecraft.world.level.entity.EntityInLevelCallback.NULL);
        assertTrue(Entities1165.removedByClient(singer, Entity.RemovalReason.DISCARDED));
        assertTrue(singer.silent);
        assertTrue(singer.isRemoved(), "the level holds it no longer, whatever the mod did");
        assertFalse(Entities1165.removedByClient(Allocated.of(Zombie.class), Entity.RemovalReason.DISCARDED));
    }

    private static int calls(String owner, String method, String desc, String wanted) throws java.io.IOException {
        int found = 0;
        try (var in = BucketsAndRemoval1165Test.class.getClassLoader().getResourceAsStream(owner + ".class")) {
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG);
            for (var m : node.methods) {
                if (!m.name.equals(method) || !m.desc.startsWith(desc)) continue;
                for (var i : m.instructions) if (i instanceof MethodInsnNode c && (c.owner + "." + c.name + c.desc).equals(wanted)) found++;
            }
        }
        return found;
    }

    @Test
    void theGameAsksEachInOnePlace() throws Exception {
        String pour = "(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z";
        assertEquals(1, calls("net/minecraft/world/item/BucketItem", "emptyContents", pour, "net/minecraft/world/item/BucketItem.emptyContents" + pour));
        assertEquals(1, calls("net/minecraft/client/multiplayer/ClientLevel", "removeEntity", "(I", "net/minecraft/world/entity/Entity.setRemoved(Lnet/minecraft/world/entity/Entity$RemovalReason;)V"));
    }
}
