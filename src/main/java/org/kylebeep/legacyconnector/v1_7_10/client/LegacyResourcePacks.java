package org.kylebeep.legacyconnector.v1_7_10.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResource;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourcePack;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSection;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSerializer;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;

/**
 * Resource packs that legacy mods add to the game at run time: packs put into {@code Minecraft.defaultResourcePacks}
 * (by reflection, then {@code refreshResources}), packs handed to {@code SimpleReloadableResourceManager.reloadResourcePack}
 * or to a domain's {@code FallbackResourceManager}, and repository entries a mod made active. Legacy lookups through the
 * game's resource manager find them first (the newest wins, as in 1.7.10), and {@code LegacyModPacks} serves them to the
 * modern game (textures, sounds). The pack of a mod container is skipped: its assets are in the game already, translated, and what a custom
 * pack class has beyond them is served by {@code LegacyModPacks}.
 */
public final class LegacyResourcePacks {
    private LegacyResourcePacks() {}

    /**
     * {@code Minecraft.defaultResourcePacks}, which is also FML's {@code resourcePackList} (mods add to it by reflection). Kept here so lookups made before the client
     * exists (or on a server) do not have to load the legacy Minecraft class. An {@code ArrayList} as in the game: mods cast it to one (Better Questing).
     */
    public static final List DEFAULT_PACKS = new Packs();

    /** Mods add to the list while other threads read it. */
    private static final class Packs extends ArrayList<Object> {
        @Override
        public synchronized boolean add(Object pack) {
            return super.add(pack);
        }

        @Override
        public synchronized void add(int index, Object pack) {
            super.add(index, pack);
        }

        @Override
        public synchronized boolean remove(Object pack) {
            return super.remove(pack);
        }

        @Override
        public synchronized boolean contains(Object pack) {
            return super.contains(pack);
        }

        @Override
        public synchronized Object[] toArray() {
            return super.toArray();
        }
    }

    /** The default packs as they are now: the game's own assets at the bottom, as 1.7.10 put them there first, the mods' jars and what mods added to the list. */
    static List<IResourcePack> defaultPacks() {
        List<IResourcePack> out = new ArrayList<>();
        IResourcePack game = legacyconnector.v1_7_10.net.minecraft.client.resources.DefaultResourcePack.mcc$INSTANCE;
        if (!DEFAULT_PACKS.contains(game)) out.add(game);
        for (Object o : DEFAULT_PACKS.toArray()) if (o instanceof IResourcePack pack) out.add(pack);
        return out;
    }

    /** Packs given to reloadResourcePack or addResourcePack, oldest first. */
    private static final List<IResourcePack> ADDED = new CopyOnWriteArrayList<>();

    public static void add(IResourcePack pack) {
        if (pack != null && !ADDED.contains(pack)) ADDED.add(pack);
    }

    /** The packs FML made for mod containers: listed among the default packs for mods that look there, but not packs a mod added. */
    private static final Set<Object> CONTAINERS = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    /** Marks the pack of a mod container. */
    public static void container(Object pack) {
        CONTAINERS.add(pack);
    }

    /** What coremod hooks in {@code Minecraft.refreshResources} added at the last resource load: behind the default packs, and behind the player's. */
    private static volatile List<IResourcePack> hooked = List.of();
    private static volatile List<IResourcePack> forced = List.of();

    /** Asks the hooks again, as each {@code refreshResources} did (a resource load starts). */
    public static void askHooks() {
        hooked = added(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClient.RESOURCE_PACKS);
        forced = added(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClient.RESOURCE_PACKS_FORCED);
    }

    private static List<IResourcePack> added(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site site) {
        if (!site.listed() || !site.active()) return List.of();
        ArrayList<Object> list = new ArrayList<>(java.util.Arrays.asList(DEFAULT_PACKS.toArray()));
        Set<Object> before = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        before.addAll(list);
        try {
            site.fire(list);
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/ModPacks").warn("A hook that adds resource packs failed", e);
        }
        List<IResourcePack> out = new ArrayList<>();
        for (Object o : list) if (!before.contains(o)) add(out, o);
        return List.copyOf(out);
    }

