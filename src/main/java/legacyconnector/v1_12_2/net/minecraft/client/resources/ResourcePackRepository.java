package legacyconnector.v1_12_2.net.minecraft.client.resources;

import com.google.common.util.concurrent.ListenableFuture;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.resources.data.IMetadataSection;
import legacyconnector.v1_12_2.net.minecraft.client.resources.data.MetadataSerializer;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * The resource packs the player can choose ({@code Minecraft.getResourcePackRepository()}), a view over the game's pack repository: the
 * entries are the game's packs, the active ones its selected packs, and choosing entries selects them and reloads the resources.
 *
 * <p>One a mod makes for a folder of its own keeps its own list, as 1.12.2's did: the packs of that folder.
 */
public class ResourcePackRepository {
    public final IResourcePack rprDefaultResourcePack;
    public final MetadataSerializer rprMetadataSerializer;
    private final File dirResourcepacks;
    /** The list of a mod's own folder ({@link #mcc$own}), null for the view of the game's. */
    private final Own mcc$own;

    /** The packs of a folder the game does not know. */
    private static final class Own {
        List<Entry> all = new ArrayList<>();
        final List<Entry> chosen = new ArrayList<>();
    }

    public ResourcePackRepository(File dirResourcepacks, File dirServerResourcepacks, IResourcePack defaultPack, MetadataSerializer serializer,
            legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings settings) {
        this.dirResourcepacks = dirResourcepacks;
        this.rprDefaultResourcePack = defaultPack;
        this.rprMetadataSerializer = serializer;
        this.mcc$own = settings == null || mcc$gameFolder(dirResourcepacks) ? null : new Own(); // the layer's own one comes without settings
        if (settings == null) return;
        if (mcc$own != null && !dirResourcepacks.isDirectory() && !dirResourcepacks.mkdirs()) LOG.warn("Unable to create resourcepack folder: {}", dirResourcepacks);
        updateRepositoryEntriesAll();
        if (mcc$own == null) return;
        List<String> names = legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings.mcc$get$resourcePacks(settings);
        List<String> older = legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings.mcc$get$incompatibleResourcePacks(settings);
        for (String name : new ArrayList<>(names)) {
            for (Entry e : mcc$own.all) {
                if (!e.getResourcePackName().equals(name)) continue;
                if (e.getPackFormat() == 3 || older.contains(name)) mcc$own.chosen.add(e);
                else LOG.warn("Resource pack {} is not chosen: it is made for another version", name);
                break;
            }
        }
    }

    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger("LegacyConnector/ResourcePacks");

