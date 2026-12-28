package org.kylebeep.legacyconnector.v1_14_4.migrate;

import net.minecraft.client.Minecraft;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;

/** Client methods 1.15 added to interfaces a 1.14.4 class implements ({@code forward/1.14.4/mc-defaults.tsv}): what the game did before they existed. */
public final class Gaps1144 {
    private Gaps1144() {}

    private record NoChunks() implements LightChunkGetter {
        @Override
        public LightChunk getChunkForLighting(int x, int z) {
            return null;
        }

        @Override
        public BlockGetter getLevel() {
            return EmptyBlockGetter.INSTANCE;
        }
    }

    /** A mod's own level view: the light of the level being shown, else none. */
    public static LevelLightEngine lightEngine(Object view) {
        var level = Minecraft.getInstance().level;
        return level != null ? level.getLightEngine() : new LevelLightEngine(new NoChunks(), false, false);
    }

    /** The biome colour at a position of the level being shown, else white. */
    public static int blockTint(Object view, BlockPos pos, ColorResolver resolver) {
        var level = Minecraft.getInstance().level;
        return level != null ? level.getBlockTint(pos, resolver) : -1;
    }

    /** 1.14 lit every model that is 3D in a GUI from the side. */
    public static boolean usesBlockLight(Object model) {
        return ((BakedModel) model).isGui3d();
    }
}
