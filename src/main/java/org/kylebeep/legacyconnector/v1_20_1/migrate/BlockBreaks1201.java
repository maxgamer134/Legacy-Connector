package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.util.OwnMethods;

/**
 * Who tells a block that a player is about to break it. Up to 1.20.1 Forge's default {@code removedByPlayer} / {@code onDestroyedByPlayer} called
 * {@code playerWillDestroy}, and the game did not; NeoForge's game mode calls it itself and the default does not. A mod's block with a removal of its own
 * heard it twice when that called {@code super} or the hook itself (a crate that drops its contents there dropped them twice), and also where its removal
 * leaves the hook out on purpose; a block taken away by a mod's hammer through this method did not hear it at all (a tall plant drops there).
 */
public final class BlockBreaks1201 {
    private BlockBreaks1201() {}

    private static final ClassValue<Boolean> OWN_REMOVAL = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return ownRemoval(type, LegacyCallers::fromTranslatedJar);
        }
    };

    static boolean ownRemoval(Class<?> type, Predicate<Class<?>> translated) {
        for (Class<?> c = type; c != null && !c.getName().startsWith("net.minecraft."); c = c.getSuperclass()) {
            if (OwnMethods.declares(c, "onDestroyedByPlayer", BlockState.class, Level.class, BlockPos.class, Player.class, boolean.class, FluidState.class)) {
                return translated.test(c);
            }
        }
        return false;
    }

    /** Whether the block is a translated mod's with a removal of its own: that one calls {@code playerWillDestroy}, or its {@code super} call does, or nobody. */
    public static boolean ownRemoval(Block block) {
        return OWN_REMOVAL.get(block.getClass());
    }

    /** {@code block.onDestroyedByPlayer(...)} of a mod: tells the block first, unless its own removal does. */
    public static boolean removed(Object block, BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        Block b = (Block) block;
        BlockState left = ownRemoval(b) ? state : b.playerWillDestroy(level, pos, state, player);
        return b.onDestroyedByPlayer(left, level, pos, player, willHarvest, fluid);
    }

    /** The same asked of the state. */
    public static boolean stateRemoved(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        return removed(state.getBlock(), state, level, pos, player, willHarvest, fluid);
    }

    /** {@code super.onDestroyedByPlayer(...)}: Forge's default (the block's destroy hook, then the fluid's block in its place). */
    public static boolean removedDefault(Object block, BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        ((Block) block).playerWillDestroy(level, pos, state, player);
        return level.setBlock(pos, fluid.createLegacyBlock(), level.isClientSide() ? 11 : 3);
    }
}
