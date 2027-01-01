package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.MapMaker;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.19 to 1.20.1's fade data of effects ({@link LegacyFactorData}): an effect with a factory gave each of its instances one, which counted along with the
 * instance, was saved with it and sent to the client. 1.21.1 has a blend of its own instead, a number inside the instance. {@code EffectFactorData1201Mixin}
 * gives the instances their data back. The server's data travels behind 1.21.1's packet of the effect as 1.20.1's packet carried it ({@link #send}), so
 * the client's instance has what a mod gave the server's. In a game without mods of those versions the packet stays as it is, and the client's data
 * (for mods of 1.21.1 there are none) would come from the effect's factory and go on where the instance before it was.
 */
public final class FactorData1201 {
    private FactorData1201() {}

    /** On every {@code MobEffectInstance}. */
    public interface Carrier {
        Optional<LegacyFactorData> legacyconnector$factorData();

        void legacyconnector$factorData(Optional<LegacyFactorData> data);
    }

    /** On {@code ClientboundUpdateMobEffectPacket}: 1.20.1's nullable {@code getFactorData()}. */
    public interface Packet {
        /** The effect's data when the packet was made; null when the sender told nothing about it. */
        Optional<LegacyFactorData> legacyconnector$sentFactorData();
    }

    /** The bit of the packet's flags (1.21.1 uses the lowest four) that says that {@link #send} wrote behind it. */
    public static final int TOLD = 1 << 6;

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/FactorData");
    private static final String KEY = "FactorCalculationData";
    private static final Map<MobEffect, Supplier<?>> FACTORIES = new MapMaker().weakKeys().makeMap();

    static void factory(MobEffect effect, Supplier<?> factory) {
        FACTORIES.put(effect, factory);
    }

    /** {@code MobEffect.createFactorData()}; an effect of the game or of a 1.21.1 mod that blends has data of that length (darkness: 22 ticks in both versions). */
    public static Optional<LegacyFactorData> create(MobEffect effect) {
        Supplier<?> factory = FACTORIES.get(effect);
        if (factory != null) return Optional.ofNullable((LegacyFactorData) factory.get());
        int blend = effect.getBlendDurationTicks();
        return blend > 0 ? Optional.of(new LegacyFactorData(blend)) : Optional.empty();
    }

    /** The state now: the instance counts on in its own object. */
    public static Optional<LegacyFactorData> snapshot(MobEffectInstance effect) {
        return of(effect).map(FactorData1201::copy);
    }

    private static LegacyFactorData copy(LegacyFactorData d) {
        return new LegacyFactorData(d.paddingDuration, d.factorStart, d.factorTarget, d.factorCurrent, d.ticksActive, d.factorPreviousFrame, d.hadEffectLastTick);
    }

    /** What 1.20.1's packet wrote after its flags. */
    public static void send(FriendlyByteBuf buf, Optional<LegacyFactorData> data) {
        buf.writeOptional(data, (b, d) -> {
            b.writeVarInt(d.paddingDuration);
            b.writeFloat(d.factorStart);
            b.writeFloat(d.factorTarget);
            b.writeFloat(d.factorCurrent);
            b.writeVarInt(d.ticksActive);
            b.writeFloat(d.factorPreviousFrame);
            b.writeBoolean(d.hadEffectLastTick);
        });
    }

    public static Optional<LegacyFactorData> receive(FriendlyByteBuf buf) {
        return buf.readOptional(b -> new LegacyFactorData(b.readVarInt(), b.readFloat(), b.readFloat(), b.readFloat(), b.readVarInt(), b.readFloat(), b.readBoolean()));
    }

    /** Client: the instance made for the packet has the data it carried, or none when the server's has none, as in 1.20.1. */
    public static void arrived(MobEffectInstance effect, Object packet) {
        Optional<LegacyFactorData> sent = packet instanceof Packet p ? p.legacyconnector$sentFactorData() : null;
        // a copy: in a game of one's own the packet itself comes over, and each of two listeners would count in the same data
        if (sent != null) give(effect, sent.map(FactorData1201::copy));
    }

    /** {@code ClientboundUpdateMobEffectPacket.getEffectFactorData()}. */
    public static LegacyFactorData ofPacket(ClientboundUpdateMobEffectPacket packet) {
        Optional<LegacyFactorData> sent = (Object) packet instanceof Packet p ? p.legacyconnector$sentFactorData() : null;
        return sent == null ? null : sent.orElse(null);
    }

    static Optional<LegacyFactorData> of(MobEffectInstance effect) {
        return (Object) effect instanceof Carrier c ? c.legacyconnector$factorData() : Optional.empty();
    }

    /** The data a mod gave the constructor. */
    static MobEffectInstance give(MobEffectInstance effect, Optional<?> data) {
        if (data != null && (Object) effect instanceof Carrier c) c.legacyconnector$factorData(data.map(LegacyFactorData.class::cast));
        return effect;
    }

    public static void tick(MobEffectInstance effect) {
        LegacyFactorData data = of(effect).orElse(null);
        if (data != null) data.tick(effect);
    }

    public static void write(MobEffectInstance effect, CompoundTag tag) {
        of(effect).flatMap(data -> LegacyFactorData.CODEC.encodeStart(NbtOps.INSTANCE, data).resultOrPartial(LOG::error)).ifPresent(data -> tag.put(KEY, data));
    }

    /** Without saved data the instance keeps its new one. */
    public static void read(MobEffectInstance effect, CompoundTag tag) {
        if (!tag.contains(KEY, Tag.TAG_COMPOUND)) return;
        Optional<LegacyFactorData> data = LegacyFactorData.CODEC.parse(NbtOps.INSTANCE, tag.getCompound(KEY)).resultOrPartial(LOG::error);
        if (data.isPresent()) give(effect, data);
    }

    /**
     * {@code effect} takes the place of {@code before} on its entity. On the server it keeps its own data, as in 1.20.1; the client's instance for a renewed
     * effect goes on where the one before was, as the server's instance did, whose data 1.20.1's packet carried.
     */
    public static void goOn(MobEffectInstance effect, MobEffectInstance before) {
        LegacyFactorData now = of(effect).orElse(null);
        LegacyFactorData old = of(before).orElse(null);
        if (now == null || old == null || now == old || !now.guessed) return;
        give(effect, Optional.of(copy(old)));
    }

    /** The packet of an effect that is not new: no fading in, unless there is an instance of it to go on from ({@link #goOn}, asked next). */
    public static void settle(MobEffectInstance effect) {
        LegacyFactorData data = of(effect).orElse(null);
        if (data == null) return;
        data.hadEffectLastTick = !effect.endsWithin(data.paddingDuration);
        data.factorStart = data.factorTarget = data.factorCurrent = data.factorPreviousFrame = data.hadEffectLastTick ? 1.0F : 0.0F;
        data.ticksActive = data.paddingDuration;
        data.guessed = true;
    }
}
