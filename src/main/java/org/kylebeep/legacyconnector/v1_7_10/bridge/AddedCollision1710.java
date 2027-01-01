package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.core.swap.ClassSwaps;

/**
 * The collision boxes 1.7.10 coremods gave to blocks of the game by adding {@code addCollisionBoxesToList} or {@code getCollisionBoundingBoxFromPool} to
 * their classes (leaves some entities walk through, buttons and plates a very small one stands on, a bed with room below). The coremod's method is on the
 * shim's class; the game's own block never calls it, so an entity that collides with such a block asks it here. Fences, panes and liquids have places of
 * their own ({@code CoremodSites.FENCE_BOXES}, {@code PANE_IGNORED}, {@code CoremodSitesCollision}). Without an entity the game's shape stays: 1.7.10's
 * path finding and ray traces did not ask these methods.
 */
public final class AddedCollision1710 {
    private AddedCollision1710() {}

    private static final String BOXES = "addCollisionBoxesToList/7", BOX = "getCollisionBoundingBoxFromPool/4";
    private static final Set<String> ELSEWHERE = Set.of("net/minecraft/block/Block", "net/minecraft/block/BlockFence", "net/minecraft/block/BlockPane",
            "net/minecraft/block/BlockLiquid");
    private static final String SHIM = "legacyconnector.v1_7_10.";

    /** Whether a coremod added one of the methods to a class of the game (fixed from the start: asked for every block an entity may touch). */
    public static final boolean LISTED = ClassSwaps.inPlaceClasses("1.7.10").stream().anyMatch(c -> method(c) != null);

    /** The method a coremod gave the class (internal name, SRG) that a place here has to call, or null. */
    static String method(String vanilla) {
        if (!vanilla.startsWith("net/minecraft/block/") || ELSEWHERE.contains(vanilla)) return null;
        Set<String> changed = ClassSwaps.inPlace("1.7.10", vanilla);
        return changed.contains(BOXES) ? BOXES : changed.contains(BOX) ? BOX : null;
    }

    /** {@link #method} of a shim block class or the nearest class above it. */
    static String methodOf(Class<?> block) {
        for (Class<?> c = block; c != null; c = c.getSuperclass()) {
            String name = c.getName();
            if (!name.startsWith(SHIM)) continue;
            String found = method(name.substring(SHIM.length()).replace('.', '/'));
            if (found != null) return found;
        }
        return null;
    }

    private static final ClassValue<String> METHOD = new ClassValue<>() {
        @Override
        protected String computeValue(Class<?> type) {
            String found = methodOf(type);
            return found == null ? "" : found;
        }
    };

    /** The boxes the coremod's method answers for the entity at the block, or null for the game's own shape. */
    public static VoxelShape shape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (!(context instanceof EntityCollisionContext e) || e.getEntity() == null || state.isAir()) return null;
        if (state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter) return null; // a mod's own block calls its methods itself
        var block = BlockBridge.legacyBlock(state);
        if (block == null) return null;
        String method = METHOD.get(block.getClass());
        if (method.isEmpty()) return null;
        return method.equals(BOXES) ? SwappedShapes1710.collision(block, level, pos, context) : SwappedShapes1710.collisionBox(block, level, pos);
    }
}
