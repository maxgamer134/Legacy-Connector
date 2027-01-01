package org.kylebeep.legacyconnector.mixinplugin.late.hurt;

/** What the old mod's hooks of a run do ({@code mixins.OldModMixin}, {@code mixins.OldModPlayerMixin}). */
public final class HurtModes {
    /** Factors by which the hooks change the amount: at the call in {@code hurt}, at the start of {@code actuallyHurt}, after the armor, after the enchantments. */
    public static float call = 1, head = 1, armor = 1, magic = 1;
    /** The amount the mod reads where the hit is recorded. */
    public static float read;

    private HurtModes() {}

    static void reset() {
        call = head = armor = magic = 1;
        read = 0;
    }
}
