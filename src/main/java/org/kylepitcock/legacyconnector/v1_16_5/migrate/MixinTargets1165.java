package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.LakeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.BlockStateConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.DeltaFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.HugeMushroomFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.SpringConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import org.joml.Matrix4f;

/**
 * Old arguments of 1.16.5 mixin targets whose signature 1.17+ changed, rebuilt from the 1.21.1 ones ({@code M} rows of forward/1.20.1/mixin-targets.tsv,
 * group "1.16.5 mixin round 3"): the wrapper the target proof gives the mod's {@code @Inject} handler calls these with a new parameter.
 *
 * <p>1.16 {@code Feature.place(ISeedReader, ChunkGenerator, Random, BlockPos, config)} is {@code place(FeaturePlaceContext)} since 1.17: the context
 * answers each old argument. A lake's 1.16 {@code BlockStateFeatureConfig} named the one fluid; 1.18 made it a pair of state providers, so the handler sees
 * the fluid the provider gives at the lake's origin.</p>
 */
public final class MixinTargets1165 {
    private MixinTargets1165() {}

    public static WorldGenLevel level(FeaturePlaceContext<?> ctx) {
        return ctx.level();
    }

    public static ChunkGenerator generator(FeaturePlaceContext<?> ctx) {
        return ctx.chunkGenerator();
    }

    public static RandomSource random(FeaturePlaceContext<?> ctx) {
        return ctx.random();
    }

    public static BlockPos origin(FeaturePlaceContext<?> ctx) {
        return ctx.origin();
    }

    /** The lake's fluid as 1.16's single-state configuration. */
    public static BlockStateConfiguration lakeConfig(FeaturePlaceContext<?> ctx) {
        FeatureConfiguration config = ctx.config();
        if (config instanceof BlockStateConfiguration state) return state;
        if (config instanceof LakeFeature.Configuration lake) return new BlockStateConfiguration(lake.fluid().getState(ctx.random(), ctx.origin()));
        return new BlockStateConfiguration(Blocks.WATER.defaultBlockState());
    }

    public static DeltaFeatureConfiguration deltaConfig(FeaturePlaceContext<?> ctx) {
        return (DeltaFeatureConfiguration) ctx.config();
    }

    public static SpringConfiguration springConfig(FeaturePlaceContext<?> ctx) {
        return (SpringConfiguration) ctx.config();
    }

    public static TreeConfiguration treeConfig(FeaturePlaceContext<?> ctx) {
        return (TreeConfiguration) ctx.config();
    }

    public static NoneFeatureConfiguration noneConfig(FeaturePlaceContext<?> ctx) {
        return NoneFeatureConfiguration.INSTANCE;
    }

    public static HugeMushroomFeatureConfiguration mushroomConfig(FeaturePlaceContext<?> ctx) {
        return (HugeMushroomFeatureConfiguration) ctx.config();
    }

    /** 1.16 {@code renderSky(MatrixStack, float)}: the stack carried the camera's view rotation, which 1.21.1 passes as the frustum (model-view) matrix. */
    public static PoseStack viewPose(Matrix4f view) {
        PoseStack pose = new PoseStack();
        pose.mulPose(view);
        return pose;
    }

    // ---- rendering targets (session mc1165-render, 2026-12-18)

    /** 1.16 GUI draws took the pose stack; 1.20 hands a GuiGraphics, whose pose is that stack ({@code LoadingOverlay.drawProgressBar}). */
    public static PoseStack poseOf(net.minecraft.client.gui.GuiGraphics graphics) {
        return graphics.pose();
    }

    /** 1.16 {@code ClientWorld.animateTick(..., boolean holdingBarrier, ...)}: since 1.17 the marker block held is passed (null: none). */
    public static boolean markerShown(net.minecraft.world.level.block.Block marker) {
        return marker != null;
    }

    /** 1.16 {@code ServerWorld(..., DimensionType, IChunkStatusListener, ChunkGenerator, ...)}: since 1.18 one {@code LevelStem} holds the type and generator. */
    public static net.minecraft.world.level.dimension.DimensionType stemType(net.minecraft.world.level.dimension.LevelStem stem) {
        return stem == null ? null : stem.type().value();
    }

    /** The generator of the 1.16 {@code ServerWorld} constructor, from the 1.18+ {@code LevelStem}. */
    public static ChunkGenerator stemGenerator(net.minecraft.world.level.dimension.LevelStem stem) {
        return stem == null ? null : stem.generator();
    }
}
