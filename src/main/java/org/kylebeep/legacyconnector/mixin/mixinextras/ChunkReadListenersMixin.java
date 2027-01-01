package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.kylebeep.legacyconnector.core.ChunkReadGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A hosted mod that throws when a chunk was read does not cost the chunk ({@link ChunkReadGuard}). Innermost: C2ME wraps the same call and makes it later, on
 * the server's thread, and what a listener throws there never comes back here.
 */
@Mixin(value = ChunkSerializer.class, priority = 500)
abstract class ChunkReadListenersMixin {
    @WrapOperation(method = "read", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/bus/api/IEventBus;post(Lnet/neoforged/bus/api/Event;)Lnet/neoforged/bus/api/Event;"))
    private static Event legacyconnector$keepTheChunk(IEventBus bus, Event event, Operation<Event> post, @Local(argsOnly = true) ServerLevel level) {
        if (event instanceof ChunkDataEvent.Load load) ChunkReadGuard.post(bus, load, level);
        else post.call(bus, event);
        return event;
    }
}
