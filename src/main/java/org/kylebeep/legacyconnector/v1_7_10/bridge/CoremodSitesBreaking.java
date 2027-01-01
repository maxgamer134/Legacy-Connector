package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodHookIndex.heads;

import java.util.function.BooleanSupplier;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * 1.7.10 coremod places around a block a player breaks: the server's {@code ItemInWorldManager.removeBlock} (start and end) and the harvest in its
 * {@code tryHarvestBlock}, the client's click on a block and its own removal in {@code PlayerControllerMP}. A library of blocks made of several parts needs all of them:
 * it takes one part away in place of the block, and keeps the parts that belong to no block when the block between them goes.
 */
public final class CoremodSitesBreaking {
    private CoremodSitesBreaking() {}

    private static final String REMOVE = "net/minecraft/server/management/ItemInWorldManager.removeBlock(IIIZ)Z",
            HARVEST = "net/minecraft/server/management/ItemInWorldManager.func_73084_b(III)Z";
    private static final Class<?>[] MANAGER_AT = {ItemInWorldManager.class, int.class, int.class, int.class};

    /** ItemInWorldManager.removeBlock (Forge's), first thing. Values: the manager, x, y, z. */
    public static final Site REMOVE_START = CoremodSites.site("player's block about to go", MANAGER_AT, heads(REMOVE, "aload 0")).returns(void.class);
    /** ItemInWorldManager.removeBlock, last thing, whether the block went or not. Values: the manager, x, y, z. */
    public static final Site REMOVE_END = CoremodSites.site("player's block gone", MANAGER_AT, REMOVE + "#tail").returns(void.class);
    /** ItemInWorldManager.tryHarvestBlock, right before {@code block.harvestBlock}. No values. */
    public static final Site HARVEST_START = CoremodSites.site("player's harvest starts", new Class<?>[0], HARVEST + "#after:iload 7").returns(void.class);
    /** ItemInWorldManager.tryHarvestBlock, right after {@code block.harvestBlock}. No values. */
    public static final Site HARVEST_END = CoremodSites.site("player's harvest done", new Class<?>[0], HARVEST
            + "#after:invokevirtual net/minecraft/block/Block.func_149636_a(Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;IIII)V").returns(void.class);

    /** Registers the places (class initialisation). */
    public static void touch() {}

    /** The game takes a block away for a player: the hooks before and after it. The end is told also when the removal throws, so that nothing stays open. */
    public static boolean removing(ServerPlayer player, Level level, BlockPos pos, BooleanSupplier removal) {
        boolean start = REMOVE_START.active(), end = REMOVE_END.active();
        if (!start && !end || !(EntityBridge.wrap(player) instanceof EntityPlayerMP legacy)) return removal.getAsBoolean();
        ItemInWorldManager manager = EntityPlayerMP.mcc$get$theItemInWorldManager(legacy);
        World world = World.mcc$wrap(level);
        if (manager.theWorld != world) manager.theWorld = world; // 1.7.10 told the manager when its player changed the dimension
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (start) REMOVE_START.fire(manager, x, y, z);
        try {
            return removal.getAsBoolean();
        } finally {
            if (end) REMOVE_END.fire(manager, x, y, z);
        }
    }

    /** The game harvests a block for a player: the hooks before and after it. */
    public static void harvesting(Runnable harvest) {
        if (HARVEST_START.active()) HARVEST_START.fire();
        try {
            harvest.run();
        } finally {
            if (HARVEST_END.active()) HARVEST_END.fire();
        }
    }

    public static final class Client {
        private Client() {}

        private static final Class<?>[] AT = {int.class, int.class, int.class, int.class};

        /** PlayerControllerMP.clickBlock, first thing; true ends it. Values: x, y, z, side. */
        public static final Site CLICKED = CoremodSites.site("block clicked", AT,
                heads("net/minecraft/client/multiplayer/PlayerControllerMP.func_78743_b(IIII)V", "aload 0"));
        /** PlayerControllerMP.onPlayerDestroyBlock, in front of {@code block.removedByPlayer}: true keeps the client from taking the block away. Values: x, y, z, side. */
        public static final Site REMOVED = CoremodSites.site("block removed on the client", AT,
                "net/minecraft/client/multiplayer/PlayerControllerMP.func_78751_a(IIII)Z#after:iload 3").returns(boolean.class);

        public static void touch() {}

        /** Whether a hook ended the click. */
        public static boolean clicked(BlockPos pos, Direction side) {
            return CLICKED.active() && CLICKED.cancels(pos.getX(), pos.getY(), pos.getZ(), side.get3DDataValue());
        }

        /** Whether a hook took the block over. 1.21.1's method does not know the side; 1.7.10 mods were told one, here it is the top. */
        public static boolean removed(BlockPos pos) {
            return REMOVED.active() && REMOVED.cancels(pos.getX(), pos.getY(), pos.getZ(), 1);
        }
    }
}
