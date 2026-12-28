package org.kylebeep.legacyconnector.core.event;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.resource.ContextAwareReloadListener;
import org.kylebeep.legacyconnector.core.pack.ModernizedTextures;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reload listeners of translated mods and of the layer itself cannot abort a reload. On the server one that throws (a mod's data file in a format its
 * library no longer reads: Tetranomicon's {@code "type": "static"} models under Tetra 6) failed the whole data reload, so creating or joining a
 * world crashed. On the client a failed resource reload makes Minecraft drop every resource pack the player selected and write that to
 * options.txt ({@code Minecraft.clearResourcePacksOnError}). The failure is logged with the mod and the error, that listener's data stays as it
 * was, and every other listener runs. Server listeners come through {@code AddReloadListenerEventGuardMixin}, client ones through
 * {@code ReloadListenerGuardMixin}, and any listener a reload starts through {@code SimpleReloadInstance.of} through {@code ReloadListenerContainMixin}
 * (one registered some other way). Listeners of modern mods are not wrapped: their failures stay theirs.
 */
public final class GuardedReloadListeners {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/DataReload");
    /** Module name -> owning mod id of a translated jar ("" when the module is not one). */
    private static final Map<String, String> OWNERS = new ConcurrentHashMap<>();
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
    /** NeoForge's condition context of the latest data reload (it reads that reload's tags once they are loaded); null before the first. */
    private static volatile ICondition.IContext reloadContext;

    private GuardedReloadListeners() {}

    /**
     * The condition context of the latest data reload, which NeoForge hands every context-aware loader: legacy code that tests conditions without one
     * (Forge 36-40's {@code CraftingHelper.processConditions(json, member)}) uses it. Null before the first reload with a translated mod's loader.
     */
    public static ICondition.IContext reloadContext() {
        return reloadContext;
    }

    /** The recipe manager's context of a data reload (RecipeManagerReloadContextMixin): known also when no legacy mod adds a listener. */
    public static void rememberContext(ICondition.IContext context) {
        if (context != null) reloadContext = context;
    }

    /** Called by AddReloadListenerEventGuardMixin and ReloadListenerGuardMixin for every listener a mod adds. */
    public static PreparableReloadListener guard(PreparableReloadListener listener) {
        if (listener == null || listener instanceof Guarded) return listener;
        String owner = owner(listener.getClass());
        return owner == null ? listener : new Guarded(listener, owner);
    }

    /** {@code listener} guarded for {@code owner} whatever its module (tests). */
    static PreparableReloadListener guardFor(PreparableReloadListener listener, String owner) {
        return listener instanceof Guarded ? listener : new Guarded(listener, owner);
    }

    private static String owner(Class<?> type) {
        Module module = type.getModule();
        String own = module == null || !module.isNamed() ? null : ownerOfModule(module.getName());
        if (own != null) return own;
        // a translated jar the module test does not see (a jar-in-jar: Flywheel inside Create, ATM8 client run 17, failed the reload unguarded):
        // the mod ids the 1.20.1 pipeline translated
        try {
            return translatedOwner.apply(type);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The translated mod of a class by the 1.20.1 pipeline's list (also nested jars), or null; replaced in tests. */
    static java.util.function.Function<Class<?>, String> translatedOwner = org.kylebeep.legacyconnector.v1_20_1.migrate.ModOwners1201::of;

    /** The translated mod (or the layer, {@code legacyconnector}) a named module belongs to, else null. */
    private static String ownerOfModule(String moduleName) {
        if (moduleName == null) return null;
        Module own = GuardedReloadListeners.class.getModule();
        if (own != null && own.isNamed() && moduleName.equals(own.getName())) return org.kylebeep.legacyconnector.LegacyConnector.MOD_ID;
        String found = OWNERS.computeIfAbsent(moduleName, GuardedReloadListeners::translatedMod);
        return found == null || found.isEmpty() ? null : found;
    }

    /**
     * The translated mod (or the layer) whose code is on the stack of {@code t} or of one of its causes and suppressed exceptions, innermost cause
     * first; null when none is. Attribution alone does not establish whether a selected resource pack caused the failure.
     */
    public static String blame(Throwable t) {
        return blame(t, module -> {
            String owner = ownerOfModule(module);
            return owner != null ? owner : org.kylebeep.legacyconnector.v1_20_1.migrate.ModOwners1201.moduleOwner(module);
        });
    }

    /** {@link #blame(Throwable)} with the module owner lookup given (tests). */
    static String blame(Throwable t, java.util.function.Function<String, String> ownerOfModule) {
        return blame(t, ownerOfModule, org.kylebeep.legacyconnector.v1_20_1.migrate.ModOwners1201::ofMixinMethod);
    }

    static String blame(Throwable t, java.util.function.Function<String, String> ownerOfModule,
            java.util.function.Function<String, String> ownerOfMixinMethod) {
        java.util.List<Throwable> chain = new java.util.ArrayList<>();
        java.util.Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        java.util.ArrayDeque<Throwable> todo = new java.util.ArrayDeque<>();
        if (t != null) todo.add(t);
        while (!todo.isEmpty() && chain.size() < 32) {
            Throwable c = todo.poll();
            if (!seen.add(c)) continue;
            chain.add(c);
            if (c.getCause() != null) todo.add(c.getCause());
            for (Throwable s : c.getSuppressed()) todo.add(s);
        }
        for (int i = chain.size() - 1; i >= 0; i--) {
            for (StackTraceElement f : chain.get(i).getStackTrace()) {
                String owner = f.getModuleName() == null ? null : ownerOfModule.apply(f.getModuleName());
                if (owner == null) owner = ownerOfMixinMethod.apply(f.getMethodName());
                if (owner != null) return owner;
            }
        }
        return null;
    }

    private static String translatedMod(String moduleName) {
        try {
            for (var file : ModList.get().getModFiles()) {
                if (!moduleName.equals(file.getFile().getId())) continue;
                if (!ModernizedTextures.isTranslated(file.getFile().getFilePath())) return "";
                return file.getMods().isEmpty() ? moduleName : file.getMods().get(0).getModId();
            }
        } catch (RuntimeException | LinkageError e) {
            return null;   // no mod list yet: not guarded this time, and not remembered (asked again later)
        }
        return "";
    }

    private static Void failed(String owner, PreparableReloadListener listener, Throwable error) {
        Throwable cause = error instanceof java.util.concurrent.CompletionException && error.getCause() != null ? error.getCause() : error;
        String key = owner + "|" + listener.getName() + "|" + cause;
        if (REPORTED.add(key)) {
            LOG.error("Reload listener {} of {} failed; its data was not (re)loaded, the rest of the reload goes on: {}",
                    listener.getName(), owner, cause.toString(), cause);
        }
        return null;
    }

    /** The guarded loader; keeps NeoForge's condition context for loaders that read it. */
    private static final class Guarded extends ContextAwareReloadListener implements PreparableReloadListener {
        private final PreparableReloadListener wrapped;
        private final String owner;

        Guarded(PreparableReloadListener wrapped, String owner) {
            this.wrapped = wrapped;
            this.owner = owner;
        }

        @Override
        public void injectContext(ICondition.IContext context, HolderLookup.Provider registryLookup) {
            reloadContext = context;
            if (wrapped instanceof ContextAwareReloadListener aware) aware.injectContext(context, registryLookup);
        }

        @Override
        public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources, ProfilerFiller preparationsProfiler,
                ProfilerFiller reloadProfiler, Executor backgroundExecutor, Executor gameExecutor) {
            // a loader that throws before or after the barrier: the barrier still has to be passed once, or the whole reload waits forever
            java.util.concurrent.atomic.AtomicReference<CompletableFuture<?>> waited = new java.util.concurrent.atomic.AtomicReference<>();
            PreparationBarrier counting = new PreparationBarrier() {
                @Override
                public <T> CompletableFuture<T> wait(T value) {
                    CompletableFuture<T> future = barrier.wait(value);
                    waited.compareAndSet(null, future);
                    return future;
                }
            };
            CompletableFuture<Void> future;
            try {
                future = wrapped.reload(counting, resources, preparationsProfiler, reloadProfiler, backgroundExecutor, gameExecutor);
            } catch (RuntimeException | LinkageError | AssertionError | StackOverflowError e) {
                return passBarrier(e, waited.get(), barrier);
            }
            return future.handle((v, error) -> error == null ? CompletableFuture.<Void>completedFuture(null) : passBarrier(error, waited.get(), barrier))
                    .thenCompose(f -> f);
        }

        private CompletableFuture<Void> passBarrier(Throwable error, CompletableFuture<?> waited, PreparationBarrier barrier) {
            failed(owner, wrapped, error);
            if (waited != null) return waited.thenApply(value -> null);
            return barrier.wait(null);
        }

        @Override
        public String getName() {
            return wrapped.getName();
        }

        /** The same listener guarded twice is one listener ({@code registerReloadListenerIfNotPresent} compares them). */
        @Override
        public boolean equals(Object o) {
            return o == this || o instanceof Guarded g && g.wrapped == wrapped;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(wrapped);
        }
    }
}
