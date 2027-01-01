package org.kylebeep.legacyconnector.v1_7_10;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourcePack;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import org.kylebeep.legacyconnector.core.pack.GeneratedPackOrder;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyResourcePacks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The packs legacy mods supply through {@code ModContainer.getCustomResourcePackClass()}. FML built a mod's pack from that
 * class instead of a plain one over its jar; mods use it to serve assets that are not in the jar (Fisk's Heroes serves the
 * sound files and sounds.json it downloads). The jar's own assets are already in the game, translated, so this pack serves
 * only what a custom pack has beyond them. It cannot list folders (legacy packs cannot either), so it serves files by name:
 * sounds.json, sounds and textures that are asked for by name. The archives and folders of containers mods add (content packs) are listed. Packs mods add while running (see
 * {@code LegacyResourcePacks}) are served whole, by packs of their own: they win over the mods' files (order: {@code GeneratedPackOrder}).
 */
public final class LegacyModPacks extends AbstractPackResources {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ModPacks");
    /** Custom pack and the plain pack over the same jar, by container, kept across reloads. */
    private static final Map<ModContainer, IResourcePack[]> PACKS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Containers a mod added with {@code FMLCommonHandler.addModToResourcePack} (scripted mods): their whole source is served. */
    private static final List<ModContainer> ADDED = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Serves the assets of {@code container}'s source (a jar or folder), as FML's {@code addModToResourcePack} did. */
    public static void mcc$addContainer(ModContainer container) {
        if (container != null && !ADDED.contains(container)) ADDED.add(container);
    }

    /** The files of the containers mods added, by the names the modern game asks for (lower case, {@code lang/*.json}); empty when it has no assets. */
    private static final Map<ModContainer, Optional<PackResources>> FILES = new java.util.concurrent.ConcurrentHashMap<>();

    /** The packs of the containers mods added, in their order. */
    private static List<PackResources> addedFiles() {
        if (ADDED.isEmpty()) return List.of();
        List<PackResources> out = new ArrayList<>();
        for (ModContainer container : ADDED) FILES.computeIfAbsent(container, c -> Optional.ofNullable(files(c.getSource()))).ifPresent(out::add);
        return out;
    }

    static PackResources files(java.io.File source) {
        if (source == null) return null;
        try {
            java.nio.file.Path root;
            if (source.isDirectory()) root = source.toPath().resolve("assets");
            else {
                // a translated jar may hold the classes only: its files are the original's
                var files = org.kylebeep.legacyconnector.core.TranslatedJars.unionView(source.toPath());
                if (files == null) files = java.nio.file.FileSystems.newFileSystem(source.toPath(), (ClassLoader) null);
                root = files.getPath("/assets"); // open as long as the game runs
            }
            return org.kylebeep.legacyconnector.core.pack.GameResourcesFolderPack.of(source.getName(), root);
        } catch (IOException | RuntimeException e) {
            LOG.warn("The pack {} a mod added could not be opened: {}", source.getName(), e.toString());
            return null;
        }
    }

    /**
     * What the packs mods added have under {@code location}: the newest one's file, as in 1.7.10. A sounds.json or a language file adds to those of the
     * other packs; the game reads one per pack, and all of these are one pack to it.
     */
    static IoSupplier<InputStream> added(List<PackResources> packs, ResourceLocation location) {
        boolean sounds = location.getPath().equals("sounds.json");
        List<IoSupplier<InputStream>> found = new ArrayList<>();
        for (PackResources pack : packs) {
            IoSupplier<InputStream> file = pack.getResource(PackType.CLIENT_RESOURCES, location);
            if (file != null) found.add(file);
        }
        if (found.isEmpty()) return null;
        if (!sounds && !location.getPath().startsWith("lang/")) return found.get(found.size() - 1);
        return () -> {
            var all = new com.google.gson.JsonObject();
            for (IoSupplier<InputStream> file : found) {
                try (InputStream in = file.get()) {
                    byte[] data = in.readAllBytes();
                    if (sounds) data = convertSounds(data, location.getNamespace());
                    com.google.gson.JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject().entrySet().forEach(e -> all.add(e.getKey(), e.getValue()));
                } catch (IOException | RuntimeException e) {
                    LOG.warn("{} of a pack a mod added could not be read: {}", location, e.toString());
                }
            }
            return new ByteArrayInputStream(all.toString().getBytes(StandardCharsets.UTF_8));
        };
    }

