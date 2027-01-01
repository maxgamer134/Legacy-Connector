package org.kylebeep.legacyconnector.compat.curios;

import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.event.CurioCanEquipEvent;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

/**
 * What a player wore comes back into the same slot. Baubles read its saved slots without asking a bauble anything; Curios asks each one again whether it
 * may be put on, when a player joins and when one goes on as another object after a death, and puts those that say no into the bag. A bauble may well say no
 * then: one of a kind, a condition that is not met yet, a mod that wrote it into a slot of another kind. A slot that is no longer there is still Curios'
 * affair, which hands the stack back.
 */
final class SavedPlaces {
    private SavedPlaces() {}

    static void listen(Predicate<ItemStack> bauble) {
        NeoForge.EVENT_BUS.addListener((CurioCanEquipEvent e) -> {
            if (!e.getStack().isEmpty() && bauble.test(e.getStack()) && reading(e.getSlotContext())) e.setEquipResult(TriState.TRUE);
        });
    }

    /**
     * Whether Curios is reading the slots of this one now, and has not just been asked about a stack somebody wants to put on: it empties the map of a wearer's
     * slots before it reads them and fills it after the last one.
     */
    static boolean reading(SlotContext ctx) {
        return ctx.entity() != null && CuriosApi.getCuriosInventory(ctx.entity()).map(ICuriosItemHandler::getCurios).filter(slots -> !slots.containsKey(ctx.identifier())).isPresent();
    }
}
