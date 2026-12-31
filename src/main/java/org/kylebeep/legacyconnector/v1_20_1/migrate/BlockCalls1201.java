package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Calls of {@code BlockBehaviour} methods on another block ({@code Blocks.HOPPER.getInteractionShape(state, level, pos)}). They were public in 1.20.1 and are
 * protected in 1.21.1, where a subclass in another package may only call them on its own type: the verifier refuses the mod class. The call table sends such
 * calls (not {@code super} ones) here, and the method is invoked through a handle, with the same virtual dispatch.
 */
public final class BlockCalls1201 {
    /** Built on first use: a Minecraft class loaded by this helper's own initialiser could not be mixed into any more (HelperStaticInitTest). */
    private static final class Handles {
        static final MethodHandle SHAPE = handle("getShape", VoxelShape.class, BlockState.class, BlockGetter.class, BlockPos.class, CollisionContext.class);
        static final MethodHandle COLLISION = handle("getCollisionShape", VoxelShape.class, BlockState.class, BlockGetter.class, BlockPos.class, CollisionContext.class);
        static final MethodHandle VISUAL = handle("getVisualShape", VoxelShape.class, BlockState.class, BlockGetter.class, BlockPos.class, CollisionContext.class);
        static final MethodHandle SUPPORT = handle("getBlockSupportShape", VoxelShape.class, BlockState.class, BlockGetter.class, BlockPos.class);
        static final MethodHandle INTERACTION = handle("getInteractionShape", VoxelShape.class, BlockState.class, BlockGetter.class, BlockPos.class);
        static final MethodHandle OCCLUSION = handle("getOcclusionShape", VoxelShape.class, BlockState.class, BlockGetter.class, BlockPos.class);
        static final MethodHandle MENU = handle("getMenuProvider", MenuProvider.class, BlockState.class, Level.class, BlockPos.class);
        static final MethodHandle RENDER = handle("getRenderShape", RenderShape.class, BlockState.class);
        static final MethodHandle PATHFINDABLE = handle("isPathfindable", boolean.class, BlockState.class, net.minecraft.world.level.pathfinder.PathComputationType.class);
    }

    private static final class ServerHandles {
        static final MethodHandle DROPS = handle("getDrops", java.util.List.class, BlockState.class, net.minecraft.world.level.storage.loot.LootParams.Builder.class);
        static final MethodHandle TICK = handle("tick", void.class, BlockState.class, net.minecraft.server.level.ServerLevel.class, BlockPos.class,
                net.minecraft.util.RandomSource.class);
        static final MethodHandle RANDOM_TICK = handle("randomTick", void.class, BlockState.class, net.minecraft.server.level.ServerLevel.class, BlockPos.class,
                net.minecraft.util.RandomSource.class);
        static final MethodHandle AFTER_BREAK = handle("spawnAfterBreak", void.class, BlockState.class, net.minecraft.server.level.ServerLevel.class, BlockPos.class,
                net.minecraft.world.item.ItemStack.class, boolean.class);
    }

    private static final class UseHandles {
        static final MethodHandle ITEM = handle("useItemOn", net.minecraft.world.ItemInteractionResult.class, net.minecraft.world.item.ItemStack.class, BlockState.class,
                Level.class, BlockPos.class, net.minecraft.world.entity.player.Player.class, net.minecraft.world.InteractionHand.class,
                net.minecraft.world.phys.BlockHitResult.class);
        static final MethodHandle BARE = handle("useWithoutItem", net.minecraft.world.InteractionResult.class, BlockState.class, Level.class, BlockPos.class,
                net.minecraft.world.entity.player.Player.class, net.minecraft.world.phys.BlockHitResult.class);
    }

    private BlockCalls1201() {}