    private static boolean mcc$gameFolder(File dir) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc != null && dir.getAbsoluteFile().toPath().normalize().equals(mc.getResourcePackDirectory().toAbsolutePath().normalize());
    }

    /** Whether the list is a mod's own, of a folder the game does not look into (not a 1.12 method). */
    public boolean mcc$own() {
        return mcc$own != null;
    }

    private static net.minecraft.server.packs.repository.PackRepository modern() {
        return net.minecraft.client.Minecraft.getInstance().getResourcePackRepository();
    }

    public File getDirResourcepacks() {
        return dirResourcepacks;
    }

    /** Finds packs added to the folder since the last scan. */
    public void updateRepositoryEntriesAll() {
        if (mcc$own != null) mcc$look(mcc$own);
        else modern().reload();
    }

    /** 1.12.2's own search: zip files and folders with a pack.mcmeta; a pack that was there keeps its entry, one that cannot be read is no entry. */
    private void mcc$look(Own own) {
        List<Entry> found = new ArrayList<>();
        File[] files = dirResourcepacks.listFiles(f -> f.isFile() && f.getName().endsWith(".zip") || f.isDirectory() && new File(f, "pack.mcmeta").isFile());
        if (files != null) for (File file : files) {
            Entry e = new Entry(file);
            int known = own.all.indexOf(e);
            if (known >= 0) {
                found.add(own.all.get(known));
                continue;
            }
            try {
                e.updateResourcePack();
                found.add(e);
            } catch (Exception broken) {
                LOG.debug("{} is no resource pack", file, broken);
            }
        }
        List<Entry> gone = new ArrayList<>(own.all);
        gone.removeAll(found);
        for (Entry e : gone) e.closeResourcePack();
        own.all = found;
    }

    /** Packs of the player's folder: what 1.12.2 listed, each with its file. The game's own, the mods' and the server's packs are no entries. */
    static boolean mcc$listed(String id) {
        return id.startsWith("file/");
    }

    /** The ids to select: what is not the player's choice stays, then the entries, the lowest first. */
    static List<String> mcc$selection(List<String> selected, List<String> entries) {
        List<String> ids = new ArrayList<>();
        for (String id : selected) if (!mcc$listed(id)) ids.add(id);
        for (String id : entries) if (!ids.contains(id)) ids.add(id);
        return ids;
    }

    /** Every pack the player can choose. */
    public List<Entry> getRepositoryEntriesAll() {
        if (mcc$own != null) return List.copyOf(mcc$own.all);
        List<Entry> out = new ArrayList<>();
        for (var pack : modern().getAvailablePacks()) if (mcc$listed(pack.getId())) out.add(new Entry(pack));
        return out;
    }

    /** The active packs, lowest priority first. */
    public List<Entry> getRepositoryEntries() {
        if (mcc$own != null) return List.copyOf(mcc$own.chosen);
        List<Entry> out = new ArrayList<>();
        for (var pack : modern().getSelectedPacks()) if (mcc$listed(pack.getId())) out.add(new Entry(pack));
        return out;
    }

    /** Makes these the active packs (the game's required packs stay) and reloads the resources. */
    public void setRepositories(List<Entry> entries) {
        if (mcc$own != null) { // served from the next reload on (Minecraft.refreshResources), which the caller asks for
            List<Entry> chosen = List.copyOf(entries);
            mcc$own.chosen.clear();
            mcc$own.chosen.addAll(chosen);
            return;
        }
        modern().setSelected(mcc$selection(modern().getSelectedPacks().stream().map(net.minecraft.server.packs.repository.Pack::getId).toList(),
                entries.stream().filter(e -> e.pack != null).map(e -> e.pack.getId()).toList()));
        var mc = net.minecraft.client.Minecraft.getInstance();
        mc.options.updateResourcePacks(modern());
    }

    /** The server's resource pack is handled by the game when it asks; mods cannot set one. */
    public IResourcePack getServerResourcePack() {
        return null;
    }

    public ListenableFuture<Object> downloadResourcePack(String url, String hash) {
        return com.google.common.util.concurrent.Futures.immediateFailedFuture(new UnsupportedOperationException("server packs are downloaded by the game"));
    }

    public ListenableFuture<Object> setServerResourcePack(File file) {
        return com.google.common.util.concurrent.Futures.immediateFailedFuture(new UnsupportedOperationException("server packs are applied by the game"));
    }

    /** Drops the server's pack: the game's own pack manager does it when leaving the server. */
    public void clearResourcePack() {
        try {
            net.minecraft.client.Minecraft.getInstance().getDownloadedPackSource().popAll();
        } catch (RuntimeException | LinkageError e) {
            // nothing to drop
        }
    }

    private static net.minecraft.server.packs.repository.Pack listed(File file) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || file.getParentFile() == null) return null;
        boolean inPacksFolder = file.getParentFile().getAbsoluteFile().toPath().normalize().equals(mc.getResourcePackDirectory().toAbsolutePath().normalize());
        return inPacksFolder ? modern().getPack("file/" + file.getName()) : null;
    }

    /** One pack the player can choose. */
    public class Entry {
        final net.minecraft.server.packs.repository.Pack pack;
        private IResourcePack resources;
        /** The "pack" section of a pack the game does not know, once read. */
        private legacyconnector.v1_12_2.net.minecraft.client.resources.data.PackMetadataSection about;
        /** The pack's picture, once drawn. */
        private ResourceLocation icon;

        Entry(net.minecraft.server.packs.repository.Pack pack) {
            this.pack = pack;
        }

        /** A mod's own legacy pack as an entry (listed and read like the game's; the game's pack manager does not know it). */
        public Entry(IResourcePack legacyPack) {
            this.pack = null;
            this.resources = legacyPack;
        }

        /** A pack in a folder or zip file; one the game lists too is the game's pack, so it can be chosen. */
        public Entry(File file) {
            this.pack = listed(file);
            if (pack == null) this.resources = file.isDirectory() ? new FolderResourcePack(file) : new FileResourcePack(file);
        }

        /** Phantom: the pack behind the entry. */
        @Deprecated
        public IResourcePack reResourcePack;

        public static IResourcePack mcc$get$reResourcePack(Entry e) {
            return e.getResourcePack();
        }

        public static void mcc$set$reResourcePack(Entry e, IResourcePack value) {
            e.resources = value;
        }

        /** Reads what the pack says about itself. */
        public void updateResourcePack() throws IOException {
            getResourcePack();
            if (pack != null) return;
            about = resources.getPackMetadata(rprMetadataSerializer, "pack");
            closeResourcePack();
        }

        public void bindTexturePackIcon(legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager textureManager) {
            if (icon == null) {
                java.awt.image.BufferedImage picture = null;
                try {
                    picture = getResourcePack().getPackImage();
                } catch (IOException | RuntimeException none) {
                    // the sign of a pack without a picture, as 1.12.2 showed
                }
                icon = picture == null ? new ResourceLocation("textures/misc/unknown_pack.png") : textureManager.getDynamicTextureLocation("texturepackicon",
                        new legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture(picture));
            }
            textureManager.bindTexture(icon);
        }

        public void closeResourcePack() {
            if (pack == null) {
                if (resources instanceof java.io.Closeable open) org.apache.commons.io.IOUtils.closeQuietly(open); // it opens again when it is read
                return;
            }
            if (pack != null && resources instanceof ModernPack m) {
                m.close();
                resources = null;
            }
        }

        public synchronized IResourcePack getResourcePack() {
            if (resources == null) resources = modernPack(pack);
            return resources;
        }

        public String getResourcePackName() {
            if (pack == null) return resources.getPackName();
            String id = pack.getId();
            return id.startsWith("file/") ? id.substring("file/".length()) : id;
        }

        public String getTexturePackDescription() {
            if (pack == null) return about == null ? legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting.RED + "Invalid pack.mcmeta (or missing 'pack' section)"
                    : about.getPackDescription().getFormattedText();
            return org.kylebeep.legacyconnector.v1_12_2.client.ClientGui1122.legacyText(pack.getDescription());
        }

        /** 1.12's pack format of the pack: 3 when it fits the game, otherwise older or newer. */
        public int getPackFormat() {
            if (pack == null) return about == null ? 0 : about.getPackFormat();
            return switch (pack.getCompatibility()) {
                case TOO_OLD -> 2;
                case TOO_NEW -> 4;
                default -> 3;
            };
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Entry e && (pack == null ? e.pack == null && e.toString().equals(toString()) : e.pack != null && e.pack.getId().equals(pack.getId()));
        }

        @Override
        public int hashCode() {
            return pack == null ? toString().hashCode() : pack.getId().hashCode();
        }

        @Override
        public String toString() {
            return pack != null ? getResourcePackName() : getResourcePackName() + ":" + (resources instanceof FolderResourcePack ? "folder" : "zip");
        }
    }

    /**
     * A pack of the game (a resource pack the player chose, the vanilla assets) as a legacy pack. 1.12's repository held file and folder
     * packs, and mods cast them or test their kind: a pack is a {@code FileResourcePack} when it came from a zip, a
     * {@code FolderResourcePack} when it came from a folder, and a plain {@code AbstractResourcePack} otherwise.
     */
    public interface ModernPack extends IResourcePack, java.io.Closeable {
        net.minecraft.server.packs.repository.Pack mcc$pack();

        @Override
        void close();
    }

    /** The legacy view of a modern pack, of the kind its source is. */
    /**
     * The headers 1.12.2 sent with a server resource pack download (mods read the game version from them): the player's name and id
     * and the game version, the 1.12.2 one, as the mods expect.
     */
    public static java.util.Map<String, String> getDownloadHeaders() {
        java.util.Map<String, String> map = new java.util.HashMap<>();
        var user = net.minecraft.client.Minecraft.getInstance().getUser();
        map.put("X-Minecraft-Username", user.getName());
        map.put("X-Minecraft-UUID", user.getProfileId().toString().replace("-", ""));
        map.put("X-Minecraft-Version", "1.12.2");
        map.put("X-Minecraft-Version-ID", "1.12.2");
        map.put("X-Minecraft-Pack-Format", "3");
        map.put("User-Agent", "Minecraft Java/1.12.2");
        return map;
    }

    public static IResourcePack modernPack(net.minecraft.server.packs.repository.Pack pack) {
        String id = pack.getId();
        File file = new File(id.startsWith("file/") ? id.substring("file/".length()) : id);
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc != null && id.startsWith("file/")) file = new File(mc.getResourcePackDirectory().toFile(), file.getPath());
        if (id.startsWith("file/") && file.isDirectory()) return new ModernFolderPack(pack, file);
        if (id.startsWith("file/") && file.isFile()) return new ModernFilePack(pack, file);
        return new ModernOtherPack(pack, file);
    }

    /** Reads a modern pack for the legacy views. */
    private static final class ModernAccess {
        final net.minecraft.server.packs.repository.Pack pack;
        private net.minecraft.server.packs.PackResources resources;
        /** Whether {@link #resources} was opened here (and is closed here), not borrowed from the game's resource manager. */
        private boolean owned;

        ModernAccess(net.minecraft.server.packs.repository.Pack pack) {
            this.pack = pack;
        }

        /**
         * The pack's resources: the instance the game's resource manager has open when the pack is loaded, else one opened here. Opening a
         * pack builds it again, and a generated pack (the translated legacy assets) is rebuilt in full: a mod that scans the pack list at
         * load (Dynamic Surroundings looks for its manifest in every pack) cost a whole asset translation per scan, run while the reload
         * it raced was baking models.
         */
        private synchronized net.minecraft.server.packs.PackResources resources() {
            if (owned && resources != null) return resources;
            // borrowed: asked again each time, since a later reload closes the instance it replaces
            var live = loaded(pack.getId());
            if (live != null) {
                resources = live;
                return live;
            }
            resources = pack.open();
            owned = true;
            return resources;
        }

        private static net.minecraft.server.packs.PackResources loaded(String id) {
            try {
                var mc = net.minecraft.client.Minecraft.getInstance();
                if (mc == null) return null;
                return mc.getResourceManager().listPacks().filter(p -> p.packId().equals(id)).findFirst().orElse(null);
            } catch (RuntimeException e) {
                return null;
            }
        }

        private net.minecraft.server.packs.resources.IoSupplier<InputStream> supplier(String name) {
            String n = name.startsWith("/") ? name.substring(1) : name;
            if (n.startsWith("assets/")) {
                int slash = n.indexOf('/', "assets/".length());
                if (slash < 0) return null;
                return resources().getResource(net.minecraft.server.packs.PackType.CLIENT_RESOURCES,
                        org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations.modern(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(n.substring("assets/".length(), slash)), n.substring(slash + 1)));
            }
            return resources().getRootResource(n.split("/"));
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
            return resources().getResource(net.minecraft.server.packs.PackType.CLIENT_RESOURCES,
                    org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations.modern(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(location.getNamespace()), location.getPath()));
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
            return new HashSet<>(resources().getNamespaces(net.minecraft.server.packs.PackType.CLIENT_RESOURCES));
        }

        <T extends IMetadataSection> T metadata(MetadataSerializer serializer, String section) throws IOException {
            var root = resources().getRootResource("pack.mcmeta");
            if (root == null) return null;
            try (InputStream in = root.get()) {
                @SuppressWarnings("unchecked")
                T out = (T) MetadataSerializer.mcc$parse(serializer, in.readAllBytes(), section);
                return out;
            }
        }

        BufferedImage image() throws IOException {
            var icon = resources().getRootResource("pack.png");
            if (icon == null) return null;
            try (InputStream in = icon.get()) {
                return javax.imageio.ImageIO.read(in);
            }
        }

        synchronized void close() {
            if (resources != null) {
                if (owned) resources.close(); // a borrowed instance belongs to the game's resource manager
                resources = null;
            }
        }
    }

    /** A modern pack shown as a {@code FileResourcePack}; everything comes from the modern pack (1.12 paths mapped). */
    public static final class ModernFilePack extends FileResourcePack implements ModernPack {
        private final ModernAccess access;

        ModernFilePack(net.minecraft.server.packs.repository.Pack pack, File file) {
            super(file);
            this.access = new ModernAccess(pack);
        }

        @Override public net.minecraft.server.packs.repository.Pack mcc$pack() { return access.pack; }
        @Override protected InputStream getInputStreamByName(String name) throws IOException { return access.byName(name); }
        @Override public boolean hasResourceName(String name) { return access.hasName(name); }
        @Override public InputStream getInputStream(ResourceLocation location) throws IOException { return access.open(location); }
        @Override public boolean resourceExists(ResourceLocation location) { return access.exists(location); }
        @Override public Set<String> getResourceDomains() { return access.domains(); }
        @Override public <T extends IMetadataSection> T getPackMetadata(MetadataSerializer serializer, String section) throws IOException { return access.metadata(serializer, section); }
        @Override public BufferedImage getPackImage() throws IOException { return access.image(); }
        @Override public String getPackName() { return access.pack.getId(); }
        @Override public void close() { access.close(); }
    }

    /** A modern pack shown as a {@code FolderResourcePack}; everything comes from the modern pack (1.12 paths mapped). */
    public static final class ModernFolderPack extends FolderResourcePack implements ModernPack {
        private final ModernAccess access;

        ModernFolderPack(net.minecraft.server.packs.repository.Pack pack, File file) {
            super(file);
            this.access = new ModernAccess(pack);
        }

        @Override public net.minecraft.server.packs.repository.Pack mcc$pack() { return access.pack; }
        @Override protected InputStream getInputStreamByName(String name) throws IOException { return access.byName(name); }
        @Override public boolean hasResourceName(String name) { return access.hasName(name); }
        @Override public InputStream getInputStream(ResourceLocation location) throws IOException { return access.open(location); }
        @Override public boolean resourceExists(ResourceLocation location) { return access.exists(location); }
        @Override public Set<String> getResourceDomains() { return access.domains(); }
        @Override public <T extends IMetadataSection> T getPackMetadata(MetadataSerializer serializer, String section) throws IOException { return access.metadata(serializer, section); }
        @Override public BufferedImage getPackImage() throws IOException { return access.image(); }
        @Override public String getPackName() { return access.pack.getId(); }
        @Override public void close() { access.close(); }
    }

    /** A modern pack shown as a {@code AbstractResourcePack}; everything comes from the modern pack (1.12 paths mapped). */
    public static final class ModernOtherPack extends AbstractResourcePack implements ModernPack {
        private final ModernAccess access;

        ModernOtherPack(net.minecraft.server.packs.repository.Pack pack, File file) {
            super(file);
            this.access = new ModernAccess(pack);
        }

        @Override public net.minecraft.server.packs.repository.Pack mcc$pack() { return access.pack; }
        @Override protected InputStream getInputStreamByName(String name) throws IOException { return access.byName(name); }
        @Override public boolean hasResourceName(String name) { return access.hasName(name); }
        @Override public InputStream getInputStream(ResourceLocation location) throws IOException { return access.open(location); }
        @Override public boolean resourceExists(ResourceLocation location) { return access.exists(location); }
        @Override public Set<String> getResourceDomains() { return access.domains(); }
        @Override public <T extends IMetadataSection> T getPackMetadata(MetadataSerializer serializer, String section) throws IOException { return access.metadata(serializer, section); }
        @Override public BufferedImage getPackImage() throws IOException { return access.image(); }
        @Override public String getPackName() { return access.pack.getId(); }
        @Override public void close() { access.close(); }
    }

    // ---- gap batch (kept together at the end)

    /** Phantom: every pack the player can choose (redirected to {@link #mcc$get$repositoryEntriesAll}). */
    @Deprecated
    public List<Entry> repositoryEntriesAll;

    public static List<Entry> mcc$get$repositoryEntriesAll(ResourcePackRepository r) {
        return r.getRepositoryEntriesAll();
    }
}
