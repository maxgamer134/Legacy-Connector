package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * The server resource manager of 1.16 was a {@code ReloadableResourceManager}: mods cast it and registered their data loaders on it at any time
 * (at server start, for the next {@code /reload}). 1.21.1's server manager is a fixed {@code MultiPackResourceManager}, and loaders come only from
 * {@code AddReloadListenerEvent}. This manager reads the running server's resources, and a loader registered on it joins every later data reload
 * through that event (where translated mods' loaders are guarded).
 */
public final class LateReloadListeners1165 extends ReloadableResourceManager {
    private static final List<PreparableReloadListener> LATE = new CopyOnWriteArrayList<>();
    private static volatile boolean subscribed;

    private final Supplier<ResourceManager> live;

    LateReloadListeners1165(Supplier<ResourceManager> live) {
        super(PackType.SERVER_DATA);
        this.live = live;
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
    public Optional<Resource> getResource(ResourceLocation location) {
        return live().getResource(location);
    }

    @Override
    public Set<String> getNamespaces() {
        return live().getNamespaces();
    }

    @Override
    public List<Resource> getResourceStack(ResourceLocation location) {
        return live().getResourceStack(location);
    }

    @Override
    public Map<ResourceLocation, Resource> listResources(String path, Predicate<ResourceLocation> filter) {
        return live().listResources(path, filter);
    }

    @Override
    public Map<ResourceLocation, List<Resource>> listResourceStacks(String path, Predicate<ResourceLocation> filter) {
        return live().listResourceStacks(path, filter);
    }

    @Override
    public Stream<PackResources> listPacks() {
        return live().listPacks();
    }
}