    /** The packs hooks put behind the player's, lowest priority first. */
    public static List<IResourcePack> forced() {
        return forced;
    }

    /** Every pack mods added, lowest priority first. */
    public static List<IResourcePack> injected() {
        List<IResourcePack> out = behindPlayers();
        for (IResourcePack p : forced) {
            out.remove(p);
            out.add(p);
        }
        return out;
    }

    /** The added packs that lie below the player's, lowest priority first. */
    public static List<IResourcePack> behindPlayers() {
        List<IResourcePack> out = new ArrayList<>();
        try {
            for (Object o : DEFAULT_PACKS.toArray()) add(out, o);
            for (IResourcePack p : hooked) add(out, p);
            for (Object o : legacyconnector.v1_7_10.net.minecraft.client.resources.ResourcePackRepository.INSTANCE.mcc$modEntryPacks()) add(out, o);
        } catch (RuntimeException | LinkageError e) {
            // not on a client yet
        }
        for (IResourcePack p : ADDED) add(out, p);
        return out;
    }

    private static void add(List<IResourcePack> out, Object o) {
        if (!(o instanceof IResourcePack pack) || o instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.FMLContainerHolder
                || o instanceof ModernPack || CONTAINERS.contains(o) || out.contains(pack)) return;
        out.add(pack);
    }

    /** The newest added pack that has the resource, as a resource; null when none has it. */
    public static IResource find(ResourceLocation location) {
        List<IResourcePack> packs = injected();
        for (int i = packs.size() - 1; i >= 0; i--) {
            IResourcePack pack = packs.get(i);
            try {
                if (pack.resourceExists(location)) return resource(pack, location);
            } catch (IOException | RuntimeException | LinkageError e) {
                // a broken pack serves nothing
            }
        }
        return null;
    }

    /** The domains of these packs. */
    public static Set<String> domains(List<IResourcePack> packs) {
        Set<String> out = new HashSet<>();
        for (IResourcePack pack : packs) {
            try {
                Set<?> domains = pack.getResourceDomains();
                if (domains != null) for (Object d : domains) if (d instanceof String s) out.add(s);
            } catch (RuntimeException | LinkageError ignored) {
                // a broken pack serves nothing
            }
        }
        return out;
    }

