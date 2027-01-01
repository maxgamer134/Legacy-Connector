package org.kylebeep.legacyconnector.v1_7_10.adapter;

import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.SoundType;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.v1_7_10.bridge.SoundBridge;

/**
 * A mod's own sound type (a subclass of 1.7.10's {@code SoundType} that names its own sounds, volume or pitch). 1.7.10 asked it anew for every step, hit,
 * fall, broken and placed block, so a type may answer another sound or pitch each time. Hits and falls use the step sound, as in 1.7.10.
 */
public final class OwnBlockSound1710 extends SoundType {
    /** One per sound type of a mod: the blocks' sounds are compared by identity when they are looked at again. */
    private static final java.util.Map<Block.SoundType, SoundType> MADE = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private final Block.SoundType legacy;

    private OwnBlockSound1710(Block.SoundType legacy, SoundEvent breaking, SoundEvent step, SoundEvent place) {
        super(legacy.volume, legacy.frequency, breaking, step, place, step, step);
        this.legacy = legacy;
    }

    /** Null for the game's types and for plain instances, whose name says which sounds are meant, and for one that names no sounds. */
    static SoundType of(Block.SoundType legacy) {
        if (legacy.getClass() == Block.SoundType.class || legacy == Block.soundTypeGlass || legacy == Block.soundTypeLadder
                || legacy == Block.soundTypeAnvil) return null;
        SoundType made = MADE.get(legacy);
        if (made != null) return made;
        try {
            SoundEvent breaking = SoundBridge.soundOrSilence(legacy.getBreakSound());
            SoundEvent step = SoundBridge.soundOrSilence(legacy.getStepResourcePath());
            SoundEvent place = SoundBridge.soundOrSilence(legacy.getPlaceSound());
            if (breaking == null || step == null || place == null) return null;
            made = new OwnBlockSound1710(legacy, breaking, step, place);
            MADE.put(legacy, made);
            return made;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("SoundType", legacy, e, null);
            return null;
        }
    }

    private <T> T ask(Supplier<T> question, T otherwise) {
        try {
            T answer = question.get();
            return answer != null ? answer : otherwise;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("SoundType", legacy, e, null);
            return otherwise;
        }
    }

    @Override
    public float getVolume() {
        return ask(legacy::getVolume, volume);
    }

    @Override
    public float getPitch() {
        return ask(legacy::getPitch, pitch);
    }

    @Override
    public SoundEvent getBreakSound() {
        return ask(() -> SoundBridge.soundOrSilence(legacy.getBreakSound()), super.getBreakSound());
    }

    @Override
    public SoundEvent getStepSound() {
        return ask(() -> SoundBridge.soundOrSilence(legacy.getStepResourcePath()), super.getStepSound());
    }

    @Override
    public SoundEvent getPlaceSound() {
        return ask(() -> SoundBridge.soundOrSilence(legacy.getPlaceSound()), super.getPlaceSound());
    }

    @Override
    public SoundEvent getHitSound() {
        return getStepSound();
    }

    @Override
    public SoundEvent getFallSound() {
        return getStepSound();
    }
}
