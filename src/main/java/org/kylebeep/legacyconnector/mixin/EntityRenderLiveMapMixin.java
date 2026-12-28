package org.kylebeep.legacyconnector.mixin;

import java.util.Map;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.client.LiveRenderers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A renderer that came after the reload is used at once, also where a performance mod answers from a copy of the maps ({@link LiveRenderers}). */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderLiveMapMixin {
    @Shadow public Map<EntityType<?>, EntityRenderer<?>> renderers;
    @Shadow private Map<PlayerSkin.Model, EntityRenderer<? extends Player>> playerRenderers;

    @Inject(method = "getRenderer(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/client/renderer/entity/EntityRenderer;", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$live(Entity entity, CallbackInfoReturnable<EntityRenderer<?>> cir) {
        EntityRenderer<?> now;
        if (entity instanceof AbstractClientPlayer player) {
            if (!LiveRenderers.players()) return;
            now = playerRenderers.get(player.getSkin().model());
        } else {
            now = LiveRenderers.of(renderers, entity.getType());
        }
        if (now != null) cir.setReturnValue(now);
    }
}
