package org.kylebeep.legacyconnector.compat.tinkers;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Compat label, keyed by mod id {@code tconstruct}: the {@code Stats} tag of Tinkers' Construct 1.12.2 as a view of the {@code InfiTool} tag of a
 * 1.7.10 tool, on the scale of {@link TinkersStats1710}. {@code InfiTool} is the only place these numbers are kept.
 */
final class ToolStats1710 {
    static final String INFI = "InfiTool";
    static final String STATS = "Stats";

    private ToolStats1710() {}

    /** Makes {@code Stats} say what {@code InfiTool} says. */
    static void show(CompoundTag tag) {
        CompoundTag infi = tag.getCompoundOrEmpty(INFI);
        CompoundTag stats = tag.getCompoundOrEmpty(STATS);
        stats.putInt("Durability", infi.getIntOr("TotalDurability", 0));
        stats.putInt("HarvestLevel", infi.getIntOr("HarvestLevel", 0));
        stats.putFloat("MiningSpeed", infi.getIntOr("MiningSpeed", 0) / 100.0F);
        stats.putFloat("Attack", infi.getIntOr("Attack", 0) * 2.0F);
        stats.putInt("FreeModifiers", infi.getIntOr("Modifiers", 0));
        if (!stats.contains("AttackSpeedMultiplier")) stats.putFloat("AttackSpeedMultiplier", 1.0F); // 1.7.10 has none: it stays here
        if (infi.getBooleanOr("Broken", false)) stats.putBoolean("Broken", true);
        else stats.remove("Broken");
        tag.put(STATS, stats);
    }

    /** Writes what 1.12.2 code changed in {@code Stats} into {@code InfiTool}; numbers that say the same are left alone. */
    static void keep(CompoundTag tag) {
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(tag, INFI, Tag.TAG_COMPOUND) || !org.kylebeep.legacyconnector.core.OldNbt.contains(tag, STATS, Tag.TAG_COMPOUND)) return;
        CompoundTag infi = tag.getCompoundOrEmpty(INFI);
        CompoundTag stats = tag.getCompoundOrEmpty(STATS);
        int total = infi.getIntOr("TotalDurability", 0), wanted = Math.max(1, stats.getIntOr("Durability", 0));
        if (stats.contains("Durability") && wanted != Math.max(1, total)) {
            // 1.7.10's modifiers work the total out again as (base + bonus) * (1 + mod): the difference goes into the bonus
            float mod = Math.max(0.01F, 1.0F + infi.getFloatOr("ModDurability", 0.0F));
            infi.putInt("BonusDurability", infi.getIntOr("BonusDurability", 0) + Math.round((wanted - total) / mod));
            infi.putInt("TotalDurability", wanted);
        }
        if (stats.contains("HarvestLevel")) set(infi, "HarvestLevel", stats.getIntOr("HarvestLevel", 0));
        if (stats.contains("MiningSpeed")) set(infi, "MiningSpeed", Math.round(stats.getFloatOr("MiningSpeed", 0.0F) * 100.0F));
        if (stats.contains("Attack")) set(infi, "Attack", Math.round(stats.getFloatOr("Attack", 0.0F) / 2.0F));
        if (stats.contains("FreeModifiers")) set(infi, "Modifiers", stats.getIntOr("FreeModifiers", 0));
        if (stats.getBooleanOr("Broken", false) != infi.getBooleanOr("Broken", false)) infi.putBoolean("Broken", stats.getBooleanOr("Broken", false));
    }

    private static void set(CompoundTag tag, String key, int value) {
        if (tag.getIntOr(key, 0) != value) tag.putInt(key, value);
    }
}
