package legacyconnector.v1_7_10.baubles.common.network;

import io.netty.buffer.ByteBuf;
import java.io.IOException;
import legacyconnector.v1_7_10.baubles.api.BaublesApi;
import legacyconnector.v1_7_10.baubles.common.lib.PlayerHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessage;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.simpleimpl.MessageContext;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * Baubles' "this slot of this player now holds that" message (server to client): mods send it after they changed a worn bauble's NBT. Read from
 * the player's slot when made, written to the same slot of the client's copy of that player.
 */
public class PacketSyncBauble implements IMessage, IMessageHandler<PacketSyncBauble, IMessage> {
    int slot;
    int playerId;
    ItemStack bauble;

    public PacketSyncBauble() {
    }

    public PacketSyncBauble(EntityPlayer player, int slot) {
        this.slot = slot;
        this.bauble = PlayerHandler.getPlayerBaubles(player).getStackInSlot(slot);
        this.playerId = player.getEntityId();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeByte(slot);
        buffer.writeInt(playerId);
        try {
            new PacketBuffer(buffer).writeItemStackToBuffer(bauble);
        } catch (IOException e) {
            // as in Baubles: the slot reads as empty
        }
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        slot = buffer.readByte();
        playerId = buffer.readInt();
        try {
            bauble = new PacketBuffer(buffer).readItemStackFromBuffer();
        } catch (IOException e) {
            // as in Baubles: the slot reads as empty
        }
    }

    @Override
    public IMessage onMessage(PacketSyncBauble message, MessageContext ctx) {
        EntityPlayer player = Client.player(message.playerId);
        IInventory baubles = player == null ? null : BaublesApi.getBaubles(player);
        // the slot is written without equip or unequip calls, as Baubles wrote its array (Curios makes those on the server only)
        if (baubles != null && message.slot >= 0 && message.slot < baubles.getSizeInventory()) baubles.setInventorySlotContents(message.slot, message.bauble);
        return null;
    }

    /** Apart, so that a server never loads the client's classes. */
    private static final class Client {
        static EntityPlayer player(int id) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            var entity = level == null ? null : level.getEntity(id);
            return entity != null && EntityBridge.wrap(entity) instanceof EntityPlayer p ? p : null;
        }
    }
}
