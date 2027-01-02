package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.Util;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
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

    /**
     * {@code SimpleReloadableResourceManager.namespacedPacks} (1.16, read through mods' {@code @Accessor}s): the per-namespace managers of the packs in
     * use. 1.21.1 keeps them in the {@code MultiPackResourceManager}: the one a server answers, or the one a reloadable manager wraps.
     */
    public static Map<String, FallbackResourceManager> namespacedPacks(ResourceManager manager) {
        Object packs = manager instanceof ReloadableResourceManager reloadable ? field(ReloadableResourceManager.class, reloadable, CloseableResourceManager.class)
                : manager;
        if (!(packs instanceof MultiPackResourceManager multi)) return Map.of();
        @SuppressWarnings("unchecked")
        Map<String, FallbackResourceManager> byNamespace = (Map<String, FallbackResourceManager>) field(MultiPackResourceManager.class, multi, Map.class);
        return byNamespace;
    }

    /** The one private field of {@code type} that {@code owner} declares. */
    private static Object field(Class<?> owner, Object of, Class<?> type) {
        for (Field f : owner.getDeclaredFields()) {
            if (f.getType() != type || Modifier.isStatic(f.getModifiers())) continue;
            try {
                f.setAccessible(true);
                return f.get(of);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(owner.getSimpleName() + "." + f.getName() + " cannot be read", e);
            }
        }
        throw new IllegalStateException(owner.getSimpleName() + " has no field of type " + type.getSimpleName());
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
