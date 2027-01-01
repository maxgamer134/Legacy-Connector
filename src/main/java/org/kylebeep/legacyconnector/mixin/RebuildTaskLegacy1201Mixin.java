package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import it.unimi.dsi.fastutil.objects.ReferenceArraySet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.chunk.VisGraph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.kylebeep.legacyconnector.mixinplugin.LegacyMixinPlugin;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyChunkBlockEntities;
import org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8B1122;
import org.kylebeep.legacyconnector.v1_12_2.client.MeshReplaced1122;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;
import org.kylebeep.legacyconnector.v1_20_1.migrate.SectionCompileScope1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Puts back 1.20.1's per-task section compile, {@code RebuildTask.compile(x, y, z, pack)} (mixin-targets.tsv E row), for legacy mixins into it.
 * 1.21.1 compiles every section in one {@code SectionCompiler} shared by the compile threads, so a mod's per-compile state kept on the task (a
 * region and the begun layers in mixin fields) would race there; the begun layers ({@code Set<RenderType>}), the region local and the layer loop
 * over that set no longer exist either. The copy below is 1.21.1's {@code SectionCompiler.compile} with 1.20.1's locals and call order: the region
 * taken from the task, the layer set declared before the random source, fluid and model render type locals, one {@code Set.iterator()} for the
 * build loop. NeoForge's additional section geometry and the translucent sort are kept. The layer's own hooks into
 * {@code SectionCompiler.compile} (1.16.5 render layers, 1.12.2 coremod layer sites, held fluids) are called from the copy at the same places.
 * <p>
 * It runs only when a legacy mod's mixin was applied to the task ({@link LegacyMixinPlugin#LEGACY_REBUILD_TASK}); otherwise doTask calls the
 * shared compiler unchanged. Priority 100: the wrap of the compile call is the innermost one, and the copy exists before legacy mixins apply.
 */
@Mixin(targets = "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection$RebuildTask", priority = 100)
public abstract class RebuildTaskLegacy1201Mixin implements LegacyChunkBlockEntities.Step {
    @Unique
    private static final boolean LC$LEGACY = Boolean.getBoolean(LegacyMixinPlugin.LEGACY_REBUILD_TASK);

    @Shadow
    protected RenderChunkRegion region;

    @Shadow
    @Final
    SectionRenderDispatcher.RenderSection this$1;

    @Unique
    private VertexSorting lc$sorting;
    @Unique
    private List<AddSectionGeometryEvent.AdditionalSectionRenderer> lc$renderers;

    @WrapOperation(method = "doTask", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionCompiler;compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;"),
            require = 0)
    private SectionCompiler.Results lc$legacyCompile(SectionCompiler compiler, SectionPos pos, RenderChunkRegion taken, VertexSorting sorting,
            SectionBufferBuilderPack pack, List<AddSectionGeometryEvent.AdditionalSectionRenderer> renderers, Operation<SectionCompiler.Results> original) {
        if (!LC$LEGACY) return original.call(compiler, pos, taken, sorting, pack, renderers);
        // 1.20.1's compile took the region from the task itself (doTask now takes it first)
        this.region = taken;
        this.lc$sorting = sorting;
        this.lc$renderers = renderers;
        Vec3 camera = Minecraft.getInstance().levelRenderer.getSectionRenderDispatcher().getCameraPosition();
        return compile((float) camera.x, (float) camera.y, (float) camera.z, pack);
    }

