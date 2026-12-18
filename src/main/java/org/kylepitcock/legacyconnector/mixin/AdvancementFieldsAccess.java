package org.kylepitcock.legacyconnector.mixin;

import java.util.Map;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.Criterion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 1.20.1 and older advancements were mutable objects: {@code Advancement.criteria} and {@code requirements} were access-transformed fields, and mods
 * changed a loaded advancement in place after the advancement manager had built its tree (adding a criterion to a vanilla advancement once advancements
 * load). 1.21.1's {@code Advancement} is a record shared by its holder, the tree's node and every player's progress, so a legacy write of those fields
 * goes through these setters ({@code AdvancementCompat.setCriteria/setRequirements}) and is seen by all of them, as the old in-place write was.
 */
@Mixin(Advancement.class)
public interface AdvancementFieldsAccess {
    @Mutable @Accessor("criteria") void legacyconnector$setCriteria(Map<String, Criterion<?>> criteria);

    @Mutable @Accessor("requirements") void legacyconnector$setRequirements(AdvancementRequirements requirements);
}
