package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.kylebeep.legacyconnector.core.client.PendingBatches;
import org.kylebeep.legacyconnector.core.client.StaleBuilders;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The shared builder a {@code getBuffer} call ends is linked to the builder it begins ({@link StaleBuilders}); the source tells what it holds ({@link PendingBatches}). */
@Mixin(MultiBufferSource.BufferSource.class)
public abstract class BufferSourceSuccessorMixin implements PendingBatches {
    @Shadow
    protected RenderType lastSharedType;

    @Shadow
    protected Map<RenderType, BufferBuilder> startedBuilders;

    @Unique
    private BufferBuilder legacyconnector$shared;

    @Override
    public boolean legacyconnector$anyStarted() {
        return !startedBuilders.isEmpty();
    }

    @Override
    public RenderType legacyconnector$sharedType() {
        return lastSharedType;
    }

    @Override
    public boolean legacyconnector$onlySharedStarted() {
        return lastSharedType != null && startedBuilders.size() == 1 && startedBuilders.containsKey(lastSharedType);
    }

    @Inject(method = "getBuffer", at = @At("HEAD"))
    private void legacyconnector$rememberShared(RenderType type, CallbackInfoReturnable<VertexConsumer> cir) {
        legacyconnector$shared = lastSharedType == null ? null : startedBuilders.get(lastSharedType);
    }

    @Inject(method = "getBuffer", at = @At("RETURN"))
    private void legacyconnector$linkSuccessor(RenderType type, CallbackInfoReturnable<VertexConsumer> cir) {
        BufferBuilder was = legacyconnector$shared;
        legacyconnector$shared = null;
        if (was != null && was != cir.getReturnValue() && cir.getReturnValue() instanceof BufferBuilder next && !startedBuilders.containsValue(was)) {
            ((StaleBuilders.Link) was).legacyconnector$setSuccessor(next);
        }
    }
}
