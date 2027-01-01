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
}
