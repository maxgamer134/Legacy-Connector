package org.kylebeep.legacyconnector.v1_12_2.bridge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Places of Minecraft 1.12.2's {@code BlockDoor} where coremods put hooks for fluids kept inside the door (round 9, part D), at 1.21.1's
 * {@link DoorBlock} ({@code DoorBlockHook1122r9DMixin}):
 * <ul>
 * <li>after the door's open state changed ({@code onBlockActivated}, {@code toggleDoor}, {@code neighborChanged}), in place of the
 * {@code markBlockRangeForRenderUpdate(lower, pos)} call: 1.21's {@code useWithoutItem}, {@code setOpen} and {@code neighborChanged}, after their
 * {@code setBlock}. Values: world, the lower half, the position (the lower half again for {@code neighborChanged}, as 1.12 passed).</li>
 * <li>the partner half's removal in {@code onBlockHarvested}, in place of {@code setBlockToAir}: the creative break of the upper half removing the
 * lower one is 1.21's {@code DoublePlantBlock.preventDropFromBottomPart} call in {@code playerWillDestroy}; the break of the lower half removing
 * the upper one runs first thing in {@code playerWillDestroy} (1.21 removes the upper half later, through {@code updateShape}). Values: world,
 * the half to remove. The hook removes it itself (keeping its fluid), so the game's removal is left out when it ran. The second
 * {@code setBlockToAir} of that method (the creative lower half removing itself) is dead after the same transformer: its condition became
 * {@code false}.</li>
 * </ul>
 * Each place calls the listed hooks. Without them, a door holding water kept by {@link HeldFluids1122} (the bridged API's water in a door,
 * which has no waterlogged state) gets the same behaviour from the bridge: the door's water is told when the door opens or closes (its tick,
 * the neighbours but the one below), and a half that goes because its partner went leaves its water behind, as the hook kept the fluid when it
 * set the half to air. Nothing here knows a mod; every place is a no-op unless a hook is listed or a fluid is held.
 */
public final class CoremodSitesR9D1122 {
    private CoremodSitesR9D1122() {}

    private static final Class<?> WORLD = legacyconnector.v1_12_2.net.minecraft.world.World.class;
    private static final Class<?> POS = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;

    private static final String DOOR = "net/minecraft/block/BlockDoor.";
    private static final String RENDER_RANGE = "#replace:func_175704_b(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/math/BlockPos;)V";
    private static final String HARVESTED = DOOR + "func_176208_a(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;"
            + "Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/entity/player/EntityPlayer;)V#replace:func_175698_g(Lnet/minecraft/util/math/BlockPos;)Z";

    /** BlockDoor.onBlockActivated (1.21 {@code useWithoutItem}). Values: world, lower half, clicked position. */
    public static final Site DOOR_USED = CoremodSites.site("door opened or closed by hand: its fluids told", new Class<?>[] {WORLD, POS, POS},
            DOOR + "func_180639_a(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;"
                    + "Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/EnumHand;Lnet/minecraft/util/EnumFacing;FFF)Z" + RENDER_RANGE)
            .returns(void.class);
    /** BlockDoor.toggleDoor (1.21 {@code setOpen}: villagers, wind charges, mods). Values: world, lower half, given position. */
    public static final Site DOOR_TOGGLED = CoremodSites.site("door opened or closed by code: its fluids told", new Class<?>[] {WORLD, POS, POS},
            DOOR + "func_176512_a(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Z)V" + RENDER_RANGE).returns(void.class);
    /** BlockDoor.neighborChanged, the redstone toggle (1.21 {@code neighborChanged}). Values: world, lower half, lower half. */
    public static final Site DOOR_POWERED = CoremodSites.site("door opened or closed by redstone: its fluids told", new Class<?>[] {WORLD, POS, POS},
            DOOR + "func_189540_a(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;"
                    + "Lnet/minecraft/block/Block;Lnet/minecraft/util/math/BlockPos;)V" + RENDER_RANGE).returns(void.class);
    /** BlockDoor.onBlockHarvested, first setBlockToAir: a creative player broke the upper half, the lower one goes. Values: world, lower half. */
    public static final Site LOWER_HALF_REMOVED = CoremodSites.site("door: lower half removed with the upper one (creative)", new Class<?>[] {WORLD, POS},
            "=" + HARVESTED).returns(void.class);
    /** BlockDoor.onBlockHarvested, third setBlockToAir: the lower half was broken, the upper one goes. Values: world, upper half. */
    public static final Site UPPER_HALF_REMOVED = CoremodSites.site("door: upper half removed with the lower one", new Class<?>[] {WORLD, POS},
            "=" + HARVESTED + "@3").returns(void.class);

    private static final boolean LISTED = DOOR_USED.listed() || DOOR_TOGGLED.listed() || DOOR_POWERED.listed() || LOWER_HALF_REMOVED.listed()
            || UPPER_HALF_REMOVED.listed();

    /** The door places in {@link #doorToggled}. */
    public static final int USED = 0, TOGGLED = 1, POWERED = 2;

    /** Registers the places (their class initialises on first use; the start report counts the places that exist then). */
    public static void touch() {
        DOOR_USED.listed();
    }

    /** Whether the door places can do anything: a hook is listed, or a fluid is held somewhere (free check for the mixin's handlers). */
    public static boolean doors() {
        return LISTED || HeldFluids1122.any();
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos legacy(BlockPos pos) {
        return legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos.immutable());
    }

