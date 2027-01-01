package org.kylebeep.legacyconnector.v1_12_2.adapter;

import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The modern damage source made from one of a 1.8.9 to 1.12.2 mod. */
public final class LegacyDamageSource1122 extends DamageSource {
    public LegacyDamageSource1122(Holder<DamageType> type, Entity direct, Entity attacker, Vec3 position) {
        super(type, direct, attacker, position);
    }

    /**
     * Only damage with an attacker threw its victim back, away from that one (EntityLivingBase.attackEntityFrom). Today every damage outside the tag does, in a
     * random direction when nobody did it: a falling anvil, a mod's own poison or electricity.
     */
    @Override
    public boolean is(net.minecraft.tags.TagKey<net.minecraft.world.damagesource.DamageType> tag) {
        return tag == net.minecraft.tags.DamageTypeTags.NO_KNOCKBACK ? getEntity() == null : super.is(tag);
    }
}
