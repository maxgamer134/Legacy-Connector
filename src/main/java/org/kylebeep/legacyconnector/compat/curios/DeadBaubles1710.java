package org.kylebeep.legacyconnector.compat.curios;

import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_7_10.baubles.api.IBauble;
import legacyconnector.v1_7_10.baubles.common.container.InventoryBaubles;
import legacyconnector.v1_7_10.baubles.common.lib.PlayerHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerDropsEvent;

/**
 * Baubles' place among the 1.7.10 mods that hear of a player's death: at normal priority and before the mods that came after it, it adds the worn
 * baubles to the drops. Who is asked earlier finds them in their slots, who is asked later among the drops. Free of Curios' classes.
 */
public final class DeadBaubles1710 {
    private final Function<EntityPlayer, Set<Integer>> waiting;

    /** {@code waiting}: the slots to empty, or null for all with a bauble (a mod posted the event itself). */
    DeadBaubles1710(Function<EntityPlayer, Set<Integer>> waiting) {
        this.waiting = waiting;
    }

    @SubscribeEvent
    public void playerDeath(PlayerDropsEvent event) {
        Set<Integer> slots = waiting.apply(event.entityPlayer);
        if (slots != null && slots.isEmpty()) return;
        InventoryBaubles worn = PlayerHandler.getPlayerBaubles(event.entityPlayer);
        worn.mcc$dropAt(event.drops, event.entityPlayer,
                slot -> slots != null ? slots.contains(slot) : worn.stackList[slot].getItem() instanceof IBauble);
    }
}
