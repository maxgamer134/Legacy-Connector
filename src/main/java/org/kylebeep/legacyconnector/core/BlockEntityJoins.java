package org.kylebeep.legacyconnector.core;

import java.util.Collection;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.util.LogicalSidedProvider;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * {@code onLoad} of translated mods' block entities at the time their Forge called it ({@link JoinOrder}). Found with a cable mod's connectors: they join
 * their network in {@code onLoad}, the network's packet follows the chunk's, and a frame drawn before the next tick asked a connector that had not joined.
 */
public final class BlockEntityJoins {
    private BlockEntityJoins() {}

    /** A layer's own block entity that hosts a legacy tile entity with an {@code onLoad} (Forge 1.8.9 to 1.12.2). */
    public interface HostsOnLoad {}

    /** On every {@link Level}: its order. */
    public interface Holder {
        JoinOrder<BlockEntity> legacyconnector$joinOrder();
    }

    private static final ClassValue<JoinOrder.Rule> RULES = new ClassValue<>() {
        @Override
        protected JoinOrder.Rule computeValue(Class<?> type) {
            return HostsOnLoad.class.isAssignableFrom(type) ? JoinOrder.Rule.AT_ONCE : JoinOrder.Rule.of(LegacyCallers.writtenFor(type));
        }
    };

    /** NeoForge's own condition: a block entity the chunk refused, or one that is gone again, is not told. */
    private static final Consumer<BlockEntity> TELL = be -> {
        if (!be.isRemoved() && be.hasLevel()) be.onLoad();
    };

    /** The level's order when this is the level's own thread, else null: then everything stays with the game's list. */
    private static JoinOrder<BlockEntity> order(Level level) {
        if (!(level instanceof Holder holder)) return null;
        boolean own;
        if (level instanceof ServerLevel server) own = server.getServer() != null && server.getServer().isSameThread();
        else own = level.isClientSide() && FMLEnvironment.getDist().isClient() && LogicalSidedProvider.WORKQUEUE.get(LogicalSide.CLIENT).isSameThread();
        return own ? holder.legacyconnector$joinOrder() : null;
    }

    /** {@code Level.addFreshBlockEntities}. */
    public static void joined(Level level, Collection<BlockEntity> all, Consumer<? super Collection<BlockEntity>> toGame) {
        JoinOrder<BlockEntity> order = order(level);
        if (order == null) toGame.accept(all);
        else order.joined(all, be -> RULES.get(be.getClass()), toGame, TELL);
    }

    /** Runs {@code work} while block entities that join wait; they are told right after it. {@code chunk}: see {@link JoinOrder#hold}. */
    public static void around(Level level, boolean chunk, Runnable work) {
        JoinOrder<BlockEntity> order = order(level);
        if (order == null) {
            work.run();
            return;
        }
        order.hold(chunk);
        boolean done = false;
        try {
            work.run();
            done = true;
        } finally {
            if (!done) order.drop(chunk);
        }
        order.release(chunk, TELL);
    }
}
