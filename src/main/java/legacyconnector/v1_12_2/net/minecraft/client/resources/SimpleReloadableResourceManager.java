package legacyconnector.v1_12_2.net.minecraft.client.resources;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * The client's resource manager as 1.12 mods see it. Resources are looked up in the mod files first (legacy paths are case sensitive)
 * and then in the game's loaded packs. Reload listeners are told when they register and again on every resource reload, on the render
 * thread (mods upload textures from them).
 */
public class SimpleReloadableResourceManager implements IReloadableResourceManager {
    private final List<IResourceManagerReloadListener> reloadListeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Per-domain pack stacks mods add their own packs to; lookups ask them first. */
    public final java.util.Map<String, FallbackResourceManager> domainResourceManagers = new java.util.concurrent.ConcurrentHashMap<>();
    public final legacyconnector.v1_12_2.net.minecraft.client.resources.data.MetadataSerializer rmMetadataSerializer;

    public SimpleReloadableResourceManager() {
        this(new legacyconnector.v1_12_2.net.minecraft.client.resources.data.MetadataSerializer());
    }

    public SimpleReloadableResourceManager(legacyconnector.v1_12_2.net.minecraft.client.resources.data.MetadataSerializer serializer) {
        this.rmMetadataSerializer = serializer;
        Mcc.SERIALIZER = serializer;
    }

    /**
     * The layer's own state, kept out of this class's declared fields: 1.12 mods find fields of this class by type (IC2's resource profiles take
     * the one {@code Map}, the domain managers, and give up when there are two), so the class declares only the fields 1.12's had.
     */
    private static final class Mcc {
        /** The serializer of the game's resource manager (sections mods registered); the lookups of {@link #find} answer metadata with it. */
        static volatile legacyconnector.v1_12_2.net.minecraft.client.resources.data.MetadataSerializer SERIALIZER;
        static final java.util.Map<Object, java.util.Map<String, java.util.Optional<java.util.Set<String>>>> NAMES =
                java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
        /** The loader proves its own single-archive files; if unavailable, keep the full lookup. */
        static final java.lang.reflect.Method ARCHIVE_NAMESPACE_CHECK = archiveNamespaceCheck();
        static volatile ArchiveIndex ARCHIVE_INDEX;
        /** Listeners told at the start of a reload, per manager (see {@link #mcc$reloading}). */
        static final java.util.Map<SimpleReloadableResourceManager, Set<IResourceManagerReloadListener>> TOLD =
                java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
        /** Set while the layer reads what the loader made for the game (see {@link #mcc$converted}). */
        static final ThreadLocal<Boolean> CONVERTED = new ThreadLocal<>();
        /** How often each listener was told, by class name (see {@link #mcc$listenerRuns}). */
        static final java.util.Map<String, Integer> RUNS = new java.util.concurrent.ConcurrentHashMap<>();
    }

    /** The registered listeners' classes and how often each was told, for tests and diagnosis: {@code [name=times, ...]}. */
    public List<String> mcc$listenerRuns() {
        List<String> out = new ArrayList<>();
        for (var l : reloadListeners) out.add(l.getClass().getName() + "=" + Mcc.RUNS.getOrDefault(l.getClass().getName(), 0));
        return out;
    }

    /** Whether a pack was added for one of its domains (not a 1.12 method). */
    public boolean mcc$has(IResourcePack pack) {
        for (FallbackResourceManager m : domainResourceManagers.values()) if (m.resourcePacks.contains(pack)) return true;
        return false;
    }

    /** Adds a pack for its domains (what 1.12 did on a resource reload; mods call it to add a pack of their own). */
    public void reloadResourcePack(IResourcePack pack) {
        if (pack == null) return;
        for (String domain : pack.getResourceDomains()) {
            domainResourceManagers.computeIfAbsent(domain, d -> new FallbackResourceManager(rmMetadataSerializer)).addResourcePack(pack);
        }
    }

    /** Takes packs out of every domain (hooks answer their packs anew at each reload). */
    public void mcc$remove(java.util.Collection<IResourcePack> packs) {
        if (!packs.isEmpty()) for (FallbackResourceManager m : domainResourceManagers.values()) m.mcc$remove(packs);
    }

