package org.kylebeep.legacyconnector.core;

import net.minecraft.core.Holder;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Damage an old mod made absolute ({@code setDamageIsAbsolute}): neither the Resistance effect nor an enchantment lowers it. The game says that with a tag of the
 * damage's type, which the source shares with others.
 */
public final class AbsoluteDamage extends DamageSource {
    public AbsoluteDamage(Holder<DamageType> type, Entity direct, Entity attacker, Vec3 position) {
        super(type, direct, attacker, position);
    }

    @Override
    public boolean is(TagKey<DamageType> tag) {
        return lowersNothing(tag) || super.is(tag);
    }

    /** Whether this is the tag of the types that effects and enchantments do not lower. */
    public static boolean lowersNothing(TagKey<DamageType> tag) {
        return tag == DamageTypeTags.BYPASSES_EFFECTS;
    }
}
