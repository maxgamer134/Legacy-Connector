package org.kylebeep.legacyconnector.compat;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.HeldFluids1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;

/** What the hooks in Sodium's and in Embeddium's chunk meshing answer: the rules stand here once, each renderer's mixins only find the place. */
public final class ChunkMeshRules {
    private ChunkMeshRules() {}

    /** A position's fluid as the renderer copied it; a block without one answers the fluid the client level holds there. Free while nothing is held. */
    public static FluidState fluid(FluidState own, ClientLevel level, BlockPos pos) {
        if (own != null && !own.isEmpty() || pos == null || !HeldFluids1122.any()) return own;
        FluidState held = HeldFluids1122.at(level, pos);
        return held != null ? held : own;
    }

    /** {@link #fluid} of the block on a side of a position. */
    public static FluidState fluidBeside(FluidState own, ClientLevel level, BlockPos pos, Direction side) {
        return HeldFluids1122.any() ? fluid(own, level, pos.relative(side)) : own;
    }

    /** The sky light the renderer copied, passed through 1.7.10 coremods' hooks on World.getSkyBlockTypeBrightness. */
    public static int light(int light, ClientLevel level, LightLayer layer, BlockPos pos) {
        if (layer != LightLayer.SKY || !CoremodSites.Client.SKY_LIGHT.listed()) return light;
        return CoremodSites.Client.skyLight(level, pos, light);
    }

    /** Whether a face is drawn, passed through 1.7.10 coremods' hooks on Block.shouldSideBeRendered. */
    public static boolean side(boolean drawn, BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return CoremodSites.Client.SIDE_RENDERED.listed() ? CoremodSites.Client.sideRendered(state, level, pos.relative(face), face, drawn) : drawn;
    }
}
