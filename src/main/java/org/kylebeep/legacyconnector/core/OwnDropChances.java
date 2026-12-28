package org.kylebeep.legacyconnector.core;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;

/**
 * The gear drop chances of a mod's own mob. Mods write them straight into an array of the old mob class, at any time, and the present game has arrays of
 * its own: the old one counts, so the host brings the game's up to it before they are read or saved, and hands back what the game sets.
 */
public final class OwnDropChances {
    /** Marks a save whose chances are the mod's: earlier builds saved the game's own beside them. */
    private static final String MARK = "LegacyConnectorDropChances";
    private static final float DEFAULT = 0.085F;

    private OwnDropChances() {}

    public static void mark(CompoundTag tag) {
        tag.putBoolean(MARK, true);
    }

    /**
     * Whether the chance {@code tag} has for the slot, which the game has read, is the mob's. In a save of an earlier build the usual one says nothing (the
     * mob may have chosen another), any other was set on purpose. A command's tag has no {@code HurtByTimestamp}, which every save has.
     */
    public static boolean counts(CompoundTag tag, EquipmentSlot slot, Mob mob) {
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(tag, slot.getType() == EquipmentSlot.Type.HAND ? "HandDropChances" : "ArmorDropChances", Tag.TAG_LIST)) return false;
        return tag.getBooleanOr(MARK, false) || !tag.contains("HurtByTimestamp") || of(mob, slot) != DEFAULT;
    }

    /** What the game has for a hand or a piece of armour. */
    public static float of(Mob mob, EquipmentSlot slot) {
        return (slot.getType() == EquipmentSlot.Type.HAND ? mob.handDropChances : mob.armorDropChances)[slot.getIndex()];
    }

    /**
     * The chance for the game's roll. It leaves out a slot with exactly 0, before looting counts; the old games added looting to that too. So 0 is the
     * nearest number below it, which without looting never drops either.
     */
    public static float rolled(float chance) {
        return chance == 0.0F ? -Float.MIN_VALUE : chance;
    }

    /**
     * The chance for the roll whether gear drops that a picked up item takes the place of. The old games dropped it for {@code random - 0.1 < chance}, so
     * one time in ten with a chance of 0; the present one takes at least 0 on the left, which is the same for every chance above 0 and never drops at 0. The
     * old roll is made here for those, and the answer is one the game drops for certain or never.
     */
    public static float replaced(float chance, net.minecraft.util.RandomSource random) {
        return chance <= 0.0F && random.nextFloat() - 0.1F < chance ? 2.0F : chance;
    }
}
