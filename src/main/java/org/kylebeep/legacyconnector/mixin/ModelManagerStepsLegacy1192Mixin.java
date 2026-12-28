package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.resources.model.AtlasSet;
import net.minecraft.client.resources.model.ModelBakery;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.kylebeep.legacyconnector.v1_16_5.client.model.BakeView1165;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The two reload steps of 1.18.2's and 1.19.2's model manager, for legacy hooks in them: {@code prepare(resources, profiler)} made the bakery, and
 * {@code apply(bakery, resources, profiler)} read the baked models before Forge's bake event saw them. Without a hook both only pass through. The profiler
 * ticks around them are 1.21.1's own.
 *
 * <p>Deviation: {@code apply} ran on the game's thread after the new atlases were uploaded and installed. 1.21.1 posts the bake event on the reload's worker
 * thread, before either, and the hooks must run before that event; so they run on the worker too. Sprites are answered from the stitched atlases of this
 * reload ({@link BakeTextures}) and the manager's models from this bake ({@link BakeView1165}), as for the event itself. A hook that needs the game's
 * thread or the uploaded texture there does not get it. Of the old {@code apply} only the read of the baked models is a point here.</p>
 */
@Mixin(value = ModelManager.class, priority = 100)
public abstract class ModelManagerStepsLegacy1192Mixin {
    @Unique
    private volatile ResourceManager lc$resources;
    @Unique
    private final ThreadLocal<Supplier<ModelBakery>> lc$construct = new ThreadLocal<>();

    @Inject(method = "reload", at = @At("HEAD"), require = 0)
    private void lc$resources(PreparableReloadListener.PreparationBarrier barrier, ResourceManager resources, ProfilerFiller prepare, ProfilerFiller apply,
            Executor background, Executor game, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
        this.lc$resources = resources;
    }

    @WrapOperation(method = "lambda$reload$0", at = @At(value = "NEW",
            target = "(Lnet/minecraft/client/color/block/BlockColors;Lnet/minecraft/util/profiling/ProfilerFiller;Ljava/util/Map;Ljava/util/Map;)Lnet/minecraft/client/resources/model/ModelBakery;"),
            require = 0)
    private ModelBakery lc$prepareStep(BlockColors colors, ProfilerFiller profiler, Map<?, ?> models, Map<?, ?> states, Operation<ModelBakery> original) {
        this.lc$construct.set(() -> original.call(colors, profiler, models, states));
        try {
            return this.prepare(this.lc$resources, profiler);
        } finally {
            this.lc$construct.remove();
        }
    }

    /** 1.19.2's {@code prepare}. */
    protected ModelBakery prepare(ResourceManager resources, ProfilerFiller profiler) {
        return this.lc$construct.get().get();
    }

    @Inject(method = "loadModels", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/ClientHooks;onModifyBakingResult(Ljava/util/Map;Ljava/util/Map;Lnet/minecraft/client/resources/model/ModelBakery;)V"),
            require = 0)
    private void lc$applyStep(ProfilerFiller profiler, Map<Identifier, AtlasSet.StitchResult> atlases, ModelBakery bakery, CallbackInfoReturnable<?> cir) {
        Map<ModelResourceLocation, BakedModel> models = bakery.getBakedTopLevelModels();
        BakeTextures.with(material -> BakeTextures.stitched(atlases, material), () -> {
            BakeView1165.during(models, () -> lc$legacyApply(bakery, this.lc$resources, profiler));
            return null;
        });
    }

    /** The place of 1.19.2's {@code apply} where it took the baked models: what a hook answers there is what the rest of the reload reads from the bakery. */
    private void lc$legacyApply(ModelBakery bakery, ResourceManager resources, ProfilerFiller profiler) {
        Map<ModelResourceLocation, BakedModel> models = bakery.getBakedTopLevelModels();
        BakeView1165.take(models);
    }
}
