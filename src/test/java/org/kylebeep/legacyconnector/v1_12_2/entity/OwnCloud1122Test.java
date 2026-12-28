package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.WitherSkull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Clouds1122;

/** A 1.12.2 mod's potion cloud, spit and archers do what the classes they extend did, and a mob is told of its effects and fights. */
class OwnCloud1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static BlocksLevel level() throws ReflectiveOperationException {
        return BlocksLevel.of(new HashMap<>(Map.of())).withWorldData().withServer().withDamage();
    }

    private static Clouds1122.Cloud cloud(BlocksLevel level) throws ReflectiveOperationException {
        var cloud = HostedMob1122.thing(Clouds1122.Cloud.class, level);
        cloud.setPosition(0.5, 64, 0.5);
        cloud.addEffect(new PotionEffect(MobEffects.SPEED, 100, 1));
        return cloud;
    }

    private static Clouds1122.Told mob(BlocksLevel level, double x) throws ReflectiveOperationException {
        var mob = HostedMob1122.in(Clouds1122.Told.class, level);
        mob.setPosition(x, 64, 0.5);
        mob.told.clear();
        return mob;
    }

    private static void tick(Entity entity, int age) {
        Entity.mcc$set$ticksExisted(entity, age);
        entity.onUpdate();
    }

    @Test
    void aCloudWaitsAndThenTouchesWhoStandsInIt() throws Exception {
        var level = level();
        var cloud = cloud(level);
        var in = mob(level, 1.5);
        var out = mob(level, 9.5);
        assertEquals(3.0F, cloud.getRadius());
        assertEquals(6.0F, Entity.mcc$get$width(cloud));
        assertEquals(EnumPushReaction.IGNORE, cloud.getPushReaction());
        tick(cloud, 10);
        assertTrue(cloud.shouldIgnoreRadius());
        assertEquals(List.of(), in.told);
        tick(cloud, 20);
        assertFalse(cloud.shouldIgnoreRadius());
        assertEquals(List.of("100x1"), in.told);
        tick(cloud, 25); // not again before the reapplication delay is over
        assertEquals(1, in.told.size());
        tick(cloud, 40);
        assertEquals(2, in.told.size());
        assertEquals(List.of(), out.told);
    }

    @Test
    void itShrinksWithEveryUseUntilItIsGone() throws Exception {
        var level = level();
        var cloud = cloud(level);
        mob(level, 0.5);
        cloud.setRadiusOnUse(-2.0F);
        tick(cloud, 20);
        assertEquals(1.0F, cloud.getRadius());
        assertFalse(Entity.mcc$get$isDead(cloud));
        tick(cloud, 40);
        assertTrue(Entity.mcc$get$isDead(cloud));
    }

    @Test
    void itEndsWithItsTime() throws Exception {
        var cloud = cloud(level());
        cloud.setDuration(50);
        tick(cloud, 69);
        assertFalse(Entity.mcc$get$isDead(cloud));
        tick(cloud, 70);
        assertTrue(Entity.mcc$get$isDead(cloud));
    }

    @Test
    void theClientsSeeItsColourAndSize() throws Exception {
        var cloud = cloud(level());
        assertTrue(cloud.getColor() != 0);
        cloud.setColor(255);
        assertEquals(255, cloud.getColor());
        assertEquals(6, cloud.getDataManager().getAll().size());
    }

    @Test
    void spitFliesAndIsGoneWhereItHits() throws Exception {
        var level = level();
        var hit = mob(level, 2.5);
        var spit = HostedMob1122.thing(Clouds1122.Spit.class, level);
        spit.setPosition(0.5, 65, 0.5);
        Entity.mcc$set$motionX(spit, 1.0);
        spit.onUpdate();
        assertEquals(1.5, Entity.mcc$get$posX(spit), 1e-6);
        assertEquals(0.99, Entity.mcc$get$motionX(spit), 1e-6);
        assertEquals(-0.06, Entity.mcc$get$motionY(spit), 1e-6);
        spit.onUpdate();
        assertEquals(List.of(hit), spit.hits);
        assertTrue(Entity.mcc$get$isDead(spit));
        assertEquals(List.of(), hit.told); // nobody spat it: no damage in anybody's name
    }

    @Test
    void anIllusionerShootsOnce() throws Exception {
        var level = level();
        var archer = HostedMob1122.in(Clouds1122.Illusioner.class, level);
        archer.setPosition(0.5, 64, 0.5);
        var target = mob(level, 8.5);
        HostedMob1122.host(archer).performRangedAttack((net.minecraft.world.entity.LivingEntity) target.mcc$entity, 0.5F);
        assertEquals(List.of(0.5F), archer.drawn);
        assertEquals(1, level.entities.stream().filter(e -> e instanceof AbstractArrow).count());
        var arrow = (EntityArrow) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(level.entities.stream().filter(e -> e instanceof AbstractArrow).findFirst().orElseThrow());
        assertTrue(Entity.mcc$get$motionX(arrow) > 1.0);
    }

    @Test
    void aWitherThrowsOneSkull() throws Exception {
        var level = level();
        var wither = HostedMob1122.in(Clouds1122.Wither.class, level);
        wither.setPosition(0.5, 64, 0.5);
        var target = mob(level, 8.5);
        HostedMob1122.host(wither).performRangedAttack((net.minecraft.world.entity.LivingEntity) target.mcc$entity, 1.0F);
        assertEquals(1, level.entities.stream().filter(e -> e instanceof WitherSkull).count());
    }

    @Test
    void aMobIsToldOfItsEffectsAndFights() throws Exception {
        var mob = mob(level(), 0.5);
        var host = HostedMob1122.host(mob);
        host.tickEffects();
        host.updateInvisibilityStatus();
        host.onEnterCombat();
        host.onLeaveCombat();
        assertEquals("effects", mob.told.get(0));
        assertTrue(mob.told.contains("metadata"), mob.told.toString());
        assertEquals(List.of("fight", "peace"), mob.told.subList(mob.told.size() - 2, mob.told.size()));
    }

    @Test
    void anArmourStandStaysInvisible() throws Exception {
        var stand = HostedMob1122.in(Clouds1122.Stand.class, level());
        stand.setInvisible(true);
        HostedMob1122.host(stand).updateInvisibilityStatus();
        assertTrue(stand.isInvisible());
    }

    @Test
    void bothHandsTakeWhatOneTakes() {
        assertTrue(EntityLiving.isItemStackInSlot(EntityEquipmentSlot.OFFHAND, ItemStack.EMPTY));
        assertTrue(EntityLiving.isItemStackInSlot(EntityEquipmentSlot.MAINHAND, ItemStack.EMPTY));
        assertFalse(EntityLiving.isItemStackInSlot(EntityEquipmentSlot.HEAD, ItemStack.EMPTY));
    }
}
