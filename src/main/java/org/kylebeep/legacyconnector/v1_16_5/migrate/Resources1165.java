package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.util.Util;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.util.Unit;

/**
 * Forward stage A1: 1.16's {@code SimpleReloadableResourceManager} is 1.21.1's {@link ReloadableResourceManager} (a class since 1.18); its
 * {@code add(pack)} is gone, the manager's packs are set by a reload. A mod that builds its own manager and adds packs gets them through a reload
 * with every pack added so far (a manager of its own has no listeners, so the reload only swaps the packs).
 */
public final class Resources1165 {
    private static final Map<ReloadableResourceManager, List<PackResources>> PACKS = new WeakHashMap<>();

    private Resources1165() {
    }

    public static void add(ReloadableResourceManager manager, PackResources pack) {
        List<PackResources> packs;
        synchronized (PACKS) {
            packs = PACKS.computeIfAbsent(manager, m -> new ArrayList<>());
            packs.add(pack);
            packs = List.copyOf(packs);
        }
        manager.createReload(Util.backgroundExecutor(), Runnable::run, CompletableFuture.completedFuture(Unit.INSTANCE), packs);
    }

    /** {@code manager.reload(background, main, packs, wait)} (1.16): 1.18's {@code createReload} with the arguments in its order, done when it is. */
    public static CompletableFuture<Unit> reload(ReloadableResourceManager manager, Executor background, Executor main, List<PackResources> packs,
            CompletableFuture<Unit> wait) {
        synchronized (PACKS) {
            PACKS.put(manager, new ArrayList<>(packs));
        }
        return manager.createReload(background, main, wait, packs).done().thenApply(x -> Unit.INSTANCE);
    }
}
