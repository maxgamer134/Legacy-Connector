package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import org.kylebeep.legacyconnector.client.HostedNames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A mob drawn by its legacy renderer has asked RenderNameTagEvent before that drew the name; the game's base renderer, which runs behind it for the lead, does
 * not post it again. Client only.
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererNameOnceMixin {
    @WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/neoforged/bus/api/IEventBus;post(Lnet/neoforged/bus/api/Event;)Lnet/neoforged/bus/api/Event;", remap = false), require = 0)
    private boolean legacyconnector$nameOnce(IEventBus bus, Event event) {
        return HostedNames.toPost(event);
    }
}