    /** The id of the game's pack that serves the custom packs of mod containers. */
    public static final String CONTAINERS_ID = "legacyconnector_mod_packs";

    /** What one of these packs serves. */
    enum Kind {
        /** Custom packs of mod containers. */
        CONTAINERS(CONTAINERS_ID, "legacy mod packs", Pack.Position.BOTTOM),
        /** Packs mods added at run time. */
        ADDED(GeneratedPackOrder.ADDED_1710, "packs added by legacy mods", Pack.Position.TOP),
        /** Packs coremods put behind the player's. */
        FORCED(GeneratedPackOrder.FORCED_1710, "packs forced by legacy mods", Pack.Position.TOP);

        final String id;
        final String title;
        final Pack.Position position;

        Kind(String id, String title, Pack.Position position) {
            this.id = id;
            this.title = title;
            this.position = position;
        }

        boolean used() {
            if (this != FORCED) return true;
            try {
                return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClient.RESOURCE_PACKS_FORCED.listed();
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
        }

        List<IResourcePack> added() {
            return this == ADDED ? LegacyResourcePacks.behindPlayers() : this == FORCED ? LegacyResourcePacks.forced() : List.of();
        }
    }

    private final Kind kind;

    LegacyModPacks(PackLocationInfo location, Kind kind) {
        super(location);
        this.kind = kind;
    }

    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        for (Kind kind : Kind.values()) if (kind.used()) add(event, kind);
    }

