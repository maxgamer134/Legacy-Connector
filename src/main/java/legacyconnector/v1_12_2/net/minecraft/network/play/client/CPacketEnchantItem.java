package legacyconnector.v1_12_2.net.minecraft.network.play.client;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayServer;

/** A numbered button of an open container (the enchanting table's three; mods use it for their own), sent as the game's button packet. */
public class CPacketEnchantItem implements Packet<INetHandlerPlayServer> {
    private int windowId;
    private int button;

    public CPacketEnchantItem() {
    }

    public CPacketEnchantItem(int windowIdIn, int buttonIn) {
        this.windowId = windowIdIn;
        this.button = buttonIn;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        windowId = buf.readByte();
        button = buf.readByte();
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeByte(windowId);
        buf.writeByte(button);
    }

    @Override
    public void processPacket(INetHandlerPlayServer handler) {
    }

    public int getWindowId() {
        return windowId;
    }

    public int getButton() {
        return button;
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        return new net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket(windowId, button);
    }
}
