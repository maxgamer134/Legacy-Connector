package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityWither;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.*;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.*;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.animal.horse.Donkey;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.EntityState;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** What a 1.7.10 mod writes into the data watcher slots of the game's own mobs: the slots, first values and meanings are those of 1.7.10's bytecode. */
class GameSlots1710Test {
    private static Level level;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        level = BlocksLevel.of(Map.of()).withWorldData();
    }

    /** A write that acts at once and is read back as it was. */
    private static void acts(Entity view, int slot, Object start, Object value, BooleanSupplier acted) {
        var watcher = view.getDataWatcher();
        String what = view.getClass().getSuperclass().getSimpleName() + " " + slot;
        assertEquals(start, watcher.getWatchedObject(slot) == null ? null : watcher.getWatchedObject(slot).getObject(), what + " at first");
        assertFalse(acted.getAsBoolean(), what + " before");
        watcher.updateObject(slot, value);
        assertTrue(acted.getAsBoolean(), what + " after " + value);
        assertEquals(value, watcher.getWatchedObject(slot).getObject(), what + " read back");
    }

    private static final byte ONE = 1, ZERO = 0;

    @Test
    void monsters() {
        var blaze = new Blaze(EntityType.BLAZE, level);
        acts(new EntityBlaze(blaze) {}, 16, ZERO, ONE, blaze::isOnFire);
        var spider = new Spider(EntityType.SPIDER, level);
        acts(new EntitySpider(spider) {}, 16, ZERO, ONE, spider::isClimbing);
        var golem = new IronGolem(EntityType.IRON_GOLEM, level);
        acts(new EntityIronGolem(golem) {}, 16, ZERO, ONE, golem::isPlayerCreated);
        var ghast = new Ghast(EntityType.GHAST, level);
        acts(new EntityGhast(ghast) {}, 16, ZERO, ONE, ghast::isCharging);
        var witch = new Witch(EntityType.WITCH, level);
        acts(new EntityWitch(witch) {}, 21, ZERO, ONE, witch::isDrinkingPotion);
        var slime = new Slime(EntityType.SLIME, level);
        acts(new EntitySlime(slime) {}, 16, ONE, (byte) 4, () -> slime.getSize() == 4);
        var zombie = new Zombie(EntityType.ZOMBIE, level);
        acts(new EntityZombie(zombie) {}, 12, ZERO, ONE, zombie::isBaby);
        var wither = new WitherBoss(EntityType.WITHER, level);
        var bossView = new EntityWither(wither) {};
        for (int head = 0; head < 3; head++) {
            int which = head;
            acts(bossView, 17 + head, 0, 7 + head, () -> wither.getAlternativeTarget(which) == 7 + which);
        }
        acts(bossView, 20, 0, 90, () -> wither.getInvulnerableTicks() == 90);
    }

    @Test
    void theCreepersThree() {
        var creeper = new Creeper(EntityType.CREEPER, level);
        var view = new EntityCreeper(creeper) {};
        acts(view, 16, (byte) -1, ONE, () -> creeper.getSwellDir() == 1);
        acts(view, 17, ZERO, ONE, creeper::isPowered);
        acts(view, 18, ZERO, ONE, creeper::isIgnited);
        view.getDataWatcher().updateObject(18, ZERO);
        assertFalse(creeper.isIgnited(), "a mod defuses it");
    }

    @Test
    void theEndermansBlockAndScream() {
        var enderman = new EnderMan(EntityType.ENDERMAN, level);
        var view = new EntityEnderman(enderman) {};
        byte wool = (byte) Block.getIdFromBlock(Blocks.wool);
        acts(view, 16, ZERO, wool, () -> enderman.getCarriedBlock() != null);
        acts(view, 17, ZERO, (byte) 14, () -> enderman.getCarriedBlock().is(net.minecraft.world.level.block.Blocks.RED_WOOL));
        assertEquals(wool, view.getDataWatcher().getWatchableObjectByte(16));
        acts(view, 18, ZERO, ONE, enderman::isCreepy);
        view.getDataWatcher().updateObject(16, ZERO);
        assertNull(enderman.getCarriedBlock());
    }

    @Test
    void animals() {
        var bat = new Bat(EntityType.BAT, level);
        bat.setResting(false);
        acts(new EntityBat(bat) {}, 16, ZERO, ONE, bat::isResting);
        var sheep = new Sheep(EntityType.SHEEP, level);
        acts(new EntitySheep(sheep) {}, 16, ZERO, (byte) (16 | DyeColor.BLUE.getId()), () -> sheep.getColor() == DyeColor.BLUE && sheep.isSheared());
        var pig = new Pig(EntityType.PIG, level);
        acts(new EntityPig(pig) {}, 16, ZERO, ONE, pig::isSaddled);
        var young = new Pig(EntityType.PIG, level);
        acts(new EntityPig(young) {}, 12, 0, -400, () -> young.isBaby() && young.getAge() == -400);
    }

    @Test
    void theWolf() {
        var wolf = new Wolf(EntityType.WOLF, level);
        var view = new EntityWolf(wolf) {};
        var owner = new UUID(5, 6);
        acts(view, 17, "", owner.toString(), () -> owner.equals(wolf.getOwnerUUID()));
        acts(view, 16, ZERO, (byte) 5, () -> wolf.isTame() && wolf.isOrderedToSit());
        acts(view, 19, ZERO, ONE, wolf::isInterested);
        acts(view, 20, (byte) 14, (byte) 11, () -> wolf.getCollarColor() == DyeColor.BLUE);
        view.getDataWatcher().updateObject(16, (byte) 2);
        assertTrue(wolf.isAngry());
        assertFalse(wolf.isTame());
    }

    @Test
    void theHorse() {
        var horse = new Horse(EntityType.HORSE, level);
        horse.setTamed(false);
        var view = new EntityHorse(horse) {};
        acts(view, 16, 0, 2 | 32, () -> horse.isTamed() && horse.isEating());
        view.getDataWatcher().updateObject(16, 2 | 64);
        assertTrue(horse.isStanding());
        assertFalse(horse.isEating());
        view.getDataWatcher().updateObject(20, 3 | 2 << 8);
        assertEquals(3 | 2 << 8, view.getHorseVariant());
        var donkey = new Donkey(EntityType.DONKEY, level);
        var chested = new EntityHorse(donkey) {};
        assertEquals(1, chested.getDataWatcher().getWatchableObjectByte(19));
        acts(chested, 16, 0, 8, donkey::hasChest);
        assertEquals(17, chested.horseChest.getSizeInventory(), "with room for what goes in");
    }

    @Test
    void theVillagersTrade() {
        var villager = new Villager(EntityType.VILLAGER, level);
        var view = new EntityVillager(villager) {};
        view.getDataWatcher().updateObject(16, 3);
        assertEquals(3, view.getDataWatcher().getWatchableObjectInt(16));
        assertEquals(3, org.kylebeep.legacyconnector.v1_7_10.bridge.VillagerBridge.idOf(villager.getVillagerData().getProfession()), "a smith");
    }

    @Test
    void aCart() {
        var cart = new Minecart(EntityType.MINECART, level);
        var view = new EntityMinecart(cart) {
            @Override
            public int getMinecartType() {
                return 0;
            }
        };
        acts(view, 17, 0, 8, () -> cart.getHurtTime() == 8);
        acts(view, 18, 1, -1, () -> cart.getHurtDir() == -1);
        acts(view, 19, 0.0F, 12.5F, () -> cart.getDamage() == 12.5F);
        acts(view, 22, ZERO, ONE, cart::hasCustomDisplay);
        acts(view, 21, 6, 9, () -> cart.getDisplayOffset() == 9); // it counts with a block of its own only, as in 1.7.10
    }

    /** Every slot of every class says something for a mob of the game without an error: each names a key the game has. */
    @Test
    void everySlotCanBeRead() {
        List<Entity> views = List.of(new EntityBlaze(new Blaze(EntityType.BLAZE, level)) {}, new EntityWitch(new Witch(EntityType.WITCH, level)) {},
                new EntityEnderman(new EnderMan(EntityType.ENDERMAN, level)) {}, new EntityZombie(new ZombieVillager(EntityType.ZOMBIE_VILLAGER, level)) {},
                new EntityWolf(new Wolf(EntityType.WOLF, level)) {}, new EntityOcelot(new Ocelot(EntityType.OCELOT, level)) {},
                new EntityOcelot(new Cat(EntityType.CAT, level)) {}, new EntityHorse(new Horse(EntityType.HORSE, level)) {},
                new EntitySkeleton(new Skeleton(EntityType.SKELETON, level)) {}, new EntityVillager(new Villager(EntityType.VILLAGER, level)) {});
        for (var view : views) {
            var rows = GameSlots1710.of(view.getClass());
            assertFalse(rows.isEmpty());
            for (var row : rows) {
                var slot = view.getDataWatcher().getWatchedObject(row.id());
                assertNotNull(slot, view.getClass().getSuperclass() + " " + row.id());
                assertEquals(row.type(), slot.getObjectType());
                assertNotNull(slot.getObject(), view.getClass().getSuperclass() + " " + row.id());
            }
        }
    }

    private static final class ABlaze extends Blaze implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        ABlaze(Level level) {
            super(EntityType.BLAZE, level);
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

    /** A bit of a slot of flags the game never used is a mod's: kept, whatever the game does with its own, and sent. */
    @Test
    void aBitOfAModsStays() {
        var here = new ABlaze(level);
        var there = new ABlaze(level);
        var server = EntityBridge.wrap(here).getDataWatcher();
        var client = EntityBridge.wrap(there).getDataWatcher();
        var kind = new ViewData1710();
        server.updateObject(16, ONE);
        assertNull(kind.changed(here), "the game sends its own");
        server.updateObject(16, (byte) 65);
        assertTrue(here.isOnFire());
        assertEquals(65, server.getWatchableObjectByte(16));
        var news = kind.changed(here);
        assertNotNull(news);
        ViewData1710.receive(there, news);
        assertEquals(64, client.getWatchableObjectByte(16), "the game's bit comes from the game");
        new EntityBlaze(here) {}.getDataWatcher().updateObject(16, ZERO);
        assertFalse(here.isOnFire());
        assertEquals(64, server.getWatchableObjectByte(16));
        server.updateObject(16, ZERO);
        assertEquals(0, server.getWatchableObjectByte(16));
        ViewData1710.receive(there, kind.changed(here));
        assertEquals(0, client.getWatchableObjectByte(16), "and is taken back");
    }

    /** A number 1.7.10 had no meaning for is read as it was written until the game says something new. */
    @Test
    void aNumberTheGameDoesNotKnow() {
        var creeper = new Creeper(EntityType.CREEPER, level);
        var watcher = new EntityCreeper(creeper) {}.getDataWatcher();
        watcher.updateObject(17, (byte) 5);
        assertFalse(creeper.isPowered(), "getPowered asked for the 1");
        assertEquals(5, watcher.getWatchableObjectByte(17));
        new EntityCreeper(creeper) {}.getDataWatcher().updateObject(17, ONE);
        assertEquals(1, watcher.getWatchableObjectByte(17));
    }

    /** A mod's own value beside them is nobody else's. */
    @Test
    void aModsOwnSlot() {
        var watcher = new EntityCreeper(new Creeper(EntityType.CREEPER, level)) {}.getDataWatcher();
        watcher.addObject(25, 40);
        watcher.updateObject(25, 41);
        assertEquals(41, watcher.getWatchableObjectInt(25));
    }

    /** updateObject with the value a slot has does nothing in 1.7.10, and a number can say less than the game's mob holds. */
    @Test
    void whatIsReadAndWrittenBackChangesNothing() {
        var slime = new Slime(EntityType.SLIME, level);
        slime.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE).setBaseValue(7);
        var jobless = new Villager(EntityType.VILLAGER, level);
        var fisherman = new Villager(EntityType.VILLAGER, level);
        fisherman.setVillagerData(fisherman.getVillagerData().setProfession(VillagerProfession.FISHERMAN));
        var horse = new Horse(EntityType.HORSE, level);
        var leather = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_HORSE_ARMOR);
        leather.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Old Friend"));
        horse.setBodyArmorItem(leather);
        var witch = new Witch(EntityType.WITCH, level);
        new org.kylebeep.legacyconnector.core.entity.GameData<List<net.minecraft.core.particles.ParticleOptions>>(net.minecraft.world.entity.LivingEntity.class,
                "DATA_EFFECT_PARTICLES").set(witch, List.of(net.minecraft.core.particles.ParticleTypes.INFESTED));
        var enderman = new EnderMan(EntityType.ENDERMAN, level);
        enderman.setCarriedBlock(net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.NORTH, true));
        var cat = new Cat(EntityType.CAT, level);
        cat.setVariant(net.minecraft.core.registries.BuiltInRegistries.CAT_VARIANT.getHolderOrThrow(net.minecraft.world.entity.animal.CatVariant.JELLIE));
        List<Entity> views = List.of(new EntitySlime(slime) {}, new EntityVillager(jobless) {}, new EntityVillager(fisherman) {}, new EntityHorse(horse) {},
                new EntityWitch(witch) {}, new EntityEnderman(enderman) {}, new EntityOcelot(cat) {});
        for (var view : views) {
            var modern = view.mcc$entity;
            for (var row : GameSlots1710.of(view.getClass())) {
                var before = EntityState.of(modern);
                var watcher = view.getDataWatcher();
                watcher.updateObject(row.id(), watcher.getWatchedObject(row.id()).getObject());
                assertSame(modern, view.mcc$entity);
                assertEquals(before, EntityState.of(modern), modern.getType() + " " + row.id());
            }
        }
        assertSame(VillagerProfession.NONE, jobless.getVillagerData().getProfession());
        assertSame(VillagerProfession.FISHERMAN, fisherman.getVillagerData().getProfession());
        assertTrue(net.minecraft.world.item.ItemStack.matches(leather, horse.getBodyArmorItem()));
    }

    /** A rocket's own stack written back keeps what 1.7.10's tag does not say. */
    @Test
    void aRocketsOwnStack() {
        var firework = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FIREWORK_ROCKET);
        firework.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("The Big One"));
        var rocket = new net.minecraft.world.entity.projectile.FireworkRocketEntity(level, 0, 0, 0, firework);
        var row = GameSlots1710.of(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFireworkRocket.class).stream().filter(r -> r.id() == 8).findFirst().orElseThrow();
        var before = EntityState.of(rocket);
        row.write().of(null, rocket, row.read().of(null, rocket));
        assertEquals(before, EntityState.of(rocket));
    }

    /** The same through the setters mods call. */
    @Test
    void whatIsReadAndSetAgainChangesNothing() {
        var jobless = new Villager(EntityType.VILLAGER, level);
        var villager = new EntityVillager(jobless) {};
        villager.setProfession(villager.getProfession());
        assertSame(VillagerProfession.NONE, jobless.getVillagerData().getProfession());
        villager.setProfession(1);
        assertSame(VillagerProfession.LIBRARIAN, jobless.getVillagerData().getProfession());
        var enderman = new EnderMan(EntityType.ENDERMAN, level);
        var fence = net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.NORTH, true);
        enderman.setCarriedBlock(fence);
        var carrier = new EntityEnderman(enderman) {};
        carrier.setCarriedBlock(carrier.getCarriedBlock());
        assertSame(fence, enderman.getCarriedBlock());
        var name = Component.literal("Red").withStyle(net.minecraft.ChatFormatting.RED);
        enderman.setCustomName(name);
        carrier.setCustomNameTag(carrier.getCustomNameTag());
        assertEquals(name, enderman.getCustomName());
        carrier.getDataWatcher().updateObject(10, carrier.getDataWatcher().getWatchableObjectString(10));
        assertEquals(name, enderman.getCustomName());
        carrier.setCustomNameTag("Blue");
        assertEquals(Component.literal("Blue"), enderman.getCustomName());
    }

    /** {@code new EntityVillager(world)} is a farmer in 1.7.10. */
    @Test
    void aVillagerAModMakesIsAFarmer() {
        var made = new Villager(EntityType.VILLAGER, level);
        org.kylebeep.legacyconnector.core.EntityKinds.made(made);
        new EntityVillager(made) {}.setProfession(0);
        assertSame(VillagerProfession.FARMER, made.getVillagerData().getProfession());
    }

    /** Slot 22 is what the horse shows; the item lies in its chest, which no write to the slot touches. */
    @Test
    void theArmoursNumberLeavesTheArmour() throws ReflectiveOperationException {
        var worn = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_HORSE_ARMOR);
        worn.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Heirloom"));
        var horse = new Horse(EntityType.HORSE, level);
        horse.setBodyArmorItem(worn.copy());
        var view = new EntityHorse(horse) {};
        for (int number : new int[] {2, 0, 7, 3}) {
            view.getDataWatcher().updateObject(22, number);
            assertEquals(number, view.getDataWatcher().getWatchableObjectInt(22));
            assertEquals(number, view.func_110241_cb());
            assertTrue(net.minecraft.world.item.ItemStack.matches(worn, horse.getBodyArmorItem()), "after " + number);
        }
        var bare = new Horse(EntityType.HORSE, level);
        var other = new EntityHorse(bare) {};
        acts(other, 22, 0, 3, () -> bare.getBodyArmorItem().is(net.minecraft.world.item.Items.DIAMOND_HORSE_ARMOR));
        assertEquals(0.0F, org.kylebeep.legacyconnector.util.Declared.openField(net.minecraft.world.entity.Mob.class, "bodyArmorDropChance").getFloat(bare), "nor dropped");
        other.getDataWatcher().updateObject(22, 1);
        assertTrue(bare.getBodyArmorItem().is(net.minecraft.world.item.Items.IRON_HORSE_ARMOR));
        other.getDataWatcher().updateObject(22, 0);
        assertTrue(bare.getBodyArmorItem().isEmpty(), "what a number put on goes with the number");
    }
}
