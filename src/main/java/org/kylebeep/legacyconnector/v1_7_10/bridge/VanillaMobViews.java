package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityAnimal;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityCow;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityMooshroom;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySheep;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityChicken;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityWolf;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityBat;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityBlaze;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCaveSpider;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCreeper;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityEnderman;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMagmaCube;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMob;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityPigZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySkeleton;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySlime;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySpider;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.spider.CaveSpider;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;

/**
 * Legacy views of modern mobs typed as their 1.7.10 classes: mods test and cast vanilla mobs ({@code instanceof EntityAnimal}
 * to breed them, {@code EntityCreeper} for its state, {@code getEntitiesWithinAABB(EntityMob.class)} to find monsters), which a
 * generic living view never matched. Mobs 1.7.10 had no class for (and modern mods' mobs) get the closest legacy base:
 * any animal is an EntityAnimal, any monster an EntityMob.
 */
public final class VanillaMobViews {
    private VanillaMobViews() {}

    static Entity create(LivingEntity modern) {
        // most specific first (subclasses before their modern parents)
        if (modern instanceof MushroomCow) return new EntityMooshroom(modern);
        if (modern instanceof Cow) return new EntityCow(modern);
        if (modern instanceof Pig) return new EntityPig(modern);
        if (modern instanceof Sheep) return new EntitySheep(modern);
        if (modern instanceof Chicken) return new EntityChicken(modern);
        if (modern instanceof Wolf) return new EntityWolf(modern);
        // 1.7.10's cat was a tamed ocelot
        if (modern instanceof net.minecraft.world.entity.animal.feline.Cat || modern instanceof net.minecraft.world.entity.animal.feline.Ocelot) {
            return new legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot(modern);
        }
        if (modern instanceof AbstractHorse) return new EntityHorse(modern);
        if (modern instanceof Bat) return new EntityBat(modern);
        if (modern instanceof ZombifiedPiglin) return new EntityPigZombie(modern);
        if (modern instanceof Zombie) return new EntityZombie(modern);
        if (modern instanceof AbstractSkeleton) return new EntitySkeleton(modern);
        if (modern instanceof Creeper) return new EntityCreeper(modern);
        if (modern instanceof CaveSpider) return new EntityCaveSpider(modern);
        if (modern instanceof Spider) return new EntitySpider(modern);
        if (modern instanceof EnderMan) return new EntityEnderman(modern);
        if (modern instanceof MagmaCube) return new EntityMagmaCube(modern);
        if (modern instanceof Slime) return new EntitySlime(modern);
        if (modern instanceof Blaze) return new EntityBlaze(modern);
        if (modern instanceof net.minecraft.world.entity.monster.Ghast) return new legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityGhast(modern);
        if (modern instanceof net.minecraft.world.entity.monster.Silverfish) return new legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySilverfish(modern);
        if (modern instanceof net.minecraft.world.entity.monster.Giant) return new legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityGiantZombie(modern);
        if (modern instanceof net.minecraft.world.entity.monster.Witch) return new legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityWitch(modern);
        if (modern instanceof net.minecraft.world.entity.boss.wither.WitherBoss) return new legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityWither(modern);
        if (modern instanceof net.minecraft.world.entity.animal.golem.IronGolem) return new legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityIronGolem(modern);
        if (modern instanceof net.minecraft.world.entity.animal.golem.SnowGolem) return new legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySnowman(modern);
        if (modern instanceof net.minecraft.world.entity.animal.squid.Squid) return new legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySquid(modern);
        if (modern instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) return new legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon(modern);
        return baseView(modern);
    }

    /**
     * The 1.7.10 vanilla class {@link #create} would make a view of (a shim class of the typed chain below), or null for the generic bases: the class a
     * coremod's class swap names for this entity. Same order as {@code create}.
     */
    static Class<?> legacyClass(LivingEntity modern) {
        if (modern instanceof MushroomCow) return EntityMooshroom.class;
        if (modern instanceof Cow) return EntityCow.class;
        if (modern instanceof Pig) return EntityPig.class;
        if (modern instanceof Sheep) return EntitySheep.class;
        if (modern instanceof Chicken) return EntityChicken.class;
        if (modern instanceof Wolf) return EntityWolf.class;
        if (modern instanceof net.minecraft.world.entity.animal.feline.Cat || modern instanceof net.minecraft.world.entity.animal.feline.Ocelot) return legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot.class;
        if (modern instanceof AbstractHorse) return EntityHorse.class;
        if (modern instanceof Bat) return EntityBat.class;
        if (modern instanceof ZombifiedPiglin) return EntityPigZombie.class;
        if (modern instanceof Zombie) return EntityZombie.class;
        if (modern instanceof AbstractSkeleton) return EntitySkeleton.class;
        if (modern instanceof Creeper) return EntityCreeper.class;
        if (modern instanceof CaveSpider) return EntityCaveSpider.class;
        if (modern instanceof Spider) return EntitySpider.class;
        if (modern instanceof EnderMan) return EntityEnderman.class;
        if (modern instanceof MagmaCube) return EntityMagmaCube.class;
        if (modern instanceof Slime) return EntitySlime.class;
        if (modern instanceof Blaze) return EntityBlaze.class;
        if (modern instanceof net.minecraft.world.entity.monster.Ghast) return legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityGhast.class;
        if (modern instanceof net.minecraft.world.entity.monster.Silverfish) return legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySilverfish.class;
        if (modern instanceof net.minecraft.world.entity.monster.Giant) return legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityGiantZombie.class;
        if (modern instanceof net.minecraft.world.entity.monster.Witch) return legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityWitch.class;
        if (modern instanceof net.minecraft.world.entity.boss.wither.WitherBoss) return legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityWither.class;
        if (modern instanceof net.minecraft.world.entity.animal.golem.IronGolem) return legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityIronGolem.class;
        if (modern instanceof net.minecraft.world.entity.animal.golem.SnowGolem) return legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySnowman.class;
        if (modern instanceof net.minecraft.world.entity.animal.squid.Squid) return legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySquid.class;
        if (modern instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) return legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon.class;
        return null;
    }

