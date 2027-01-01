package legacyconnector.v1_7_10.baubles.common.event;

import legacyconnector.v1_7_10.baubles.api.IBauble;
import legacyconnector.v1_7_10.baubles.common.container.InventoryBaubles;
import legacyconnector.v1_7_10.baubles.common.lib.PlayerHandler;
import legacyconnector.v1_7_10.baubles.common.network.PacketHandler;
import legacyconnector.v1_7_10.baubles.common.network.PacketSyncAllBauble;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.compat.curios.CuriosBaubles;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;

/**
 * When Baubles sent what a player wears: everything as he comes in, changes the dimension or is first seen by another player, a slot when it
 * changes. The layer calls these where the channel is open ({@link PacketHandler#mcc$isOpen}), which it only is with Curios.
 */
public class EventHandlerNetwork {
    public static void syncBaubles(EntityPlayer player) {
        InventoryBaubles baubles = PlayerHandler.getPlayerBaubles(player);
        for (int i = 0; i < baubles.getSizeInventory(); i++) baubles.syncSlotToClients(i);
    }

    /** He came in wearing his baubles: that puts none of them on, so {@code onEquipped} is not called for them, on neither side. */
    public static void mcc$cameIn(EntityPlayerMP player) {
        CuriosBaubles.settle(player);
        mcc$sendAll(player, player);
        InventoryBaubles baubles = PlayerHandler.getPlayerBaubles(player);
        for (int i = 0; i < baubles.getSizeInventory(); i++) mcc$loaded(baubles.getStackInSlot(i), player);
    }

    /** {@code to} is told everything {@code wearer} wears. */
    public static void mcc$sendAll(EntityPlayer wearer, EntityPlayerMP to) {
        PacketHandler.INSTANCE.sendTo(new PacketSyncAllBauble(wearer), to);
    }

    /** One bauble that fails does not keep the others from being told. */
    public static void mcc$loaded(ItemStack worn, EntityPlayer player) {
        if (worn == null || !(worn.getItem() instanceof IBauble bauble)) return;
        try {
            bauble.onPlayerLoad(worn, player);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onPlayerLoad", bauble, e, null);
        }
    }
}
