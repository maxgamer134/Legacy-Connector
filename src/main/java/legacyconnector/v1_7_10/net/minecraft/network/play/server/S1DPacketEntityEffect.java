package legacyconnector.v1_7_10.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;

/** Shows a potion effect on an entity (the effect itself is applied by the entity). */
public class S1DPacketEntityEffect extends Packet {
    private int entityId;
    private PotionEffect effect;
    private byte id;
    private byte amplifier;
    private short duration;

    public S1DPacketEntityEffect() {
    }

    public S1DPacketEntityEffect(int entityId, PotionEffect effect) {
        this.entityId = entityId;
        this.effect = effect;
        this.id = (byte) effect.getPotionID();
        this.amplifier = (byte) effect.getAmplifier();
        this.duration = (short) Math.min(effect.getDuration(), 32767);
    }

    @Override
    public void readPacketData(PacketBuffer data) throws IOException {
        entityId = data.readInt();
        id = data.readByte();
        amplifier = data.readByte();
        duration = data.readShort();
        effect = new PotionEffect(id & 255, duration, amplifier);
    }

    @Override
    public void writePacketData(PacketBuffer data) throws IOException {
        data.writeInt(entityId);
        data.writeByte(id);
        data.writeByte(amplifier);
        data.writeShort(duration);
    }

    /** Whether the effect never runs out on the client's display. */
    public boolean func_149429_c() {
        return duration == 32767;
    }

    public int func_149426_d() {
        return entityId;
    }

    public byte func_149427_e() {
        return id;
    }

    public byte func_149428_f() {
        return amplifier;
    }

    public short func_149425_g() {
        return duration;
    }

    @Override
    public void mcc$send(net.minecraft.server.level.ServerPlayer player) {
        var inst = effect == null ? null : effect.mcc$modern();
        if (inst != null) player.connection.send(new net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket(entityId, inst, false));
    }
}
