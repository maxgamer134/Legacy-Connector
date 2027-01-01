package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityHanging;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityWither;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItemFrame;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecartFurnace;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecartTNT;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityPainting;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCreeper;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityEnderman;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityGhast;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityIronGolem;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySkeleton;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySlime;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityBat;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityChicken;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySheep;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySquid;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityTameable;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityWolf;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityPotion;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityWitherSkull;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.client.DrawOnlyEntities;
import org.kylebeep.legacyconnector.core.LimbSwing;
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
        place(legacy, e);
        if (e instanceof LivingEntity l && legacy instanceof EntityLivingBase b) {
            DrawOnlyEntities.turn(l, EntityLivingBase.mcc$get$rotationYawHead(b), EntityLivingBase.mcc$get$prevRotationYawHead(b),
                    EntityLivingBase.mcc$get$renderYawOffset(b), EntityLivingBase.mcc$get$prevRenderYawOffset(b));
        }
        copy(legacy, e);
        return e;
    }

    static void place(Entity legacy, net.minecraft.world.entity.Entity e) {
        DrawOnlyEntities.place(e, Entity.mcc$get$posX(legacy), Entity.mcc$get$posY(legacy), Entity.mcc$get$posZ(legacy), legacy.mcc$gamesYaw(Entity.mcc$get$rotationYaw(legacy)),
                legacy.mcc$gamesYaw(Entity.mcc$get$prevRotationYaw(legacy)), Entity.mcc$get$rotationPitch(legacy), Entity.mcc$get$prevRotationPitch(legacy), Entity.mcc$get$ticksExisted(legacy));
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
        copyThings(legacy, e);
        copyMobs(legacy, e);
    }

    /** What 1.7.10's renderers of things read besides: read in each of them, for every class {@link VanillaEntities} knows. */
    private static void copyThings(Entity legacy, net.minecraft.world.entity.Entity e) {
        if (e instanceof ThrownPotion p && legacy instanceof EntityPotion l && l.mcc$thrown() != null) {
            var stack = ItemStack.mcc$toModern(l.mcc$thrown());
            if (!net.minecraft.world.item.ItemStack.matches(stack, p.getItem())) p.setItem(stack.copy());
        }
        if (e instanceof WitherSkull s && legacy instanceof EntityWitherSkull l) s.setDangerous(l.isInvulnerable());
        if (e instanceof EndCrystal c && legacy instanceof EntityEnderCrystal l) c.time = EntityEnderCrystal.mcc$get$innerRotation(l);
        if (e instanceof net.minecraft.world.entity.projectile.AbstractArrow a && legacy instanceof EntityArrow l) a.shakeTime = l.arrowShake;
        if (e instanceof net.minecraft.world.entity.ExperienceOrb && legacy instanceof EntityXPOrb l) e.tickCount = EntityXPOrb.mcc$get$xpColor(l); // its colour
        if (e instanceof net.minecraft.world.entity.decoration.Painting && legacy instanceof EntityPainting l && EntityBridge.wrap(e) instanceof EntityPainting view
                && EntityPainting.mcc$get$art(view) != EntityPainting.mcc$get$art(l)) {
            EntityPainting.mcc$set$art(view, EntityPainting.mcc$get$art(l));
        }
        if (e instanceof net.minecraft.world.entity.vehicle.VehicleEntity v) { // how it rocks after a hit
            if (legacy instanceof EntityBoat l) rock(v, l.getTimeSinceHit(), l.getForwardDirection(), l.getDamageTaken());
            if (legacy instanceof EntityMinecart l) rock(v, l.getRollingAmplitude(), l.getRollingDirection(), l.getDamage());
        }
        if (e instanceof net.minecraft.world.entity.vehicle.MinecartFurnace f && legacy instanceof EntityMinecartFurnace) {
            ModernAccess.showBurning(f, (legacy.getDataWatcher().getWatchableObjectByte(16) & 1) != 0);
        }
        if (e instanceof net.minecraft.world.entity.vehicle.MinecartTNT t && legacy instanceof EntityMinecartTNT l) ModernAccess.showFuse(t, l.func_94104_d());
    }

    private static void rock(net.minecraft.world.entity.vehicle.VehicleEntity v, int time, int direction, float damage) {
        v.setHurtTime(time);
        v.setHurtDir(direction);
        v.setDamage(damage);
    }

    /** The same for the mobs. Health, things worn, name and the like are not kept by an old mob without a world, so there is nothing to show of them.
     * A horse cannot be made without a world: 1.7.10's constructor asks it. */
    private static void copyMobs(Entity legacy, net.minecraft.world.entity.Entity e) {
        if (e instanceof LivingEntity m && legacy instanceof EntityLivingBase l) {
            LimbSwing.swing(m, EntityLivingBase.mcc$get$limbSwing(l));
            LimbSwing.amount(m, EntityLivingBase.mcc$get$limbSwingAmount(l));
            LimbSwing.prevAmount(m, EntityLivingBase.mcc$get$prevLimbSwingAmount(l));
        }
        if (e instanceof net.minecraft.world.entity.TamableAnimal t && legacy instanceof EntityTameable l) {
            if (t.isTame() != l.isTamed()) t.setTame(l.isTamed(), false);
            t.setInSittingPose(l.isSitting());
        }
        if (e instanceof net.minecraft.world.entity.animal.Wolf w && legacy instanceof EntityWolf l) {
            w.setRemainingPersistentAngerTime(l.isAngry() ? 1 : 0);
            if (w.getCollarColor().getId() != l.getCollarColor()) ModernAccess.setCollarColor(w, net.minecraft.world.item.DyeColor.byId(l.getCollarColor()));
        }
        if (e instanceof net.minecraft.world.entity.animal.Cat && legacy instanceof EntityOcelot l && EntityBridge.wrap(e) instanceof EntityOcelot view
                && view.getTameSkin() != l.getTameSkin()) {
            view.setTameSkin(l.getTameSkin());
        }
        if (e instanceof net.minecraft.world.entity.animal.Pig p && legacy instanceof EntityPig l && p.isSaddled() != l.getSaddled()) ModernAccess.setSaddled(p, l.getSaddled());
        if (e instanceof net.minecraft.world.entity.npc.Villager && legacy instanceof EntityVillager l && EntityBridge.wrap(e) instanceof EntityVillager view
                && view.getProfession() != l.getProfession()) {
            view.setProfession(l.getProfession());
        }
        if (e instanceof net.minecraft.world.entity.animal.Chicken c && legacy instanceof EntityChicken l) {
            c.flap = l.field_70886_e;
            c.oFlap = l.field_70888_h;
            c.flapSpeed = l.destPos;
            c.oFlapSpeed = l.field_70884_g;
        }
        if (e instanceof net.minecraft.world.entity.animal.Squid s && legacy instanceof EntitySquid l) {
            s.xBodyRot = l.squidPitch;
            s.xBodyRotO = l.prevSquidPitch;
            s.zBodyRot = l.squidYaw;
            s.zBodyRotO = l.prevSquidYaw;
            s.tentacleAngle = l.tentacleAngle;
            s.oldTentacleAngle = l.lastTentacleAngle;
        }
        if (e instanceof Slime s && legacy instanceof EntitySlime l) {
            s.squish = EntitySlime.mcc$get$squishFactor(l);
            s.oSquish = EntitySlime.mcc$get$prevSquishFactor(l);
        }
        if (e instanceof net.minecraft.world.entity.monster.Creeper c && legacy instanceof EntityCreeper l) {
            ModernAccess.showPowered(c, l.getPowered());
            // the flash at the beginning and at the end of this tick
            c.oldSwell = Math.round(l.getCreeperFlashIntensity(0.0F) * (c.maxSwell - 2));
            c.swell = Math.round(l.getCreeperFlashIntensity(1.0F) * (c.maxSwell - 2));
        }
        if (e instanceof net.minecraft.world.entity.monster.EnderMan m && legacy instanceof EntityEnderman l) {
            ModernAccess.showCreepy(m, l.isScreaming());
            var block = l.getCarriedBlock();
            var state = block == null || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.air ? null : BlockBridge.toModern(block, l.getCarryingData());
            if (m.getCarriedBlock() != state) m.setCarriedBlock(state);
        }
        if (e instanceof net.minecraft.world.entity.monster.Ghast g && legacy instanceof EntityGhast l) g.setCharging(l.func_110182_bF());
        if (e instanceof net.minecraft.world.entity.monster.ZombieVillager z && legacy instanceof EntityZombie l) ModernAccess.showConverting(z, l.isConverting());
        if (e instanceof net.minecraft.world.entity.animal.IronGolem g && legacy instanceof EntityIronGolem l) ModernAccess.showArms(g, l.getAttackTimer(), l.getHoldRoseTick());
        if (e instanceof net.minecraft.world.entity.boss.wither.WitherBoss w && legacy instanceof EntityWither l) w.setInvulnerableTicks(l.getInvulTime());
        if (e instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon d && legacy instanceof EntityDragon l) {
            d.flapTime = EntityDragon.mcc$get$animTime(l);
            d.oFlapTime = EntityDragon.mcc$get$prevAnimTime(l);
            d.dragonDeathTime = EntityDragon.mcc$get$deathTicks(l);
            d.posPointer = l.ringBufferIndex;
            for (int i = 0; i < d.positions.length; i++) System.arraycopy(l.ringBuffer[i], 0, d.positions[i], 0, 3);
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
