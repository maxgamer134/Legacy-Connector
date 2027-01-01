package org.kylebeep.legacyconnector.v1_7_10.adapter;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * A real 1.21.1 block standing in for a 1.7.10 mod block: {@link LegacyPlainBlockAdapter} or, for a mod's track (a legacy {@code BlockRailBase}),
 * {@link LegacyRailBlockAdapter}, a modern rail. Both forward to the same logic, {@link LegacyBlockCore}. Metadata becomes the {@link #META}
 * block state property (read a state's metadata with {@link #metaOf}); metadata values with a subtype item of their own live in flattened
 * member blocks of the same legacy block ({@code BlockFlattening1710}).
 */
public interface LegacyBlockAdapter extends LegacyBlockHostBase, net.minecraft.world.level.block.Fallable,
        org.kylebeep.legacyconnector.core.HostedBeds.Host, org.kylebeep.legacyconnector.core.BeyondCell, org.kylebeep.legacyconnector.core.SolidFaces,
        org.kylebeep.legacyconnector.core.CodeNames.Named, org.kylebeep.legacyconnector.core.RayPassed,
        org.kylebeep.legacyconnector.core.FluidProof, org.kylebeep.legacyconnector.core.DrawnWhole, org.kylebeep.legacyconnector.core.PlacedOpacity,
        org.kylebeep.legacyconnector.core.SilkExperience, org.kylebeep.legacyconnector.core.OwnToolRule {
    @Override
    default boolean mcc$rightTool(BlockState state, net.minecraft.world.item.ItemStack tool) {
        LegacyBlockCore core = mcc$core();
        return core != null && core.rightTool(state, tool);
    }

    @Override
    default Integer mcc$refusedSilkExperience(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.player.Player player, BlockPos pos, BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity tile, net.minecraft.world.item.ItemStack tool) {
        LegacyBlockCore core = mcc$core();
        return core == null ? null : core.refusedSilkExperience(level, player, pos, state, tile, tool);
    }

    @Override
    default boolean mcc$opacityByPlace(BlockState state) {
        LegacyBlockCore core = mcc$core();
        return core != null && core.opacityByPlace(state);
    }

    /** A modern falling block entity landed: the legacy BlockFalling hook (landing sound). */
    @Override
    default void onLand(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, BlockState state, BlockState replaced,
                        net.minecraft.world.entity.item.FallingBlockEntity entity) {
        LegacyBlockCore core = mcc$core();
        if (core != null) core.onFallingBlockLanded(level, pos, state);
    }

    IntegerProperty META = LegacyBlockCore.META;

    @Override
    default net.minecraft.world.phys.shapes.VoxelShape mcc$drawnWhole(Level level, BlockPos pos, net.minecraft.world.entity.player.Player player) {
        LegacyBlockCore core = mcc$core();
        return core == null ? null : core.drawnWhole(level, pos, player);
    }

    @Override
    default boolean mcc$passedByRays(BlockState state, boolean liquids) {
        LegacyBlockCore core = mcc$core();
        return core != null && core.mcc$passedByRays(state, liquids);
    }

    @Override
    default Boolean mcc$fluidProof(BlockState state, net.minecraft.world.level.material.Fluid fluid) {
        LegacyBlockCore core = mcc$core();
        return core == null ? null : core.mcc$fluidProof(fluid);
    }

    @Override
    default org.kylebeep.legacyconnector.core.WaterKinds.Known mcc$waterKind() {
        Block legacy = (Block) mcc$core().legacy();
        String name = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.nameOf(legacy);
        boolean itself = org.kylebeep.legacyconnector.core.WaterKinds.modAnswers(legacy.getClass(), "getMaterial",
                java.lang.invoke.MethodType.methodType(legacyconnector.v1_7_10.net.minecraft.block.material.Material.class))
                || org.kylebeep.legacyconnector.core.WaterKinds.modAnswers(legacy.getMaterial().getClass(), "blocksMovement", java.lang.invoke.MethodType.methodType(boolean.class));
        return org.kylebeep.legacyconnector.core.WaterKinds.Known.of(name, legacy.getClass(), itself,
                () -> org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.todayOfItsClass(legacy));
    }

    @Override
    default boolean mcc$waterMaterial(BlockState state) {
        LegacyBlockCore core = mcc$core();
        return core != null && core.mcc$waterMaterial();
    }

    /** Whether the state is a 1.7.10 mod's block of a liquid material. */
    static boolean liquid(BlockState state) {
        return state.getBlock() instanceof LegacyBlockAdapter a && a.legacy() instanceof Block block && block.getMaterial().isLiquid();
    }

    @Override
    default boolean mcc$lavaMaterial(BlockState state) {
        LegacyBlockCore core = mcc$core();
        return core != null && core.mcc$lavaMaterial();
    }

    /** The host of a legacy block: a rail for a mod's track, an entity block when the legacy block has tile entities. */
    static LegacyBlockAdapter create(Block legacy) {
        return LegacyBlockCore.create(legacy);
    }

    @Override
    default net.minecraft.network.chat.Component mcc$codeName(net.minecraft.world.item.ItemStack stack) {
        LegacyBlockCore core = mcc$core();
        String name = core == null ? null : core.codeName();
        return name == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyText.literal(name);
    }

    /** Whether the mod's class (not the shim's) overrides the legacy method. */
    static boolean overrides(Object obj, String name, Class<?>... params) {
        return LegacyBlockCore.overrides(obj, name, params);
    }

    /** Whether two modern blocks hold states of the same legacy block (a base and its flattened members). */
    static boolean sameFamily(net.minecraft.world.level.block.Block a, net.minecraft.world.level.block.Block b) {
        return LegacyBlockCore.sameFamily(a, b);
    }

    /** The legacy metadata of a state of any legacy block host (base, member or deepslate twin); 0 for other blocks. */
    static int metaOf(BlockState state) {
        return LegacyBlockCore.metaOf(state);
    }

    /** See {@link LegacyBlockCore#refreshAll}. */
    static void refreshAll() {
        LegacyBlockCore.refreshAll();
    }

    /** A render id outside the vanilla ones (above 41 or negative) with no handler behind it: the block is invisible. */
    static boolean drawnByNobody(int type) {
        return LegacyBlockCore.drawnByNobody(type);
    }

    /**
     * Whether the block's collision may reach outside its cell (a post 1.5 high). The state cache that answers {@code hasLargeCollisionShape}
     * is built without a world, where such a block reports a plain cube; the mixin asks here so entities still collide with the part that sticks out.
     */
    @Override
    default boolean mayCollideBeyondCell() {
        LegacyBlockCore core = mcc$core();
        return core != null && core.mayCollideBeyondCell();
    }

    @Override
    default Boolean mcc$sideSolid(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos,
            net.minecraft.core.Direction face) {
        LegacyBlockCore core = mcc$core();
        return core == null ? null : core.mcc$sideSolid(getter, pos, face);
    }

    /** Also what Forge's own {@code isSideSolid} said for a mod's block that leaves it alone: a full cube by its word holds on every side, however small its box. */
    @Override
    default boolean mcc$supports(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos,
            net.minecraft.core.Direction face, net.minecraft.world.level.block.SupportType type) {
        return org.kylebeep.legacyconnector.core.SolidFaces.super.mcc$supports(state, getter, pos, face, type)
                || Boolean.TRUE.equals(mcc$forgeSideSolid(state, getter, pos, face));
    }

    @Override
    default Boolean mcc$forgeSideSolid(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos,
            net.minecraft.core.Direction face) {
        LegacyBlockCore core = mcc$core();
        return core == null ? null : core.forgeSideSolid(getter, pos, face);
    }

    @Override
    default boolean mcc$holdsVine() {
        LegacyBlockCore core = mcc$core();
        return core != null && core.holdsVine();
    }

    @Override
    default Boolean mcc$holds(Asker asker, net.minecraft.world.level.block.Block who, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter getter, BlockPos pos, net.minecraft.core.Direction face) {
        LegacyBlockCore core = mcc$core();
        return core == null ? null : core.mcc$holds(asker, getter, pos, face);
    }

    @Override
    default boolean mcc$torchOnTop(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos) {
        LegacyBlockCore core = mcc$core();
        return core != null && core.mcc$torchOnTop(getter, pos);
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
