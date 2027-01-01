package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityList;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityEnderman;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityPigZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityWolf;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.OwnWorld1710;

/**
 * The game's mobs saved as 1.7.10 wrote them, which is also what one saves that a mod made in a World of its own (a building's file): everything of them is
 * there again when they are made from it, under the names and kinds of today.
 */
class OldFormMobs1710Test {
    private static final String OWNER = "6c1f3c52-6d0c-4f0e-9a51-0d6f5c9d2a11";
    private World world;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void fresh() throws Exception {
        world = World.mcc$wrap(BlocksLevel.of(Map.of()).withWorldData().withServer().withDamage());
    }

    private static NBTTagCompound named(String id) {
        var tag = new NBTTagCompound();
        tag.setString("id", id);
        return tag;
    }

    /** As Schematica does it: made in the mod's own world, saved from there, and made in the real one from that. */
    private <E extends Entity> E back(E own) {
        assertNull(own.mcc$entity);
        var tag = new NBTTagCompound();
        assertTrue(own.writeToNBTOptional(tag));
        return made(tag);
    }

    @SuppressWarnings("unchecked")
    private <E extends Entity> E made(NBTTagCompound tag) {
        var made = EntityList.createEntityFromNBT(tag, world);
        assertNotNull(made);
        assertNotNull(made.mcc$entity);
        return (E) made;
    }

    /** The chest as large as the animal has room for, as reading a tag makes it. */
    private static void room(EntityHorse horse) throws Exception {
        var made = EntityHorse.class.getDeclaredMethod("func_110226_cD");
        made.setAccessible(true);
        made.invoke(horse);
    }

    private static EntityHorse animal(int type) throws Exception {
        var horse = new EntityHorse(new OwnWorld1710.Building());
        horse.setHorseType(type);
        horse.setHorseTamed(true);
        horse.func_152120_b(OWNER);
        horse.setTemper(40);
        room(horse);
        horse.horseChest.setInventorySlotContents(0, new ItemStack(Items.saddle));
        return horse;
    }

    @Test
    void aDonkeyHasItsChestAndOwner() throws Exception {
        for (int type : new int[] {1, 2}) {
            var own = animal(type);
            own.setChested(true);
            room(own);
            own.horseChest.setInventorySlotContents(2, new ItemStack(Items.diamond, 5));
            own.horseChest.setInventorySlotContents(16, new ItemStack(Items.stick, 7));
            EntityHorse horse = back(own);
            var modern = assertInstanceOf(AbstractChestedHorse.class, horse.mcc$entity);
            assertEquals(type == 1 ? EntityType.DONKEY : EntityType.MULE, modern.getType());
            assertTrue(modern.isTamed());
            assertEquals(OWNER, modern.getOwnerUUID().toString());
            assertEquals(40, modern.getTemper());
            assertTrue(modern.isSaddled());
            assertTrue(modern.hasChest());
            assertSame(net.minecraft.world.item.Items.DIAMOND, modern.getInventory().getItem(1).getItem());
            assertEquals(5, modern.getInventory().getItem(1).getCount());
            assertEquals(7, modern.getInventory().getItem(15).getCount());
            assertSame(Items.diamond, horse.horseChest.getStackInSlot(2).getItem());
        }
    }

    @Test
    void aHorseHasItsArmourLooksAndOwner() throws Exception {
        var own = animal(0);
        own.setHorseVariant(3 | 2 << 8);
        own.horseChest.setInventorySlotContents(1, new ItemStack(Items.iron_horse_armor));
        EntityHorse horse = back(own);
        var modern = assertInstanceOf(Horse.class, horse.mcc$entity);
        assertEquals(OWNER, modern.getOwnerUUID().toString());
        assertEquals(3 | 2 << 8, horse.getHorseVariant());
        assertTrue(modern.isSaddled());
        assertSame(net.minecraft.world.item.Items.IRON_HORSE_ARMOR, modern.getBodyArmorItem().getItem());
    }

    @Test
    void theDeadHorses() throws Exception {
        assertEquals(EntityType.ZOMBIE_HORSE, back(animal(3)).mcc$entity.getType());
        assertEquals(EntityType.SKELETON_HORSE, back(animal(4)).mcc$entity.getType());
    }

