package org.kylebeep.legacyconnector.v1_7_10.bridge;

import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.damagesource.DamageContainer;

/**
 * Worn 1.7.10 armor keeps its own damage rule. Forge 1.7.10 took a flat 4% of the damage per armor point from each worn piece
 * ({@code ISpecialArmor.ArmorProperties.ApplyArmor}: pieces add up, 25 points absorb everything, a piece absorbs at most what its durability
 * allows) while the current game caps the armor attribute at 30 and lets big hits through
 * ({@code damage * (1 - clamp(armor - damage / (2 + toughness / 4), armor / 5, 20) / 25)}). A boss hitting for 350 against a set of 42
 * points was survivable in 1.7.10 and kills in one hit under the current formula.
 * <p>
 * The legacy pieces' share is worked out by {@code ApplyArmor} on the incoming damage ({@link EventBridge1710}); this class takes the
 * same pieces out of the current formula, which then only sees the armor the legacy pieces did not bring (a modern piece in a mixed set,
 * modifiers of other mods). Native armor and entities without legacy armor are not touched.
 */
public final class LegacyArmor1710 {
    private LegacyArmor1710() {}

    /** Damage left after plain 1.7.10 armor of {@code points} (the vanilla 1.7.10 rule, {@code EntityLivingBase.applyArmorCalculations}). */
    public static float afterPoints(float damage, int points) {
        return damage * (25 - Math.min(25, Math.max(0, points))) / 25.0F;
    }

    /** The id prefix of the armor modifier a legacy armor item gives its wearer (ItemBridge). */
    private static final String LEGACY_MODIFIER = "legacy_armor_";

    /**
     * Replaces the armor reduction the game is about to compute: the same formula as the game's, with the armor points the legacy pieces
     * bring left out (those were applied by the legacy rule already).
     */
    static void excludeFromModernArmor(DamageContainer container, LivingEntity living) {
        AttributeInstance armor = living.getAttribute(Attributes.ARMOR);
        if (armor == null) return;
        container.addModifier(DamageContainer.Reduction.ARMOR, (c, reduction) -> {
            float damage = c.getNewDamage();
            float points = modernPoints(armor);
            float toughness = (float) living.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
            float left = CombatRules.getDamageAfterAbsorb(living, damage, c.getSource(), points, toughness);
            return damage - left;
        });
    }

    /**
     * The legacy pieces' result applied at the game's armor-reduction stage instead of at the incoming-damage event: the hit keeps its raw
     * amount for the invulnerability bookkeeping ({@code lastHurt}, i-frames), as in 1.7.10 where {@code attackEntityFrom} stored the raw
     * damage before {@code ApplyArmor} ran. A hit the armor absorbs whole still grants its i-frames, hurt animation and knockback.
     *
     * @param legacyLeft damage left after {@code ApplyArmor} for the amount the event carried
     * @param excludeLegacyPoints true when the modern formula must not count the legacy pieces' armor points again
     */
    static void applyLegacyReduction(DamageContainer container, LivingEntity living, float legacyLeft, boolean excludeLegacyPoints) {
        AttributeInstance armor = living.getAttribute(Attributes.ARMOR);
        container.addModifier(DamageContainer.Reduction.ARMOR, (c, reduction) -> {
            float damage = c.getNewDamage();
            float left = Math.max(0.0F, Math.min(damage, legacyLeft));
            if (left <= 0.0F) return damage;
            float points = armor == null ? 0.0F : excludeLegacyPoints ? modernPoints(armor) : (float) armor.getValue();
            float toughness = (float) living.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
            return damage - CombatRules.getDamageAfterAbsorb(living, left, c.getSource(), points, toughness);
        });
    }

    /** The armor attribute's value without the legacy pieces' modifiers, clamped as the attribute itself is. */
    static float modernPoints(AttributeInstance armor) {
        double base = armor.getBaseValue();
        double add = base, mulBase = 0;
        double mulTotal = 1;
        for (AttributeModifier m : armor.getModifiers()) {
            if (m.id().getNamespace().equals("legacyconnector") && m.id().getPath().startsWith(LEGACY_MODIFIER)) continue;
            switch (m.operation()) {
                case ADD_VALUE -> add += m.amount();
                case ADD_MULTIPLIED_BASE -> mulBase += m.amount();
                case ADD_MULTIPLIED_TOTAL -> mulTotal *= 1.0 + m.amount();
            }
        }
        double value = (add + base * mulBase) * mulTotal;
        return (float) Math.max(0.0, Math.min(30.0, value));
    }
}
