package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Forge 1.20.1's block tag {@code forge:chorus_additionally_grows_on}: wherever the chorus plant and its flower asked for end stone below them, Forge took a
 * block of this tag too. NeoForge has neither the tag nor the question. A mod's tag file is read as {@code c:chorus_additionally_grows_on}, like Forge's
 * other tags; without a mod that fills it the tag is empty and nothing changes. Forge before 1.20.1 had no such tag.
 */
public final class ChorusGround1201 {
    private ChorusGround1201() {}

    /** Built on first use: this class is loaded before the game's registries are ready. */
    private static final class Ground {
        static final TagKey<Block> TAG = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "chorus_additionally_grows_on"));
    }

    /** {@code Tags.Blocks.CHORUS_ADDITIONALLY_GROWS_ON}. */
    public static TagKey<Block> tag() {
        return Ground.TAG;
    }

    /** Whether a state that was asked to be {@code asked} passes for it: the tag's blocks pass for end stone. */
    public static boolean passes(BlockState state, Block asked) {
        return asked == Blocks.END_STONE && state.is(Ground.TAG);
    }
}
