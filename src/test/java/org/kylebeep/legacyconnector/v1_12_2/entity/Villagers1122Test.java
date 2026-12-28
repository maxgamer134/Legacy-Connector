package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHarvestFarmland;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIPlay;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITasks;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation;
import legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipe;
import legacyconnector.v1_12_2.net.minecraft.village.Village;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Animals1122;

/** A mod's villager of 1.12.2 that changes nothing does what the game's own class did. */
class Villagers1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static List<Integer> priorities(Animals1122.Villager villager) {
        return EntityAITasks.mcc$get$taskEntries(villager.tasks).stream().map(e -> e.priority).sorted().toList();
    }

    private static long count(Animals1122.Villager villager, Class<?> task) {
        return EntityAITasks.mcc$get$taskEntries(villager.tasks).stream().filter(e -> task.isInstance(e.action)).count();
    }

    @Test
    void whatItDoesAllDay() throws ReflectiveOperationException {
        assertEquals(List.of(0, 1, 1, 1, 1, 1, 1, 2, 3, 4, 5, 6, 7, 9, 9, 9, 10), priorities(HostedMob1122.of(Animals1122.Villager.class)));
    }

    @Test
    void farmersFarmAndChildrenPlay() throws ReflectiveOperationException {
        var farmer = HostedMob1122.in(Animals1122.Villager.class, BlocksLevel.of(Map.of()).withWorldData().withServer());
        farmer.finalizeMobSpawn(null, null, false);
        farmer.finalizeMobSpawn(null, null, false);
        assertEquals(1, count(farmer, EntityAIHarvestFarmland.class));
        var child = HostedMob1122.in(Animals1122.Villager.class, BlocksLevel.of(Map.of()).withWorldData().withServer());
        child.setGrowingAge(-100);
        child.finalizeMobSpawn(null, null, false);
        assertEquals(1, count(child, EntityAIPlay.class));
        assertEquals(0, count(child, EntityAIHarvestFarmland.class));
        child.addGrowth(100);
        assertEquals(1, count(child, EntityAIHarvestFarmland.class), "grown up");
        var priest = HostedMob1122.in(Animals1122.Villager.class, BlocksLevel.of(Map.of()).withWorldData().withServer());
        priest.setProfession(2);
        priest.finalizeMobSpawn(null, null, false);
        assertEquals(0, count(priest, EntityAIHarvestFarmland.class));
    }

    /** Three bread or twelve potatoes or carrots; beetroot is food to share, but nothing that makes it willing. */
    /** A world with one block state of a mod everywhere. */
    private static final class Field extends legacyconnector.v1_12_2.net.minecraft.world.World {
        legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState grows;

        private Field() {
            super((net.minecraft.world.level.LevelAccessor) null);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getBlockState(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            return grows;
        }
    }

    @Test
    void itReapsTheRipeCropsOfModsToo() throws ReflectiveOperationException {
        var field = org.kylebeep.legacyconnector.Allocated.of(Field.class);
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 64, 0);
        var hosted = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(); // whichever block carries the mod's: not one of the game's crops
        var crop = new testmod1122.OldCrop();
        field.grows = crop.withAge(crop.getMaxAge());
        assertTrue(EntityAIHarvestFarmland.mcc$ripe(field, at, hosted));
        field.grows = crop.withAge(crop.getMaxAge() - 1);
        assertFalse(EntityAIHarvestFarmland.mcc$ripe(field, at, hosted));
        field.grows = new testmod1122.OldCrop.Grass().getDefaultState();
        assertFalse(EntityAIHarvestFarmland.mcc$ripe(field, at, hosted));
        var wheat = (net.minecraft.world.level.block.CropBlock) net.minecraft.world.level.block.Blocks.WHEAT;
        assertTrue(EntityAIHarvestFarmland.mcc$ripe(field, at, wheat.getStateForAge(7)));
        assertFalse(EntityAIHarvestFarmland.mcc$ripe(field, at, wheat.getStateForAge(6)));
    }

    @Test
    void whatMakesItWilling() throws ReflectiveOperationException {
        var villager = HostedMob1122.of(Animals1122.Villager.class);
        assertFalse(villager.getIsWillingToMate(true));
        villager.getVillagerInventory().addItem(new ItemStack(Items.BEETROOT, 12));
        assertFalse(villager.getIsWillingToMate(true));
        villager.getVillagerInventory().addItem(new ItemStack(Items.BREAD, 4));
        assertFalse(villager.getIsWillingToMate(false));
        assertTrue(villager.getIsWillingToMate(true));
        assertEquals(1, villager.getVillagerInventory().getStackInSlot(1).getCount());
        assertEquals(12, villager.getVillagerInventory().getStackInSlot(0).getCount());
    }

    @Test
    void itPicksUpFoodAndNothingElse() throws ReflectiveOperationException {
        var villager = HostedMob1122.of(Animals1122.Villager.class);
        assertTrue(villager.canPickUpLoot());
        var world = Entity.mcc$get$world(villager);
        var bread = new EntityItem(world, 0.0, 0.0, 0.0, new ItemStack(Items.BREAD, 5));
        villager.mcc$pickUp(bread);
        assertTrue(Entity.mcc$get$isDead(bread));
        assertEquals(5, villager.getVillagerInventory().getStackInSlot(0).getCount());
        var sword = new EntityItem(world, 0.0, 0.0, 0.0, new ItemStack(Items.IRON_SWORD));
        villager.mcc$pickUp(sword);
        assertFalse(Entity.mcc$get$isDead(sword));
    }

    @Test
    void itsInventoryIsFromSlotThreeHundredOn() throws ReflectiveOperationException {
        var villager = HostedMob1122.of(Animals1122.Villager.class);
        assertTrue(HostedMob1122.host(villager).getSlot(301).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CARROT, 7)));
        assertEquals(7, villager.getVillagerInventory().getStackInSlot(1).getCount());
        assertFalse(HostedMob1122.host(villager).getSlot(308).set(net.minecraft.world.item.ItemStack.EMPTY));
    }

    /** The first use of a trade makes it willing and gives five more experience. */
    @Test
    void aFirstTrade() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var villager = HostedMob1122.in(Animals1122.Villager.class, level);
        villager.useRecipe(new MerchantRecipe(new ItemStack(Items.EMERALD), new ItemStack(Items.BREAD)));
        assertTrue(villager.getIsWillingToMate(false));
        var orb = (net.minecraft.world.entity.ExperienceOrb) level.entities.get(level.entities.size() - 1);
        assertTrue(orb.DEFAULT_COUNT >= 8 && orb.DEFAULT_COUNT <= 11, "" + orb.DEFAULT_COUNT);
    }

    @Test
    void itIsNamedAfterItsCareer() throws ReflectiveOperationException {
        var villager = HostedMob1122.of(Animals1122.Villager.class);
        villager.setProfession(2);
        villager.getRecipes(null);
        EntityVillager.mcc$set$careerId(villager, 1); // other tests give the priest more careers, and it takes one at random
        assertEquals("entity.Villager.cleric", ((TextComponentTranslation) villager.getDisplayName()).getKey());
    }

    @Test
    void aVillageRemembers() {
        var village = new Village();
        var player = UUID.randomUUID();
        assertEquals(0, village.getPlayerReputation(player));
        for (int i = 0; i < 5; i++) village.modifyPlayerReputation(player, -3);
        assertTrue(village.isPlayerReputationTooLow(player));
        village.modifyPlayerReputation(player, -100);
        assertEquals(-30, village.getPlayerReputation(player));
        village.tick(100);
        assertTrue(village.isMatingSeason());
        village.endMatingSeason();
        assertFalse(village.isMatingSeason());
        village.tick(3700);
        assertTrue(village.isMatingSeason());
    }
}
