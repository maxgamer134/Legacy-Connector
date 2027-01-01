package legacyconnector.v1_7_10.baubles.api;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import org.kylebeep.legacyconnector.compat.curios.CuriosBaubles;

/**
 * Baubles 1.0 entry point, re-implemented on Curios. Only linked when the Curios bridge is active (Curios installed),
 * in which case the legacy Baubles mod is not loaded at all.
 */
public class BaublesApi {
    /**
     * Slots 0 amulet, 1-2 rings, 3 belt - Baubles' layout, backed by the player's Curios slots. The same object at every call, of Baubles' own
     * class, to which mods cast what they get here.
     */
    public static IInventory getBaubles(EntityPlayer player) {
        return player == null ? null : legacyconnector.v1_7_10.baubles.common.lib.PlayerHandler.getPlayerBaubles(player);
    }

    /** The slots themselves, where writing calls no bauble: Curios', or the layer's own without Curios. */
    public static IInventory mcc$slots(EntityPlayer player) {
        var mods = net.neoforged.fml.ModList.get();
        return mods != null && mods.isLoaded("curios")
                ? CuriosBaubles.inventory(player)
                : org.kylebeep.legacyconnector.v1_7_10.bridge.PlainBaubles.of(player);
    }
}
