package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.kylebeep.legacyconnector.core.client.SoundWalks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Old mods start and queue sounds while the engine goes through its ticking sounds and its queue (see {@link SoundWalks}). */
@Mixin(SoundEngine.class)
public abstract class SoundEngineWalksMixin {
    @WrapOperation(method = "tickNonPaused", at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;", ordinal = 0), require = 0)
    private Iterator<TickableSoundInstance> legacyconnector$ticking(List<TickableSoundInstance> sounds, Operation<Iterator<TickableSoundInstance>> original) {
        return SoundWalks.ticking(sounds);
    }

    /** The second set walked there: the first one is of the sounds that play. */
    @WrapOperation(method = "tickNonPaused", at = @At(value = "INVOKE", target = "Ljava/util/Set;iterator()Ljava/util/Iterator;", ordinal = 1), require = 0)
    private Iterator<Map.Entry<SoundInstance, Integer>> legacyconnector$waiting(Set<Map.Entry<SoundInstance, Integer>> queue,
            Operation<Iterator<Map.Entry<SoundInstance, Integer>>> original) {
        return SoundWalks.waiting(queue);
    }
}
