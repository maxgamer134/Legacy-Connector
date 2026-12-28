package org.kylebeep.legacyconnector.mixin;

import java.util.Map;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.v1_20_1.migrate.NamedPlayerRenderers;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Takes the renderers 1.20.1 mods added by name out of the player renderers before the layer event shows the map to every mod ({@link NamedPlayerRenderers}). */
@Mixin(EntityRenderDispatcher.class)
public abstract class NamedPlayerRenderersMixin {
    @Shadow private Map<PlayerSkin.Model, EntityRenderer<? extends Player>> playerRenderers;

    @Inject(method = "onResourceManagerReload", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;playerRenderers:Ljava/util/Map;"))
    private void legacyconnector$modelsOnly(ResourceManager resources, CallbackInfo ci) {
        playerRenderers = NamedPlayerRenderers.split(playerRenderers);
    }
}