    static net.minecraft.world.ItemInteractionResult useItemOn(BlockBehaviour self, net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos,
            net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        try {
            return (net.minecraft.world.ItemInteractionResult) UseHandles.ITEM.invokeExact(self, stack, state, level, pos, player, hand, hit);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    static net.minecraft.world.InteractionResult useWithoutItem(BlockBehaviour self, BlockState state, Level level, BlockPos pos,
            net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
        try {
            return (net.minecraft.world.InteractionResult) UseHandles.BARE.invokeExact(self, state, level, pos, player, hit);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** The drops by {@code self}, which need not be the state's block (a mod's ore answers with its base ore's drops for its own state). */
    @SuppressWarnings("unchecked")
    public static java.util.List<net.minecraft.world.item.ItemStack> getDrops(BlockBehaviour self, BlockState state,
            net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        try {
            return (java.util.List<net.minecraft.world.item.ItemStack>) (java.util.List<?>) (java.util.List) ServerHandles.DROPS.invokeExact(self, state, params);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public static void tick(BlockBehaviour self, BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        try {
            ServerHandles.TICK.invokeExact(self, state, level, pos, random);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public static void randomTick(BlockBehaviour self, BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos,
            net.minecraft.util.RandomSource random) {
        try {
            ServerHandles.RANDOM_TICK.invokeExact(self, state, level, pos, random);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public static void spawnAfterBreak(BlockBehaviour self, BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos,
            net.minecraft.world.item.ItemStack tool, boolean experience) {
        try {
            ServerHandles.AFTER_BREAK.invokeExact(self, state, level, pos, tool, experience);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    private static MethodHandle handle(String name, Class<?> result, Class<?>... params) {
        try {
            return MethodHandles.privateLookupIn(BlockBehaviour.class, MethodHandles.lookup()).findVirtual(BlockBehaviour.class, name, MethodType.methodType(result, params));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static RuntimeException rethrow(Throwable t) {
        if (t instanceof RuntimeException r) throw r;
        if (t instanceof Error e) throw e;
        return new IllegalStateException(t);
    }

    public static VoxelShape getShape(BlockBehaviour self, BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        try {
            return (VoxelShape) Handles.SHAPE.invokeExact(self, state, level, pos, ctx);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public static VoxelShape getCollisionShape(BlockBehaviour self, BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        try {
            return (VoxelShape) Handles.COLLISION.invokeExact(self, state, level, pos, ctx);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public static VoxelShape getVisualShape(BlockBehaviour self, BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        try {
            return (VoxelShape) Handles.VISUAL.invokeExact(self, state, level, pos, ctx);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public static VoxelShape getBlockSupportShape(BlockBehaviour self, BlockState state, BlockGetter level, BlockPos pos) {
        try {
            return (VoxelShape) Handles.SUPPORT.invokeExact(self, state, level, pos);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public static VoxelShape getInteractionShape(BlockBehaviour self, BlockState state, BlockGetter level, BlockPos pos) {
        try {
            return (VoxelShape) Handles.INTERACTION.invokeExact(self, state, level, pos);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public static VoxelShape getOcclusionShape(BlockBehaviour self, BlockState state, BlockGetter level, BlockPos pos) {
        try {
            return (VoxelShape) Handles.OCCLUSION.invokeExact(self, state, level, pos);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public static MenuProvider getMenuProvider(BlockBehaviour self, BlockState state, Level level, BlockPos pos) {
        try {
            return (MenuProvider) Handles.MENU.invokeExact(self, state, level, pos);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public static RenderShape getRenderShape(BlockBehaviour self, BlockState state) {
        try {
            return (RenderShape) Handles.RENDER.invokeExact(self, state);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** {@code block.isPathfindable(state, level, pos, type)}: 1.20.5 dropped the level and position (the bridge of a mod's own override drops them too). */
    public static boolean isPathfindable(BlockBehaviour self, BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.pathfinder.PathComputationType type) {
        try {
            return (boolean) Handles.PATHFINDABLE.invokeExact(self, state, type);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }
}