    private static boolean isDoor(BlockState state) {
        return state != null && state.getBlock() instanceof DoorBlock && state.hasProperty(DoorBlock.HALF);
    }

    /**
     * After a door's {@code setBlock} of a new open state, at {@code pos} (either half). The listed hooks get the lower half and the position
     * (1.12's render range); without them a held water in the upper half is told: its tick, and its neighbours but the half below (the lower
     * half's own water ticks through its state change, {@link HeldFluids1122#blockChanged}).
     */
    public static void doorToggled(int place, Level level, BlockPos pos) {
        if (level == null || pos == null) return;
        BlockState here = level.getBlockState(pos);
        if (!isDoor(here)) return;
        BlockPos lower = here.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos.immutable();
        Site site = place == USED ? DOOR_USED : place == TOGGLED ? DOOR_TOGGLED : DOOR_POWERED;
        if (site.listed() && site.active()) {
            try {
                site.fire(WorldBridge1122.wrap(level), legacy(lower), legacy(place == POWERED ? lower : pos));
            } catch (RuntimeException | LinkageError ignored) {
                // a view that cannot be built: the hook is left out, as when it is not there
            }
            return;
        }
        if (!level.isClientSide() && HeldFluids1122.any()) notifyHeld(level, lower.above(), Direction.DOWN);
    }

    /** The bridge's body of the door hook: a held fluid at the position ticks, the neighbours but {@code except} are told. */
    private static void notifyHeld(Level level, BlockPos pos, Direction except) {
        BlockState state = level.getBlockState(pos);
        if (!state.getFluidState().isEmpty()) return; // a block's own fluid: 1.21's waterloggables tick it themselves
        FluidState fluid = level.getFluidState(pos);
        if (fluid.isEmpty()) return;
        level.scheduleTick(pos, fluid.getType(), fluid.getType().getTickDelay(level));
        for (Direction side : Direction.values()) {
            if (side != except) level.neighborChanged(pos.relative(side), state.getBlock(), pos);
        }
    }

    /**
     * {@code DoorBlock.playerWillDestroy}, first thing: the lower half was broken; 1.12 removed the upper half here (its hook keeps the fluid).
     * Only when that hook is listed (without it 1.21 removes the upper half through {@code updateShape}, see {@link #shapeUpdated}).
     */
    public static void lowerHalfBroken(Level level, BlockPos pos, BlockState state) {
        if (!UPPER_HALF_REMOVED.listed() || !UPPER_HALF_REMOVED.active() || level == null || pos == null || !isDoor(state)) return;
        if (state.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) return;
        BlockPos above = pos.above();
        if (!level.getBlockState(above).is(state.getBlock())) return;
        try {
            UPPER_HALF_REMOVED.fire(WorldBridge1122.wrap(level), legacy(above));
        } catch (RuntimeException | LinkageError ignored) {
            // left to the game's own removal
        }
    }

    /**
     * {@code DoorBlock.playerWillDestroy}'s {@code DoublePlantBlock.preventDropFromBottomPart} (a creative or tool-less break of the upper half
     * removes the lower half without drops). The listed hook takes the removal over for a creative player, as in 1.12; without it a lower half
     * holding water ({@link HeldFluids1122}) becomes that water, as 1.21 does for a waterlogged half. {@code original} is the game's call.
     */
    public static void partnerBelowRemoved(Level level, BlockPos pos, BlockState state, Player player, Runnable original) {
        if (level != null && pos != null && isDoor(state) && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
            BlockPos below = pos.below();
            BlockState lower = level.getBlockState(below);
            if (lower.is(state.getBlock()) && isDoor(lower) && lower.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                if (LOWER_HALF_REMOVED.listed()) {
                    if (player != null && player.isCreative() && LOWER_HALF_REMOVED.active()) {
                        boolean ran;
                        try {
                            ran = LOWER_HALF_REMOVED.stands(WorldBridge1122.wrap(level), legacy(below));
                        } catch (RuntimeException | LinkageError e) {
                            ran = false;
                        }
                        if (ran) {
                            level.levelEvent(player, 2001, below, Block.getId(lower));
                            return;
                        }
                    }
                } else if (HeldFluids1122.any() && lower.getFluidState().isEmpty()) {
                    FluidState held = level.getFluidState(below);
                    if (!held.isEmpty()) {
                        level.setBlock(below, held.createLegacyBlock(), 35);
                        level.levelEvent(player, 2001, below, Block.getId(lower));
                        return;
                    }
                }
            }
        }
        original.run();
    }

    /**
     * {@code DoorBlock.updateShape}'s answer for a door half holding water ({@link HeldFluids1122}): when the half goes (its partner went, or it
     * lost its support) its water stays, as the 1.12 hook kept the fluid of the half it set to air; when it stays, its water reacts to the
     * neighbour, as 1.21's waterloggables schedule their water in {@code updateShape}.
     */
    public static BlockState shapeUpdated(BlockState state, LevelAccessor level, BlockPos pos, BlockState result) {
        if (!HeldFluids1122.any() || level == null || pos == null || result == null || state == null) return result;
        if (!state.getFluidState().isEmpty()) return result;
        FluidState held = level.getFluidState(pos);
        if (held.isEmpty()) return result;
        if (result.isAir()) return held.createLegacyBlock();
        if (result.is(state.getBlock())) level.scheduleTick(pos, held.getType(), held.getType().getTickDelay(level));
        return result;
    }
}
