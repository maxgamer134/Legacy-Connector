package org.kylebeep.legacyconnector.v1_20_1.migrate;

import javax.annotation.Nullable;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.kylebeep.legacyconnector.util.HostedDamageSource;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_19_2.migrate.ChangedDamage1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyDamageSource1192;

/**
 * What 1.21.1 reads from damage type tags that 1.20.1 did not have, and 1.20.1 and older decided by the source itself. A mod of those versions cannot have put
 * its damage in such a tag, so for its damage the old rule answers (read in {@code LivingEntity.hurt}, {@code PanicGoal.shouldPanic} and {@code ArmorStand.hurt}
 * of 1.16.5 to 1.20.1):
 * <ul>
 * <li>{@code no_knockback}: only damage with an attacker pushed its victim, away from that attacker (1.20.1: not an explosion). Without the tag 1.21.1 pushes for
 * every damage, a bleeding or a radiation too, and in a random direction when nothing says where it came from.</li>
 * <li>{@code panic_causes}: an animal fled from whatever living thing hurt it.</li>
 * <li>{@code can_break_armor_stand}, {@code always_kills_armor_stands}: the message id {@code player}; an arrow.</li>
 * </ul>
 * A tag that does hold the type (a data pack's) counts as well. Damage of the game's and of native mods' types is not touched.
 */
public final class DamageRules1201 {
    private DamageRules1201() {}

    /** Damage a mod up to 1.19.2 made, or damage of a type a legacy mod registered. */
    public static boolean old(DamageSource source) {
        if (source instanceof LegacyDamageSource1192) return true;
        return source.typeHolder().unwrapKey().map(k -> LegacyProblems.isLegacyNamespace(k.location().getNamespace())).orElse(false);
    }

    /**
     * Whether a damage predicate's tag test holds. 1.21.1 tests the source's registered type; a source a mod of 1.19.2 or older made carries its flags itself
     * ({@code setIsFire()}, {@code setExplosion()}, {@code setProjectile()}, {@code bypassInvul()}), and 1.16.5's protection enchantments and damage predicates asked those.
     */
    public static boolean matches(net.minecraft.advancements.critereon.TagPredicate<DamageType> test, DamageSource source, boolean byType) {
        return source instanceof LegacyDamageSource1192 || ChangedDamage1192.has(source, test.tag()) ? source.is(test.tag()) == test.expected() : byType;
    }

    /** {@code source.is(tag)}: the old rule for the four tags, else what the tags say. */
    public static boolean is(DamageSource source, TagKey<DamageType> tag, boolean tagged) {
        if (ChangedDamage1192.has(source, tag)) return true;
        // the game's own keys are interned: four comparisons for every other tag
        if (tag != DamageTypeTags.NO_KNOCKBACK && tag != DamageTypeTags.PANIC_CAUSES && tag != DamageTypeTags.CAN_BREAK_ARMOR_STAND
                && tag != DamageTypeTags.ALWAYS_KILLS_ARMOR_STANDS) return tagged;
        return old(source) ? rule(source, tag, tagged) : tagged;
    }

    static boolean rule(DamageSource source, TagKey<DamageType> tag, boolean tagged) {
        Entity attacker = source.getEntity();
        if (tag == DamageTypeTags.NO_KNOCKBACK) {
            if (attacker == null) return true;
            // up to 1.19.2 the attacker alone decided, also for the message ids that are the game's types now ("magic" with an attacker)
            if (source instanceof LegacyDamageSource1192 l) return tagged && !l.vanillaType();
            return tagged || source.is(DamageTypeTags.IS_EXPLOSION);
        }
        if (tagged) return true;
        if (tag == DamageTypeTags.PANIC_CAUSES) return attacker instanceof LivingEntity && !source.is(DamageTypeTags.NO_ANGER);
        if (tag == DamageTypeTags.CAN_BREAK_ARMOR_STAND) return "player".equals(source.getMsgId());
        return source.getDirectEntity() instanceof AbstractArrow;
    }

    /**
     * Where the push of a hit comes from, as {x, z} seen from the victim: up to 1.20.1 the attacker's place, also for a shot (1.21.1 takes the projectile's
     * flight or the source's position). Null: not such damage, or no attacker.
     */
    @Nullable
    public static double[] pushedFrom(LivingEntity victim, DamageSource source) {
        Entity attacker = source.getEntity();
        if (attacker == null || !(source instanceof HostedDamageSource) && !old(source)) return null;
        double x = attacker.getX() - victim.getX();
        double z = attacker.getZ() - victim.getZ();
        while (x * x + z * z < 1.0E-4D) {
            x = (Math.random() - Math.random()) * 0.01D;
            z = (Math.random() - Math.random()) * 0.01D;
        }
        return new double[]{x, z};
    }

    /**
     * {@code PanicGoal.shouldPanic()} of a legacy mod's mob: hurt by a living thing lately, freezing (since 1.17) or on fire. 1.21.1 asks the last damage alone:
     * a mob that burns without being hurt stays, and one that a cactus or a potion hurt flees. The goals that ask for the environmental causes (the wolf's, the
     * panda's: a mod's mob may extend one) fled from cold and fire alone. Null: a mob of the game or of a native mod, or another tag.
     */
    @Nullable
    public static Boolean panics(PathfinderMob mob, TagKey<DamageType> causes) {
        return panics(mob, causes, LegacyCallers.writtenFor(mob.getClass()));
    }

    @Nullable
    static Boolean panics(PathfinderMob mob, TagKey<DamageType> causes, String version) {
        boolean any = causes == DamageTypeTags.PANIC_CAUSES;
        if (!inPlace(version) || !any && causes != DamageTypeTags.PANIC_ENVIRONMENTAL_CAUSES) return null;
        return any && mob.getLastHurtByMob() != null || !beforeFreezing(version) && mob.isFreezing() || mob.isOnFire();
    }

    /**
     * Whether an item held up blocks by its animation: up to 1.19.2 {@code LivingEntity.isBlocking} asked {@code getUseAnimation(stack) == UseAnim.BLOCK} (Forge
     * 1.19.2 the shield ability as well), since 1.20 the ability alone, which a sword that parries does not name.
     */
    public static boolean blocksByAnimation(ItemStack stack) {
        return blocksByAnimation(stack, LegacyCallers.writtenFor(stack.getItem().getClass()));
    }

    static boolean blocksByAnimation(ItemStack stack, String version) {
        return inPlace(version) && minor(version) < 20 && stack.getItem().getUseAnimation(stack) == UseAnim.BLOCK;
    }

    /** Whether the version is one whose mods run on the game's own classes (1.13.2 to 1.20.1). */
    static boolean inPlace(String version) {
        return minor(version) >= 13;
    }

    static boolean beforeFreezing(String version) {
        return minor(version) < 17;
    }

    static int minor(String version) {
        if (version == null || !version.startsWith("1.")) return 0;
        int end = version.indexOf('.', 2);
        try {
            return Integer.parseInt(end < 0 ? version.substring(2) : version.substring(2, end));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
