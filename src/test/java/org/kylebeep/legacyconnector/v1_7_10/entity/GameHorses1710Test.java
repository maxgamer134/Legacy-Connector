package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityIronGolem;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.horse.Donkey;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** What 1.7.10's classes kept in fields of their own (a horse's chest, a pig's steering, ...) is there on the game's mobs too, and is the mob's. */
class GameHorses1710Test {
    private static BlocksLevel level;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        level = BlocksLevel.of(Map.of()).withWorldData();
    }

    private static final class ADonkey extends Donkey {
        private Player shownTo;

        ADonkey(Level level) {
            super(EntityType.DONKEY, level);
        }

        @Override
        public void openCustomInventoryScreen(Player player) {
            shownTo = player;
        }
    }

    /** EntityHorse.openGUI: a tame horse, ridden by nobody else. */
    @Test
    void itsWindowOpens() throws ReflectiveOperationException {
        var donkey = new ADonkey(level);
        donkey.setTamed(false);
        var view = new EntityHorse(donkey) {};
        var modern = AServerPlayer.of(level, GameType.SURVIVAL);
        var player = (EntityPlayer) EntityBridge.wrap(modern);
        view.openGUI(player);
        assertNull(donkey.shownTo, "not tame");
        donkey.setTamed(true);
        view.openGUI(player);
        assertSame(modern, donkey.shownTo);
        donkey.shownTo = null;
        Allocated.set(donkey, Entity.class, "passengers", com.google.common.collect.ImmutableList.of(AServerPlayer.of(level, GameType.SURVIVAL)));
        view.openGUI(player);
        assertNull(donkey.shownTo, "somebody else rides it");
        Allocated.set(donkey, Entity.class, "passengers", com.google.common.collect.ImmutableList.of(modern));
        view.openGUI(player);
        assertSame(modern, donkey.shownTo);
    }

    @Test
    void itsChestIsTheHorsesOwn() {
        var donkey = new Donkey(EntityType.DONKEY, level);
        var chest = new EntityHorse(donkey) {}.horseChest;
        assertNotNull(chest);
        assertEquals(2, chest.getSizeInventory());
        chest.setInventorySlotContents(0, new ItemStack(Items.saddle));
        assertTrue(donkey.isSaddled());
        var view = new EntityHorse(donkey) {};
        view.setChested(true);
        assertTrue(donkey.hasChest());
        assertEquals(17, chest.getSizeInventory());
        chest.setInventorySlotContents(16, new ItemStack(Items.wheat, 5));
        assertEquals(5, donkey.getInventory().getItem(15).getCount());
        donkey.getInventory().setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 3));
        assertSame(Items.stick, chest.getStackInSlot(2).getItem());
        assertEquals(2, ItemStack.mcc$get$stackSize(chest.decrStackSize(2, 2)));
        assertEquals(1, donkey.getInventory().getItem(1).getCount());
        assertTrue(donkey.isSaddled(), "the chest changed nothing else");
        assertNull(chest.getStackInSlot(3));
        assertNull(chest.getStackInSlot(17));
    }

    /** EntityHorse.dropChestItems: everything of the chest, once; the horse has nothing left for its own death. */
    @Test
    void itsChestIsDropped() throws ReflectiveOperationException {
        var at = BlocksLevel.of(Map.of()).withWorldData();
        var donkey = new Donkey(EntityType.DONKEY, at);
        var view = new EntityHorse(donkey) {};
        view.setChested(true);
        view.horseChest.setInventorySlotContents(5, new ItemStack(Items.wheat, 5));
        view.dropChestItems();
        view.dropChestItems();
        var dropped = at.added.stream().filter(e -> e instanceof net.minecraft.world.entity.item.ItemEntity).map(e -> ((net.minecraft.world.entity.item.ItemEntity) e).getItem())
                .filter(i -> i.is(net.minecraft.world.item.Items.WHEAT)).toList();
        assertEquals(1, dropped.size());
        assertEquals(5, dropped.get(0).getCount());
        assertTrue(donkey.getInventory().getItem(4).isEmpty());
    }

    @Test
    void armourIsItsSecondSlot() {
        var horse = new Horse(EntityType.HORSE, level);
        var view = new EntityHorse(horse) {};
        view.horseChest.setInventorySlotContents(1, new ItemStack(Items.diamond_horse_armor));
        assertSame(net.minecraft.world.item.Items.DIAMOND_HORSE_ARMOR, horse.getBodyArmorItem().getItem());
        assertEquals(3, view.func_110241_cb());
        view.horseChest.setInventorySlotContents(1, null);
        assertTrue(horse.getBodyArmorItem().isEmpty());
    }

    /** EntityHorse.setTamedBy sets both, asks nothing and says true. */
    @Test
    void aTameHorseGetsAnotherOwner() throws ReflectiveOperationException {
        var horse = new Horse(EntityType.HORSE, level);
        horse.setTamed(true);
        var modern = AServerPlayer.of(level, GameType.SURVIVAL);
        assertTrue(new EntityHorse(horse) {}.setTamedBy((EntityPlayer) EntityBridge.wrap(modern)));
        assertEquals(modern.getUUID(), horse.getOwnerUUID());
    }

    @Test
    void itRearsWithTheSound() {
        var horse = new Horse(EntityType.HORSE, level);
        new EntityHorse(horse) {}.makeHorseRearWithSound();
        assertTrue(horse.isStanding());
    }

    @Test
    void aPigIsSpurred() {
        var spurred = new int[1];
        var pig = new Pig(EntityType.PIG, level) {
            @Override
            public boolean boost() {
                spurred[0]++;
                return super.boost();
            }
        };
        var steering = new EntityPig(pig) {}.getAIControlledByPlayer();
        assertNotNull(steering);
        assertFalse(steering.isSpeedBoosted());
        assertFalse(steering.isControlledByPlayer(), "nobody on it");
        steering.boostSpeed();
        assertEquals(1, spurred[0]);
        assertTrue(steering.isSpeedBoosted());
    }

    @Test
    void theGolemsTimers() {
        var golem = new IronGolem(EntityType.IRON_GOLEM, level);
        var view = new EntityIronGolem(golem) {};
        EntityIronGolem.mcc$set$attackTimer(view, 7);
        EntityIronGolem.mcc$set$holdRoseTick(view, 30);
        assertEquals(7, golem.getAttackAnimationTick());
        assertEquals(30, golem.getOfferFlowerTick());
        assertEquals(7, EntityIronGolem.mcc$get$attackTimer(view));
    }

    /** Several trades of one villager sell an emerald: the one that asks for the same is used. */
    @Test
    void theTradeThatWasMadeIsUsed() {
        var villager = new Villager(EntityType.VILLAGER, level);
        var wheat = offer(net.minecraft.world.item.Items.WHEAT);
        var carrots = offer(net.minecraft.world.item.Items.CARROT);
        villager.getOffers().clear();
        villager.getOffers().add(wheat);
        villager.getOffers().add(carrots);
        var recipe = new MerchantRecipe(new ItemStack(Items.carrot, 4), null, new ItemStack(Items.emerald));
        new EntityVillager(villager) {}.useRecipe(recipe);
        assertEquals(0, wheat.getUses());
        assertEquals(1, carrots.getUses());
    }

    private static MerchantOffer offer(net.minecraft.world.item.Item buys) {
        return new MerchantOffer(new ItemCost(buys, 4), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD), 12, 0, 0.05F);
    }
}