    /** A resource of a pack, read at once (legacy IResource streams do not throw). */
    public static IResource resource(IResourcePack pack, ResourceLocation location) throws IOException {
        byte[] bytes;
        try (InputStream in = pack.getInputStream(location)) {
            if (in == null) throw new FileNotFoundException(location.toString());
            bytes = in.readAllBytes();
        }
        byte[] meta = null;
        ResourceLocation metaLocation = new ResourceLocation(location.getResourceDomain(), location.getResourcePath() + ".mcmeta");
        try {
            if (pack.resourceExists(metaLocation)) {
                try (InputStream in = pack.getInputStream(metaLocation)) {
                    if (in != null) meta = in.readAllBytes();
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // no metadata
        }
        final byte[] metadata = meta;
        String name = pack.getPackName();
        return new IResource() {
            @Override
            public InputStream getInputStream() {
                return new ByteArrayInputStream(bytes);
            }

            @Override
            public boolean hasMetadata() {
                return metadata != null;
            }

            @Override
            public IMetadataSection getMetadata(String section) {
                return metadata == null ? null : IMetadataSerializer.mcc$parse(metadata, section);
            }

            @Override
            public String getResourcePackName() {
                return name;
            }
        };
    }

    /**
     * A modern pack (a resource pack the player chose, the server's pack) as a legacy pack. In 1.7.10 every pack in the repository was
     * a file or folder pack: mods cast the selected pack to {@code AbstractResourcePack} and read files by name through
     * {@code getInputStreamByName} (a texture loader behind many item renderers and HUDs; the cast threw), or test for the zip or folder
     * kind. A pack is a {@code FileResourcePack} when it came from a zip, a {@code FolderResourcePack} when it came from a folder, and
     * a plain {@code AbstractResourcePack} otherwise (built-in and server packs).
     */
    public interface ModernPack extends IResourcePack, Closeable {
        Pack mcc$pack();

        @Override
        void close();
    }

    /** The legacy view of a modern pack, of the kind its source is. */
    public static IResourcePack modernPack(Pack pack) {
        java.io.File file = packFile(pack);
        if (file.isDirectory()) return new ModernFolderPack(pack, file);
        if (file.isFile()) return new ModernFilePack(pack, file);
        return new ModernOtherPack(pack, file);
    }

    /** The file or folder a player's pack came from ({@code file/<name>} under resourcepacks), else a name-only stand-in. */
    private static java.io.File packFile(Pack pack) {
        String id = pack.getId();
        String name = id.startsWith("file/") ? id.substring("file/".length()) : id;
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc != null && id.startsWith("file/") ? new java.io.File(mc.getResourcePackDirectory().toFile(), name) : new java.io.File(name);
    }

    /** Reads a modern pack for the legacy views. */
    private static final class ModernAccess {
        final Pack pack;
        private PackResources resources;

        ModernAccess(Pack pack) {
            this.pack = pack;
        }

        private synchronized PackResources resources() {
            if (resources == null) resources = pack.open();
            return resources;
        }

        /** {@code assets/<domain>/<path>} (or a root file such as pack.mcmeta) of the modern pack. */
        private net.minecraft.server.packs.resources.IoSupplier<InputStream> supplier(String name) {
            String n = name.startsWith("/") ? name.substring(1) : name;
            if (n.startsWith("assets/")) {
                int slash = n.indexOf('/', "assets/".length());
                if (slash < 0) return null;
                String domain = n.substring("assets/".length(), slash), path = n.substring(slash + 1);
                return org.kylebeep.legacyconnector.core.client.LegacyHorseSheets.inPack(resources(), TextureLocations.modern(domain, path));
            }
            try {
                return resources().getRootResource(n.split("/"));
            } catch (IllegalArgumentException e) {
                // A legacy name modern locations reject (capital letters, as in a class-path texture folder): read the pack's own
                // folder or zip entry, as 1.7.10's file and folder packs did; absent, the caller gets the usual FileNotFoundException.
                return rawEntry(n);
            }
        }

        /** The pack folder's file or the pack zip's entry by its exact legacy name, else null. */
        private net.minecraft.server.packs.resources.IoSupplier<InputStream> rawEntry(String n) {
            java.io.File file = packFile(pack);
            if (file.isDirectory()) {
                java.io.File f = org.kylebeep.legacyconnector.core.SafePaths.inside(file, n);
                return f != null && f.isFile() ? () -> new java.io.FileInputStream(f) : null;
            }
            if (!file.isFile()) return null;
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file)) {
                if (zip.getEntry(n) == null) return null;
            } catch (IOException e) {
                return null;
            }
            return () -> {
                java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file);
                InputStream in = zip.getInputStream(zip.getEntry(n));
                return new java.io.FilterInputStream(in) {
                    @Override
                    public void close() throws IOException {
                        try {
                            super.close();
                        } finally {
                            zip.close();
                        }
                    }
                };
            };
        }

        InputStream byName(String name) throws IOException {
            var supplier = supplier(name);
            if (supplier == null) throw new FileNotFoundException(name);
            return supplier.get();
        }

        boolean hasName(String name) {
            try {
                return supplier(name) != null;
            } catch (RuntimeException e) {
                return false;
            }
        }

        private net.minecraft.server.packs.resources.IoSupplier<InputStream> supplier(ResourceLocation location) {
            return org.kylebeep.legacyconnector.core.client.LegacyHorseSheets.inPack(resources(),
                    TextureLocations.modern(location.getResourceDomain(), location.getResourcePath()));
        }

        InputStream open(ResourceLocation location) throws IOException {
            var supplier = supplier(location);
            if (supplier == null) throw new FileNotFoundException(location.toString());
            return supplier.get();
        }

        boolean exists(ResourceLocation location) {
            try {
                return supplier(location) != null;
            } catch (RuntimeException e) {
                return false;
            }
        }

        Set<String> domains() {
            return new HashSet<>(resources().getNamespaces(PackType.CLIENT_RESOURCES));
        }

