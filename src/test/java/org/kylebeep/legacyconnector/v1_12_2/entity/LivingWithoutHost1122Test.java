package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityMob;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.world.World;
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
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import testmod1122.OwnWorld1122;

/** A living thing without an entity of the game: made without a world, or in a world a mod made itself. */
class LivingWithoutHost1122Test {
    private static final UUID RAGE = UUID.fromString("6c1f3c52-6d0c-4f0e-9a51-0d6f5c9d2a11");
    private final Map<Object, Object> before = new HashMap<>();

    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> types() throws ReflectiveOperationException {
        var field = Hosts1122.class.getDeclaredField("FALLBACK");
        field.setAccessible(true);
        return (Map<Object, Object>) field.get(null);
    }

    @BeforeEach
    void hosts() throws ReflectiveOperationException {
        before.putAll(types());
        types().put(Hosts1122.Kind.MONSTER, EntityType.ZOMBIE);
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
            getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(60);
            getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(9);
            getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.5);
        }

        public void health(float value) {
            dataManager.set(EntityLivingBase.HEALTH, value);
        }

        public float health() {
            return dataManager.get(EntityLivingBase.HEALTH);
        }
    }

    private static World real() throws Exception {
        return new World(BlocksLevel.of(Map.of()).withWorldData().withServer()) {};
    }

    private static Ogre equipped() {
        var ogre = new Ogre(null);
        ogre.setLocationAndAngles(40.5, 70, -8.5, 90, 10);
        ogre.setHealth(17);
        ogre.setAbsorptionAmount(3);
        ogre.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        ogre.setItemStackToSlot(EntityEquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        ogre.addPotionEffect(new PotionEffect(MobEffects.SPEED, 400, 1));
        ogre.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).applyModifier(new AttributeModifier(RAGE, "rage", 4, 0));
        ogre.setCustomNameTag("Grum");
        ogre.setAlwaysRenderNameTag(true);
        ogre.setSilent(true);
        ogre.setNoGravity(true);
        ogre.setCanPickUpLoot(true);
        ogre.setLeftHanded(true);
        ogre.enablePersistence();
        return ogre;
    }

    private static void isEquipped(EntityLiving ogre) {
        assertEquals(60, ogre.getMaxHealth());
        assertEquals(17, ogre.getHealth());
        assertEquals(3, ogre.getAbsorptionAmount());
        assertSame(Items.IRON_SWORD, ogre.getHeldItemMainhand().getItem());
        assertSame(Items.IRON_HELMET, ogre.getItemStackFromSlot(EntityEquipmentSlot.HEAD).getItem());
        assertTrue(ogre.getItemStackFromSlot(EntityEquipmentSlot.FEET).isEmpty());
        assertTrue(ogre.isPotionActive(MobEffects.SPEED));
        assertEquals(1, ogre.getActivePotionEffect(MobEffects.SPEED).getAmplifier());
        assertEquals(1, ogre.getActivePotionEffects().size());
        assertEquals(9, ogre.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).getBaseValue());
        assertEquals(4, ogre.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).getModifier(RAGE).getAmount());
        assertEquals("Grum", ogre.getCustomNameTag());
        assertTrue(ogre.hasCustomName());
        assertTrue(ogre.getAlwaysRenderNameTag());
        assertTrue(ogre.isSilent());
        assertTrue(ogre.hasNoGravity());
        assertTrue(ogre.canPickUpLoot());
        assertTrue(ogre.isLeftHanded());
        assertTrue(ogre.isNoDespawnRequired());
        assertTrue(ogre.isEntityAlive());
    }

    /** The game's entity has all of it, and the effect changes the speed once. */
    private static void handedOver(Entity ogre) {
        var mob = (Mob) ogre.mcc$entity;
        assertEquals(new net.minecraft.world.phys.Vec3(40.5, 70, -8.5), mob.position());
        assertEquals(60, mob.getMaxHealth());
        assertEquals(17, mob.getHealth());
        assertEquals(3, mob.getAbsorptionAmount());
        assertEquals(net.minecraft.world.item.Items.IRON_SWORD, mob.getMainHandItem().getItem());
        assertEquals(net.minecraft.world.item.Items.IRON_HELMET, mob.getItemBySlot(EquipmentSlot.HEAD).getItem());
        assertEquals(1, mob.getEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED).getAmplifier());
        assertEquals(0.5, mob.getAttributeBaseValue(Attributes.MOVEMENT_SPEED));
        assertEquals(1, mob.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().size());
        assertEquals(0.7, mob.getAttributeValue(Attributes.MOVEMENT_SPEED), 1.0E-6);
        assertEquals("Grum", mob.getCustomName().getString());
        assertTrue(mob.isCustomNameVisible());
        assertTrue(mob.isSilent());
        assertTrue(mob.isNoGravity());
        assertTrue(mob.canPickUpLoot());
        assertTrue(mob.isLeftHanded());
        assertTrue(mob.isPersistenceRequired());
    }

    @Test
    void itStartsWithFullHealth() {
        var ogre = new Ogre(null);
        assertNull(ogre.mcc$entity);
        assertEquals(60, ogre.getMaxHealth());
        assertEquals(60, ogre.getHealth());
        assertTrue(ogre.isEntityAlive());
        assertTrue(ogre.getHeldItemMainhand().isEmpty());
        assertEquals("", ogre.getCustomNameTag());
        assertFalse(ogre.hasCustomName());
    }

    @Test
    void itsHealthHasItsLimits() {
        var ogre = new Ogre(null);
        ogre.setHealth(500);
        assertEquals(60, ogre.getHealth());
        ogre.setHealth(10);
        ogre.heal(5);
        assertEquals(15, ogre.getHealth());
        ogre.health(8);
        assertEquals(8, ogre.getHealth(), "mods write the value itself");
        assertEquals(8, ogre.health());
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
        ogre.addPotionEffect(new PotionEffect(MobEffects.SPEED, 100, 0));
        ogre.addPotionEffect(new PotionEffect(MobEffects.SPEED, 50, 2));
        assertEquals(1, ogre.getActivePotionEffects().size());
        assertEquals(2, ogre.getActivePotionEffect(MobEffects.SPEED).getAmplifier());
        assertEquals(50, ogre.getActivePotionEffect(MobEffects.SPEED).getDuration());
        ogre.removePotionEffect(MobEffects.SPEED);
        assertFalse(ogre.isPotionActive(MobEffects.SPEED));
        ogre.addPotionEffect(new PotionEffect(MobEffects.SPEED, 100, 0));
        ogre.clearActivePotions();
        assertTrue(ogre.getActivePotionEffects().isEmpty());
    }

    /** With a world on the server's side the effect changes the numbers there too. */
    @Test
    void anEffectChangesItsNumbersInAModsWorld() {
        var ogre = new Ogre(new OwnWorld1122.Building());
        assertNull(ogre.mcc$entity);
        ogre.addPotionEffect(new PotionEffect(MobEffects.SPEED, 100, 1));
        assertEquals(0.7, ogre.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getAttributeValue(), 1.0E-6);
        ogre.removePotionEffect(MobEffects.SPEED);
        assertEquals(0.5, ogre.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getAttributeValue(), 1.0E-6);
    }

    @Test
    void itsSaveHoldsIt() {
        var tag = new NBTTagCompound();
        equipped().writeToNBT(tag);
        var again = new Ogre(new OwnWorld1122.Building()); // only a server's world reads the numbers back
        again.readFromNBT(tag);
        isEquipped(again);
    }

    @Test
    void theGamesEntityGetsIt() throws Exception {
        var ogre = equipped();
        var world = real();
        Entity.mcc$set$world(ogre, world);
        assertTrue(world.spawnEntity(ogre));
        handedOver(ogre);
        isEquipped(ogre);
    }

    /** The layer's own way to spawn one (a child, a dropped thing). */
    @Test
    void theOtherWayIntoTheGameToo() throws Exception {
        var ogre = equipped();
        assertSame(ogre.mcc$entity, null);
        var modern = EntityBridge1122.host(real(), ogre);
        assertSame(modern, ogre.mcc$entity);
        handedOver(ogre);
        isEquipped(ogre);
    }

    /** 1.12 only marked a removed mob dead; a mod that catches one may save it after that. */
    @Test
    void oneAModRemovedKeepsItsEffects() throws Exception {
        keepsItsEffect((world, ogre) -> ogre.setDead());
        keepsItsEffect(World::removeEntity);
        keepsItsEffect(World::removeEntityDangerously);
    }

    private static void keepsItsEffect(java.util.function.BiConsumer<World, Entity> removal) throws Exception {
        var ogre = equipped();
        var world = real();
        Entity.mcc$set$world(ogre, world);
        assertTrue(world.spawnEntity(ogre));
        removal.accept(world, ogre);
        assertTrue(ogre.mcc$entity.isRemoved());
        assertTrue(ogre.isPotionActive(MobEffects.SPEED));
        assertEquals(1, ogre.getActivePotionEffect(MobEffects.SPEED).getAmplifier());
        assertEquals(1, ogre.getActivePotionEffects().size());
    }
}
