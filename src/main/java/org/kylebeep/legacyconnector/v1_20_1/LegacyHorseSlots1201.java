package org.kylebeep.legacyconnector.v1_20_1;

import net.minecraft.world.SimpleContainer;

/** What {@code AbstractHorseLegacySlotsMixin} adds to every horse for {@link org.kylebeep.legacyconnector.v1_20_1.migrate.HorseInventory1201}. */
public interface LegacyHorseSlots1201 {
    /** The game's own inventory: the saddle, then the chest. */
    SimpleContainer lc$modernInventory();

    void lc$setModernInventory(SimpleContainer inventory);

    /** The inventory with 1.20.1's slots, one per modern inventory; null as long as there is none. */
    SimpleContainer lc$legacyInventory();

    /** 1.20.1's {@code getInventorySize()} as the horse's class overrides it. */
    int lc$legacyInventorySize();

    /** 1.20.1's {@code updateContainerEquipment()}, which a slot access ran after it changed the inventory. */
    void lc$updateContainerEquipment();
}
