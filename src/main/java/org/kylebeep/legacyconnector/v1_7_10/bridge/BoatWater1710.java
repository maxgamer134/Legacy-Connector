package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.BlockFluidFinite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost;

/**
 * 1.7.10's boats floated on every block of the water material. A mod's fluid block of that time holds no fluid of the game (it flows by its own ticks), so a
 * boat finds nothing there and sinks to the ground: to a boat it is water of the block's height.
 */
public final class BoatWater1710 {
    private BoatWater1710() {
    }

    /** What a boat finds in a block that holds {@code found}. */
    public static FluidState seen(BlockState state, FluidState found) {
        if (!found.isEmpty() || !(state.getBlock() instanceof LegacyBlockAdapter a) || !(a.legacy() instanceof Block block)) return found;
        FluidState water = of(block, LegacyBlockAdapter.metaOf(state));
        return water == null ? found : water;
    }

    /**
     * Whether the old water moves this boat ({@code LegacyBlockCore.thingInWater}: EntityBoat's lift, reckoned with nothing but the game's fall between two
     * moves). The game's own lift for a boat in water would come on top of it: a boat under the surface then stayed there, one in a thick oil did not sink.
     */
    public static boolean moves(Boat boat) {
        if (boat instanceof LegacyHost) return false; // it runs its own update
        var box = boat.getBoundingBox().deflate(1.0E-7D); // the blocks Entity.checkInsideBlocks tells
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            BlockState state = boat.level().getBlockState(pos);
            if (state.getBlock() instanceof LegacyBlockAdapter a && a.legacy() instanceof Block block && block.getMaterial() == Material.water
                    && state.getFluidState().isEmpty()) return true;
        }
        return false;
    }

    /** Null for a block no boat floats on. */
    static FluidState of(Block block, int meta) {
        if (!org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.ownLiquid(block) || block.getMaterial() != Material.water) return null;
        // up to 1.5.2 the metadata of such a block may tell liquids apart instead
        if (block instanceof legacyconnector.v1_6_4.net.minecraftforge.liquids.ILiquid liquid && liquid.isMetaSensitive()) return Fluids.WATER.getSource(false);
        // a finite fluid counts its layers, a flowing one how far it is from its source
        int layers = block instanceof BlockFluidFinite ? meta + 1 : 8 - meta;
        return layers >= 8 ? Fluids.WATER.getSource(false) : Fluids.FLOWING_WATER.getFlowing(Math.max(1, layers), false);
    }
}
