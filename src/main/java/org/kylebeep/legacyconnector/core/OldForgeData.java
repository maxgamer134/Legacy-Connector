package org.kylebeep.legacyconnector.core;

import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Forge up to 1.20.1 saved what mods keep on an entity or block entity ({@code getEntityData}, {@code getPersistentData}) as {@code ForgeData};
 * NeoForge reads only {@code NeoForgeData}, so in an older world it was lost: on players the flags that a book was given once, what survives death
 * ({@code PlayerPersisted}), and whatever mods note on mobs and machines. Read once: what NeoForge saved since wins.
 */
public final class OldForgeData {
    private OldForgeData() {}

    public static void adopt(CompoundTag saved, Supplier<CompoundTag> persistent) {
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(saved, "ForgeData", Tag.TAG_COMPOUND) || org.kylebeep.legacyconnector.core.OldNbt.contains(saved, "NeoForgeData", Tag.TAG_COMPOUND)) return;
        persistent.get().merge(saved.getCompoundOrEmpty("ForgeData").copy());
    }
}