    private static void add(AddPackFindersEvent event, Kind kind) {
        PackLocationInfo info = new PackLocationInfo(kind.id, Component.literal("Legacy Connector: " + kind.title), PackSource.BUILT_IN, Optional.empty());
        Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(PackLocationInfo location) {
                return new LegacyModPacks(location, kind);
            }

            @Override
            public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                if (kind == Kind.ADDED) askHooks();
                return new LegacyModPacks(location, kind);
            }
        };
        Pack pack = Pack.readMetaAndCreate(info, supplier, PackType.CLIENT_RESOURCES, new PackSelectionConfig(true, kind.position, false));
        if (pack != null) event.addRepositorySource(consumer -> consumer.accept(pack));
    }

    private static void askHooks() {
        try {
            LegacyResourcePacks.askHooks();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The resource packs of coremod hooks could not be asked for", e);
        }
    }

    private record Custom(long stamp, List<IResourcePack[]> packs) {}

    private static volatile Custom customs = new Custom(-1, List.of());

    /** {@link #customPacks()} of the mod list as it is now: looked through once, since every texture no mod file has asks these packs. */
    private static List<IResourcePack[]> containerPacks() {
        long stamp = Loader.mcc$modListStamp();
        Custom known = customs;
        if (stamp >= 0 && known.stamp == stamp) return known.packs;
        List<IResourcePack[]> now = customPacks();
        customs = new Custom(stamp, now);
        return now;
    }

    /** Each container's custom pack (and the plain one over its jar), made on first use. */
    private static List<IResourcePack[]> customPacks() {
        List<IResourcePack[]> out = new ArrayList<>();
        List<ModContainer> containers;
        try {
            containers = Loader.instance().getModList();
        } catch (RuntimeException | LinkageError e) {
            return out;
        }
        for (ModContainer container : containers) {
            Class<?> cls;
            try {
                cls = container.getCustomResourcePackClass();
            } catch (RuntimeException | LinkageError e) {
                continue;
            }
            if (cls == null || cls == legacyconnector.v1_7_10.cpw.mods.fml.client.FMLFileResourcePack.class
                    || cls == legacyconnector.v1_7_10.cpw.mods.fml.client.FMLFolderResourcePack.class) continue;
            IResourcePack[] pair = PACKS.computeIfAbsent(container, c -> {
                try {
                    // FML's one pack of the mod, which is also in its list
                    IResourcePack listed = legacyconnector.v1_7_10.cpw.mods.fml.client.FMLClientHandler.instance().getResourcePackFor(c.getModId());
                    IResourcePack custom = listed != null && listed.getClass() == cls ? listed : (IResourcePack) Declared.publicConstructor(cls, ModContainer.class).newInstance(c);
                    IResourcePack plain = c.getSource() == null ? null : c.getSource().isDirectory()
                            ? new legacyconnector.v1_7_10.cpw.mods.fml.client.FMLFolderResourcePack(c)
                            : new legacyconnector.v1_7_10.cpw.mods.fml.client.FMLFileResourcePack(c);
                    LOG.info("Serving the custom resource pack {} of {}", cls.getName(), c.getModId());
                    return new IResourcePack[] {custom, plain};
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    LOG.warn("The custom resource pack {} of {} could not be made: {}", cls.getName(), c.getModId(), e.toString());
                    return new IResourcePack[0];
                }
            });
            if (pair.length == 2) out.add(pair);
        }
        return out;
    }

    /** The mods' custom packs, then the containers mods added. */
    private static List<IResourcePack[]> packs() {
        List<IResourcePack[]> custom = containerPacks();
        if (ADDED.isEmpty()) return custom;
        List<IResourcePack[]> out = new ArrayList<>(custom);
        for (ModContainer container : ADDED) {
            IResourcePack[] pair = PACKS.computeIfAbsent(container, c -> {
                if (c.getSource() == null) return new IResourcePack[0];
                IResourcePack plain = c.getSource().isDirectory() ? new legacyconnector.v1_7_10.cpw.mods.fml.client.FMLFolderResourcePack(c)
                        : new legacyconnector.v1_7_10.cpw.mods.fml.client.FMLFileResourcePack(c);
                return new IResourcePack[] {plain, null};
            });
            if (pair.length == 2) out.add(pair);
        }
        return out;
    }

    /**
     * The custom pack of a legacy mod that has {@code location} when the plain pack over the mod's jar does not (a file the mod serves
     * itself: Fisk's Heroes serves its HeroPacks' assets this way), or null. 1.7.10 kept these packs in the game's resource packs, so
     * legacy lookups found such files too.
     */
    public static IResourcePack customPackWith(legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation location) {
        for (IResourcePack[] pair : packs()) {
            try {
                if (serves(pair, location)) return pair[0];
            } catch (RuntimeException | LinkageError e) {
                // a broken pack serves nothing
            }
        }
        return null;
    }

    /** Whether the first pack has the file and the second, the plain one over a mod's jar, does not. A pack a mod added itself (content packs) has no second. */
    static boolean serves(IResourcePack[] pair, legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation location) {
        return pair[0].resourceExists(location) && (pair[1] == null || !pair[1].resourceExists(location));
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... elements) {
        if (elements.length == 1 && elements[0].equals(PACK_META)) {
            int format = SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES);
            byte[] meta = ("{\"pack\":{\"pack_format\":" + format + ",\"description\":\"Legacy mods' own packs\"}}").getBytes(StandardCharsets.UTF_8);
            return () -> new ByteArrayInputStream(meta);
        }
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        if (type != PackType.CLIENT_RESOURCES) return null;
        var legacy = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(location.getNamespace(), location.getPath());
        List<IResourcePack> added = kind.added();
        if (!added.isEmpty()) {
            IoSupplier<InputStream> words = words(added, location);
            if (words != null) return words;
        }
        for (int i = added.size() - 1; i >= 0; i--) { // the newest wins
            IResourcePack pack = added.get(i);
            var named = named(location, legacy, name -> pack.resourceExists(name));
            if (named != null) return serve(pack, named, location);
        }
        if (kind != Kind.CONTAINERS) return null;
        IoSupplier<InputStream> file = added(addedFiles(), location);
        if (file != null) return file;
        for (IResourcePack[] pair : packs()) {
            var named = named(location, legacy, name -> serves(pair, name));
            if (named != null) return serve(pair[0], named, location);
        }
        return null;
    }

    /** Sound files by the name the modern game asks for, with the names the sounds.json files gave them where those differ (1.7.10 kept capitals). */
    private static final Map<ResourceLocation, Set<legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation>> WRITTEN = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The name under which a pack has the file: the one asked for, else one its sounds.json wrote ({@code sounds/Suit/Step.ogg} is asked for in small
     * letters, and a pack that looks its files up by name finds only the written one). Null when it has neither; a broken pack has nothing.
     */
    private static legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation named(ResourceLocation location, legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation asked,
            java.util.function.Predicate<legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation> has) {
        try {
            if (has.test(asked)) return asked;
            for (var written : WRITTEN.getOrDefault(location, Set.of())) if (has.test(written)) return written;
        } catch (RuntimeException | LinkageError e) {
            // a broken pack serves nothing
        }
        return null;
    }

    /**
     * A language file of the packs mods added: 1.7.10 read {@code lang/en_US.lang} of every pack, the newer ones over the older; the game asks for one
     * file, {@code lang/en_us.json}, and all these packs are one to it. Null for any other file.
     */
    static IoSupplier<InputStream> words(List<IResourcePack> packs, ResourceLocation location) {
        String old = org.kylebeep.legacyconnector.core.pack.AddedLanguage.oldName(location.getPath());
        if (old == null) return null;
        int region = old.lastIndexOf('_');
        String named = region < 0 ? old : old.substring(0, region) + old.substring(region, old.length() - ".lang".length()).toUpperCase(java.util.Locale.ROOT) + ".lang";
        List<IoSupplier<InputStream>> jsons = new ArrayList<>(), langs = new ArrayList<>();
        for (IResourcePack pack : packs) {
            for (String path : new String[] {location.getPath(), old, named}) {
                if (path == named && named.equals(old)) continue;
                var legacy = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(location.getNamespace(), path);
                try {
                    if (pack.resourceExists(legacy)) (path.endsWith(".json") ? jsons : langs).add(() -> pack.getInputStream(legacy));
                } catch (RuntimeException | LinkageError ignored) {
                    // a broken pack serves nothing
                }
            }
        }
        return org.kylebeep.legacyconnector.core.pack.AddedLanguage.of(jsons, langs);
    }

    private static IoSupplier<InputStream> serve(IResourcePack pack, legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation legacy, ResourceLocation location) {
        boolean sounds = location.getPath().equals("sounds.json");
        return () -> {
            InputStream in = pack.getInputStream(legacy);
            if (in == null) throw new IOException("No " + location);
            if (!sounds) return in;
            try (in) {
                return new ByteArrayInputStream(convertSounds(in.readAllBytes(), location.getNamespace()));
            }
        };
    }

    /**
     * As the loader converts the sounds.json in mod jars: a sound named without a domain was the file's own domain's in
     * 1.7.10 (the modern game reads it as minecraft's), and "category" is gone. Names had capitals, which the modern game refuses.
     */
    static byte[] convertSounds(byte[] data, String namespace) {
        try {
            var root = com.google.gson.JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var e : root.entrySet()) {
                if (!e.getValue().isJsonObject()) continue;
                var event = e.getValue().getAsJsonObject();
                event.remove("category");
                if (!(event.get("sounds") instanceof com.google.gson.JsonArray list)) continue;
                for (int i = 0; i < list.size(); i++) {
                    var sound = list.get(i);
                    if (sound.isJsonPrimitive()) {
                        list.set(i, new com.google.gson.JsonPrimitive(withDomain(sound.getAsString(), namespace)));
                    } else if (sound instanceof com.google.gson.JsonObject o && o.has("name")) {
                        o.addProperty("name", withDomain(o.get("name").getAsString(), namespace));
                    }
                }
            }
            var named = new com.google.gson.JsonObject();
            for (var e : root.entrySet()) named.add(org.kylebeep.legacyconnector.core.Ids.normalizePath(e.getKey()), e.getValue());
            return named.toString().getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return data;
        }
    }

    private static String withDomain(String name, String namespace) {
        int colon = name.indexOf(':');
        String written = name.substring(colon + 1), path = org.kylebeep.legacyconnector.core.Ids.normalizePath(written);
        String domain = colon < 0 ? namespace : org.kylebeep.legacyconnector.core.Ids.normalizePath(name.substring(0, colon));
        if (!path.equals(written)) {
            ResourceLocation file = ResourceLocation.tryBuild(domain, "sounds/" + path + ".ogg");
            if (file != null) WRITTEN.computeIfAbsent(file, f -> java.util.concurrent.ConcurrentHashMap.newKeySet())
                    .add(new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(domain, "sounds/" + written + ".ogg"));
        }
        return domain + ":" + path;
    }

    /**
     * The game only plays sound files it found by listing {@code sounds/}, and stitches into its atlases the textures it found by
     * listing their folders. A legacy pack cannot list, but its sounds.json names its sound files, and the icons mods registered name
     * their textures, so those are listed with their .mcmeta (the ones only these packs have: Fisk's Heroes' HeroPack suit icons).
     */
    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (type != PackType.CLIENT_RESOURCES) return;
        if (kind == Kind.CONTAINERS) for (PackResources pack : addedFiles()) {
            pack.listResources(type, namespace, path, (file, data) -> {
                IoSupplier<InputStream> newest = getResource(type, file);
                output.accept(file, newest == null ? data : newest);
            });
        }
        if (path.equals("textures") || path.startsWith("textures/")) {
            listIcons(type, namespace, path, output);
            return;
        }
        if (!(path.equals("sounds") || path.startsWith("sounds/"))) return;
        IoSupplier<InputStream> json = getResource(type, ResourceLocation.fromNamespaceAndPath(namespace, "sounds.json"));
        if (json == null) return;
        com.google.gson.JsonObject root;
        try (InputStream in = json.get()) {
            root = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            return;
        }
        Set<String> listed = new HashSet<>();
        for (var e : root.entrySet()) {
            if (!(e.getValue() instanceof com.google.gson.JsonObject event) || !(event.get("sounds") instanceof com.google.gson.JsonArray list)) continue;
            for (var sound : list) {
                String name = sound.isJsonPrimitive() ? sound.getAsString()
                        : sound instanceof com.google.gson.JsonObject o && o.has("name") && !"event".equals(o.has("type") ? o.get("type").getAsString() : "") ? o.get("name").getAsString() : null;
                ResourceLocation id = name == null ? null : ResourceLocation.tryParse(name);
                if (id == null || !id.getNamespace().equals(namespace)) continue;
                ResourceLocation file = id.withPath(p -> "sounds/" + p + ".ogg");
                if (!file.getPath().startsWith(path) || !listed.add(file.getPath())) continue;
                IoSupplier<InputStream> data = getResource(type, file);
                if (data != null) output.accept(file, data);
            }
        }
    }

    private void listIcons(PackType type, String namespace, String path, ResourceOutput output) {
        Set<String> listed = new HashSet<>();
        for (String id : legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap.mcc$spriteIds()) {
            int colon = id.indexOf(':');
            if (!id.substring(0, colon).equals(namespace)) continue;
            ResourceLocation file = ResourceLocation.tryBuild(namespace, "textures/" + id.substring(colon + 1) + ".png");
            if (file == null || !file.getPath().startsWith(path + "/") || !listed.add(file.getPath())) continue;
            IoSupplier<InputStream> data = getResource(type, file);
            if (data == null) continue;
            output.accept(file, data);
            // the game takes a texture's animation only from a listed .mcmeta beside it
            ResourceLocation meta = file.withSuffix(".mcmeta");
            IoSupplier<InputStream> animation = getResource(type, meta);
            if (animation != null) output.accept(meta, animation);
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        Set<String> out = new HashSet<>();
        if (type != PackType.CLIENT_RESOURCES) return out;
        if (kind != Kind.CONTAINERS) {
            for (String d : LegacyResourcePacks.domains(kind.added())) if (ResourceLocation.isValidNamespace(d)) out.add(d);
            return out;
        }
        for (IResourcePack[] pair : packs()) {
            try {
                Set<?> domains = pair[0].getResourceDomains();
                if (domains != null) for (Object d : domains) {
                    if (d instanceof String s && ResourceLocation.isValidNamespace(s)) out.add(s);
                }
            } catch (RuntimeException | LinkageError ignored) {
                // a broken pack serves nothing
            }
        }
        for (PackResources pack : addedFiles()) out.addAll(pack.getNamespaces(type));
        return out;
    }

    @Override
    public void close() {
    }
}
