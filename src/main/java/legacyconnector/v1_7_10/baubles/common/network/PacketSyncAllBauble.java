package legacyconnector.v1_7_10.baubles.common.network;

import io.netty.buffer.ByteBuf;
import java.util.Map;
import java.util.TreeMap;
import legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots;
import legacyconnector.v1_7_10.baubles.common.container.InventoryBaubles;
import legacyconnector.v1_7_10.baubles.common.event.EventHandlerNetwork;
import legacyconnector.v1_7_10.baubles.common.lib.PlayerHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.ByteBufUtils;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessage;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.MessageContext;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.compat.curios.CuriosBaubles;

/** Baubles Expanded's "this player wears all of this" message (server to client). The client puts nothing on for it, each bauble hears {@code onPlayerLoad}. */
public class PacketSyncAllBauble implements IMessage, IMessageHandler<PacketSyncAllBauble, IMessage> {
    private int playerId;
    private final Map<Integer, ItemStack> inventory = new TreeMap<>();

    public PacketSyncAllBauble() {
    }

    public PacketSyncAllBauble(EntityPlayer player) {
        playerId = player.getEntityId();
        InventoryBaubles baubles = PlayerHandler.getPlayerBaubles(player);
        for (int i = 0; i < baubles.getSizeInventory(); i++) {
            ItemStack worn = baubles.getStackInSlot(i);
            if (worn != null) inventory.put(i, worn);
        }
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(playerId);
        ByteBufUtils.writeVarInt(buffer, inventory.size(), BaubleExpandedSlots.maxSlotIdBytes);
        inventory.forEach((slot, worn) -> {
            ByteBufUtils.writeVarInt(buffer, slot, BaubleExpandedSlots.maxSlotIdBytes);
            ByteBufUtils.writeItemStack(buffer, worn);
        });
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        playerId = buffer.readInt();
        int size = ByteBufUtils.readVarInt(buffer, BaubleExpandedSlots.maxSlotIdBytes);
        for (int i = 0; i < size; i++) inventory.put(ByteBufUtils.readVarInt(buffer, BaubleExpandedSlots.maxSlotIdBytes), ByteBufUtils.readItemStack(buffer));
    }

    @Override
    public IMessage onMessage(PacketSyncAllBauble message, MessageContext ctx) {
        EntityPlayer player = PacketSyncBauble.Client.player(message.playerId);
        if (player != null) mcc$apply(message, player);
        return null;
    }

    /** All slots first, then the calls: a bauble that counts its like among them finds every one. */
    static void mcc$apply(PacketSyncAllBauble message, EntityPlayer player) {
        CuriosBaubles.all(player, message.inventory);
        message.inventory.values().forEach(worn -> EventHandlerNetwork.mcc$loaded(worn, player));
    }
}