        BufferedImage image() throws IOException {
            var icon = resources().getRootResource("pack.png");
            if (icon == null) return null;
            try (InputStream in = icon.get()) {
                return javax.imageio.ImageIO.read(in);
            }
        }

        String name() {
            String id = pack.getId();
            return id.startsWith("file/") ? id.substring("file/".length()) : id;
        }

        synchronized void close() {
            if (resources != null) {
                resources.close();
                resources = null;
            }
        }
    }

    /** A modern pack read from {@code FileResourcePack}'s kind of source; everything comes from the modern pack (1.7.10 paths mapped). */
    public static final class ModernFilePack extends legacyconnector.v1_7_10.net.minecraft.client.resources.FileResourcePack implements ModernPack {
        private final ModernAccess access;

        ModernFilePack(Pack pack, java.io.File file) {
            super(file);
            this.access = new ModernAccess(pack);
        }

        @Override public Pack mcc$pack() { return access.pack; }
        @Override protected InputStream getInputStreamByName(String name) throws IOException { return access.byName(name); }
        @Override public boolean hasResourceName(String name) { return access.hasName(name); }
        @Override public InputStream getInputStream(ResourceLocation location) throws IOException { return access.open(location); }
        @Override public boolean resourceExists(ResourceLocation location) { return access.exists(location); }
        @Override public Set getResourceDomains() { return access.domains(); }
        @Override public IMetadataSection getPackMetadata(IMetadataSerializer serializer, String section) { return null; }
        @Override public BufferedImage getPackImage() throws IOException { return access.image(); }
        @Override public String getPackName() { return access.name(); }
        @Override public void close() { access.close(); }
    }

    /** A modern pack read from {@code FolderResourcePack}'s kind of source; everything comes from the modern pack (1.7.10 paths mapped). */
    public static final class ModernFolderPack extends legacyconnector.v1_7_10.net.minecraft.client.resources.FolderResourcePack implements ModernPack {
        private final ModernAccess access;

        ModernFolderPack(Pack pack, java.io.File file) {
            super(file);
            this.access = new ModernAccess(pack);
        }

        @Override public Pack mcc$pack() { return access.pack; }
        @Override protected InputStream getInputStreamByName(String name) throws IOException { return access.byName(name); }
        @Override public boolean hasResourceName(String name) { return access.hasName(name); }
        @Override public InputStream getInputStream(ResourceLocation location) throws IOException { return access.open(location); }
        @Override public boolean resourceExists(ResourceLocation location) { return access.exists(location); }
        @Override public Set getResourceDomains() { return access.domains(); }
        @Override public IMetadataSection getPackMetadata(IMetadataSerializer serializer, String section) { return null; }
        @Override public BufferedImage getPackImage() throws IOException { return access.image(); }
        @Override public String getPackName() { return access.name(); }
        @Override public void close() { access.close(); }
    }

    /** A modern pack read from {@code AbstractResourcePack}'s kind of source; everything comes from the modern pack (1.7.10 paths mapped). */
    public static final class ModernOtherPack extends legacyconnector.v1_7_10.net.minecraft.client.resources.AbstractResourcePack implements ModernPack {
        private final ModernAccess access;

        ModernOtherPack(Pack pack, java.io.File file) {
            super(file);
            this.access = new ModernAccess(pack);
        }

        @Override public Pack mcc$pack() { return access.pack; }
        @Override protected InputStream getInputStreamByName(String name) throws IOException { return access.byName(name); }
        @Override public boolean hasResourceName(String name) { return access.hasName(name); }
        @Override public InputStream getInputStream(ResourceLocation location) throws IOException { return access.open(location); }
        @Override public boolean resourceExists(ResourceLocation location) { return access.exists(location); }
        @Override public Set getResourceDomains() { return access.domains(); }
        @Override public IMetadataSection getPackMetadata(IMetadataSerializer serializer, String section) { return null; }
        @Override public BufferedImage getPackImage() throws IOException { return access.image(); }
        @Override public String getPackName() { return access.name(); }
        @Override public void close() { access.close(); }
    }
}
