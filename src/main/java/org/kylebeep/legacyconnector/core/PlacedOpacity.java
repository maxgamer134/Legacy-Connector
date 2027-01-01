package org.kylebeep.legacyconnector.core;

import net.minecraft.world.level.block.state.BlockState;

/** A hosted block that may take light by what its tile entity holds (a cable filled with foam): the game's number, kept per state, does not say it. */
public interface PlacedOpacity {
    /** Whether the block has to be asked at its place; asked by {@code BlockStatePlacedOpacityMixin}. */
    boolean mcc$opacityByPlace(BlockState state);
}
