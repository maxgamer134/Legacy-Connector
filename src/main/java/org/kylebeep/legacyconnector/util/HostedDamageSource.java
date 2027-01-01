package org.kylebeep.legacyconnector.util;

import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The modern form of a damage source a 1.7.10 or 1.12.2 mod made itself. Both versions' {@code EntityLivingBase.attackEntityFrom} threw the victim back only
 * when there was an attacker, away from the attacker, whatever the damage was; 1.21.1 throws back for every type outside the tag {@code no_knockback}, a falling
 * anvil's without an attacker too, in a random direction. 1.13.2 to 1.20.1 have the same rule in {@code DamageRules1201}, which gives the direction for these as well.
 */
public class HostedDamageSource extends DamageSource {
    public HostedDamageSource(Holder<DamageType> type, @Nullable Entity direct, @Nullable Entity attacker, @Nullable Vec3 position) {
        super(type, direct, attacker, position);
    }

    @Override
    public boolean is(TagKey<DamageType> tag) {
        return tag == DamageTypeTags.NO_KNOCKBACK ? getEntity() == null : super.is(tag);
    }

    /** Whether 1.21.1 throws the victim of this source back just as the old rule does. */
    public static boolean throwsBackAlike(DamageSource source) {
        Entity attacker = source.getEntity();
        return source.is(DamageTypeTags.NO_KNOCKBACK) == (attacker == null) && (attacker == null || attacker == source.getDirectEntity());
    }
}
