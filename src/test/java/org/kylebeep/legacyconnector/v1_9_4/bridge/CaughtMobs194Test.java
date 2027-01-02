package org.kylebeep.legacyconnector.v1_9_4.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityList;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.SpawnerNbt1122;

/** A mod of 1.8 to 1.10 that catches a mob has its old name as the id ("PigZombie"), and gets the very mob back from it. */
class CaughtMobs194Test {
    private static Level level;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        level = BlocksLevel.of(Map.of()).withWorldData();
    }

    private static Entity view(EntityType<?> type) {
        return EntityBridge1122.wrap(type.create(level));
    }

    private static NBTTagCompound caught(EntityType<?> type, int way) {
        var tag = new NBTTagCompound();
        if (way == 3) { // Cyclic's magic net: the data, and the name by itself
            var mob = view(type);
            tag = Redirects194.writeToNBT(mob, tag);
            tag.setString("id", Redirects194.mcc$getEntityStringForInstance(mob));
            return tag;
        }
        if (way == 0) assertTrue(Redirects194.writeToNBTOptional(view(type), tag));
        else if (way == 1) assertTrue(Redirects194.writeToNBTAtomically(view(type), tag));
        else tag = Redirects194.serializeNBT(view(type));
        return tag;
    }

    private static void comesBack(EntityType<?> type, String name) {
        for (int way = 0; way < 4; way++) {
            var tag = caught(type, way);
            assertEquals(name, tag.getString("id"));
            String id = Redirects194.presentId(tag.mcc$modern());
            assertNotNull(id, name);
            assertSame(type, EntityList.mcc$modernType(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id)), name);
            String today = EntityType.getKey(type).toString();
            assertEquals(today, EntityList.mcc$presentIds(tag.mcc$modern()).getString("id"), "the chunk loader");
            assertEquals(today, SpawnerNbt1122.entity(tag.mcc$modern()).getString("id"), "a spawner");
            assertEquals(name, tag.getString("id"), "the mod's own tag is left alone");
        }
    }

    @Test
    void aMobOfThenByItsName() {
        comesBack(EntityType.ZOMBIFIED_PIGLIN, "PigZombie");
        comesBack(EntityType.IRON_GOLEM, "VillagerGolem");
        comesBack(EntityType.MOOSHROOM, "MushroomCow");
        comesBack(EntityType.PIG, "Pig");
    }

    /** Up to 1.10 these were a zombie, a skeleton, a horse and a guardian with another look. */
    @Test
    void whatSharedANameIsWhatItWas() {
        comesBack(EntityType.HUSK, "Zombie");
        comesBack(EntityType.STRAY, "Skeleton");
        comesBack(EntityType.DONKEY, "EntityHorse");
        comesBack(EntityType.ELDER_GUARDIAN, "Guardian");
        comesBack(EntityType.ZOMBIE, "Zombie");
    }

    /**
     * Made anew by the name, which the mod may have kept anywhere, and then given the data: copyDataFromOld (Ender Utilities' way to another dimension), or
     * the saved tag.
     */
    @Test
    void madeAnewItIsWhatItWas() {
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        for (EntityType<?> type : new EntityType<?>[] {EntityType.DONKEY, EntityType.MULE, EntityType.HUSK, EntityType.STRAY, EntityType.ELDER_GUARDIAN, EntityType.HORSE}) {
            Entity old = view(type);
            old.mcc$entity.setCustomName(net.minecraft.network.chat.Component.literal("Ann"));
            String name = Redirects194.getEntityString(old);
            Entity copied = Redirects194.createEntityByName(name, world);
            copied.copyDataFromOld(old);
            Entity read = Redirects194.createEntityByName(name, world);
            read.readFromNBT(Redirects194.writeToNBT(old, new NBTTagCompound()));
            for (Entity made : new Entity[] {copied, read}) {
                assertSame(type, made.mcc$entity.getType());
                assertSame(made, EntityBridge1122.wrap(made.mcc$entity));
                assertEquals("Ann", made.mcc$entity.getCustomName().getString());
                assertEquals(old.mcc$entity.getUUID(), made.mcc$entity.getUUID());
            }
        }
    }

    /** What is in a donkey's chest comes along. */
    @Test
    void aDonkeyKeepsItsChest() {
        var donkey = (net.minecraft.world.entity.animal.horse.Donkey) EntityType.DONKEY.create(level);
        donkey.getSlot(499).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHEST));
        donkey.getSlot(500).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
        Entity made = Redirects194.createEntityByName("EntityHorse", org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level));
        made.copyDataFromOld(EntityBridge1122.wrap(donkey));
        assertEquals(3, made.mcc$entity.getSlot(500).get().getCount());
    }

    /** A plain horse with its name, armour and saddle, and a skeleton's horse: from a net of this build, and from one filled before the kind was noted. */
    @Test
    void aHorseFromItsNet() {
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        for (EntityType<?> type : new EntityType<?>[] {EntityType.HORSE, EntityType.SKELETON_HORSE}) {
            for (boolean before : new boolean[] {false, true}) {
                Entity old = view(type);
                old.mcc$entity.setCustomName(net.minecraft.network.chat.Component.literal("Ann"));
                if (old.mcc$entity instanceof net.minecraft.world.entity.animal.horse.Horse horse) {
                    horse.equipSaddle(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SADDLE), null);
                    horse.setBodyArmorItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_HORSE_ARMOR));
                }
                var tag = before ? old.writeToNBT(new NBTTagCompound()) : Redirects194.writeToNBT(old, new NBTTagCompound());
                // (the nightly of then wrote "skeleton_horse" for that one)
                tag.setString("id", before && type != EntityType.HORSE ? "skeleton_horse" : "EntityHorse");
                Entity made = Redirects194.createEntityFromNBT(tag, world);
                assertNotNull(made, type + " " + before);
                made.readFromNBT(tag); // as the net does
                assertSame(type, made.mcc$entity.getType());
                assertEquals("Ann", made.mcc$entity.getCustomName().getString());
                if (made.mcc$entity instanceof net.minecraft.world.entity.animal.horse.Horse horse) {
                    assertTrue(horse.isSaddled());
                    assertTrue(horse.getBodyArmorItem().is(net.minecraft.world.item.Items.DIAMOND_HORSE_ARMOR));
                }
            }
        }
    }

    /** From a net filled before, a zombified piglin too. */
    @Test
    void aPiglinFromANetFilledBefore() {
        var tag = view(EntityType.ZOMBIFIED_PIGLIN).writeToNBT(new NBTTagCompound());
        tag.setString("id", "PigZombie");
        Entity made = Redirects194.createEntityFromNBT(tag, org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level));
        assertSame(EntityType.ZOMBIFIED_PIGLIN, made.mcc$entity.getType());
    }

    /** {@code new EntityHorse(world)} in a mod of then is marked by the loader; the same in a 1.12.2 mod stays a horse. */
    @Test
    void madeByItsClass() {
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        for (boolean then : new boolean[] {true, false}) {
            var horse = new legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityHorse(world);
            if (then) Redirects194.madeThen(horse);
            horse.copyDataFromOld(view(EntityType.DONKEY));
            assertSame(then ? EntityType.DONKEY : EntityType.HORSE, horse.mcc$entity.getType());
        }
    }

    /**
     * The number in the data decides, as it did then: a mod that changes it in the tag makes a horse of a donkey, a zombie of a husk or a zombie villager, a skeleton
     * of a stray, and the other way round. Copying the data as they are never does.
     */
    @Test
    void theNumberInTheDataDecides() {
        turns(EntityType.DONKEY, "Type", 0, EntityType.HORSE);
        turns(EntityType.DONKEY, "Type", 2, EntityType.MULE);
        turns(EntityType.HORSE, "Type", 1, EntityType.DONKEY);
        turns(EntityType.STRAY, "SkeletonType", 0, EntityType.SKELETON);
        turns(EntityType.WITHER_SKELETON, "SkeletonType", 2, EntityType.STRAY);
        turns(EntityType.HUSK, "ZombieType", 0, EntityType.ZOMBIE);
        turns(EntityType.ZOMBIE, "ZombieType", 6, EntityType.HUSK);
        turns(EntityType.ZOMBIE_VILLAGER, "ZombieType", 0, EntityType.ZOMBIE);
        turns(EntityType.ZOMBIE_VILLAGER, "IsVillager", 0, EntityType.ZOMBIE);
        turns(EntityType.ZOMBIE, "IsVillager", 1, EntityType.ZOMBIE_VILLAGER);
        turns(EntityType.ELDER_GUARDIAN, "Elder", 0, EntityType.GUARDIAN);
    }

    private static void turns(EntityType<?> from, String key, int number, EntityType<?> to) {
        Entity old = view(from);
        var tag = Redirects194.writeToNBT(old, new NBTTagCompound());
        tag.setInteger(key, number);
        Entity made = Redirects194.createEntityByName(Redirects194.getEntityString(old), org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level));
        made.readFromNBT(tag);
        assertSame(to, made.mcc$entity.getType(), from + " with " + key + " " + number);
        tag.setString("id", Redirects194.getEntityString(old));
        assertSame(to, EntityList.mcc$modernType(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(Redirects194.presentId(tag.mcc$modern()))), "by its tag");
    }

    /** A kind chosen after the copy is the one it has. */
    @Test
    void theKindChosenAfterwards() {
        Entity made = Redirects194.createEntityByName("Skeleton", org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level));
        made.copyDataFromOld(view(EntityType.STRAY));
        org.kylebeep.legacyconnector.v1_10_2.bridge.Redirects1102.setSkeletonType(made, legacyconnector.v1_12_2.net.minecraft.entity.monster.SkeletonType.NORMAL);
        assertSame(EntityType.SKELETON, made.mcc$entity.getType());
    }

    /** One made by another name, or already in the world, only takes over the data. */
    @Test
    void anotherMobStaysWhatItIs() {
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        Entity skeleton = Redirects194.createEntityByName("Skeleton", world);
        skeleton.copyDataFromOld(view(EntityType.HUSK));
        assertSame(EntityType.SKELETON, skeleton.mcc$entity.getType());
        Entity zombie = view(EntityType.ZOMBIE);
        zombie.copyDataFromOld(view(EntityType.HUSK));
        zombie.readFromNBT(Redirects194.writeToNBT(view(EntityType.HUSK), new NBTTagCompound()));
        assertSame(EntityType.ZOMBIE, zombie.mcc$entity.getType());
    }

    /** 1.12.2 had a registry name for each, and mods there make the mob by it. */
    @Test
    void byTheRegistryNameOf1122() {
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        for (EntityType<?> type : new EntityType<?>[] {EntityType.DONKEY, EntityType.MULE, EntityType.HUSK, EntityType.STRAY, EntityType.ELDER_GUARDIAN, EntityType.ZOMBIFIED_PIGLIN, EntityType.ALLAY}) {
            assertSame(type, EntityList.createEntityByIDFromName(EntityList.getKey(view(type)), world).mcc$entity.getType());
        }
    }

    @Test
    void aMobOfTodayToo() {
        for (EntityType<?> type : new EntityType<?>[] {EntityType.ALLAY, EntityType.ZOGLIN, EntityType.WARDEN}) {
            var tag = caught(type, 0);
            assertEquals(Redirects194.entityString(view(type)), tag.getString("id"));
            assertSame(type, EntityList.mcc$modernType(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(Redirects194.presentId(tag.mcc$modern()))));
        }
    }

    /** The mod looks the name up for an entity or for its class. */
    @Test
    void theNameIsTheSameEverywhere() {
        var pigman = view(EntityType.ZOMBIFIED_PIGLIN);
        assertEquals("PigZombie", Redirects194.entityString(pigman));
        assertEquals("PigZombie", Redirects194.getEntityString(pigman));
        assertEquals("PigZombie", Redirects194.mcc$getEntityStringForInstance(pigman));
        assertEquals("PigZombie", Redirects194.getEntityStringFromClass(pigman.getClass()));
        assertEquals("Zombie", Redirects194.mcc$getEntityStringForInstance(view(EntityType.HUSK)));
        assertEquals("allay", Redirects194.mcc$getEntityStringForInstance(view(EntityType.ALLAY)));
    }

    /** A mod that puts another name into the tag gets that one. */
    @Test
    void anotherNameCounts() {
        var tag = caught(EntityType.HUSK, 0);
        tag.setString("id", "Creeper");
        assertEquals("minecraft:creeper", Redirects194.presentId(tag.mcc$modern()));
        tag.setString("id", "Nobody.KnowsIt");
        assertNull(Redirects194.presentId(tag.mcc$modern()));
        assertFalse(SpawnerNbt1122.entity(tag.mcc$modern()).contains("id"), "as before");
    }
}
