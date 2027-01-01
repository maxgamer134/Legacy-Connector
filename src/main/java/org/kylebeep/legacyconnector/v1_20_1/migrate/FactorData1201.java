package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.MapMaker;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.19 to 1.20.1's fade data of effects ({@link LegacyFactorData}): an effect with a factory gave each of its instances one, which counted along with the
 * instance, was saved with it and sent to the client. 1.21.1 has a blend of its own instead, a number inside the instance. {@code EffectFactorData1201Mixin}
 * gives the instances their data back. The client's comes from the same factory and goes on where the instance before it was: 1.21.1's packet has no
 * place for the server's.
 */
public final class FactorData1201 {
    private FactorData1201() {}

    /** On every {@code MobEffectInstance}. */
    public interface Carrier {
        Optional<LegacyFactorData> legacyconnector$factorData();

        void legacyconnector$factorData(Optional<LegacyFactorData> data);
    }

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
        give(effect, Optional.of(new LegacyFactorData(old.paddingDuration, old.factorStart, old.factorTarget, old.factorCurrent, old.ticksActive,
                old.factorPreviousFrame, old.hadEffectLastTick)));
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
