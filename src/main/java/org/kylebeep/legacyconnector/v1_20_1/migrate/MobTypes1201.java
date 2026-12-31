package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.entity.animal.Turtle;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.horse.SkeletonHorse;
import net.minecraft.world.entity.animal.horse.ZombieHorse;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Zoglin;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_12_2.entity.LivingHost1122;
import org.kylebeep.legacyconnector.v1_20_1.LegacyQueries1201;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost;

/**
 * What a legacy mod's mob got from the game's class it extends, and 1.21.1 asks of its entity type: up to 1.20.1 {@code Zombie.getMobType()} made every zombie
 * undead, {@code Turtle.canBreatheUnderwater()} let every turtle breathe. The classes are those with such an override in 1.16.5 and 1.20.1.
 */
public final class MobTypes1201 {
    private MobTypes1201() {}

    /** {@code getMobType()} of the game's class a mob extends. */
    public static LegacyMobType inherited(LivingEntity mob) {
        if (mob instanceof Zombie || mob instanceof AbstractSkeleton || mob instanceof Phantom || mob instanceof Zoglin || mob instanceof WitherBoss
                || mob instanceof SkeletonHorse || mob instanceof ZombieHorse) return LegacyMobType.UNDEAD;
        if (mob instanceof Spider || mob instanceof Silverfish || mob instanceof Endermite || mob instanceof Bee) return LegacyMobType.ARTHROPOD;
        if (mob instanceof AbstractIllager) return LegacyMobType.ILLAGER;
        if (mob instanceof WaterAnimal || mob instanceof Guardian || mob instanceof Turtle || mob instanceof Axolotl) return LegacyMobType.WATER;
        return LegacyMobType.UNDEFINED;
    }

    /** {@code canBreatheUnderwater()} without an override of its own: undead, and a legacy mod's mob of a class of the game that breathed. */
    public static boolean breathesUnderwater(LivingEntity mob) {
        if (mob instanceof Dolphin) return false;
        if (is(mob, LegacyMobType.UNDEAD)) return true;
        return breathingClass(mob) && ofLegacyMod(mob);
    }

    /** {@code canBreatheUnderwater()} of a mob whose class has no answer of its own: 1.21.1's type tag, or {@link #breathesUnderwater}. */
    public static boolean breathes(LivingEntity mob) {
        return mob.getType().is(EntityTypeTags.CAN_BREATHE_UNDER_WATER) || breathesUnderwater(mob);
    }

    /**
     * The answer for a mob the game calls {@code now} (other mods' hooks included): {@code asked}, what its class says, where that is another than it would
     * have without an override ({@code inherited}).
     */
    public static boolean breathes(boolean now, boolean inherited, boolean asked) {
        return asked != inherited ? asked : now || inherited;
    }

    /** Whose {@code getDeathSound()} is asked at every death ({@link #asksDeathSound}). */
    private static volatile java.util.function.Predicate<LivingEntity> oldMob = mob -> mob instanceof LegacyLivingHost || mob instanceof LivingHost1122 || ofLegacyMod(mob);

    /**
     * Whether {@code LivingEntity.hurt} asks the dying mob for its sound also when it plays none, for a hit within the pause after another: 1.7.10 to 1.20.1
     * asked first and looked at the hit after it, and mods do things in {@code getDeathSound()}. 1.21.1 asks only for a sound it plays.
     */
    public static boolean asksDeathSound(LivingEntity mob) {
        return oldMob.test(mob);
    }

    /** Whether the mob's class is a mod's for 1.13.2 to 1.20.1. */
    public static boolean ofLegacyMod(LivingEntity mob) {
        return DamageRules1201.inPlace(LegacyCallers.writtenFor(mob.getClass()));
    }

    static boolean breathingClass(LivingEntity mob) {
        return mob instanceof Turtle || mob instanceof Guardian || mob instanceof Axolotl || mob instanceof Frog
                || mob instanceof WaterAnimal && !(mob instanceof Dolphin);
    }

    /** {@code entity instanceof LivingEntity && entity.getMobType() == type}. */
    public static boolean is(Entity entity, LegacyMobType type) {
        return entity instanceof LivingEntity living && LegacyQueries1201.legacyMobType(living) == type;
    }

    /** Whether the wither is not hurt by the attacker (undead, and no player, whom {@code WitherBoss.hurt} named apart; its choice of prey did not). */
    public static boolean witherFriend(Entity entity) {
        return !(entity instanceof Player) && is(entity, LegacyMobType.UNDEAD);
    }

    /** A creature of the water, which a pufferfish does not puff up for (1.20.1: but for an axolotl). */
    public static boolean calmsPufferfish(Entity entity) {
        return entity.getType() != EntityType.AXOLOTL && is(entity, LegacyMobType.WATER);
    }
}
