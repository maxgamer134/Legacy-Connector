package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityHanging;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItemFrame;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySkeleton;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySlime;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityBat;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySheep;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.client.DrawOnlyEntities;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess;
import org.kylebeep.legacyconnector.v1_7_10.entity.VanillaEntities;

/** Vanilla 1.7.10 entities made without a world, drawn through an entity of the game that shows what the legacy one holds ({@link DrawOnlyEntities}). */
public final class DrawOnly1710 {
    private DrawOnly1710() {}

    /** The game's type for a legacy object of exactly a vanilla class (with the variants 1.7.10 kept in one class), or null for a mod's class. */
    public static EntityType<?> typeOf(Entity legacy) {
        if (legacy instanceof EntitySkeleton s && VanillaEntities.isVanilla(s.getClass())) return s.getSkeletonType() == 1 ? EntityType.WITHER_SKELETON : EntityType.SKELETON;
        if (legacy.getClass() == EntityZombie.class && ((EntityZombie) legacy).isVillager()) return EntityType.ZOMBIE_VILLAGER;
        if (legacy instanceof EntityOcelot o && VanillaEntities.isVanilla(o.getClass()) && o.getTameSkin() > 0) return EntityType.CAT;
        if (legacy instanceof EntityHorse h && VanillaEntities.isVanilla(h.getClass())) {
            return switch (h.getHorseType()) {
                case 1 -> EntityType.DONKEY;
                case 2 -> EntityType.MULE;
                case 3 -> EntityType.ZOMBIE_HORSE;
                case 4 -> EntityType.SKELETON_HORSE;
                default -> EntityType.HORSE;
            };
        }
        if (legacy.getClass() == EntityTNTPrimed.class) return EntityType.TNT;
        if (legacy.getClass() == legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat.class) return EntityType.BOAT;
        if (legacy.getClass() == legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon.class) return EntityType.ENDER_DRAGON;
        return VanillaEntities.typeOf(legacy.getClass());
    }

    /** The entity to draw the legacy one with, or null. */
    public static net.minecraft.world.entity.Entity of(Entity legacy) {
        var e = DrawOnlyEntities.of(legacy, typeOf(legacy));
        if (e == null) return null;
        DrawOnlyEntities.place(e, Entity.mcc$get$posX(legacy), Entity.mcc$get$posY(legacy), Entity.mcc$get$posZ(legacy), Entity.mcc$get$rotationYaw(legacy),
                Entity.mcc$get$prevRotationYaw(legacy), Entity.mcc$get$rotationPitch(legacy), Entity.mcc$get$prevRotationPitch(legacy), Entity.mcc$get$ticksExisted(legacy));
        if (e instanceof LivingEntity l && legacy instanceof EntityLivingBase b) {
            DrawOnlyEntities.turn(l, EntityLivingBase.mcc$get$rotationYawHead(b), EntityLivingBase.mcc$get$prevRotationYawHead(b),
                    EntityLivingBase.mcc$get$renderYawOffset(b), EntityLivingBase.mcc$get$prevRenderYawOffset(b));
        }
        copy(legacy, e);
        return e;
    }

    /** What a renderer shows beyond place and look. */
    static void copy(Entity legacy, net.minecraft.world.entity.Entity e) {
        if (e instanceof AgeableMob a && legacy instanceof EntityAgeable l && a.isBaby() != l.isChild()) a.setBaby(l.isChild());
        if (e instanceof Zombie z && legacy instanceof EntityZombie l && z.isBaby() != l.isChild()) z.setBaby(l.isChild());
        if (e instanceof Slime s && legacy instanceof EntitySlime l && s.getSize() != l.getSlimeSize()) s.setSize(l.getSlimeSize(), false);
        if (e instanceof Sheep s && legacy instanceof EntitySheep l) {
            s.setColor(net.minecraft.world.item.DyeColor.byId(l.getFleeceColor() & 15));
            s.setSheared(l.getSheared());
        }
        if (e instanceof Horse h && legacy instanceof EntityHorse l) ModernAccess.setHorseTypeVariant(h, l.getHorseVariant());
        if (e instanceof net.minecraft.world.entity.ambient.Bat b && legacy instanceof EntityBat l) b.setResting(l.getIsBatHanging());
        if (e instanceof ItemFrame f && legacy instanceof EntityItemFrame l) {
            ModernAccess.setHangingDirection(f, facing(l));
            // only on a change: setting them makes a sound and tells the blocks around
            var shown = ItemStack.mcc$toModern(l.getDisplayedItem());
            if (!net.minecraft.world.item.ItemStack.matches(shown, f.getItem())) f.setItem(shown, false);
            if (f.getRotation() != l.getRotation() * 2) f.setRotation(l.getRotation() * 2);
        }
        if (e instanceof AbstractMinecart c && legacy instanceof EntityMinecart l) {
            if (l.hasDisplayTile()) {
                c.setDisplayBlockState(BlockBridge.toModern(l.getDisplayTile(), l.getDisplayTileData()));
                c.setDisplayOffset(l.getDisplayTileOffset());
            } else if (c.hasCustomDisplay()) {
                c.setCustomDisplay(false);
            }
        }
        if (e instanceof FallingBlockEntity f && legacy instanceof EntityFallingBlock l && l.getBlock() != null) {
            ModernAccess.setFallingBlockState(f, BlockBridge.toModern(l.getBlock(), EntityFallingBlock.mcc$get$metadata(l)));
        }
        if (e instanceof PrimedTnt t && legacy instanceof EntityTNTPrimed l) t.setFuse(EntityTNTPrimed.mcc$get$fuse(l));
        if (e instanceof net.minecraft.world.entity.ExperienceOrb o && legacy instanceof EntityXPOrb l && o.getValue() != l.getXpValue()
                && EntityBridge.wrap(o) instanceof EntityXPOrb view) {
            EntityXPOrb.mcc$set$xpValue(view, l.getXpValue());
        }
    }

    private static Direction facing(EntityHanging l) {
        return Direction.from2DDataValue(EntityHanging.mcc$get$hangingDirection(l));
    }

    /**
     * How far from the point it is drawn at the game's renderer has to draw it. Only an item frame differs: 1.7.10 drew it in the middle of the block before
     * the wall it names, wherever the entity is; the game draws it at the entity, half a block less a frame's thickness from that middle.
     */
    public static Vec3 offset(Entity legacy) {
        if (!(legacy instanceof EntityItemFrame l)) return Vec3.ZERO;
        Direction d = facing(l);
        return new Vec3(EntityHanging.mcc$get$field_146063_b(l) + d.getStepX() + 0.5D - Entity.mcc$get$posX(l) - d.getStepX() * 0.46875D,
                EntityHanging.mcc$get$field_146064_c(l) + 0.5D - Entity.mcc$get$posY(l),
                EntityHanging.mcc$get$field_146062_d(l) + d.getStepZ() + 0.5D - Entity.mcc$get$posZ(l) - d.getStepZ() * 0.46875D);
    }
}