    /**
     * The closest base class for a mob 1.7.10 had no class of. The game's enemies are IMob whatever they extend (a phantom flies, a hoglin is an animal):
     * mods find what to fight by that interface, not by EntityMob alone.
     */
    private static Entity baseView(LivingEntity modern) {
        boolean enemy = modern instanceof net.minecraft.world.entity.monster.Enemy;
        if (modern instanceof net.minecraft.world.entity.TamableAnimal) return new TameableView(modern);
        if (modern instanceof Animal) return enemy ? new HostileAnimalView(modern) : new AnimalView(modern);
        if (modern instanceof net.minecraft.world.entity.AgeableMob) return new AgeableView(modern);
        if (modern instanceof Monster || enemy && modern instanceof net.minecraft.world.entity.PathfinderMob) return new MobView(modern);
        if (modern instanceof net.minecraft.world.entity.animal.fish.WaterAnimal) return new WaterMobView(modern);
        if (modern instanceof net.minecraft.world.entity.animal.golem.AbstractGolem) return new GolemView(modern);
        if (modern instanceof net.minecraft.world.entity.PathfinderMob) return new CreatureView(modern);
        if (modern instanceof net.minecraft.world.entity.ambient.AmbientCreature) return new AmbientView(modern);
        if (modern instanceof net.minecraft.world.entity.FlyingMob) return enemy ? new HostileFlyingView(modern) : new FlyingView(modern);
        // any other Mob: mods cast the living entity of spawn and AI events to EntityLiving
        if (modern instanceof net.minecraft.world.entity.Mob) return enemy ? new HostileMobView(modern) : new GenericMobView(modern);
        return null;
    }

    /** Any other animal (modern ones 1.7.10 did not have, modern mods' animals). */
    static class AnimalView extends EntityAnimal {
        AnimalView(LivingEntity modern) {
            super(modern);
        }

        @Override
        public EntityAgeable createChild(EntityAgeable mate) {
            return null;
        }
    }

    /** An animal that is an enemy too (the hoglin). */
    static final class HostileAnimalView extends AnimalView implements legacyconnector.v1_7_10.net.minecraft.entity.monster.IMob {
        HostileAnimalView(LivingEntity modern) {
            super(modern);
        }
    }

    /** Any other animal that can be tamed (the parrot). */
    static final class TameableView extends legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityTameable {
        TameableView(LivingEntity modern) {
            super(modern);
        }

        @Override
        public EntityAgeable createChild(EntityAgeable mate) {
            return null;
        }
    }

    /** Any other mob that grows up (the wandering trader, modern mods' villagers). */
    static final class AgeableView extends EntityAgeable {
        AgeableView(LivingEntity modern) {
            super(modern);
        }

        @Override
        public EntityAgeable createChild(EntityAgeable mate) {
            return null;
        }
    }

    /** Any other water mob (fish, dolphins). */
    static final class WaterMobView extends legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityWaterMob {
        WaterMobView(LivingEntity modern) {
            super(modern);
        }
    }

    /** Any other golem. */
    static final class GolemView extends legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityGolem {
        GolemView(LivingEntity modern) {
            super(modern);
        }
    }

    /** Any other mob that finds paths (the allay). */
    static final class CreatureView extends legacyconnector.v1_7_10.net.minecraft.entity.EntityCreature {
        CreatureView(LivingEntity modern) {
            super(modern);
        }
    }

    /** Any other ambient mob. */
    static final class AmbientView extends legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityAmbientCreature {
        AmbientView(LivingEntity modern) {
            super(modern);
        }
    }

    /** Any other flying mob. */
    static class FlyingView extends legacyconnector.v1_7_10.net.minecraft.entity.EntityFlying {
        FlyingView(LivingEntity modern) {
            super(modern);
        }
    }

    /** A flying enemy (the phantom). */
    static final class HostileFlyingView extends FlyingView implements legacyconnector.v1_7_10.net.minecraft.entity.monster.IMob {
        HostileFlyingView(LivingEntity modern) {
            super(modern);
        }
    }

    /** An enemy of no other kind (modern mods' slimes and bosses). */
    static final class HostileMobView extends GenericMobView implements legacyconnector.v1_7_10.net.minecraft.entity.monster.IMob {
        HostileMobView(LivingEntity modern) {
            super(modern);
        }
    }

    /** Any other mob. */
    static class GenericMobView extends legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving {
        GenericMobView(LivingEntity modern) {
            super(modern);
        }
    }

    /** Any other monster. */
    static final class MobView extends EntityMob {
        MobView(LivingEntity modern) {
            super(modern);
        }
    }
}
