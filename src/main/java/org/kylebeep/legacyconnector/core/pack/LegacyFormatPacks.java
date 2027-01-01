package org.kylebeep.legacyconnector.core.pack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.IoSupplier;
import org.kylebeep.legacyconnector.core.Ids;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * User resource packs made for 1.6-1.12 ({@code pack_format} 1-3) in the game's {@code resourcepacks/} folder. The game reads such a
 * pack as it reads a modern one, which fails two ways for a 1.7.10-era pack:
 * <ul>
 *   <li>1.7-1.10 allowed upper case in file names ({@code sounds/music/Track_Name.ogg}). The modern pack skips those files ("Invalid
 *   path") and a sounds.json naming one fails as a whole ("Invalid sounds.json").</li>
 *   <li>Before 1.9 ({@code pack_format} 1) a sound name without a namespace in {@code assets/<ns>/sounds.json} meant a file of
 *   {@code <ns>}; the modern game looks for it under {@code minecraft:}.</li>
 * </ul>
 * Such a pack is served through {@link Resources} instead: every file under {@code assets/} is presented under its lower-cased,
 * sanitized name (the rule the loader applies to legacy mod jars, {@link Ids#normalizePath}), and sounds.json is converted as the
 * loader converts a jar's. The pack keeps its id, place in the pack list and selection; packs of a newer format are left alone.
 * Hooked into the game's folder pack source by {@code FolderPackDetectorLegacyFormatMixin}.
 */
public final class LegacyFormatPacks {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ResourcePacks");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    /** The newest pack format served through the adapter: 3 = 1.11-1.12. */
    static final int NEWEST_LEGACY_FORMAT = 3;
    /** The newest format whose bare sound names meant the sounds.json's own namespace (1 = 1.6-1.8; 1.9 read them as minecraft's). */
    static final int NEWEST_OWN_DOMAIN_SOUNDS_FORMAT = 1;

    private LegacyFormatPacks() {}

    /** The supplier the game made for {@code path}, or one serving it as a legacy pack when its pack.mcmeta says it is one. */
    public static Pack.ResourcesSupplier adapt(Path path, Pack.ResourcesSupplier original) {
        if (original == null || path == null || org.kylebeep.legacyconnector.core.flags.Flags.NO_LEGACY_PACK_ADAPTER.on()) return original;
        try {
            byte[] meta = readRaw(path, "pack.mcmeta");
            int format = meta == null ? -1 : legacyFormat(meta);
            if (format < 0 || holdsData(path)) return original;
            LOG.info("Resource pack {} is in the pack format {} of an old game version: its file names and sounds.json are served the way that version read them",
                    path.getFileName(), format);
            return new Supplier(path, format);
        } catch (IOException | RuntimeException e) {
            return original;
        }
    }

    /** Whether the pack has a {@code data/} folder. The game finds data packs the same way, and no game of these formats had any: that one only names a wrong format. */
    private static boolean holdsData(Path path) throws IOException {
        if (Files.isDirectory(path)) return Files.isDirectory(path.resolve("data"));
        try (ZipFile zip = new ZipFile(path.toFile())) {
            return zip.stream().anyMatch(e -> e.getName().startsWith("data/"));
        }
    }

    /** The pack_format of a legacy pack's pack.mcmeta, or -1 for a modern one (or one that names newer formats or overlays). */
    static int legacyFormat(byte[] mcmeta) {
        try {
            JsonElement root = JsonParser.parseString(new String(mcmeta, StandardCharsets.UTF_8));
            if (!(root instanceof JsonObject o) || !(o.get("pack") instanceof JsonObject pack)) return -1;
            if (pack.has("supported_formats") || o.has("overlays")) return -1;
            JsonElement f = pack.get("pack_format");
            if (f == null || !f.isJsonPrimitive() || !f.getAsJsonPrimitive().isNumber()) return -1;
            int format = f.getAsInt();
            return format >= 1 && format <= NEWEST_LEGACY_FORMAT ? format : -1;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** The name a legacy pack's file under {@code assets/} is served at, or null for a file outside {@code assets/<ns>/}. */
    static String modernAssetPath(String raw) {
        String p = raw.replace('\\', '/');
        while (p.startsWith("/")) p = p.substring(1);
        if (!p.startsWith("assets/") || p.endsWith("/")) return null;
        String rest = p.substring("assets/".length());
        int slash = rest.indexOf('/');
        if (slash <= 0 || slash == rest.length() - 1) return null;
        String ns = folder(rest.substring(0, slash));
        String path = Ids.normalizePath(rest.substring(slash + 1));
        if (ns.isEmpty() || path.isEmpty() || ResourceLocation.tryBuild(ns, path) == null) return null;
        return "assets/" + ns + "/" + path;
    }

    /**
     * A legacy sounds.json in {@code namespace}: event names and sound names are lower-cased and sanitized like file names, a sound
     * name without a namespace is qualified with the file's own namespace for {@code pack_format} 1 (minecraft's from format 2 on),
     * and "category" (gone since 1.9) is kept as "legacy_category", which the modern parser ignores. Malformed JSON is returned as is.
     */
    static byte[] convertSounds(byte[] data, String namespace, int format) {
        String bare = format <= NEWEST_OWN_DOMAIN_SOUNDS_FORMAT ? namespace : "minecraft";
        try {
            JsonElement parsed = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) return data;
            JsonObject out = new JsonObject();
            for (var e : parsed.getAsJsonObject().entrySet()) {
                if (!e.getValue().isJsonObject()) continue;
                JsonObject event = e.getValue().getAsJsonObject().deepCopy();
                JsonElement category = event.remove("category");
                if (category != null) event.add("legacy_category", category);
                if (event.get("sounds") instanceof JsonArray list) {
                    JsonArray sounds = new JsonArray();
                    for (JsonElement sound : list) {
                        if (sound.isJsonPrimitive()) {
                            sounds.add(soundRef(sound.getAsString(), bare));
                        } else if (sound instanceof JsonObject o) {
                            JsonObject copy = o.deepCopy();
                            if (copy.get("name") instanceof JsonElement n && n.isJsonPrimitive()) copy.addProperty("name", soundRef(n.getAsString(), bare));
                            sounds.add(copy);
                        }
                    }
                    event.add("sounds", sounds);
                }
                String key = Ids.normalizePath(e.getKey());
                if (!out.has(key)) out.add(key, event);
            }
            return GSON.toJson(out).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return data;
        }
    }

    private static String soundRef(String ref, String bareNamespace) {
        int colon = ref.indexOf(':');
        if (colon < 0) return bareNamespace + ":" + Ids.normalizePath(ref);
        return folder(ref.substring(0, colon)) + ":" + Ids.normalizePath(ref.substring(colon + 1));
    }

    /** The folder under {@code assets/} of a legacy domain. A dot stays, as in the files the loader takes from a mod's jar, which a pack replaces. */
    private static String folder(String domain) {
        return Ids.normalizePath(domain).replace('/', '_');
    }

    /** The bytes of {@code name} at the root of the pack (zip or folder), or null. */
    private static byte[] readRaw(Path path, String name) throws IOException {
        if (Files.isDirectory(path)) {
            Path file = path.resolve(name);
            return Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
        }
        if (!Files.isRegularFile(path)) return null;
        try (ZipFile zip = new ZipFile(path.toFile())) {
            ZipEntry entry = zip.getEntry(name);
            if (entry == null) return null;
            try (InputStream in = zip.getInputStream(entry)) {
                return in.readAllBytes();
            }
        }
    }

    private record Supplier(Path path, int format) implements Pack.ResourcesSupplier {
        @Override
        public PackResources openPrimary(PackLocationInfo location) {
            return new Resources(location, path, format);
        }

        @Override
        public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
            return new Resources(location, path, format);
        }
    }

    /** A legacy pack (zip or folder) with its asset files under their modern names. */
    static final class Resources extends AbstractPackResources {
        private final Path path;
        private final int format;
        private ZipFile zip;
        private boolean closed;
        /** modern path ({@code assets/<ns>/...}) -> the entry or relative file name in the pack; the first file wins a clash. */
        private java.util.NavigableMap<String, String> index;
        private final Set<String> namespaces = new HashSet<>();

        Resources(PackLocationInfo location, Path path, int format) {
            super(location);
            this.path = path;
            this.format = format;
        }

        private synchronized java.util.NavigableMap<String, String> index() {
            if (index != null) return index;
            java.util.NavigableMap<String, String> out = new TreeMap<>();
            try {
                if (Files.isDirectory(path)) {
                    Path assets = path.resolve("assets");
                    if (Files.isDirectory(assets)) {
                        try (Stream<Path> files = Files.walk(assets)) {
                            files.filter(Files::isRegularFile).forEach(f -> add(out, path.relativize(f).toString().replace('\\', '/')));
                        }
                    }
                } else {
                    Enumeration<? extends ZipEntry> entries = zip().entries();
                    while (entries.hasMoreElements()) {
                        ZipEntry entry = entries.nextElement();
                        if (!entry.isDirectory()) add(out, entry.getName());
                    }
                }
            } catch (IOException | UncheckedIOException e) {
                LOG.warn("Resource pack {} could not be read: {}", path.getFileName(), e.toString());
            }
            for (String key : out.keySet()) namespaces.add(key.substring("assets/".length(), key.indexOf('/', "assets/".length())));
            index = out;
            return out;
        }

        private static void add(Map<String, String> out, String raw) {
            String modern = modernAssetPath(raw);
            if (modern == null) return;
            out.putIfAbsent(modern, raw);
            // a folder with a dot is served under both names, as the mod's own files are (the loader's LegacyResourceConverter.plainFolder)
            int end = modern.indexOf('/', "assets/".length());
            String ns = modern.substring("assets/".length(), end);
            if (ns.indexOf('.') >= 0) out.putIfAbsent("assets/" + ns.replace('.', '_') + modern.substring(end), raw);
        }

        private synchronized ZipFile zip() throws IOException {
            if (closed) throw new IOException("Resource pack " + path.getFileName() + " is closed");
            if (zip == null) zip = new ZipFile(path.toFile());
            return zip;
        }

        private IoSupplier<InputStream> open(String raw) {
            if (Files.isDirectory(path)) {
                Path file = path.resolve(raw);
                return () -> Files.newInputStream(file);
            }
            return () -> {
                ZipFile z = zip();
                ZipEntry entry = z.getEntry(raw);
                if (entry == null) throw new IOException("No " + raw + " in " + path.getFileName());
                return z.getInputStream(entry);
            };
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... elements) {
            if (elements.length != 1 || elements[0].isEmpty() || elements[0].contains("/") || elements[0].contains("\\") || elements[0].startsWith(".")) return null;
            if (Files.isDirectory(path)) {
                Path file = path.resolve(elements[0]);
                return Files.isRegularFile(file) ? () -> Files.newInputStream(file) : null;
            }
            try {
                return zip().getEntry(elements[0]) == null ? null : open(elements[0]);
            } catch (IOException e) {
                return null;
            }
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
            if (type != PackType.CLIENT_RESOURCES) return null;
            String raw = index().get("assets/" + location.getNamespace() + "/" + location.getPath());
            if (raw == null) return null;
            IoSupplier<InputStream> data = open(raw);
            if (!location.getPath().equals("sounds.json")) return data;
            String ns = location.getNamespace();
            return () -> {
                try (InputStream in = data.get()) {
                    return new ByteArrayInputStream(convertSounds(in.readAllBytes(), ns, format));
                }
            };
        }

        @Override
        public void listResources(PackType type, String namespace, String prefix, ResourceOutput output) {
            if (type != PackType.CLIENT_RESOURCES) return;
            String start = "assets/" + namespace + "/" + (prefix.isEmpty() || prefix.endsWith("/") ? prefix : prefix + "/");
            for (Map.Entry<String, String> e : index().tailMap(start).entrySet()) {
                if (!e.getKey().startsWith(start)) break;
                ResourceLocation id = ResourceLocation.tryBuild(namespace, e.getKey().substring(("assets/" + namespace + "/").length()));
                if (id != null) output.accept(id, getResource(type, id));
            }
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            if (type != PackType.CLIENT_RESOURCES) return Set.of();
            index();
            return Collections.unmodifiableSet(namespaces);
        }

        @Override
        public synchronized void close() {
            closed = true;
            if (zip != null) {
                try {
                    zip.close();
                } catch (IOException ignored) {
                    // nothing left to release
                }
                zip = null;
            }
        }
    }
}
