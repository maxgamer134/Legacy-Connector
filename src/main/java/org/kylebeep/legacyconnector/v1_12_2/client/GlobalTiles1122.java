package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;

/**
 * {@code RenderGlobal.setTileEntities} of 1.12.2: the tile entities drawn wherever the player looks ({@code isGlobalRenderer}). A chunk being compiled told
 * {@code RenderGlobal.updateTileEntities} which came and which went; here the compiling thread notes its answer and the client's tick passes it on.
 */
public final class GlobalTiles1122 {
    private record Answer(TileEntity tile, boolean global) {}

    private final ConcurrentLinkedQueue<Answer> answers = new ConcurrentLinkedQueue<>();
    private final Set<TileEntity> listed = Collections.newSetFromMap(new IdentityHashMap<>());

    private static final GlobalTiles1122 GAME = new GlobalTiles1122();

    GlobalTiles1122() {}

    static void register() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> {
            if (GAME.idle()) return;
            var level = net.minecraft.client.Minecraft.getInstance().level;
            GAME.tick(tile -> !tile.isInvalid() && tile.mcc$host != null && !tile.mcc$host.isRemoved() && tile.mcc$host.getLevel() == level,
                    (gone, come) -> Minecraft.mcc$get$renderGlobal(Minecraft.getMinecraft()).updateTileEntities(gone, come));
        });
    }

    /** Any thread: what the renderer of {@code tile} said while its chunk was compiled. */
    static boolean told(TileEntity tile, boolean global) {
        GAME.note(tile, global);
        return global;
    }

    boolean idle() {
        return answers.isEmpty() && listed.isEmpty();
    }

    void note(TileEntity tile, boolean global) {
        answers.add(new Answer(tile, global));
    }

    void tick(Predicate<TileEntity> there, BiConsumer<List<TileEntity>, List<TileEntity>> update) {
        List<TileEntity> gone = new ArrayList<>(), come = new ArrayList<>();
        for (Answer a; (a = answers.poll()) != null;) {
            if (a.global) {
                if (listed.add(a.tile)) come.add(a.tile);
            } else if (listed.remove(a.tile)) gone.add(a.tile);
        }
        for (var it = listed.iterator(); it.hasNext();) {
            TileEntity tile = it.next();
            if (there.test(tile)) continue;
            it.remove();
            gone.add(tile);
        }
        come.removeAll(gone);
        if (!gone.isEmpty() || !come.isEmpty()) update.accept(gone, come);
    }
}