    /** Lists a mod's own pack in its domains' stacks, as 1.12's reload did; the stacks' lookups skip it (the game serves those files). */
    public void mcc$addModPack(IResourcePack pack) {
        if (pack == null) return;
        for (String domain : pack.getResourceDomains()) {
            domainResourceManagers.computeIfAbsent(domain, d -> new FallbackResourceManager(rmMetadataSerializer)).mcc$addServed(pack);
        }
    }

    /** Listeners told at the start of this reload (see {@link #mcc$reloading}); the notification queued when they registered must not repeat it. */
    private Set<IResourceManagerReloadListener> toldBeforeStitch() {
        return Mcc.TOLD.computeIfAbsent(this, k -> java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));
    }

    @Override
    public void registerReloadListener(IResourceManagerReloadListener listener) {
        reloadListeners.add(listener);
        notify(listener, true);
    }

    /**
     * Forge 1.12 mods registered their listeners before the game's own, so each reload told them before the models were loaded and the block atlas
     * stitched (their state is rebuilt by the stitch and model events that follow: Tinkers' Construct's texture generator clears itself here and
     * is filled by TextureStitchEvent.Pre). The generated resources are built at the start of a reload, where this runs; the listeners are told again
     * once the game has reloaded ({@link #mcc$reloaded}).
     */
    public void mcc$reloading() {
        Mcc.ARCHIVE_INDEX = null;
        for (var l : reloadListeners) {
            synchronized (toldBeforeStitch()) {
                toldBeforeStitch().add(l);
            }
            notify(l, false);
        }
    }

    /** A mod asked for a refresh, which told every listener before it returned. */
    public void mcc$asked() {
        for (var l : reloadListeners) notify(l, false);
    }

    /**
     * Called after the game reloaded its resources. A model loader told at the start of this reload is left out: the models have been loaded and
     * baked since, and 1.12 told it only before that (CD4017BE_lib drops what its models took from their parent, so they drew no geometry).
     */
    public void mcc$reloaded() {
        Set<IResourceManagerReloadListener> told;
        synchronized (toldBeforeStitch()) {
            told = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            told.addAll(toldBeforeStitch());
            toldBeforeStitch().clear();
        }
        for (var l : reloadListeners) {
            if (l instanceof legacyconnector.v1_12_2.net.minecraftforge.client.model.ICustomModelLoader && told.contains(l)) continue;
            notify(l, false);
        }
    }

    private void notify(IResourceManagerReloadListener listener, boolean registration) {
        Runnable run = () -> {
            if (registration) {
                synchronized (toldBeforeStitch()) {
                    // the reload already told it, after which the state it rebuilds was filled: this stale call must not clear it
                    if (toldBeforeStitch().contains(listener)) return;
                }
            }
            Mcc.RUNS.merge(listener.getClass().getName(), 1, Integer::sum);
            try {
                listener.onResourceManagerReload(this);
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Client").warn("A resource reload listener ({}) failed", listener.getClass().getName(), e);
            }
        };
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient() || com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) run.run();
        else com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(run::run);
    }

    @Override
    public Set<String> getResourceDomains() {
        Set<String> out = new java.util.TreeSet<>();
        for (var info : net.neoforged.fml.ModList.get().getMods()) out.add(info.getModId());
        out.add("minecraft");
        return out;
    }

    @Override
    public IResource getResource(ResourceLocation location) throws IOException {
        if (org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.RESOURCE_LOOKUP.listed() && org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.RESOURCE_LOOKUP.active()) { // coremod hook site (no-op unless listed)
            Object[] answer = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.RESOURCE_LOOKUP.answer(location); // a hook for a location subclass of its own: null for other locations
            if (answer != null && answer[0] instanceof IResource resource) return resource;
        }
        FallbackResourceManager added = domainResourceManagers.get(location.getNamespace());
        if (added != null && added.mcc$serves()) {
            try {
                return added.getResource(location);
            } catch (IOException e) {
                // not in the packs mods added
            }
        }
        List<IResource> all = find(location, true);
        if (all.isEmpty()) throw new java.io.FileNotFoundException(location.toString());
        return all.get(0);
    }

    /**
     * The file as what stands in for the game's own model loader needs it: today's names in it, where the mods' code gets the text its mod wrote. Asked
     * through {@link #getResource} like any other file, so packs and hooks of mods answer it too.
     */
    public static IResource mcc$converted(ResourceLocation location) throws IOException {
        Boolean before = Mcc.CONVERTED.get();
        Mcc.CONVERTED.set(Boolean.TRUE);
        try {
            return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getResourceManager().getResource(location);
        } finally {
            if (before == null) Mcc.CONVERTED.remove();
            else Mcc.CONVERTED.set(before);
        }
    }

    /** Every file of the name, the lowest pack's first as in 1.12.2: the game's, the mods' as they were loaded, the packs the player chose. */
    @Override
    public List<IResource> getAllResources(ResourceLocation location) throws IOException {
        List<IResource> all = find(location, false);
        FallbackResourceManager added = domainResourceManagers.get(location.getNamespace());
        if (added != null && added.mcc$serves()) {
            try {
                all.addAll(added.getAllResources(location));
            } catch (IOException e) {
                // not in the packs mods added
            }
        }
        if (all.isEmpty()) throw new java.io.FileNotFoundException(location.toString());
        return all;
    }

    private static List<IResource> find(ResourceLocation location, boolean first) throws IOException {
        List<IResource> out = new ArrayList<>();
        String ns = org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(location.getNamespace()); // the folder in the translated jars
        String raw = location.getPath();
        String lower = org.kylebeep.legacyconnector.core.Ids.normalizePath(raw);
        boolean client = net.neoforged.fml.loading.FMLEnvironment.dist.isClient();
        // a resource pack the player chose lies above the mods' jars
        if (client && first && Client.chosen(location, ns, lower, out, true)) return out;
        boolean converted = Mcc.CONVERTED.get() != null, fromGame = false;
        for (var file : archivesForNamespace(ns)) {
            java.util.Set<String> names = namesOf(file, ns);
            java.util.function.Function<String[], Path> resolve = names == null ? file.getFile()::findResource
                    : parts -> names.contains(String.join("/", parts)) ? file.getFile().findResource(parts) : null;
            Path p = findModResource(resolve, ns, raw, lower, converted);
            if (p != null) {
                byte[] meta = org.kylebeep.legacyconnector.core.pack.ModAssetIndex.sections(converted ? null
                        : regular(resolve.apply(new String[] {"legacyconnector_written", "assets", ns, lower + ".mcmeta"})), p.resolveSibling(p.getFileName() + ".mcmeta"));
                byte[] stored = Files.readAllBytes(p);
                boolean game = ns.equals("minecraft") && org.kylebeep.legacyconnector.core.pack.ModAssetIndex.isGame(file);
                fromGame |= game;
                if (game) stored = org.kylebeep.legacyconnector.core.pack.GreyPng.coloured(stored);
                out.add(new Resource(location, org.kylebeep.legacyconnector.v1_12_2.Assets1122.ownModelRead(ns, lower, stored), meta, file.getFile().getFileName()));
                if (first) return out;
            }
        }
        java.util.Collections.reverse(out); // asked from the top, listed from the bottom
        if (client) Client.find(location, out, first, fromGame);
        if (client && !first) Client.chosen(location, ns, lower, out, false);
        return out;
    }

    /**
     * Every file under a mod file's {@code assets/<namespace>} (and its {@code legacyconnector_raw} copy), listed once per mod file and
     * namespace: a 1.12 resource lookup then tests a set instead of probing up to four paths through the union file system per archive
     * (thousands of lookups while mods load and models are translated). Mod files do not change while the game runs. Null when the
     * listing failed: then the paths are probed as before.
     */
    // the listing per mod file is Mcc.NAMES

    private static java.util.Set<String> namesOf(net.neoforged.neoforgespi.language.IModFileInfo info, String ns) {
        var file = info.getFile();
        var byNs = Mcc.NAMES.computeIfAbsent(file, k -> new java.util.concurrent.ConcurrentHashMap<>());
        return byNs.computeIfAbsent(ns, k -> {
            java.util.Set<String> out = new java.util.HashSet<>();
            try {
                for (String[] root : new String[][] {{"assets", ns}, {"legacyconnector_raw", "assets", ns}, {"legacyconnector_written", "assets", ns}}) {
                    Path dir = file.findResource(root);
                    if (dir == null || !Files.isDirectory(dir)) continue;
                    String prefix = String.join("/", root);
                    try (var walk = Files.walk(dir)) {
                        walk.filter(Files::isRegularFile).forEach(f -> {
                            String rel = dir.relativize(f).toString().replace('\\', '/');
                            out.add(prefix + "/" + rel);
                        });
                    }
                }
                return java.util.Optional.of(out);
            } catch (IOException | RuntimeException e) {
                return java.util.Optional.empty();
            }
        }).orElse(null);
    }


    /** Cache only the proven archive namespace filter, never resource data or pack results. */
    private record ArchiveIndex(
            List<net.neoforged.neoforgespi.language.IModFileInfo> files,
            java.util.concurrent.ConcurrentMap<String, List<net.neoforged.neoforgespi.language.IModFileInfo>> namespaces) {}


    private static List<net.neoforged.neoforgespi.language.IModFileInfo> archivesForNamespace(String namespace) {
        var files = net.neoforged.fml.ModList.get().getModFiles();
        ArchiveIndex index = Mcc.ARCHIVE_INDEX;
        if (index == null || !sameFiles(index.files(), files)) {
            index = new ArchiveIndex(List.copyOf(files), new java.util.concurrent.ConcurrentHashMap<>());
            Mcc.ARCHIVE_INDEX = index;
        }
        final ArchiveIndex snapshot = index;
        return index.namespaces().computeIfAbsent(namespace, name -> org.kylebeep.legacyconnector.core.pack.ModAssetIndex.inOldOrder().stream()
                .filter(file -> archiveMayContain(file.getFile(), name)).toList());
    }

    private static boolean sameFiles(List<net.neoforged.neoforgespi.language.IModFileInfo> a,
            List<net.neoforged.neoforgespi.language.IModFileInfo> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (a.get(i) != b.get(i)) return false;
        return true;
    }

    private static java.lang.reflect.Method archiveNamespaceCheck() {
        try {
            return Class.forName("org.kylebeep.legacyconnector.loader.SingleArchiveResources")
                    .getMethod("mayContain", Object.class, String.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    private static boolean archiveMayContain(Object file, String namespace) {
        if (Mcc.ARCHIVE_NAMESPACE_CHECK == null) return true;
        try {
            return (boolean) Mcc.ARCHIVE_NAMESPACE_CHECK.invoke(null, file, namespace);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return true;
        }
    }

    /**
     * The original of a model, blockstate or .mcmeta file that is kept beside the converted one comes first (a text the mod fills in itself), then the mod file.
     * A path that is normalized already is not probed twice. {@code converted}: the file made for the game where the mod's own text is kept only for the mod.
     */
    static Path findModResource(java.util.function.Function<String[], Path> resolve, String ns, String raw, String lower, boolean converted) {
        if (raw.startsWith("models/") || raw.startsWith("blockstates/") || raw.endsWith(".mcmeta")) {
            for (String kept : converted ? new String[] {"legacyconnector_raw"} : new String[] {"legacyconnector_raw", "legacyconnector_written"}) {
                Path p = regular(resolve.apply(new String[] {kept, "assets", ns, raw}));
                if (p != null) return p;
                if (!raw.equals(lower)) {
                    p = regular(resolve.apply(new String[] {kept, "assets", ns, lower}));
                    if (p != null) return p;
                }
            }
        }
        Path p = regular(resolve.apply(new String[] {"assets", ns, raw}));
        if (p != null || raw.equals(lower)) return p;
        return regular(resolve.apply(new String[] {"assets", ns, lower}));
    }

    private static Path regular(Path path) {
        return path != null && Files.isRegularFile(path) ? path : null;
    }

    /** The game's own packs (vanilla assets, resource packs), client only. */
    private static final class Client {
        /** Whether a pack of the game's is a mod's jar, or the game's own files where those were listed already. */
        static boolean archive(String pack, boolean fromGame) {
            return pack.startsWith("mod/") && pack.indexOf(':') < 0 || fromGame && pack.equals("vanilla");
        }

        /** Adds the file from the resource packs the player chose; true when one has it. A vanilla texture may have its 1.12 name there or today's. */
        static boolean chosen(ResourceLocation location, String ns, String lower, List<IResource> out, boolean first) {
            String today = today(ns, lower);
            for (String path : today.equals(lower) ? List.of(lower) : List.of(lower, today)) {
                var id = net.minecraft.resources.ResourceLocation.tryBuild(ns, path);
                var found = first ? org.kylebeep.legacyconnector.core.pack.ChosenPacks.find(id) : null;
                var all = first ? found == null ? List.<org.kylebeep.legacyconnector.core.pack.ChosenPacks.Found>of() : List.of(found)
                        : org.kylebeep.legacyconnector.core.pack.ChosenPacks.all(id);
                for (var f : all) out.add(new Resource(location, f.bytes(), f.mcmeta(), f.pack()));
                if (!all.isEmpty()) return true;
            }
            return false;
        }

        /** A vanilla texture under its 1.12 folder and name (minecraft:textures/blocks/gravel.png: Extra Utilities 2 reads them to draw its own) by today's. */
        private static String today(String namespace, String path) {
            if (!namespace.equals("minecraft") || !path.endsWith(".png") || !path.startsWith("textures/blocks/") && !path.startsWith("textures/items/")) return path;
            return "textures/" + org.kylebeep.legacyconnector.v1_12_2.VanillaTextures1122.modern(path.substring("textures/".length(), path.length() - 4)) + ".png";
        }

        /** {@code fromGame}: the mods' archives, already asked, have given the game's own file too. */
        static void find(ResourceLocation location, List<IResource> out, boolean first, boolean fromGame) throws IOException {
            boolean asked = !out.isEmpty();
            var manager = net.minecraft.client.Minecraft.getInstance().getResourceManager();
            String path = today(location.getNamespace(), location.getPath());
            // the game's horse skins, as the sheets the horse model of 1.12 is drawn with
            byte[] horse = location.getNamespace().equals("minecraft") ? org.kylebeep.legacyconnector.core.client.LegacyHorseSheets.png(path) : null;
            if (horse != null) {
                out.add(new Resource(location, horse, null, "vanilla"));
                return;
            }
            // sheets put together from today's files (all paintings, the map markers), as they are for binding
            byte[] sheet = location.getNamespace().equals("minecraft") ? org.kylebeep.legacyconnector.v1_7_10.client.LegacyEntityTextures.sheetFile(path) : null;
            if (sheet != null) {
                out.add(new Resource(location, sheet, null, "vanilla"));
                return;
            }
            var id = net.minecraft.resources.ResourceLocation.tryBuild(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(location.getNamespace()), path);
            if (id == null) id = location.mcc$modern();
            for (var r : manager.getResourceStack(id)) {
                // asked in their own place, as chosen for the reload that is running
                if (org.kylebeep.legacyconnector.core.pack.ChosenPacks.chosen(r.sourcePackId())) continue;
                // the packs over the mods' jars and the game's: the archives gave these files
                if (asked && archive(r.sourcePackId(), fromGame)) continue;
                byte[] bytes;
                try (var in = r.open()) {
                    bytes = in.readAllBytes();
                }
                if (id.getNamespace().equals("minecraft")) bytes = org.kylebeep.legacyconnector.core.pack.GreyPng.coloured(bytes);
                byte[] meta = org.kylebeep.legacyconnector.core.pack.ChosenPacks.current(manager, id.withPath(id.getPath() + ".mcmeta")).orElse(null);
                out.add(new Resource(location, bytes, meta, r.sourcePackId()));
                if (first) return;
            }
            if (out.isEmpty() && id != null) {
                // while the resource packs are being built (a mod making sprites from vanilla textures), the game's manager has no packs yet
                // An empty output here means the resource stack above was empty; do not query every pack a second time.
                var supplier = net.minecraft.client.Minecraft.getInstance().getVanillaPackResources()
                        .getResource(net.minecraft.server.packs.PackType.CLIENT_RESOURCES, id);
                if (supplier != null) {
                    try (var in = supplier.get()) {
                        out.add(new Resource(location, org.kylebeep.legacyconnector.core.pack.GreyPng.coloured(in.readAllBytes()), null, "vanilla"));
                    }
                }
            }
        }
    }

    /** {@code mcmeta} holds the resource's .mcmeta file, or null; sections are read on request (mods read the "animation" section of their own textures). */
    private record Resource(ResourceLocation location, byte[] bytes, byte[] mcmeta, String pack) implements IResource {
        @Override
        public ResourceLocation getResourceLocation() {
            return location;
        }

        @Override
        public java.io.InputStream getInputStream() {
            return new ByteArrayInputStream(bytes);
        }

        @Override
        public boolean hasMetadata() {
            return mcmeta != null;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T extends legacyconnector.v1_12_2.net.minecraft.client.resources.data.IMetadataSection> T getMetadata(String sectionName) {
            return mcmeta == null ? null : (T) legacyconnector.v1_12_2.net.minecraft.client.resources.data.MetadataSerializer.mcc$parse(Mcc.SERIALIZER, mcmeta, sectionName);
        }

        @Override
        public String getResourcePackName() {
            return pack;
        }

        @Override
        public void close() {
        }
    }
}
