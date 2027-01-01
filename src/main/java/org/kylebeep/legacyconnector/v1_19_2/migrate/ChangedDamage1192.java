package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;

/**
 * What a mod up to 1.19.2 changed on a damage source of the game ({@code event.getSource().bypassArmor()}). There every source kept such flags itself, and the
 * change counted for the damage being dealt; since 1.19.4 the type's tags say it, for all damage of the type. The source keeps the mod's changes (a mixin
 * makes {@code DamageSource} one of these) and answers the tags that stand for them. Sources the mods made themselves have fields of their own
 * ({@link LegacyDamageSource1192}).
 */
public interface ChangedDamage1192 {
    int ARMOR = 1, HELMET = 2, INVULNERABILITY = 4, MAGIC_TOO = 8, ENCHANTMENTS = 16, FIRE = 32, PROJECTILE = 64, EXPLOSION = 128, NO_AGGRO = 256, DIFFICULTY = 512,
            MAGIC = 1024, FALL = 2048, THORNS = 4096;

    int lc$changed();

    void lc$changed(int flags);

    static DamageSource add(DamageSource source, int flag) {
        set(source, flag, true);
        return source;
    }

    /** Sets the flag, or takes back what a mod set; what the source's type says stays. */
    static void set(DamageSource source, int flag, boolean on) {
        if ((Object) source instanceof ChangedDamage1192 c) c.lc$changed(on ? c.lc$changed() | flag : c.lc$changed() & ~flag);
    }

    static boolean has(DamageSource source, int flag) {
        return (Object) source instanceof ChangedDamage1192 c && (c.lc$changed() & flag) != 0;
    }

    /** Whether a mod gave the source what the tag stands for. */
    static boolean has(DamageSource source, TagKey<DamageType> tag) {
        return (Object) source instanceof ChangedDamage1192 c && c.lc$changed() != 0 && (c.lc$changed() & flag(tag)) != 0;
    }

    private static int flag(TagKey<DamageType> tag) {
        if (tag == DamageTypeTags.BYPASSES_ARMOR || tag == DamageTypeTags.BYPASSES_SHIELD) return ARMOR;
        if (tag == DamageTypeTags.DAMAGES_HELMET) return HELMET;
        if (tag == DamageTypeTags.BYPASSES_INVULNERABILITY) return INVULNERABILITY;
        if (tag == DamageTypeTags.BYPASSES_EFFECTS || tag == DamageTypeTags.BYPASSES_RESISTANCE) return MAGIC_TOO;
        if (tag == DamageTypeTags.BYPASSES_ENCHANTMENTS) return ENCHANTMENTS;
        if (tag == DamageTypeTags.IS_FIRE) return FIRE;
        if (tag == DamageTypeTags.IS_PROJECTILE) return PROJECTILE;
        if (tag == DamageTypeTags.IS_EXPLOSION) return EXPLOSION;
        if (tag == DamageTypeTags.NO_ANGER) return NO_AGGRO;
        if (tag == DamageTypeTags.WITCH_RESISTANT_TO || tag == DamageTypeTags.AVOIDS_GUARDIAN_THORNS) return MAGIC;
        return tag == DamageTypeTags.IS_FALL ? FALL : 0;
    }
}
