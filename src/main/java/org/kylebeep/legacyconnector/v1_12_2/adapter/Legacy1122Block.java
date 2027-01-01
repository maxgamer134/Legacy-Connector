package org.kylebeep.legacyconnector.v1_12_2.adapter;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * A real 1.21.1 block standing in for a 1.12.2 mod block: {@link Legacy1122PlainBlock} (and its entity, fluid and deepslate-ore kinds) or,
 * for a mod's track (a legacy {@code BlockRailBase}), {@link Legacy1122RailBlock}, a modern rail. Both forward to the same logic,
 * {@link Legacy1122BlockCore}. A 1.12 block saved its state as 4 metadata bits, kept as the one {@link #META} property and mapped to the legacy
 * state through the block's own {@code getStateFromMeta}/{@code getMetaFromState}; build a state of a metadata value with
 * {@link #stateForMeta} (a rail's shape follows the metadata).
 *
 * <p>Gameplay hooks the mod's block overrides are forwarded with legacy worlds, positions, states and players (as the 1.7.10 adapter
 * does); hooks it does not override keep the modern behaviour. Translated semantics:</p>
 * <ul>
 *     <li>right click: 1.12 called {@code onBlockActivated} for each hand before the item was used; the modern {@code useItemOn} runs
 *     for each hand (also an empty one), so it is the one forwarded, and a false answer lets the item be used;</li>
 *     <li>drops: computed by the legacy code ({@code getItemDropped}, {@code quantityDropped}, {@code damageDropped}, silk touch),
 *     not by loot tables; a mod's own {@code harvestBlock} replaces the modern harvesting;</li>
 *     <li>random ticks: the legacy {@code randomTick} (an update tick by default) when the block asked for them.</li>
 * </ul>
 */
public interface Legacy1122Block extends Legacy1122BlockHostBase, net.minecraft.world.level.block.BonemealableBlock,
        org.kylebeep.legacyconnector.core.HostedBeds.Host, org.kylebeep.legacyconnector.core.BeyondCell, org.kylebeep.legacyconnector.core.PlacedOpacity, org.kylebeep.legacyconnector.core.SolidFaces,
        org.kylebeep.legacyconnector.core.RayPassed, org.kylebeep.legacyconnector.core.FluidProof, org.kylebeep.legacyconnector.core.SilkExperience,
        org.kylebeep.legacyconnector.core.OwnToolRule, net.minecraft.world.level.block.Fallable {
    IntegerProperty META = Legacy1122BlockCore.META;

    @Override
    default boolean mcc$rightTool(BlockState state, net.minecraft.world.item.ItemStack tool) {
        Legacy1122BlockCore core = mcc$core();
        return core != null && core.rightTool(state, tool);
    }

    @Override
    default Integer mcc$refusedSilkExperience(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.player.Player player, net.minecraft.core.BlockPos pos,
            BlockState state, net.minecraft.world.level.block.entity.BlockEntity tile, net.minecraft.world.item.ItemStack tool) {
        Legacy1122BlockCore core = mcc$core();
        return core == null ? null : core.refusedSilkExperience(level, player, pos, state, tile, tool);
    }

    /**
     * Whether the block's or item's class declares the method below the base class: the mod's own classes and the shim's vanilla
     * subclasses (BlockFalling, BlockRotatedPillar, ...) count; Block, Item and ItemBlock themselves do not (their defaults are what
     * the modern game already does); synthesized vanilla classes only pass calls up, so they are looked through.
     */
    static boolean overrides(Object obj, String name, Class<?>... params) {
        return Legacy1122BlockCore.overrides(obj, name, params);
    }

    /** Whether the block answers its boxes by position: the game's cached shape, made without a world, does not tell their height then. */
    @Override
    default boolean mayCollideBeyondCell() {
        Legacy1122BlockCore core = mcc$core();
        return core != null && core.mayCollideBeyondCell();
    }

    @Override
    default boolean mcc$opacityByPlace(BlockState state) {
        Legacy1122BlockCore core = mcc$core();
        return core != null && core.opacityByPlace(state);
    }

    @Override
    default boolean mcc$passedByRays(BlockState state, boolean liquids) {
        Legacy1122BlockCore core = mcc$core();
        return core != null && core.mcc$passedByRays(state, liquids);
    }

    @Override
    default Boolean mcc$fluidProof(BlockState state, net.minecraft.world.level.material.Fluid fluid) {
        Legacy1122BlockCore core = mcc$core();
        return core == null ? null : core.mcc$fluidProof(state, fluid);
    }

    @Override
    default org.kylebeep.legacyconnector.core.WaterKinds.Known mcc$waterKind() {
        var legacy = mcc$core().legacy();
        var name = legacy.getRegistryName();
        var material = legacy.getDefaultState().getMaterial();
        boolean itself = org.kylebeep.legacyconnector.core.WaterKinds.modAnswers(legacy.getClass(), "getMaterial", java.lang.invoke.MethodType.methodType(
                legacyconnector.v1_12_2.net.minecraft.block.material.Material.class, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class))
                || org.kylebeep.legacyconnector.core.WaterKinds.modAnswers(material.getClass(), "blocksMovement", java.lang.invoke.MethodType.methodType(boolean.class));
        return org.kylebeep.legacyconnector.core.WaterKinds.Known.of(name == null ? null : name.toString(), legacy.getClass(), itself,
                () -> org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaBlocks1122.todayOfItsClass(legacy));
    }

    @Override
    default boolean mcc$waterMaterial(BlockState state) {
        Legacy1122BlockCore core = mcc$core();
        return core != null && core.mcc$waterMaterial(state);
    }

    @Override
    default boolean mcc$lavaMaterial(BlockState state) {
        Legacy1122BlockCore core = mcc$core();
        return core != null && core.mcc$lavaMaterial(state);
    }

    @Override
    default Boolean mcc$sideSolid(BlockState state, net.minecraft.world.level.BlockGetter getter, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction face) {
        Legacy1122BlockCore core = mcc$core();
        return core == null ? null : core.mcc$sideSolid(state, getter, pos, face);
    }

    @Override
    default Boolean mcc$forgeSideSolid(BlockState state, net.minecraft.world.level.BlockGetter getter, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction face) {
        Legacy1122BlockCore core = mcc$core();
        return core == null ? null : core.mcc$forgeSideSolid(state, getter, pos, face);
    }

    @Override
    default Boolean mcc$shutsChest(BlockState state, net.minecraft.world.level.BlockGetter getter, net.minecraft.core.BlockPos pos) {
        Legacy1122BlockCore core = mcc$core();
        return core == null ? null : core.mcc$shutsChest(state, getter, pos);
    }

    /** The game's falling block of this block came to rest. */
    @Override
    default void onLand(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, BlockState fallen, BlockState hit,
            net.minecraft.world.entity.item.FallingBlockEntity entity) {
        Legacy1122BlockCore core = mcc$core();
        if (core != null) core.mcc$landed(level, pos, fallen, hit);
    }

    /** It broke. 1.12.2 told the block only when it was not to be placed at all, not when there was no room for it. */
    @Override
    default void onBrokenAfterFall(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.entity.item.FallingBlockEntity entity) {
        Legacy1122BlockCore core = mcc$core();
        if (core != null && org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.fallingNotPlaced(entity)) core.mcc$brokeFalling(level, pos);
    }

    @Override
    default Boolean mcc$holds(Asker asker, net.minecraft.world.level.block.Block who, BlockState state, net.minecraft.world.level.BlockGetter getter,
            net.minecraft.core.BlockPos pos, net.minecraft.core.Direction face) {
        Legacy1122BlockCore core = mcc$core();
        return core == null ? null : core.mcc$holds(asker, who, state, getter, pos, face);
    }

    @Override
    default boolean mcc$torchOnTop(BlockState state, net.minecraft.world.level.BlockGetter getter, net.minecraft.core.BlockPos pos) {
        Legacy1122BlockCore core = mcc$core();
        return core != null && core.mcc$torchOnTop(state, getter, pos);
    }

    /** This host as the modern block it is. */
    default net.minecraft.world.level.block.Block block() {
        return (net.minecraft.world.level.block.Block) this;
    }

    // Block's own methods, declared so that code holding the shared type reaches them (every host is a Block)

    BlockState defaultBlockState();

    net.minecraft.world.item.Item asItem();

    net.minecraft.world.level.block.state.StateDefinition<net.minecraft.world.level.block.Block, BlockState> getStateDefinition();

    String getDescriptionId();
}
