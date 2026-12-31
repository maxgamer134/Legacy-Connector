package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityDonkey;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityMule;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.HorseArmorType;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.init.SoundEvents;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Horses1122;

/** A mod's horse that extends one of the game's keeps what 1.12.2's class did (values read from 1.12.2's bytecode). */
class Horses1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static double health(EntityLiving mob) {
        return mob.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).getBaseValue();
    }

    private static double speed(EntityLiving mob) {
        return mob.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getBaseValue();
    }

    @Test
    void healthAndSpeedAreRolled() throws ReflectiveOperationException {
        var horse = HostedMob1122.of(Horses1122.Horse.class);
        assertTrue(health(horse) >= 15.0 && health(horse) <= 30.0, "health " + health(horse));
        assertTrue(speed(horse) >= 0.1125 - 1.0E-6 && speed(horse) <= 0.3375, "speed " + speed(horse));
        assertTrue(horse.getHorseJumpStrength() >= 0.4 && horse.getHorseJumpStrength() <= 1.0);
        var donkey = HostedMob1122.of(Horses1122.Donkey.class);
        assertTrue(health(donkey) >= 15.0 && health(donkey) <= 30.0, "health " + health(donkey));
        assertEquals(0.17499999701976776, speed(donkey));
        assertEquals(0.5, donkey.getHorseJumpStrength());
        for (var undead : new EntityLiving[] {HostedMob1122.of(Horses1122.Skeleton.class), HostedMob1122.of(Horses1122.Zombie.class)}) {
            assertEquals(15.0, health(undead));
            assertEquals(0.20000000298023224, speed(undead));
            assertFalse(undead.canBeLeashedTo(null), "no lead on an undead horse");
        }
        assertTrue(horse.canBeLeashedTo(null));
    }

    @Test
    void theChestHasFifteenSlots() throws ReflectiveOperationException {
        var donkey = HostedMob1122.of(Horses1122.Donkey.class);
        assertEquals(2, donkey.slots());
        assertTrue(donkey.replaceItemInInventory(499, new ItemStack(Blocks.CHEST)));
        assertTrue(donkey.hasChest());
        assertEquals(17, donkey.slots());
        assertTrue(donkey.replaceItemInInventory(514, new ItemStack(Items.WHEAT)));
        assertFalse(donkey.replaceItemInInventory(515, new ItemStack(Items.WHEAT)));
        assertTrue(donkey.replaceItemInInventory(499, ItemStack.EMPTY));
        assertFalse(donkey.hasChest());
        var llama = HostedMob1122.of(Horses1122.Llama.class);
        llama.setStrength(2);
        llama.setChested(true);
        assertEquals(8, llama.slots());
    }

    @Test
    void saddleAndArmour() throws ReflectiveOperationException {
        var horse = HostedMob1122.of(Horses1122.Horse.class);
        assertFalse(horse.replaceItemInInventory(400, new ItemStack(Items.WHEAT)));
        assertTrue(horse.replaceItemInInventory(400, new ItemStack(Items.SADDLE)));
        assertTrue(horse.isHorseSaddled());
        assertTrue(horse.canJump());
        double bare = horse.getEntityAttribute(SharedMonsterAttributes.ARMOR).getAttributeValue();
        assertTrue(horse.isArmor(new ItemStack(Items.DIAMOND_HORSE_ARMOR)));
        assertFalse(horse.isArmor(new ItemStack(Items.WHEAT)));
        assertNull(horse.getVariantTexturePaths()[2]);
        horse.put(1, new ItemStack(Items.DIAMOND_HORSE_ARMOR));
        assertEquals(HorseArmorType.DIAMOND, horse.getHorseArmorType());
        assertEquals("textures/entity/horse/armor/horse_armor_diamond.png", horse.getVariantTexturePaths()[2]);
        assertEquals(bare + 11.0, horse.getEntityAttribute(SharedMonsterAttributes.ARMOR).getAttributeValue());
        horse.put(1, new ItemStack(Items.IRON_HORSE_ARMOR));
        assertEquals(bare + 5.0, horse.getEntityAttribute(SharedMonsterAttributes.ARMOR).getAttributeValue(), "the old bonus goes");
        horse.put(1, ItemStack.EMPTY);
        assertEquals(HorseArmorType.NONE, horse.getHorseArmorType());
        assertEquals(bare, horse.getEntityAttribute(SharedMonsterAttributes.ARMOR).getAttributeValue());
        assertTrue(horse.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
        assertEquals(new ItemStack(Items.SADDLE).getItem(), horse.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null).getStackInSlot(0).getItem());
    }

    @Test
    void foals() throws ReflectiveOperationException {
        var horse = HostedMob1122.of(Horses1122.Horse.class);
        var donkey = HostedMob1122.of(Horses1122.Donkey.class);
        assertInstanceOf(EntityMule.class, horse.createChild(donkey));
        assertInstanceOf(EntityMule.class, donkey.createChild(horse));
        assertInstanceOf(EntityDonkey.class, donkey.createChild(HostedMob1122.of(Horses1122.Donkey.class)));
        var other = HostedMob1122.of(Horses1122.Horse.class);
        horse.setHorseVariant(3 | 2 << 8);
        other.setHorseVariant(3 | 2 << 8);
        for (int i = 0; i < 20; ++i) {
            int coat = ((EntityHorse) horse.createChild(other)).getHorseVariant();
            assertTrue((coat & 255) < 7 && coat >> 8 < 5, "coat " + coat);
        }
        assertNull(HostedMob1122.of(Horses1122.Mule.class).createChild(horse));
        assertNull(HostedMob1122.of(Horses1122.Skeleton.class).createChild(horse));
        assertFalse(HostedMob1122.of(Horses1122.Mule.class).canMateWith(horse));
        assertFalse(horse.canMateWith(donkey), "neither is in love");
        for (var parent : new legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse[] {horse, donkey}) {
            parent.setHorseTamed(true);
            parent.setHealth(parent.getMaxHealth());
            parent.setInLove(null);
        }
        assertTrue(horse.canMateWith(donkey));
        assertTrue(donkey.canMateWith(horse));
        assertFalse(horse.canMateWith(HostedMob1122.of(Horses1122.Mule.class)));
    }

    /** Each kind asks the plain horse first, which opens its mouth, and then names its own sound. */
    @Test
    void itOpensItsMouthToNeigh() throws ReflectiveOperationException {
        var horse = HostedMob1122.of(Horses1122.Horse.class);
        assertFalse(horse.mouthOpen());
        assertEquals(SoundEvents.ENTITY_HORSE_AMBIENT.getSoundName(), horse.ambient().getSoundName());
        assertTrue(horse.mouthOpen());
    }

    @Test
    void aRearingOrEatingHorseStandsStill() throws ReflectiveOperationException {
        var horse = HostedMob1122.of(Horses1122.Horse.class);
        horse.setHealth(horse.getMaxHealth());
        assertFalse(horse.blocked());
        horse.setEatingHaystack(true);
        assertTrue(horse.blocked());
        horse.setRearing(true);
        assertFalse(horse.isEatingHaystack(), "it stops eating to rear");
        assertTrue(horse.blocked());
        assertEquals(Entity.mcc$get$height(horse), horse.getEyeHeight());
        assertFalse(horse.isBreedingItem(new ItemStack(Items.GOLDEN_CARROT)));
    }

    @Test
    void theTrapIsATask() throws ReflectiveOperationException {
        var horse = HostedMob1122.of(Horses1122.Skeleton.class);
        int before = legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITasks.mcc$get$taskEntries(horse.tasks).size();
        horse.setTrap(true);
        horse.setTrap(true);
        assertEquals(before + 1, legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITasks.mcc$get$taskEntries(horse.tasks).size());
        horse.setTrap(false);
        assertEquals(before, legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITasks.mcc$get$taskEntries(horse.tasks).size());
    }

    /** The inventory key of the rider asks the vehicle's class. */
    @Test
    void aHorseHasAHostOfItsOwn() {
        assertEquals(Hosts1122.Kind.HORSE, Hosts1122.kindOf(Horses1122.Llama.class));
        assertEquals(Hosts1122.Kind.MOB, Hosts1122.kindOf(testmod1122.Animals1122.Cow.class));
        assertTrue(net.minecraft.world.entity.HasCustomInventoryScreen.class.isAssignableFrom(HorseHost1122.class));
    }

    /** The inventory key asks this: a mod's own horse is no horse of the modern game. */
    @Test
    void aModsHorseIsRiddenAsOne() throws ReflectiveOperationException {
        var controller = org.kylebeep.legacyconnector.Allocated.of(legacyconnector.v1_12_2.net.minecraft.client.multiplayer.PlayerControllerMP.class);
        var horse = HostedMob1122.of(Horses1122.Horse.class);
        var creature = HostedMob1122.of(MobPickup1122Test.Taker.class);
        try (var game = new org.kylebeep.legacyconnector.RunningGame()) {
            var player = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.client.player.LocalPlayer.class);
            game.minecraft.player = player;
            org.kylebeep.legacyconnector.Allocated.set(player, net.minecraft.world.entity.Entity.class, "vehicle", HostedMob1122.host(horse));
            assertTrue(controller.isRidingHorse());
            org.kylebeep.legacyconnector.Allocated.set(player, net.minecraft.world.entity.Entity.class, "vehicle", HostedMob1122.host(creature));
            assertFalse(controller.isRidingHorse());
        }
    }
}
