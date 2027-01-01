package org.kylebeep.legacyconnector.v1_7_10.adapter;

import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * A modern damage source made from a mod's own legacy damage source (a subclass, or a custom damage type string). It keeps the
 * modern type the layer picked for the damage maths and answers the death message the way the legacy source does
 * ({@code getDeathMessage(victim)}: custom subclasses override it, plain custom types name {@code death.attack.<type>}),
 * and hands the legacy source back to legacy code instead of a re-wrapped copy.
 */
public final class LegacyDamageSource1710 extends DamageSource {
    private final legacyconnector.v1_7_10.net.minecraft.util.DamageSource legacy;

    /** Whether the death message is the legacy source's; a source of the game's own types keeps the game's. */
    private final boolean ownMessage;

    public LegacyDamageSource1710(DamageSource base, legacyconnector.v1_7_10.net.minecraft.util.DamageSource legacy) {
        this(base, legacy, true);
    }

    public LegacyDamageSource1710(DamageSource base, legacyconnector.v1_7_10.net.minecraft.util.DamageSource legacy, boolean ownMessage) {
        super(base.typeHolder(), base.getDirectEntity(), base.getEntity(), base.sourcePositionRaw());
        this.legacy = legacy;
        this.ownMessage = ownMessage;
    }

    public legacyconnector.v1_7_10.net.minecraft.util.DamageSource legacy() {
        return legacy;
    }

    /**
     * Only damage with an attacker threw its victim back, away from that one (EntityLivingBase.attackEntityFrom). Today every damage outside the tag does, in a
     * random direction when nobody did it: a falling anvil, a mod's own poison or electricity.
     */
    @Override
    public boolean is(net.minecraft.tags.TagKey<net.minecraft.world.damagesource.DamageType> tag) {
        return tag == net.minecraft.tags.DamageTypeTags.NO_KNOCKBACK ? getEntity() == null : super.is(tag);
    }

    /** The legacy source's own answer ({@code isDifficultyScaled}), whatever the picked type says: whether a player takes more of it on hard and less on easy. */
    @Override
    public boolean scalesWithDifficulty() {
        try {
            return legacy.isDifficultyScaled();
        } catch (RuntimeException | LinkageError e) {
            // the mod's override failed: the picked type's rule
        }
        return super.scalesWithDifficulty();
    }

    @Override
    public Component getLocalizedDeathMessage(LivingEntity victim) {
        if (!ownMessage) return super.getLocalizedDeathMessage(victim);
        try {
            var victimView = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(victim);
            if (victimView instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase living) {
                var message = legacy.getDeathMessage(living);
                if (message != null) return message.mcc$toModern();
            }
        } catch (RuntimeException | LinkageError e) {
            // the mod's override failed: the modern message of the picked type
        }
        return super.getLocalizedDeathMessage(victim);
    }
}
