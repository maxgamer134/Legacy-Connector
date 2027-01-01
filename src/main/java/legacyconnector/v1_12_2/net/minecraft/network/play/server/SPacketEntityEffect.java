package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/** A potion effect on an entity. */
public class SPacketEntityEffect implements Packet<INetHandlerPlayClient> {
    private int entityId;
    private byte effectId;
    private byte amplifier;
    private int duration;
    private byte flags;
    /** The effect the packet was made of; null for one that was read. */
    private legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect effect;

    public SPacketEntityEffect() {
    }

    public SPacketEntityEffect(int entityIdIn, legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect effect) {
        this.entityId = entityIdIn;
        this.effect = effect;
        this.effectId = (byte) legacyconnector.v1_12_2.net.minecraft.potion.Potion.getIdFromPotion(effect.getPotion());
        this.amplifier = (byte) effect.getAmplifier();
        this.duration = Math.min(effect.getDuration(), 32767);
        this.flags = (byte) ((effect.getIsAmbient() ? 1 : 0) | (effect.doesShowParticles() ? 2 : 0));
    }

    public int getEntityId() {
        return entityId;
    }

    /** The potion's number cut to one byte, as 1.12.2 sent it (a number over 127 is negative here). */
    public byte getEffectId() {
        return effectId;
    }

    public byte getAmplifier() {
        return amplifier;
    }

    public int getDuration() {
        return duration;
    }

    /** Whether the duration is the longest 1.12.2 sends (shown as endless). */
    public boolean isMaxDuration() {
        return duration == 32767;
    }

    public boolean doesShowParticles() {
        return (flags & 2) == 2;
    }

    public boolean getIsAmbient() {
        return (flags & 1) == 1;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        entityId = buf.readVarInt();
        effectId = buf.readByte();
        amplifier = buf.readByte();
        duration = buf.readVarInt();
        flags = buf.readByte();
        var potion = legacyconnector.v1_12_2.net.minecraft.potion.Potion.getPotionById(effectId & 255);
        effect = potion == null ? null : new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(potion, duration, amplifier, getIsAmbient(), doesShowParticles());
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeVarInt(entityId);
        buf.writeByte(effectId);
        buf.writeByte(amplifier);
        buf.writeVarInt(duration);
        buf.writeByte(flags);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleEntityEffect(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        var modern = effect == null ? null : effect.mcc$toModern();
        return modern == null ? null : new net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket(entityId, modern, false);
    }
}
