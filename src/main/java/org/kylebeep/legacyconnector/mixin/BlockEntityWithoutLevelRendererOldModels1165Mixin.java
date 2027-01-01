package org.kylebeep.legacyconnector.mixin;

import java.util.Map;
import net.minecraft.client.model.ShieldModel;
import net.minecraft.client.model.SkullModelBase;
import net.minecraft.client.model.TridentModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.block.SkullBlock;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ItemRenderers1165;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An item renderer a mod up to 1.16.5 makes has the shield's and the trident's model from its constructor on, as there ({@link ItemRenderers1165}). */
@Mixin(BlockEntityWithoutLevelRenderer.class)
public abstract class BlockEntityWithoutLevelRendererOldModels1165Mixin implements ItemRenderers1165.Filled {
    @Shadow
    private ShieldModel shieldModel;
    @Shadow
    private TridentModel tridentModel;
    @Shadow
    private Map<SkullBlock.Type, SkullModelBase> skullModels;
    @Shadow
    @Final
    private EntityModelSet entityModelSet;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void legacyconnector$made(BlockEntityRenderDispatcher dispatcher, EntityModelSet models, CallbackInfo ci) {
        ItemRenderers1165.made(this, models);
    }

    @Inject(method = "onResourceManagerReload", at = @At("RETURN"))
    private void legacyconnector$reloaded(ResourceManager manager, CallbackInfo ci) {
        ItemRenderers1165.reloaded(entityModelSet, skullModels);
    }

    @Override
    public void legacyconnector$models(ShieldModel shield, TridentModel trident) {
        shieldModel = shield;
        tridentModel = trident;
    }

    @SuppressWarnings("unchecked")
    @Override
    public void legacyconnector$skulls(Map<?, ?> skulls) {
        skullModels = (Map<SkullBlock.Type, SkullModelBase>) skulls;
    }
}