    /** 1.20.1 {@code compile(x, y, z, pack)}: see the class comment. */
    private SectionCompiler.Results compile(float x, float y, float z, SectionBufferBuilderPack pack) {
        SectionCompiler.Results results = new SectionCompiler.Results();
        BlockPos blockpos = this$1.getOrigin().immutable();
        BlockPos blockpos1 = blockpos.offset(15, 15, 15);
        VisGraph visgraph = new VisGraph();
        RenderChunkRegion renderchunkregion = this.region;
        this.region = null;
        PoseStack posestack = new PoseStack();
        if (renderchunkregion != null) {
            ModelBlockRenderer.enableCaching();
            Set<RenderType> set = new ReferenceArraySet<>(RenderType.chunkBufferLayers().size());
            Map<RenderType, BufferBuilder> map = new Reference2ObjectArrayMap<>(RenderType.chunkBufferLayers().size());
            RandomSource randomsource = RandomSource.create();
            BlockRenderDispatcher blockrenderdispatcher = Minecraft.getInstance().getBlockRenderer();
            SectionCompileScope1201 scope = SectionCompileScope1201.enter(pack, map);
            try {
                for (BlockPos blockpos2 : BlockPos.betweenClosed(blockpos, blockpos1)) {
                    BlockState blockstate = renderchunkregion.getBlockState(blockpos2);
                    if (blockstate.isSolidRender(renderchunkregion, blockpos2)) visgraph.setOpaque(blockpos2);
                    if (blockstate.hasBlockEntity()) {
                        BlockEntity blockentity = renderchunkregion.getBlockEntity(blockpos2);
                        if (CoremodSitesR8B1122.COMPILE) CoremodSitesR8B1122.blockEntity(blockentity);
                        if (blockentity != null) handleBlockEntity(results, blockentity);
                    }
                    FluidState fluidstate = lc$fluidState(blockstate, renderchunkregion, blockpos2);
                    if (!fluidstate.isEmpty()) {
                        RenderType rendertype = ItemBlockRenderTypes.getRenderLayer(fluidstate);
                        BufferBuilder bufferbuilder = lc$beginLayer(map, set, pack, rendertype);
                        lc$renderLiquid(blockrenderdispatcher, blockpos2, renderchunkregion, bufferbuilder, blockstate, fluidstate, rendertype);
                    }
                    if (blockstate.getRenderShape() == RenderShape.MODEL) {
                        var own = blockrenderdispatcher.getBlockModel(blockstate);
                        var model = MeshReplaced1122.of(own, renderchunkregion, blockpos2, blockstate);
                        ModelData modelData = model.getModelData(renderchunkregion, blockpos2, blockstate, renderchunkregion.getModelData(blockpos2));
                        randomsource.setSeed(blockstate.getSeed(blockpos2));
                        for (RenderType rendertype2 : model.getRenderTypes(blockstate, randomsource, modelData)) {
                            BufferBuilder bufferbuilder2 = lc$beginLayer(map, set, pack, rendertype2);
                            posestack.pushPose();
                            posestack.translate((float) SectionPos.sectionRelative(blockpos2.getX()), (float) SectionPos.sectionRelative(blockpos2.getY()),
                                    (float) SectionPos.sectionRelative(blockpos2.getZ()));
                            if (model == own) {
                                lc$renderBatched(blockrenderdispatcher, blockstate, blockpos2, renderchunkregion, posestack, bufferbuilder2, randomsource, modelData,
                                        rendertype2);
                            } else {
                                MeshReplaced1122.drawing(model, () -> lc$renderBatched(blockrenderdispatcher, blockstate, blockpos2, renderchunkregion, posestack,
                                        bufferbuilder2, randomsource, modelData, rendertype2));
                            }
                            posestack.popPose();
                        }
                    }
                }
                net.neoforged.neoforge.client.ClientHooks.addAdditionalGeometry(lc$renderers == null ? List.of() : lc$renderers,
                        type -> lc$beginLayer(map, set, pack, type), renderchunkregion, posestack);
                set.contains(RenderType.translucent()); // 1.20.1 sorted the translucent layer here: where a mod's mixin answers for it
                SectionPos sectionpos = SectionPos.of(blockpos);
                if (CoremodSitesR8B1122.COMPILE) CoremodSitesR8B1122.layersFilled(map, sectionpos, type -> lc$beginLayer(map, set, pack, type));
                for (RenderType rendertype1 : set) {
                    lc$buildLayer(results, scope, pack, sectionpos, rendertype1);
                }
            } finally {
                scope.exit();
            }
            ModelBlockRenderer.clearCache();
        }
        results.visibilitySet = visgraph.resolve();
        return results;
    }

