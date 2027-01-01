package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;

/**
 * 1.19.2 {@code DamageSource}'s flag fields ({@code bypassArmor}, {@code exhaustion}...) read and written by a mixin's {@code @Shadow} fields (mc-calls.tsv
 * {@code $get$}/{@code $set$} rows; the mixin pass routes the shadow's accesses here). 1.19.4 moved the flags into the damage type and its tags; a source a
 * 1.19.2 mod made is a {@link LegacyDamageSource1192}, which keeps them as fields, so a mixin that copies one source's flags onto another (a library's
 * damage source copy) reads and writes those. A 1.21.1 source answers what its type says (the tag the flag became, its exhaustion and scaling); a flag
 * written to it is kept beside the type ({@link ChangedDamage1192}).
 */
public final class DamageFields1192 {
    private DamageFields1192() {
    }

    private static LegacyDamageSource1192 legacy(DamageSource s) {
        return s instanceof LegacyDamageSource1192 l ? l : null;
    }

    private static boolean tag(DamageSource s, TagKey<DamageType> tag) {
        try {
            return s != null && s.is(tag);
        } catch (RuntimeException e) {
            return false; // no registered type yet
        }
    }

    public static boolean damageHelmet(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.damageHelmet : tag(s, DamageTypeTags.DAMAGES_HELMET);
    }

    public static void damageHelmet(DamageSource s, boolean v) {
        LegacyDamageSource1192 l = legacy(s);
        if (l != null) { l.damageHelmet = v; l.modified = true; }
        else ChangedDamage1192.set(s, ChangedDamage1192.HELMET, v);
    }

    public static boolean bypassArmor(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.bypassArmor : tag(s, DamageTypeTags.BYPASSES_ARMOR);
    }

    public static void bypassArmor(DamageSource s, boolean v) {
        LegacyDamageSource1192 l = legacy(s);
        if (l != null) { l.bypassArmor = v; l.modified = true; }
        else ChangedDamage1192.set(s, ChangedDamage1192.ARMOR, v);
    }

    public static boolean bypassInvul(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.bypassInvul : tag(s, DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    public static void bypassInvul(DamageSource s, boolean v) {
        LegacyDamageSource1192 l = legacy(s);
        if (l != null) { l.bypassInvul = v; l.modified = true; }
        else ChangedDamage1192.set(s, ChangedDamage1192.INVULNERABILITY, v);
    }

    public static boolean bypassMagic(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.bypassMagic : tag(s, DamageTypeTags.BYPASSES_EFFECTS);
    }

    public static void bypassMagic(DamageSource s, boolean v) {
        LegacyDamageSource1192 l = legacy(s);
        if (l != null) { l.bypassMagic = v; l.modified = true; }
        else ChangedDamage1192.set(s, ChangedDamage1192.MAGIC_TOO, v);
    }

    public static boolean bypassEnchantments(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.bypassEnchantments : tag(s, DamageTypeTags.BYPASSES_ENCHANTMENTS);
    }

    public static void bypassEnchantments(DamageSource s, boolean v) {
        LegacyDamageSource1192 l = legacy(s);
        if (l != null) { l.bypassEnchantments = v; l.modified = true; }
        else ChangedDamage1192.set(s, ChangedDamage1192.ENCHANTMENTS, v);
    }

    public static float exhaustion(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.exhaustion : s == null ? 0.1F : s.getFoodExhaustion();
    }

    public static void exhaustion(DamageSource s, float v) {
        LegacyDamageSource1192 l = legacy(s);
        if (l != null) { l.exhaustion = v; l.modified = true; }
    }

    public static boolean isFireSource(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.isFireSource : tag(s, DamageTypeTags.IS_FIRE);
    }

    public static void isFireSource(DamageSource s, boolean v) {
        LegacyDamageSource1192 l = legacy(s);
        if (l != null) { l.isFireSource = v; l.modified = true; }
        else ChangedDamage1192.set(s, ChangedDamage1192.FIRE, v);
    }

    public static boolean isProjectile(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.isProjectile : tag(s, DamageTypeTags.IS_PROJECTILE);
    }

    public static void isProjectile(DamageSource s, boolean v) {
        LegacyDamageSource1192 l = legacy(s);
        if (l != null) { l.isProjectile = v; l.modified = true; }
        else ChangedDamage1192.set(s, ChangedDamage1192.PROJECTILE, v);
    }

    public static boolean scalesWithDifficulty(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.scalesWithDifficulty : s != null && s.scalesWithDifficulty();
    }

    public static void scalesWithDifficulty(DamageSource s, boolean v) {
        LegacyDamageSource1192 l = legacy(s);
        if (l != null) { l.scalesWithDifficulty = v; l.modified = true; }
        else ChangedDamage1192.set(s, ChangedDamage1192.DIFFICULTY, v);
    }

    public static boolean isMagic(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.isMagic : tag(s, DamageTypeTags.WITCH_RESISTANT_TO);
    }

    public static void isMagic(DamageSource s, boolean v) {
        LegacyDamageSource1192 l = legacy(s);
        if (l != null) { l.isMagic = v; l.modified = true; }
        else ChangedDamage1192.set(s, ChangedDamage1192.MAGIC, v);
    }

    public static boolean isExplosion(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.isExplosion : tag(s, DamageTypeTags.IS_EXPLOSION);
    }

    public static void isExplosion(DamageSource s, boolean v) {
        LegacyDamageSource1192 l = legacy(s);
        if (l != null) { l.isExplosion = v; l.modified = true; }
        else ChangedDamage1192.set(s, ChangedDamage1192.EXPLOSION, v);
    }

    public static boolean isFall(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.isFall : tag(s, DamageTypeTags.IS_FALL);
    }

    public static void isFall(DamageSource s, boolean v) {
        LegacyDamageSource1192 l = legacy(s);
        if (l != null) { l.isFall = v; l.modified = true; }
        else ChangedDamage1192.set(s, ChangedDamage1192.FALL, v);
    }

    public static boolean noAggro(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.noAggro : tag(s, DamageTypeTags.NO_ANGER);
    }

    public static void noAggro(DamageSource s, boolean v) {
        LegacyDamageSource1192 l = legacy(s);
        if (l != null) { l.noAggro = v; l.modified = true; }
        else ChangedDamage1192.set(s, ChangedDamage1192.NO_AGGRO, v);
    }
}
