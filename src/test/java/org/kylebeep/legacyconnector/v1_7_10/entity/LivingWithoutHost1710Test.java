package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMob;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.OwnWorld1710;

/** A living thing without an entity of the game: made without a world, or in a world a mod made itself. */
class LivingWithoutHost1710Test {
    private static final UUID RAGE = UUID.fromString("6c1f3c52-6d0c-4f0e-9a51-0d6f5c9d2a11");
    private final Map<Object, Object> before = new HashMap<>();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> types() throws ReflectiveOperationException {
        var field = LegacyHosts.class.getDeclaredField("FALLBACK");
        field.setAccessible(true);
        return (Map<Object, Object>) field.get(null);
    }

    @BeforeEach
    void hosts() throws ReflectiveOperationException {
        before.putAll(types());
        types().putAll(Map.of(LegacyHosts.Kind.ENTITY, EntityType.MARKER, LegacyHosts.Kind.ITEM, EntityType.ITEM, LegacyHosts.Kind.MONSTER, EntityType.ZOMBIE));
    }

    @AfterEach
    void asBefore() throws ReflectiveOperationException {
        types().clear();
        types().putAll(before);
    }

    public static class Ogre extends EntityMob {
        public Ogre(World world) {
            super(world);
        }

        @Override
        public void applyEntityAttributes() {
            super.applyEntityAttributes();
            getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(60);
            getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(9);
            getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.5);
        }
    }

    public static class Coin extends EntityItem {
        public Coin(World world) {
            super(world);
        }
    }

    private static World real() throws Exception {
        return World.mcc$wrap(BlocksLevel.of(Map.of()).withWorldData().withServer());
    }

    private static Ogre equipped() {
        var ogre = new Ogre(null);
        ogre.setLocationAndAngles(40.5, 70, -8.5, 90, 10);
        ogre.setHealth(17);
        ogre.setAbsorptionAmount(3);
        ogre.setCurrentItemOrArmor(0, new ItemStack(Items.iron_sword));
        ogre.setCurrentItemOrArmor(4, new ItemStack(Items.iron_helmet));
        ogre.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 400, 1));
        ogre.getEntityAttribute(SharedMonsterAttributes.attackDamage).applyModifier(new AttributeModifier(RAGE, "rage", 4, 0));
        ogre.setCustomNameTag("Grum");
        ogre.setAlwaysRenderNameTag(true);
        ogre.setCanPickUpLoot(true);
        ogre.enablePersistence();
        return ogre;
    }

    private static void isEquipped(EntityLiving ogre) {
        assertEquals(60, ogre.getMaxHealth());
        assertEquals(17, ogre.getHealth());
        assertEquals(3, ogre.getAbsorptionAmount());
        assertSame(Items.iron_sword, ogre.getHeldItem().getItem());
        assertSame(Items.iron_helmet, ogre.getEquipmentInSlot(4).getItem());
        assertNull(ogre.getEquipmentInSlot(1));
        assertTrue(ogre.isPotionActive(Potion.moveSpeed));
        assertEquals(1, ogre.getActivePotionEffect(Potion.moveSpeed).getAmplifier());
        assertEquals(1, ogre.getActivePotionEffects().size());
        assertEquals(9, ogre.getEntityAttribute(SharedMonsterAttributes.attackDamage).getBaseValue());
        assertEquals(4, ogre.getEntityAttribute(SharedMonsterAttributes.attackDamage).getModifier(RAGE).getAmount());
        assertEquals("Grum", ogre.getCustomNameTag());
        assertTrue(ogre.hasCustomNameTag());
        assertTrue(ogre.getAlwaysRenderNameTag());
        assertTrue(ogre.canPickUpLoot());
        assertTrue(ogre.isNoDespawnRequired());
        assertTrue(ogre.isEntityAlive());
    }

    /** The game's entity has all of it, and the effect changes the speed once. */
    private static void handedOver(Entity ogre) {
        var mob = (Mob) ogre.mcc$entity;
        assertEquals(60, mob.getMaxHealth());
        assertEquals(17, mob.getHealth());
        assertEquals(3, mob.getAbsorptionAmount());
        assertEquals(net.minecraft.world.item.Items.IRON_SWORD, mob.getMainHandItem().getItem());
        assertEquals(net.minecraft.world.item.Items.IRON_HELMET, mob.getItemBySlot(EquipmentSlot.HEAD).getItem());
        assertEquals(1, mob.getEffect(MobEffects.MOVEMENT_SPEED).getAmplifier());
        assertEquals(0.5, mob.getAttributeBaseValue(Attributes.MOVEMENT_SPEED));
        assertEquals(1, mob.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().size());
        assertEquals(0.7, mob.getAttributeValue(Attributes.MOVEMENT_SPEED), 1.0E-6);
        assertEquals("Grum", mob.getCustomName().getString());
        assertTrue(mob.isCustomNameVisible());
        assertTrue(mob.canPickUpLoot());
        assertTrue(mob.isPersistenceRequired());
    }

    @Test
    void itStartsWithFullHealth() {
        var ogre = new Ogre(null);
        assertNull(ogre.mcc$entity);
        assertEquals(60, ogre.getMaxHealth());
        assertEquals(60, ogre.getHealth());
        assertTrue(ogre.isEntityAlive());
        assertNull(ogre.getHeldItem());
        assertEquals("", ogre.getCustomNameTag());
        assertFalse(ogre.hasCustomNameTag());
    }

    @Test
    void itsHealthHasItsLimits() {
        var ogre = new Ogre(null);
        ogre.setHealth(500);
        assertEquals(60, ogre.getHealth());
        ogre.setHealth(10);
        ogre.heal(5);
        assertEquals(15, ogre.getHealth());
        ogre.getDataWatcher().updateObject(6, 8.0F);
        assertEquals(8, ogre.getHealth(), "mods write the slot itself");
        ogre.setHealth(-3);
        assertEquals(0, ogre.getHealth());
        assertFalse(ogre.isEntityAlive());
        ogre.heal(5);
        assertEquals(0, ogre.getHealth(), "the dead do not heal");
    }

    @Test
    void itKeepsWhatItIsGiven() {
        isEquipped(equipped());
    }

    @Test
    void itsEffectsJoinAndEnd() {
        var ogre = new Ogre(null);
        ogre.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 100, 0));
        ogre.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 50, 2));
        assertEquals(1, ogre.getActivePotionEffects().size());
        assertEquals(2, ogre.getActivePotionEffect(Potion.moveSpeed).getAmplifier());
        assertEquals(50, ogre.getActivePotionEffect(Potion.moveSpeed).getDuration());
        ogre.removePotionEffect(Potion.moveSpeed.id);
        assertFalse(ogre.isPotionActive(Potion.moveSpeed));
        ogre.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 100, 0));
        ogre.clearActivePotions();
        assertTrue(ogre.getActivePotionEffects().isEmpty());
    }

    /** With a world on the server's side the effect changes the numbers there too. */
    @Test
    void anEffectChangesItsNumbersInAModsWorld() {
        var ogre = new Ogre(new OwnWorld1710.Building());
        ogre.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 100, 1));
        assertEquals(0.7, ogre.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue(), 1.0E-6);
        ogre.removePotionEffect(Potion.moveSpeed.id);
        assertEquals(0.5, ogre.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue(), 1.0E-6);
    }

    @Test
    void itsSaveHoldsIt() {
        var tag = new NBTTagCompound();
        equipped().writeToNBT(tag);
        var again = new Ogre(new OwnWorld1710.Building()); // only a server's world reads the numbers back
        again.readFromNBT(tag);
        isEquipped(again);
    }

    @Test
    void theGamesEntityGetsIt() throws Exception {
        var ogre = equipped();
        var world = real();
        ogre.setWorld(world);
        assertTrue(world.spawnEntityInWorld(ogre));
        handedOver(ogre);
        isEquipped(ogre);
    }

    /** Out of the real world, into a mod's own and back, as portal code does it. */
    @Test
    void itMovesIntoAModsWorldAndBack() throws Exception {
        try (var events = new org.kylebeep.legacyconnector.GameEvents()) {
            itMoves(events);
        }
    }

    private static void itMoves(org.kylebeep.legacyconnector.GameEvents events) throws Exception {
        var ogre = equipped();
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        events.running(level.getServer()); // what the gear adds is asked of the running game
        var world = World.mcc$wrap(level);
        ogre.setWorld(world);
        assertTrue(world.spawnEntityInWorld(ogre));
        var first = ogre.mcc$entity;
        var id = ogre.getUniqueID();
        world.removeEntity(ogre);
        Entity.mcc$set$isDead(ogre, false);

        var own = new OwnWorld1710.Building();
        own.getChunkProvider().provideChunk(2, -1);
        ogre.setWorld(own);
        assertTrue(own.spawnEntityInWorld(ogre));
        assertNull(ogre.mcc$entity);
        assertSame(own, Entity.mcc$get$worldObj(ogre));
        assertFalse(Entity.mcc$get$isDead(ogre));
        assertEquals(40.5, Entity.mcc$get$posX(ogre));
        assertEquals(-8.5, Entity.mcc$get$posZ(ogre));
        assertEquals(90, Entity.mcc$get$rotationYaw(ogre));
        assertEquals(id, ogre.getUniqueID());
        isEquipped(ogre);
        assertEquals(0.7, ogre.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue(), 1.0E-6);

        own.removeEntity(ogre);
        Entity.mcc$set$isDead(ogre, false);
        var other = real();
        ogre.setWorld(other);
        assertTrue(other.spawnEntityInWorld(ogre));
        assertNotNull(ogre.mcc$entity);
        assertNotSame(first, ogre.mcc$entity);
        assertEquals(id, ogre.mcc$entity.getUUID());
        handedOver(ogre);
        isEquipped(ogre);
    }

    /** 1.7.10 only marked a removed mob dead; a mod that catches one may save it after that. */
    @Test
    void oneAModRemovedKeepsItsEffects() throws Exception {
        try (var events = new org.kylebeep.legacyconnector.GameEvents()) {
            var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
            events.running(level.getServer());
            var world = World.mcc$wrap(level);
            var ogre = equipped();
            ogre.setWorld(world);
            assertTrue(world.spawnEntityInWorld(ogre));
            ogre.setDead();
            assertTrue(ogre.mcc$entity.isRemoved());
            hasItsEffect(ogre);
            var tag = new NBTTagCompound();
            ogre.writeToNBT(tag);
            assertEquals(1, tag.getTagList("ActiveEffects", 10).tagCount());
        }
    }

    private static void hasItsEffect(EntityLiving ogre) {
        assertTrue(ogre.isPotionActive(Potion.moveSpeed));
        assertEquals(1, ogre.getActivePotionEffect(Potion.moveSpeed).getAmplifier());
        assertEquals(1, ogre.getActivePotionEffects().size());
    }

    /** One the real world still has stays there; 1.7.10 had it in both. */
    @Test
    void oneInTheRealWorldStaysThere() throws Exception {
        var ogre = new Ogre(null);
        ogre.setLocationAndAngles(40.5, 70, -8.5, 0, 0);
        var world = real();
        ogre.setWorld(world);
        assertTrue(world.spawnEntityInWorld(ogre));
        var modern = ogre.mcc$entity;
        if (!modern.isAddedToLevel()) modern.onAddedToLevel();
        var own = new OwnWorld1710.Building();
        own.getChunkProvider().provideChunk(2, -1);
        assertTrue(own.spawnEntityInWorld(ogre));
        assertSame(modern, ogre.mcc$entity);
    }

    /** The game's entity holds an item's stack: it goes along, so nothing is lost. */
    @Test
    void anItemKeepsItsStack() throws Exception {
        var world = real();
        var coin = new Coin(null);
        coin.setPosition(40.5, 70, -8.5);
        coin.setWorld(world);
        assertTrue(world.spawnEntityInWorld(coin));
        coin.setEntityItemStack(new ItemStack(Items.diamond, 5));
        world.removeEntity(coin);
        Entity.mcc$set$isDead(coin, false);
        var own = new OwnWorld1710.Building();
        own.getChunkProvider().provideChunk(2, -1);
        assertTrue(own.spawnEntityInWorld(coin));
        assertSame(Items.diamond, coin.getEntityItem().getItem());
        assertEquals(5, ItemStack.mcc$get$stackSize(coin.getEntityItem()));
    }
}
