package org.kylebeep.legacyconnector.v1_7_10.adapter;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;

/**
 * Air that holds the metadata a legacy mod wrote to it. Up to 1.7.10 every position of a chunk section had four bits of metadata, air included, saved and
 * sent to the clients with the chunk, and mods kept marks there (Starminer: which way the plant beside that air grows, #106). Modern air has no states.
 * To the game this is air in every respect; legacy code reads it as {@code Blocks.air} with its metadata.
 *
 * <p>In a section with no other block the mark is lost, as in 1.7.10, which had no storage for such a section
 * ({@code Chunk.func_150807_a} and {@code setBlockMetadata} return false there).
 */
public final class AirWithMetadata extends AirBlock {
    /** 1 to 15: air with metadata 0 is the game's own. */
    public static final IntegerProperty METADATA = IntegerProperty.create("metadata", 1, 15);

    private static AirWithMetadata block;

    private AirWithMetadata() {
        super(BlockBehaviour.Properties.of().replaceable().noCollission().noLootTable().air());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(METADATA);
    }

    /** Registered with the other legacy blocks, before the registries are frozen. */
    public static void register() {
        if (block != null) return;
        AirWithMetadata made = new AirWithMetadata();
        LegacyRegistrar.register(BuiltInRegistries.BLOCK, Identifier.fromNamespaceAndPath("legacyconnector", "air_with_metadata"), (Block) made);
        block = made;
    }

    /** Air with that metadata (its low four bits, as the section stored it). */
    public static BlockState of(int metadata) {
        int kept = metadata & 15;
        return kept == 0 || block == null ? Blocks.AIR.defaultBlockState() : block.defaultBlockState().setValue(METADATA, kept);
    }

    /** Whether a section without a block takes that state all the same: a mark the server sent, whose block may be the next change of the same packet. */
    public static boolean sentToEmptySection(boolean client, BlockState state) {
        return client && state.getBlock() instanceof AirWithMetadata;
    }

    /** The metadata of that air, 0 for any other state. */
    public static int metadata(BlockState state) {
        return state.getBlock() instanceof AirWithMetadata ? state.getValue(METADATA) : 0;
    }
}