    @Test
    void aZombieVillager() {
        var own = new EntityZombie(new OwnWorld1710.Building());
        own.setVillager(true);
        EntityZombie zombie = back(own);
        assertInstanceOf(ZombieVillager.class, zombie.mcc$entity);
        assertTrue(zombie.isVillager());
        var plain = back(new EntityZombie(new OwnWorld1710.Building()));
        assertEquals(EntityType.ZOMBIE, plain.mcc$entity.getType());
    }

    /** With its job and trades; the number 1.7.10 wrote is not one of today's keys. */
    @Test
    void aVillagersTrade() {
        var own = new EntityVillager(new OwnWorld1710.Building());
        own.setProfession(1);
        var list = new legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList();
        list.add(new legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe(new ItemStack(Items.paper, 24), new ItemStack(Items.emerald)));
        EntityVillager.mcc$set$buyingList(own, list);
        EntityVillager villager = back(own);
        var modern = assertInstanceOf(Villager.class, villager.mcc$entity);
        assertEquals(VillagerProfession.LIBRARIAN, modern.getVillagerData().getProfession());
        assertEquals(1, modern.getOffers().size());
        assertSame(net.minecraft.world.item.Items.PAPER, modern.getOffers().get(0).getBaseCostA().getItem());
        assertSame(net.minecraft.world.item.Items.EMERALD, modern.getOffers().get(0).getResult().getItem());
    }

