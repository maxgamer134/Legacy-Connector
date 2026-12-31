package org.kylebeep.legacyconnector.v1_12_2.client;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * 1.12.2's {@code IWorldEventListener.notifyLightSet}: a client world told its listeners of every block whose light it had worked out anew, so a mod that
 * keeps what it built from the light builds it again. The client's light engine works out its changes in runs; the positions are collected during a run and
 * told once it is over, when they can be read. 1.7.10's {@code World.setLightValue} told its listeners too, by {@code markBlockForRenderUpdate}. Nothing is collected while no mod listens, and nothing on a server: its engine runs on another thread.
 */
public final class LightSets1122 {
    private LightSets1122() {}

    /** Set with the first listener of any world. */
    public static volatile boolean listening;

    /** Written by the client's thread only, the one that runs a client level's light engine. */
    private static final LongLinkedOpenHashSet SET = new LongLinkedOpenHashSet();
    private static volatile Level pending;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            pending = null;
            SET.clear();
        });
    }

    /** The light engine of a level writes the light of a block. */
    public static void set(BlockGetter getter, long pos) {
        if (!(getter instanceof Level level) || !level.isClientSide) return;
        if (pending != level) {
            SET.clear();
            pending = level;
        }
        SET.add(pos);
    }

    /** A light engine finished a run. */
    public static void finished(LevelLightEngine engine) {
        Level level = pending;
        if (level == null || level.getLightEngine() != engine) return;
        long[] all = SET.toLongArray();
        SET.clear();
        pending = null;
        tell(WorldBridge1122.wrap(level), LongArrayList.wrap(all));
        legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level).mcc$lightSet(all);
    }

    static void tell(World world, LongArrayList positions) {
        if (world == null || positions.isEmpty() || world.mcc$listeners().isEmpty()) return;
        try {
            world.mcc$lightSet(positions.longStream().mapToObj(p -> new BlockPos(net.minecraft.core.BlockPos.getX(p), net.minecraft.core.BlockPos.getY(p),
                    net.minecraft.core.BlockPos.getZ(p))).toList());
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("telling a world listener of new light", e);
        }
    }
}
