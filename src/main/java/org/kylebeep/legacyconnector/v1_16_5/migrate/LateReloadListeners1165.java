package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.kylebeep.legacyconnector.core.event.GuardedReloadListeners;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The server resource manager of 1.16 was a {@code ReloadableResourceManager}: mods cast it and registered their data loaders on it at any time
 * (at server start, for the next {@code /reload}). 1.21.1's server manager is a fixed {@code MultiPackResourceManager}, and loaders come only from
 * {@code AddReloadListenerEvent}. This manager reads the running server's resources, and a loader registered on it joins every later data reload
 * through that event (where translated mods' loaders are guarded).
 *
 * <p>Up to 1.15.2 the server was about to start before it loaded its data ({@link #ofOldServer}): a loader registered in that event took part in the world's
 * first load, and was gone with the server. 1.21.1 has loaded the data by then, so such a loader runs once when every mod has heard the event.
 */
public final class LateReloadListeners1165 extends ReloadableResourceManager {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");
    private static final List<PreparableReloadListener> LATE = new CopyOnWriteArrayList<>();
    private static volatile boolean subscribed;

    /** Loaders registered on a server of 1.13.2 to 1.15.2, which end with it. */
    private static final List<PreparableReloadListener> OF_SERVER = new CopyOnWriteArrayList<>();
    /** While a server is about to start: the loaders whose first load is still to come; else null. */
    private static List<PreparableReloadListener> firstLoad;

    private final Supplier<ResourceManager> live;
    private boolean oldServer;

    LateReloadListeners1165(Supplier<ResourceManager> live) {
        super(PackType.SERVER_DATA);
        this.live = live;
        // while a data load asks for its loaders: 1.16's list of them (a mod reads the field and puts its loader at a position)
        List<PreparableReloadListener> loading = ReloadOrder1165.listeners();
        if (loading != null) this.listeners = loading;
    }

    /** The manager of a server of 1.13.2 to 1.15.2. */
    public static LateReloadListeners1165 ofOldServer(MinecraftServer server) {
        LateReloadListeners1165 manager = new LateReloadListeners1165(() -> server == null ? null : server.getResourceManager());
        manager.oldServer = true;
        return manager;
    }

    /** A server is about to start, before any mod hears of it. */
    public static void starting() {
        firstLoad = new ArrayList<>();
    }

    /** Every mod heard that the server is about to start: the loaders registered meanwhile read the world's data, which is there already. */
    public static void started(ResourceManager resources) {
        List<PreparableReloadListener> now = firstLoad;
        firstLoad = null;
        if (now == null) return;
        for (PreparableReloadListener listener : now) {
            try {
                GuardedReloadListeners.guard(listener).reload(CompletableFuture::completedFuture, resources, InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE,
                        Runnable::run, Runnable::run).join();
            } catch (RuntimeException | LinkageError e) {
                LOG.error("The data loader {}, registered as the server started, failed", listener.getName(), e);
            }
        }
    }

    public static void stopped() {
        LATE.removeAll(OF_SERVER);
        OF_SERVER.clear();
    }

    private ResourceManager live() {
        ResourceManager m = live.get();
        return m != null ? m : ResourceManager.Empty.INSTANCE;
    }

    @Override
    public void registerReloadListener(PreparableReloadListener listener) {
        if (listener == null || LATE.contains(listener)) return;
        subscribe();
        LATE.add(listener);
        if (!oldServer) return;
        OF_SERVER.add(listener);
        if (firstLoad != null) firstLoad.add(listener);
    }

    @Override
    public void registerReloadListenerIfNotPresent(PreparableReloadListener listener) {
        registerReloadListener(listener);
    }

    private static void subscribe() {
        if (subscribed) return;
        synchronized (LateReloadListeners1165.class) {
            if (subscribed) return;
            NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> LATE.forEach(event::addListener));
            subscribed = true;
        }
    }

    @Override
    public void close() {
    }

    @Override
    public Optional<Resource> getResource(Identifier location) {
        return live().getResource(location);
    }

    @Override
    public Set<String> getNamespaces() {
        return live().getNamespaces();
    }

    @Override
    public List<Resource> getResourceStack(Identifier location) {
        return live().getResourceStack(location);
    }

    @Override
    public Map<Identifier, Resource> listResources(String path, Predicate<Identifier> filter) {
        return live().listResources(path, filter);
    }

    @Override
    public Map<Identifier, List<Resource>> listResourceStacks(String path, Predicate<Identifier> filter) {
        return live().listResourceStacks(path, filter);
    }

    @Override
    public Stream<PackResources> listPacks() {
        return live().listPacks();
    }
}
