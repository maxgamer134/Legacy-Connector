package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderCrystal;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFallingBlock;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityXPOrb;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySlime;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityRabbit;
import legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityPotion;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.projectile.ThrownPotion;
import org.kylebeep.legacyconnector.client.DrawOnlyEntities;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.VanillaEntities1122;
import org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess;

/**
 * Vanilla 1.12.2 entities made without a world that the layer has no port of their renderer for (crystals, orbs, thrown things, bats, guardians, ...), drawn
 * through an entity of the game that shows what the legacy one holds ({@link DrawOnlyEntities}).
 */
public final class DrawOnly1122 {
    private DrawOnly1122() {}

    /**
     * Whether the game's renderer should draw an entity of exactly the vanilla class {@code cls} rather than the port found for it, which is that of
     * {@code portClass}, a superclass: the port draws the superclass (a cow for a mooshroom, a zombie for a pig zombie).
     */
    public static boolean betterThanPort(Class<?> cls, Class<?> portClass) {
        EntityType<?> type = VanillaEntities1122.mcc$modernTypeOf(cls);
        if (type == null || cls == portClass) return false;
        if (portClass == null) return true;
        EntityType<?> port = VanillaEntities1122.mcc$modernTypeOf(portClass);
        // a port of an abstract class serves its subclasses; the skeletons' has one texture
        return port != null || type == EntityType.STRAY || type == EntityType.WITHER_SKELETON;
    }

    /** The entity to draw the legacy one with, or null (a mod's class, or no level open). */
    public static net.minecraft.world.entity.Entity of(Entity legacy) {
        var e = DrawOnlyEntities.of(legacy, VanillaEntities1122.mcc$modernTypeOf(legacy.getClass()));
        if (e == null) return null;
        DrawOnlyEntities.place(e, Entity.mcc$get$posX(legacy), Entity.mcc$get$posY(legacy), Entity.mcc$get$posZ(legacy), Entity.mcc$get$rotationYaw(legacy),
                Entity.mcc$get$prevRotationYaw(legacy), Entity.mcc$get$rotationPitch(legacy), Entity.mcc$get$prevRotationPitch(legacy), Entity.mcc$get$ticksExisted(legacy));
        if (e instanceof LivingEntity l && legacy instanceof EntityLivingBase b) {
            DrawOnlyEntities.turn(l, EntityLivingBase.mcc$get$rotationYawHead(b), EntityLivingBase.mcc$get$prevRotationYawHead(b),
                    EntityLivingBase.mcc$get$renderYawOffset(b), EntityLivingBase.mcc$get$prevRenderYawOffset(b));
        }
        if (e instanceof AgeableMob a && legacy instanceof EntityAgeable l && a.isBaby() != l.isChild()) a.setBaby(l.isChild());
        if (e instanceof Zombie z && legacy instanceof EntityZombie l && z.isBaby() != l.isChild()) z.setBaby(l.isChild());
        if (e instanceof Slime s && legacy instanceof EntitySlime l && s.getSize() != l.getSlimeSize()) s.setSize(l.getSlimeSize(), false);
        if (e instanceof Rabbit r && legacy instanceof EntityRabbit l) r.setVariant(Rabbit.Variant.byId(l.getRabbitType()));
        if (e instanceof EndCrystal c && legacy instanceof EntityEnderCrystal l) c.setShowBottom(l.shouldShowBottom());
        if (e instanceof ThrownPotion p && legacy instanceof EntityPotion l && l.getPotion() != null) p.setItem(Stacks1122.toModern(l.getPotion()));
        if (e instanceof FallingBlockEntity f && legacy instanceof EntityFallingBlock l && l.getBlock() != null) {
            ModernAccess.setFallingBlockState(f, StatesBridge1122.toModern(l.getBlock()));
        }
        if (e instanceof net.minecraft.world.entity.ExperienceOrb o && legacy instanceof EntityXPOrb l && o.getValue() != l.getXpValue()
                && EntityBridge1122.wrap(o) instanceof EntityXPOrb view) {
            EntityXPOrb.mcc$set$xpValue(view, l.getXpValue());
        }
        return e;
    }
}
