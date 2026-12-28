package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.OwnItem1122;

/** A mod's subclass of 1.12.2's EntityItem: a modern item entity holds its stack, and each of the mod's hooks runs once. */
class OwnItemEntity1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static OwnItem1122 item(int count) {
        return new OwnItem1122(new ItemStack(Items.STICK, count));
    }

    /** As spawnEntity does it for an item a mod made without a world. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ItemHost1122 host(OwnItem1122 legacy) throws ReflectiveOperationException {
        var host = new ItemHost1122((EntityType) EntityType.ITEM, Allocated.of(ServerLevel.class), legacy);
        legacy.mcc$markHosted();
        return host;
    }

    @Test
    void itIsHostedByAnItemEntity() {
        assertEquals(Hosts1122.Kind.ITEM, Hosts1122.kindOf(OwnItem1122.class));
        assertTrue(ItemEntity.class.isAssignableFrom(ItemHost1122.class), "hoppers and other mods look for item entities");
    }

    @Test
    void theModernItemTakesOverWhatWasPutIn() throws ReflectiveOperationException {
        var legacy = item(3);
        legacy.setPickupDelay(17);
        EntityItem.mcc$set$age(legacy, 120);
        EntityItem.mcc$set$lifespan(legacy, 9000);
        var host = host(legacy);
        assertEquals(net.minecraft.world.item.Items.STICK, host.getItem().getItem());
        assertEquals(3, host.getItem().getCount());
        assertEquals(17, ItemEntityAccess1122.pickupDelay(host));
        assertEquals(120, host.getAge());
        assertEquals(9000, host.lifespan);
        assertTrue(legacy.getDataManager().isEmpty(), "the stack is kept in one place");
    }

    @Test
    void bothSidesSeeOneStack() throws ReflectiveOperationException {
        var legacy = item(3);
        var host = host(legacy);
        legacy.getItem().shrink(1);
        assertEquals(2, legacy.getItem().getCount()); // the next look writes it back, as the end of the tick does
        assertEquals(2, host.getItem().getCount());
        // a hopper took one
        host.setItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 1));
        assertEquals(1, legacy.getItem().getCount());
        assertEquals(1, legacy.getDataManager().get(EntityItem.ITEM).getCount());
        legacy.setItem(new ItemStack(Items.DIAMOND, 2));
        assertEquals(net.minecraft.world.item.Items.DIAMOND, host.getItem().getItem());
    }

    @Test
    void eachHookRunsOnce() throws ReflectiveOperationException {
        var types = VanillaRegistries.createLookup().lookupOrThrow(Registries.DAMAGE_TYPE);
        var legacy = item(3);
        legacy.own = 7;
        var host = host(legacy);
        host.tick();
        assertEquals(List.of("update"), legacy.calls);
        assertEquals(0, host.getAge(), "the modern item's own tick does not run beside it");
        legacy.calls.clear();
        assertFalse(host.hurtOrSimulate(new DamageSource(types.getOrThrow(DamageTypes.CACTUS)), 1.0F));
        assertEquals(List.of("attack"), legacy.calls);
        legacy.calls.clear();
        var tag = new CompoundTag();
        host.addAdditionalSaveData(tag);
        assertEquals(List.of("write"), legacy.calls);
        assertEquals(4, tag.getShortOr("Health", (short) 0));

        var loaded = item(1);
        var again = host(loaded);
        again.readAdditionalSaveData(tag);
        assertEquals(List.of("read"), loaded.calls);
        assertEquals(7, loaded.own);
        assertEquals(3, again.getItem().getCount());
    }

    @Test
    void theNamesStayTheModsOwn() throws ReflectiveOperationException {
        var legacy = item(1);
        host(legacy);
        legacy.setOwner("Alice");
        legacy.setThrower("Bob");
        assertEquals("Alice", legacy.getOwner());
        assertEquals("Bob", legacy.getThrower());
    }

    @Test
    void theSmallerStackMergesIntoTheLarger() {
        var few = item(3);
        var many = item(20);
        few.setPickupDelay(7);
        EntityItem.mcc$set$age(few, 10);
        EntityItem.mcc$set$age(many, 50);
        assertTrue(many.combineItems(few));
        assertEquals(23, many.getItem().getCount());
        assertEquals(10, EntityItem.mcc$get$age(many));
        assertEquals(7, EntityItem.mcc$get$pickupDelay(many));
        assertFalse(many.combineItems(item(60)), "more than a stack");
        assertFalse(many.combineItems(many));
        assertSame(Items.STICK, many.getItem().getItem());
    }
}
