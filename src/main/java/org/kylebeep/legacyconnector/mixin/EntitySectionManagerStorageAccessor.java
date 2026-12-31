package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.entity.EntityPersistentStorage;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The entities' files of a level ({@code v1_7_10/bridge/EntityLoading}). */
@Mixin(PersistentEntitySectionManager.class)
public interface EntitySectionManagerStorageAccessor {
    @Accessor("permanentStorage")
    EntityPersistentStorage<?> legacyconnector$storage();
}
