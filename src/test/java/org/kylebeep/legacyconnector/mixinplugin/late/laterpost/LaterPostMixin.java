package org.kylebeep.legacyconnector.mixinplugin.late.laterpost;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import org.kylebeep.legacyconnector.mixinplugin.late.LaterPosts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** As C2ME wraps it: the event of a chunk that was read is posted later, on the server's thread. */
@Mixin(ChunkSerializer.class)
abstract class LaterPostMixin {
    @WrapOperation(method = "read", at = @At(value = "INVOKE", target = "Lnet/neoforged/bus/api/IEventBus;post(Lnet/neoforged/bus/api/Event;)Lnet/neoforged/bus/api/Event;"), require = 2)
    private static Event later(IEventBus bus, Event event, Operation<Event> post) {
        LaterPosts.WAITING.add(() -> post.call(bus, event));
        return event;
    }
}
