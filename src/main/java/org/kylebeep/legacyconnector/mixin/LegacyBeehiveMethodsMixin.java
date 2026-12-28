package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 1.20.1's static {@code BeehiveBlockEntity.removeIgnoredBeeTags(CompoundTag)} and {@code setBeeReleaseData(int, Bee)}, put back so legacy injections into
 * them still have a target ({@code E} rows); 1.21.1's {@code Occupant} calls them where it does that work ({@code BeehiveOccupant1201Mixin},
 * {@code Beehive1201}). Applied before mods' mixins (priority).
 */
@Mixin(value = BeehiveBlockEntity.class, priority = 100)
public abstract class LegacyBeehiveMethodsMixin {
    @Shadow
    @Final
    static List<String> IGNORED_BEE_TAGS;

    private static void removeIgnoredBeeTags(CompoundTag tag) {
        for (String s : IGNORED_BEE_TAGS) tag.remove(s);
    }

    /** The age and love time adjustment stays 1.21.1's ({@code Occupant.setBeeReleaseData}); this is the old point legacy code hooked. */
    private static void setBeeReleaseData(int ticksInHive, Bee bee) {
    }
}