    /** {@code SectionCompiler.getOrBeginLayer}, which also records the begun layer in the 1.20.1 set. */
    @Unique
    private static BufferBuilder lc$beginLayer(Map<RenderType, BufferBuilder> map, Set<RenderType> set, SectionBufferBuilderPack pack, RenderType type) {
        BufferBuilder builder = map.get(type);
        if (builder == null) {
            ByteBufferBuilder memory = pack.buffer(type);
            builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            map.put(type, builder);
        }
        set.add(type);
        return builder;
    }

    /** One layer of the build loop: the build and the translucent sort of 1.21.1. */
    @Unique
    private void lc$buildLayer(SectionCompiler.Results results, SectionCompileScope1201 scope, SectionBufferBuilderPack pack, SectionPos sectionpos,
            RenderType type) {
        BufferBuilder builder = scope.builder(type);
        if (builder == null) return;
        MeshData meshdata = builder.build();
        if (meshdata == null) return;
        if (type == RenderType.translucent()) results.transparencyState = meshdata.sortQuads(pack.buffer(RenderType.translucent()), lc$sorting);
        results.renderedLayers.put(type, meshdata);
    }

    /** {@code blockstate.getFluidState()} with the held fluid of SectionCompilerHeldFluidHook1122r9DMixin. */
    @Unique
    private static FluidState lc$fluidState(BlockState state, RenderChunkRegion region, BlockPos pos) {
        FluidState own = state.getFluidState();
        if (!own.isEmpty() || !HeldFluids1122.any()) return own;
        FluidState held = region.getFluidState(pos);
        return held == null ? own : held;
    }

    /** {@code renderLiquid} in the fluid's layer (RenderLayer1165SectionMixin). */
    @Unique
    private static void lc$renderLiquid(BlockRenderDispatcher dispatcher, BlockPos pos, RenderChunkRegion region, BufferBuilder buffer, BlockState state,
            FluidState fluid, RenderType layer) {
        RenderType before = Render1165.enterRenderLayer(layer);
        try {
            dispatcher.renderLiquid(pos, region, buffer, state, fluid);
        } finally {
            Render1165.setRenderLayer(before);
        }
    }

    /** {@code renderBatched} in the model's layer (RenderLayer1165SectionMixin). */
    @Unique
    private static void lc$renderBatched(BlockRenderDispatcher dispatcher, BlockState state, BlockPos pos, RenderChunkRegion region, PoseStack pose,
            BufferBuilder buffer, RandomSource random, ModelData data, RenderType layer) {
        RenderType before = Render1165.enterRenderLayer(layer);
        try {
            dispatcher.renderBatched(state, pos, region, pose, buffer, true, random, data, layer);
        } finally {
            Render1165.setRenderLayer(before);
        }
    }

    /** The step above for a section mesher of its own ({@link LegacyChunkBlockEntities}): false when a legacy hook cancelled it. */
    @Override
    public boolean legacyconnector$runsBlockEntityStep(BlockEntity blockEntity) {
        SectionCompiler.Results results = new SectionCompiler.Results();
        handleBlockEntity(results, blockEntity);
        return !results.blockEntities.isEmpty() || !results.globalBlockEntities.isEmpty();
    }

    /**
     * 1.20.1 {@code RebuildTask.handleBlockEntity(results, blockEntity)} (E row), 1.21.1's {@code SectionCompiler.handleBlockEntity}: the step that hands a
     * block entity to its renderer. Legacy mixins hook it to take a block entity over (an instancing renderer cancels it, so the block entity is not drawn
     * twice), so it keeps 1.20.1's name and shape on the task.
     */
    private <E extends BlockEntity> void handleBlockEntity(SectionCompiler.Results results, E blockEntity) {
        BlockEntityRenderer<E> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity);
        if (renderer == null) return;
        if (renderer.shouldRenderOffScreen(blockEntity)) results.globalBlockEntities.add(blockEntity);
        else results.blockEntities.add(blockEntity); // Neo: Fix MC-112730
    }
}
