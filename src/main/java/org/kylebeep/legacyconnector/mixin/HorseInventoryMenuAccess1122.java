package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.inventory.HorseInventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What the 1.12.2 view of the menu reads from it. */
@Mixin(HorseInventoryMenu.class)
public interface HorseInventoryMenuAccess1122 {
    @Accessor("horse")
    AbstractHorse legacyconnector$horse();
}
