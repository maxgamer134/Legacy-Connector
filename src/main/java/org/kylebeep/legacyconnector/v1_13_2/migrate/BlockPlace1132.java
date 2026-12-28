package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.extensions.IBlockExtension;

/**
 * Forge 25's block hooks that knew the place: {@code getLightValue} and {@code doesSideBlockRendering}, both asked with a {@code LevelReader} (1.14.4 used
 * another view, see {@code Occlusion1144}). The game now asks with views that are no level reader while it builds a chunk's mesh; the client's level
 * answers for them.
 */
public final class BlockPlace1132 {
    private BlockPlace1132() {}

    /** A block class that overrides {@code getLightValue(state, level, pos)}: its light may change with the place. */
    public interface Light extends IBlockExtension {
        int getLightValue(BlockState state, LevelReader level, BlockPos pos);

        @Override
        default boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }
    }

    /** A block class that overrides {@code doesSideBlockRendering(state, level, pos, face)}. */
    public interface Sides {
        boolean doesSideBlockRendering(BlockState state, LevelReader level, BlockPos pos, Direction face);
    }

    private static LevelReader reader(BlockGetter level) {
        if (level instanceof LevelReader reader) return reader;
        return level instanceof net.minecraft.client.renderer.block.BlockAndTintGetter && net.neoforged.fml.loading.FMLEnvironment.getDist().isClient() ? ClientOnly.level() : null;
    }

    /** Client classes, loaded on a client only. */
    private static final class ClientOnly {
        static LevelReader level() {
            return net.minecraft.client.Minecraft.getInstance().level;
        }
    }

    public static int lightEmission(Object block, BlockState state, BlockGetter level, BlockPos pos) {
        LevelReader reader = block instanceof Light ? reader(level) : null;
        return reader == null ? state.getLightEmission() : ((Light) block).getLightValue(state, reader, pos);
    }

    public static int lightValue(BlockState state, LevelReader level, BlockPos pos) {
        return state.getLightEmission(level, pos);
    }

    public static int lightValue(Block block, BlockState state, LevelReader level, BlockPos pos) {
        return block.getLightEmission(state, level, pos);
    }

    /** The state's own light, as Forge answered. */
    public static int superLightValue(Object block, BlockState state, LevelReader level, BlockPos pos) {
        return state.getLightEmission();
    }

    public static boolean hidesNeighborFace(Object block, BlockGetter level, BlockPos pos, BlockState state, BlockState neighbour, Direction face) {
        LevelReader reader = block instanceof Sides ? reader(level) : null;
        return reader != null && ((Sides) block).doesSideBlockRendering(state, reader, pos, face);
    }

    public static boolean hidesSide(BlockState state, LevelReader level, BlockPos pos, Direction face) {
        return hidesSide(state.getBlock(), state, level, pos, face);
    }

    public static boolean hidesSide(Block block, BlockState state, LevelReader level, BlockPos pos, Direction face) {
        return block instanceof Sides own ? own.doesSideBlockRendering(state, level, pos, face) : superHidesSide(block, state, level, pos, face);
    }

    /** A full opaque cube hides every side. */
    public static boolean superHidesSide(Object block, BlockState state, LevelReader level, BlockPos pos, Direction face) {
        return state.isSolidRender(level, pos);
    }
}
