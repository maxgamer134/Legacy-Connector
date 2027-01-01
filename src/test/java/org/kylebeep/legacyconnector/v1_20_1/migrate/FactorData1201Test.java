package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.20.1's {@code FactorData}: how far an effect has faded in, asked of the effect (new data) and of its running instance (the data so far). */
class FactorData1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static MobEffect effect() {
        return new MobEffect(MobEffectCategory.HARMFUL, 0) {};
    }

    private static void tick(LegacyFactorData data, MobEffectInstance instance) throws ReflectiveOperationException {
        LegacyFactorData.class.getMethod("tick", MobEffectInstance.class).invoke(data, instance);
    }

    @Test
    void theFactoryOfAnEffectMakesItsData() {
        MobEffect effect = effect();
        assertEquals(Optional.empty(), Round9Compat.createFactorData(effect));
        LateGaps1201.setFactorDataFactory(effect, (Supplier<?>) () -> new LegacyFactorData(7));
        Optional<LegacyFactorData> one = Round9Compat.createFactorData(effect);
        assertEquals(7, one.orElseThrow().paddingDuration);
        assertTrue(one.get() != Round9Compat.createFactorData(effect).orElseThrow(), "each instance has its own");
    }

    @Test
    void darknessHasIts22Ticks() {
        assertEquals(22, Round9Compat.createFactorData(MobEffects.DARKNESS.value()).orElseThrow().paddingDuration);
        assertEquals(Optional.empty(), Round9Compat.createFactorData(MobEffects.POISON.value()));
    }

    /** The numbers follow 1.20.1's {@code FactorData.tick}: the first tick only notices the effect, then it fades in over the padding, and out at its end. */
    @Test
    void itFadesInAndOutAsIn1201() throws Exception {
        LegacyFactorData data = new LegacyFactorData(4);
        MobEffectInstance instance = new MobEffectInstance(MobEffects.POISON, 100);
        float[] in = {0F, 0.25F, 0.5F, 0.75F, 1F, 1F};
        for (float f : in) {
            tick(data, instance);
            assertEquals(f, data.factorCurrent);
        }
        instance = new MobEffectInstance(MobEffects.POISON, 4);
        float[] out = {1F, 0.75F, 0.5F, 0.25F, 0F};
        for (float f : out) {
            tick(data, instance);
            assertEquals(f, data.factorCurrent);
        }
        tick(data, new MobEffectInstance(MobEffects.POISON, MobEffectInstance.INFINITE_DURATION));
        assertTrue(data.hadEffectLastTick, "an endless effect never ends within the padding");
    }

    /** What the layer's mixin makes of every instance; mixins do not run here. */
    private static final class Running extends MobEffectInstance implements FactorData1201.Carrier {
        private Optional<LegacyFactorData> data;

        Running(Holder<MobEffect> effect, int duration) {
            super(effect, duration);
            data = FactorData1201.create(effect.value());
        }

        @Override
        public Optional<LegacyFactorData> legacyconnector$factorData() {
            return data;
        }

        @Override
        public void legacyconnector$factorData(Optional<LegacyFactorData> data) {
            this.data = data;
        }
    }

    @Test
    void theInstanceAnswersItsRunningDataAndKeepsItInTheSave() {
        Running effect = new Running(MobEffects.DARKNESS, 200);
        for (int i = 0; i < 12; i++) FactorData1201.tick(effect);
        LegacyFactorData data = Round9Compat.getFactorData(effect).orElseThrow();
        assertEquals(11 / 22F, data.factorCurrent);
        CompoundTag tag = new CompoundTag();
        FactorData1201.write(effect, tag);
        assertEquals(22, tag.getCompound("FactorCalculationData").getInt("padding_duration"));
        Running loaded = new Running(MobEffects.DARKNESS, 188);
        FactorData1201.read(loaded, tag);
        assertEquals(data.factorCurrent, Round9Compat.getFactorData(loaded).orElseThrow().factorCurrent);
        FactorData1201.tick(loaded);
        assertEquals(12 / 22F, loaded.data.orElseThrow().factorCurrent);
    }

    /** 1.20.1's {@code LivingEntity.forceAddEffect} put the new instance in with the data it had, fresh or given by the mod. */
    @Test
    void anInstancePutInOnTheServerKeepsItsOwnData() {
        Running old = new Running(MobEffects.DARKNESS, 200);
        for (int i = 0; i < 12; i++) FactorData1201.tick(old);
        Running fresh = new Running(MobEffects.DARKNESS, 300);
        FactorData1201.goOn(fresh, old);
        assertEquals(0F, fresh.data.orElseThrow().factorCurrent);
        Running given = new Running(MobEffects.DARKNESS, 300);
        given.data = Optional.of(new LegacyFactorData(22, 1F, 1F, 1F, 22, 1F, true));
        FactorData1201.goOn(given, old);
        assertEquals(1F, given.data.orElseThrow().factorCurrent);
    }

    /** The client makes a new instance for every packet: it goes on where the old one was, as the 1.20.1 packet carried the server's data. */
    @Test
    void anUpdatedEffectGoesOnFadingAndAJoiningPlayerSeesItFull() {
        Running old = new Running(MobEffects.DARKNESS, 200);
        for (int i = 0; i < 12; i++) FactorData1201.tick(old);
        // the packet of a renewed effect says "no blending" (ServerPlayer.onEffectUpdated), then the instance takes the old one's place
        Running now = new Running(MobEffects.DARKNESS, 300);
        FactorData1201.settle(now);
        FactorData1201.goOn(now, old);
        assertEquals(11 / 22F, now.data.orElseThrow().factorCurrent);
        assertTrue(now.data.get() != old.data.get());
        FactorData1201.tick(now);
        assertEquals(12 / 22F, now.data.get().factorCurrent);
        assertEquals(11 / 22F, now.data.get().factorPreviousFrame);
        Running again = new Running(MobEffects.DARKNESS, 400);
        FactorData1201.settle(again);
        FactorData1201.goOn(again, now);
        assertEquals(12 / 22F, again.data.orElseThrow().factorCurrent, "renewed twice");
        Running joined = new Running(MobEffects.DARKNESS, 300);
        FactorData1201.settle(joined);
        FactorData1201.tick(joined);
        assertEquals(1F, joined.data.orElseThrow().factorCurrent);
        assertEquals(1F, joined.data.get().factorPreviousFrame);
    }
}
