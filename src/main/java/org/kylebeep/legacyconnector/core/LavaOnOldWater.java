package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.fluids.FluidInteractionRegistry;

/**
 * The game's lava where it meets a 1.7.10 or 1.12.2 block of the water material, a mod's fluid mostly: 1.21.1 asks for its own water fluid, the original
 * asked the block's material ({@code BlockLiquid.checkForMixing}, {@code BlockDynamicLiquid.updateTick}).
 */
public final class LavaOnOldWater {
    private LavaOnOldWater() {}

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> FluidInteractionRegistry.addInteraction(NeoForgeMod.LAVA_TYPE.value(),
                new FluidInteractionRegistry.InteractionInformation((level, lava, beside, state) -> meets(level, beside, state), LavaOnOldWater::turnsTo)));
    }

    /** Beside or under water: a source and the thicker half of a flow (levels 0 to 4) harden; thinner and falling lava stayed as it was. */
    static boolean meets(BlockGetter level, BlockPos beside, FluidState lava) {
        return hardens(lava) && FluidProof.water(level.getBlockState(beside));
    }

    private static boolean hardens(FluidState lava) {
        return lava.isSource() || lava.getAmount() >= 4 && !(lava.hasProperty(FlowingFluid.FALLING) && lava.getValue(FlowingFluid.FALLING));
    }

    static BlockState turnsTo(FluidState lava) {
        return (lava.isSource() ? Blocks.OBSIDIAN : Blocks.COBBLESTONE).defaultBlockState();
    }

    /** Lava comes down on {@code pos}: water there becomes stone, and the lava stays above it. */
    public static boolean hardensBelow(LevelAccessor level, BlockPos pos, BlockState there) {
        if (!FluidProof.water(there)) return false;
        level.setBlock(pos, EventHooks.fireFluidPlaceBlockEvent(level, pos, pos.above(), Blocks.STONE.defaultBlockState()), 3);
        level.levelEvent(1501, pos, 0); // the fizz
        return true;
    }
}
