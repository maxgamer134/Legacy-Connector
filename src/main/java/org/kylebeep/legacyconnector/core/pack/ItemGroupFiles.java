package org.kylebeep.legacyconnector.core.pack;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/** Adds the old mods' item groups for EMI where EMI is there: the pack's class is made of EMI's and is not loaded without it. */
public final class ItemGroupFiles {
    private ItemGroupFiles() {}

    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (ModList.get().isLoaded("emi")) org.kylebeep.legacyconnector.compat.emi.ItemGroupsPack.onAddPackFinders(event);
    }
}