    @Test
    void whatAnEndermanCarries() {
        var tag = named("Enderman");
        tag.setShort("carried", (short) legacyconnector.v1_7_10.net.minecraft.block.Block.getIdFromBlock(Blocks.grass));
        tag.setShort("carriedData", (short) 0);
        EntityEnderman enderman = made(tag);
        assertSame(Blocks.grass, enderman.getCarriedBlock());
        assertTrue(((EnderMan) enderman.mcc$entity).getCarriedBlock().is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK));
        tag.setShort("carried", (short) 0);
        EntityEnderman empty = made(tag);
        assertNull(((EnderMan) empty.mcc$entity).getCarriedBlock());
    }

    @Test
    void theAngryOnes() {
        var pig = named("PigZombie");
        pig.setShort("Anger", (short) 321);
        EntityPigZombie pigman = made(pig);
        assertEquals(321, ((ZombifiedPiglin) pigman.mcc$entity).getRemainingPersistentAngerTime());
        var own = named("Wolf");
        own.setBoolean("Angry", true);
        own.setByte("CollarColor", (byte) 3);
        EntityWolf wolf = made(own);
        assertTrue(((Wolf) wolf.mcc$entity).isAngry());
        assertEquals(3, wolf.getCollarColor());
    }

    /** What hangs and stands in a building beside its animals. */
    @Test
    void aFrameAndACart() {
        var hung = new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItemFrame(new OwnWorld1710.Building(), 4, 70, -3, 1);
        hung.setDisplayedItem(new ItemStack(Items.diamond));
        hung.setItemRotation(3);
        var frame = back(hung);
        assertEquals(EntityType.ITEM_FRAME, frame.mcc$entity.getType());
        assertSame(Items.diamond, frame.getDisplayedItem().getItem());
        assertEquals(3, frame.getRotation());
        assertEquals(1, legacyconnector.v1_7_10.net.minecraft.entity.EntityHanging.mcc$get$hangingDirection(frame));
        var loaded = new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecartChest(new OwnWorld1710.Building());
        loaded.setInventorySlotContents(26, new ItemStack(Items.stick, 9));
        var cart = back(loaded);
        assertEquals(EntityType.CHEST_MINECART, cart.mcc$entity.getType());
        assertEquals(9, ItemStack.mcc$get$stackSize(cart.getStackInSlot(26)));
    }

    /** Today's save has both names where a mod asked for it: the present one counts. */
    @Test
    void whatWasSavedTodayCounts() {
        var tag = named("PigZombie");
        tag.setShort("Anger", (short) 321);
        tag.setInteger("AngerTime", 12);
        EntityPigZombie pigman = made(tag);
        assertEquals(12, ((ZombifiedPiglin) pigman.mcc$entity).getRemainingPersistentAngerTime());
        var villager = named("Villager");
        villager.setInteger("Profession", 1);
        var data = new NBTTagCompound();
        data.setString("profession", "minecraft:cleric");
        data.setString("type", "minecraft:plains");
        data.setInteger("level", 2);
        villager.setTag("VillagerData", data);
        Entity cleric = made(villager);
        assertEquals(VillagerProfession.CLERIC, ((Villager) cleric.mcc$entity).getVillagerData().getProfession());
    }

    /** As soul vials, safari nets and lassos do it: the mob's save with its old name as the id. */
    private static NBTTagCompound caught(Entity mob) {
        var tag = new NBTTagCompound();
        mob.writeToNBT(tag);
        tag.setString("id", EntityList.getEntityString(mob));
        return tag;
    }

    /** The same by the layer's builds up to 0.6.3, which did not note the kind. */
    private static NBTTagCompound caughtBefore(Entity mob) {
        var tag = caught(mob);
        org.kylebeep.legacyconnector.core.entity.SavedKind.forget(tag.mcc$modern());
        var written = tag.mcc$modern().getCompound("LegacyConnectorOld");
        for (String key : new java.util.ArrayList<>(written.getAllKeys())) { // nor the old keys of a kind, only those every mob has
            if (java.util.Set.of("HealF", "AttackTime", "Attributes", "ActiveEffects", "Equipment", "DropChances", "Leash", "Leashed").contains(key)) continue;
            tag.removeTag(key);
            written.remove(key);
        }
        return tag;
    }

    @Test
    void aCaughtDonkeyHasItsChestAndOwner() throws Exception {
        EntityHorse donkey = made(named("minecraft:donkey"));
        var wild = assertInstanceOf(AbstractChestedHorse.class, donkey.mcc$entity);
        wild.setTamed(true);
        wild.setOwnerUUID(java.util.UUID.fromString(OWNER));
        assertTrue(wild.getSlot(499).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHEST)));
        assertTrue(wild.getSlot(400).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SADDLE)));
        assertTrue(wild.getSlot(500).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 5)));
        for (var tag : new NBTTagCompound[] {caught(donkey), caughtBefore(donkey)}) {
            assertEquals("EntityHorse", tag.getString("id"));
            var modern = assertInstanceOf(AbstractChestedHorse.class, made(tag).mcc$entity);
            assertEquals(EntityType.DONKEY, modern.getType());
            assertTrue(modern.isTamed());
            assertEquals(OWNER, String.valueOf(modern.getOwnerUUID()));
            assertTrue(modern.isSaddled());
            assertTrue(modern.hasChest());
            assertEquals(5, modern.getSlot(500).get().getCount());
        }
    }

    @Test
    void whatWasCaughtBeforeIsToldByItsKeys() {
        var as = new java.util.LinkedHashMap<String, String>();
        for (String same : new String[] {"horse", "donkey", "skeleton_horse", "zombie_horse", "llama", "trader_llama", "camel", "zombie", "zombie_villager", "skeleton",
                "stray", "bogged", "wither_skeleton", "ocelot", "cat", "squid", "glow_squid"}) as.put(same, same);
        as.put("mule", "donkey"); // the same save
        as.put("husk", "zombie");
        var wrong = new java.util.ArrayList<String>();
        as.forEach((kind, expected) -> {
            Entity mob = made(named("minecraft:" + kind));
            String now = made(caught(mob)).mcc$entity.getType().toShortString(), before = made(caughtBefore(mob)).mcc$entity.getType().toShortString();
            if (!now.equals(kind) || !before.equals(expected)) wrong.add(kind + ": now " + now + ", caught before " + before);
        });
        assertEquals(java.util.List.of(), wrong);
    }

    @Test
    void aTagOf1710ItselfIsNotGuessed() {
        var old = named("EntityHorse");
        old.setInteger("Temper", 3);
        assertEquals(EntityType.HORSE, made(old).mcc$entity.getType());
        assertEquals(EntityType.SKELETON, made(named("Skeleton")).mcc$entity.getType());
    }

    /** As Schematica saves a building: today's save, made again in the mod's own world and saved from there; then put down from that. */
    private net.minecraft.world.entity.Entity copied(String today) throws Exception {
        var mob = made(new NBTTagCompound(net.minecraft.nbt.TagParser.parseTag(today)));
        var saved = new NBTTagCompound();
        assertTrue(mob.writeToNBTOptional(saved));
        // writeToNBTOptional names it by today's id; most mods put the old name in themselves
        var byId = EntityList.createEntityFromNBT(saved, new OwnWorld1710.Building());
        assertNotNull(byId, today);
        saved.setString("id", EntityList.getEntityString(mob));
        var own = EntityList.createEntityFromNBT(saved, new OwnWorld1710.Building());
        assertNotNull(own, saved.getString("id"));
        assertSame(own.getClass(), byId.getClass());
        return back(own).mcc$entity;
    }

    @Test
    void aBuildingsDonkeyHasItsChestAndOwner() throws Exception {
        for (String kind : new String[] {"donkey", "mule"}) {
            var modern = assertInstanceOf(AbstractChestedHorse.class, copied("{id:\"minecraft:" + kind + "\",Tame:1b,Temper:40,Owner:[I;1,2,3,4],ChestedHorse:1b,"
                    + "SaddleItem:{id:\"minecraft:saddle\",count:1},Items:[{Slot:0b,id:\"minecraft:diamond\",count:5},{Slot:14b,id:\"minecraft:stick\",count:7}]}"));
            assertEquals(kind, modern.getType().toShortString());
            assertTrue(modern.isTamed());
            assertEquals(40, modern.getTemper());
            assertEquals("00000001-0000-0002-0000-000300000004", String.valueOf(modern.getOwnerUUID()));
            assertTrue(modern.isSaddled());
            assertTrue(modern.hasChest());
            assertEquals(5, modern.getInventory().getItem(1).getCount());
            assertEquals(7, modern.getInventory().getItem(15).getCount());
        }
    }

    @Test
    void aBuildingsHorseHasItsArmour() throws Exception {
        var modern = assertInstanceOf(net.minecraft.world.entity.animal.horse.Horse.class,
                copied("{id:\"minecraft:horse\",Tame:1b,Variant:515,body_armor_item:{id:\"minecraft:iron_horse_armor\",count:1}}"));
        assertEquals(515, modern.getVariant().getId() | modern.getMarkings().getId() << 8);
        assertSame(net.minecraft.world.item.Items.IRON_HORSE_ARMOR, modern.getBodyArmorItem().getItem());
    }

    @Test
    void aBuildingsOtherMobsAreWhatTheyWere() throws Exception {
        assertEquals(EntityType.ZOMBIE_VILLAGER, copied("{id:\"minecraft:zombie_villager\"}").getType());
        // those of today keep their kind through a world that knows only the old ones
        for (EntityType<?> kind : new EntityType<?>[] {EntityType.HUSK, EntityType.DROWNED, EntityType.STRAY, EntityType.BOGGED, EntityType.ZOMBIE, EntityType.SKELETON}) {
            var mob = (net.minecraft.world.entity.LivingEntity) copied("{id:\"" + EntityType.getKey(kind) + "\",Health:7f}");
            assertEquals(kind, mob.getType());
            assertEquals(7.0F, mob.getHealth());
        }
        var guard = assertInstanceOf(net.minecraft.world.entity.monster.Zombie.class, copied("{id:\"minecraft:zombie\",Health:25f,attributes:[{id:\"minecraft:generic.max_health\",base:30.0d}],"
                + "ArmorItems:[{},{},{},{id:\"minecraft:iron_helmet\",count:1}],HandItems:[{id:\"minecraft:iron_sword\",count:1},{}],ArmorDropChances:[0.085f,0.085f,0.085f,0.5f],"
                + "PersistenceRequired:1b,active_effects:[{id:\"minecraft:speed\",amplifier:1b,duration:600}]}"));
        assertSame(net.minecraft.world.item.Items.IRON_HELMET, guard.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).getItem());
        assertSame(net.minecraft.world.item.Items.IRON_SWORD, guard.getMainHandItem().getItem());
        assertEquals(1, guard.getEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED).getAmplifier());
        assertEquals(30.0F, guard.getMaxHealth());
        assertEquals(25.0F, guard.getHealth());
        assertTrue(guard.isPersistenceRequired());
        var again = new net.minecraft.nbt.CompoundTag();
        guard.saveWithoutId(again);
        assertEquals(0.5F, again.getList("ArmorDropChances", 5).getFloat(3));
        assertEquals(EntityType.WITHER_SKELETON, copied("{id:\"minecraft:wither_skeleton\"}").getType());
        var wolf = assertInstanceOf(net.minecraft.world.entity.animal.Wolf.class, copied("{id:\"minecraft:wolf\",Owner:[I;1,2,3,4],CollarColor:11b,Sitting:1b}"));
        assertEquals("00000001-0000-0002-0000-000300000004", String.valueOf(wolf.getOwnerUUID()));
        assertEquals(net.minecraft.world.item.DyeColor.BLUE, wolf.getCollarColor());
        assertTrue(wolf.isOrderedToSit());
        var piglin = assertInstanceOf(net.minecraft.world.entity.monster.ZombifiedPiglin.class, copied("{id:\"minecraft:zombified_piglin\",AngerTime:300}"));
        assertEquals(300, piglin.getRemainingPersistentAngerTime());
        var enderman = assertInstanceOf(net.minecraft.world.entity.monster.EnderMan.class, copied("{id:\"minecraft:enderman\",carriedBlockState:{Name:\"minecraft:grass_block\"}}"));
        assertTrue(enderman.getCarriedBlock() != null && enderman.getCarriedBlock().is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK));
        var villager = assertInstanceOf(net.minecraft.world.entity.npc.Villager.class,
                copied("{id:\"minecraft:villager\",VillagerData:{profession:\"minecraft:cleric\",level:1,type:\"minecraft:plains\"}}"));
        assertEquals(net.minecraft.world.entity.npc.VillagerProfession.CLERIC, villager.getVillagerData().getProfession());
    }

    /** Every kind 1.7.10 had: the game's own one answers by the old name, and a mod's own world has it too. A dropped item is one of today's everywhere. */
    @Test
    void everyKindHasItsNameAndIsInAModsOwnWorld() {
        var wrong = new java.util.ArrayList<String>();
        int seen = 0;
        for (String name : new java.util.TreeSet<>(EntityList.func_151515_b())) {
            var cls = (Class<?>) EntityList.stringToClassMapping.get(name);
            if (!cls.getName().startsWith("legacyconnector.v1_7_10.net.minecraft.")) continue;
            seen++;
            var game = EntityList.createEntityByName(name, world);
            if (game == null) wrong.add(name + ": none in the game's world");
            else if (!name.equals(EntityList.getEntityString(game))) wrong.add(name + ": called " + EntityList.getEntityString(game));
            var own = EntityList.createEntityByName(name, new OwnWorld1710.Building());
            if (own == null) wrong.add(name + ": none in a mod's own world");
            else if (own.mcc$entity != null && !name.equals("Item")) wrong.add(name + ": one of the game's in a mod's own world");
        }
        assertTrue(seen > 40, "kinds: " + seen);
        assertEquals(java.util.List.of(), wrong);
    }

    @Test
    void oneWithoutANameIsNotReportedAsBroken() {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("CustomName", "");
        tag.putBoolean("CustomNameVisible", false);
        var present = org.kylebeep.legacyconnector.core.SavedName.present(tag, world.mcc$fullLevel().registryAccess());
        assertFalse(present.contains("CustomName"));
        assertTrue(present.contains("CustomNameVisible"));
        assertTrue(tag.contains("CustomName"), "the mod's own tag stays");
    }

    /** The old keys are beside today's for mods to read, and the game's own mob is made from today's. */
    @Test
    void aModFindsTheOldKeysOfTheGamesMob() throws Exception {
        var donkey = made(new NBTTagCompound(net.minecraft.nbt.TagParser.parseTag("{id:\"minecraft:donkey\",Owner:[I;1,2,3,4]}")));
        var tag = new NBTTagCompound();
        donkey.writeToNBT(tag);
        assertEquals(1, tag.getInteger("Type"));
        assertEquals("00000001-0000-0002-0000-000300000004", tag.getString("OwnerUUID"));
        var present = Entity.mcc$present(tag.mcc$modern(), null);
        assertFalse(present.contains("Type"));
        assertFalse(present.contains("OwnerUUID"));
    }
}
