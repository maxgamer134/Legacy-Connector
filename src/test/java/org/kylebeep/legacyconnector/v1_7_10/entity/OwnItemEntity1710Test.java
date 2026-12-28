package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import testmod1710.OwnItem1710;

/** A mod's subclass of 1.7.10's EntityItem: saved under the original's keys, merged and damaged by its rules. */
class OwnItemEntity1710Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
        org.kylebeep.legacyconnector.GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static OwnItem1710 item(int count) {
        return new OwnItem1710(new ItemStack(Items.stick, count));
    }

    @Test
    void itIsHostedByAnItemEntity() {
        assertEquals(LegacyHosts.Kind.ITEM, LegacyHosts.kindOf(OwnItem1710.class));
        assertTrue(net.minecraft.world.entity.item.ItemEntity.class.isAssignableFrom(LegacyItemHost.class));
    }

    @Test
    void theOriginalsKeysAreWrittenAndReadBack() {
        var saved = item(3);
        saved.own = 7;
        saved.setOwner("Alice");
        saved.setThrower("Bob");
        EntityItem.mcc$set$age(saved, 120);
        EntityItem.mcc$set$lifespan(saved, 9000);
        var tag = new NBTTagCompound();
        saved.writeEntityToNBT(tag);
        assertEquals(java.util.Set.of("Health", "Age", "Lifespan", "Thrower", "Owner", "Item", "Own"), tag.mcc$modern().keySet());
        assertEquals(5, tag.getShort("Health"));
        assertEquals(120, tag.getShort("Age"));
        assertEquals(9000, tag.getInteger("Lifespan"));

        var loaded = item(1);
        loaded.readEntityFromNBT(tag);
        assertEquals(Items.stick, loaded.getEntityItem().getItem());
        assertEquals(3, ItemStack.mcc$get$stackSize(loaded.getEntityItem()));
        assertEquals(120, EntityItem.mcc$get$age(loaded));
        assertEquals(9000, EntityItem.mcc$get$lifespan(loaded));
        assertEquals("Alice", loaded.getOwner());
        assertEquals("Bob", loaded.getThrower());
        assertEquals(7, loaded.own);
    }

    @Test
    void theHostWritesTheStackOnce() throws ReflectiveOperationException {
        var host = Allocated.of(LegacyItemHost.class);
        Allocated.set(host, LegacyItemHost.class, "legacy", item(3));
        Allocated.set(host, LegacyItemHost.class, "unread", new org.kylebeep.legacyconnector.core.UnreadEntityNbt());
        Allocated.set(host, net.minecraft.world.entity.Entity.class, "blockPosition", net.minecraft.core.BlockPos.ZERO);
        var tag = new CompoundTag();
        host.addAdditionalSaveData(tag);
        assertEquals(1, occurrences(tag.toString(), "Item:{"), tag.toString());
    }

    /** As the game's entities are once a mixin gave them the field for their legacy view. */
    private static final class Host extends LegacyItemHost implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object slot1710;

        Host(net.minecraft.world.entity.EntityType<? extends LegacyItemHost> type, net.minecraft.world.level.Level level, Entity legacy) {
            super(type, level, legacy);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return slot1710;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            slot1710 = value;
        }
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void eachHookRunsOnce() throws ReflectiveOperationException {
        var types = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE);
        var legacy = new OwnItem1710.Counting(new ItemStack(Items.stick, 3));
        var host = new Host((net.minecraft.world.entity.EntityType) net.minecraft.world.entity.EntityType.ITEM,
                Allocated.of(net.minecraft.server.level.ServerLevel.class), legacy);
        host.tick();
        assertEquals(java.util.List.of("update"), legacy.calls);
        assertEquals(0, host.getAge(), "the modern item's own tick does not run beside it");
        legacy.calls.clear();
        assertFalse(host.hurtOrSimulate(new net.minecraft.world.damagesource.DamageSource(types.getOrThrow(net.minecraft.world.damagesource.DamageTypes.CACTUS)), 1.0F));
        assertEquals(java.util.List.of("attack"), legacy.calls);
        legacy.calls.clear();
        var tag = new CompoundTag();
        host.addAdditionalSaveData(tag);
        assertEquals(java.util.List.of("write"), legacy.calls);
        legacy.calls.clear();
        tag.putShort("Air", (short) 300); // every saved entity has it
        host.readAdditionalSaveData(tag);
        assertEquals(java.util.List.of("read"), legacy.calls);
        assertEquals(3, host.getItem().getCount());
    }

    private static int occurrences(String text, String part) {
        return (text.length() - text.replace(part, "").length()) / part.length();
    }

    /** Written before the game's keys were: only what the mod's own method wrote. */
    @Test
    void anOlderSaveKeepsTheStackTheModPutsBack() {
        var tag = new NBTTagCompound();
        tag.setInteger("Own", 7);
        var loaded = item(2);
        loaded.readEntityFromNBT(tag);
        assertFalse(Entity.mcc$get$isDead(loaded));
        assertEquals(2, ItemStack.mcc$get$stackSize(loaded.getEntityItem()));
        assertEquals(6000, EntityItem.mcc$get$lifespan(loaded));
        assertEquals(7, loaded.own);
    }

    @Test
    void aModThatSavesTheStackItselfGetsItOnce() {
        var tag = new NBTTagCompound();
        new OwnItem1710.Keeper(new ItemStack(Items.stick, 3)).writeEntityToNBT(tag);
        var loaded = new OwnItem1710.Keeper(new ItemStack(Items.diamond, 1));
        loaded.readEntityFromNBT(tag);
        assertEquals(Items.stick, loaded.getEntityItem().getItem());
        assertEquals(3, ItemStack.mcc$get$stackSize(loaded.getEntityItem()));
    }

    @Test
    void theSmallerStackMergesIntoTheLarger() {
        var few = item(3);
        var many = item(20);
        EntityItem.mcc$set$age(few, 10);
        EntityItem.mcc$set$age(many, 50);
        EntityItem.mcc$set$delayBeforeCanPickup(few, 7);
        EntityItem.mcc$set$delayBeforeCanPickup(many, 2);
        assertTrue(many.combineItems(few));
        assertTrue(Entity.mcc$get$isDead(few));
        assertFalse(Entity.mcc$get$isDead(many));
        assertEquals(23, ItemStack.mcc$get$stackSize(many.getEntityItem()));
        assertEquals(10, EntityItem.mcc$get$age(many));
        assertEquals(7, EntityItem.mcc$get$delayBeforeCanPickup(many));
        assertFalse(many.combineItems(item(60)), "more than a stack");
        assertFalse(many.combineItems(new OwnItem1710(new ItemStack(Items.diamond, 1))));
    }

    @Test
    void theStackIsInWatcherSlotTen() {
        var own = item(3);
        assertEquals(Items.stick, own.getDataWatcher().getWatchableObjectItemStack(10).getItem());
        own.getDataWatcher().updateObject(10, new ItemStack(Items.diamond, 2));
        assertEquals(Items.diamond, own.getEntityItem().getItem());
    }

    @Test
    void fiveDamageDestroyIt() {
        var own = item(3);
        assertFalse(own.attackEntityFrom(DamageSource.inFire, 3));
        assertFalse(Entity.mcc$get$isDead(own));
        assertFalse(own.attackEntityFrom(DamageSource.inFire, 2), "the original's answer is always false");
        assertTrue(Entity.mcc$get$isDead(own));
    }
}
