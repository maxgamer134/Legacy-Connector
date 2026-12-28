package org.kylebeep.legacyconnector.v1_19_2.migrate;

import javax.annotation.Nullable;
import net.minecraft.advancements.criterion.DamageSourcePredicate;
import net.minecraft.advancements.criterion.TagPredicate;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;

/**
 * 1.19.2's damage source predicate flags (stage C rows, {@code forward/1.19.2/mc-calls.tsv}): 1.19.4 replaced them with damage type tags, as its own
 * data fixer turned each flag into a tag check. A null flag was unchecked. The builder shapes 1.20.1 still had are in stage D's
 * {@code PredicateBuilders1201}.
 */
public final class PredicateBuilders1192 {
    private PredicateBuilders1192() {
    }

    private static DamageSourcePredicate.Builder flag(DamageSourcePredicate.Builder builder, TagKey<DamageType> tag, @Nullable Boolean value) {
        if (value != null) builder.tag(value ? TagPredicate.is(tag) : TagPredicate.isNot(tag));
        return builder;
    }

    public static DamageSourcePredicate.Builder bypassesArmor(DamageSourcePredicate.Builder b, @Nullable Boolean v) {
        return flag(b, DamageTypeTags.BYPASSES_ARMOR, v);
    }

    public static DamageSourcePredicate.Builder bypassesInvulnerability(DamageSourcePredicate.Builder b, @Nullable Boolean v) {
        return flag(b, DamageTypeTags.BYPASSES_INVULNERABILITY, v);
    }

    public static DamageSourcePredicate.Builder bypassesMagic(DamageSourcePredicate.Builder b, @Nullable Boolean v) {
        return flag(b, DamageTypeTags.BYPASSES_EFFECTS, v);
    }

    public static DamageSourcePredicate.Builder isExplosion(DamageSourcePredicate.Builder b, @Nullable Boolean v) {
        return flag(b, DamageTypeTags.IS_EXPLOSION, v);
    }

    public static DamageSourcePredicate.Builder isFire(DamageSourcePredicate.Builder b, @Nullable Boolean v) {
        return flag(b, DamageTypeTags.IS_FIRE, v);
    }

    public static DamageSourcePredicate.Builder isLightning(DamageSourcePredicate.Builder b, @Nullable Boolean v) {
        return flag(b, DamageTypeTags.IS_LIGHTNING, v);
    }

    /** {@code isMagic}: the data fixer's tag for it is the one witches resist. */
    public static DamageSourcePredicate.Builder isMagic(DamageSourcePredicate.Builder b, @Nullable Boolean v) {
        return flag(b, DamageTypeTags.WITCH_RESISTANT_TO, v);
    }

    public static DamageSourcePredicate.Builder isProjectile(DamageSourcePredicate.Builder b, @Nullable Boolean v) {
        return flag(b, DamageTypeTags.IS_PROJECTILE, v);
    }
}
