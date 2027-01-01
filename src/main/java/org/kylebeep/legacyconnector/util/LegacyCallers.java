package org.kylebeep.legacyconnector.util;

import java.net.URI;
import java.util.Optional;

/**
 * Tells whether code on the current stack comes from a jar the loader translated (a legacy mod), so that a compatibility shim can change behaviour for
 * legacy mods only and leave the pack's native mods on NeoForge's own rules. Callers should only ask on their rare path (a stack walk is not free).
 */
public final class LegacyCallers {
    private LegacyCallers() {}

    /** True when any frame of the current stack belongs to a translated legacy jar. */
    public static boolean calledFromTranslatedJar() {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)
                .walk(s -> s.map(StackWalker.StackFrame::getDeclaringClass).anyMatch(LegacyCallers::fromTranslatedJar));
    }

    private static final String PROVENANCE = "META-INF/legacyconnector/provenance.json";
    private static final java.util.Map<Module, Boolean> TRANSLATED = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * True when the class is loaded from a translated jar (not the layer's own jar): one of the loader's cache, or a Fabric mod's. Sinytra Connector loads
     * those from a copy of its own beside the game's mods, so only the provenance file in the jar tells. Read once per module.
     */
    public static boolean fromTranslatedJar(Class<?> c) {
        Module m = c.getModule();
        if (!m.isNamed() || m.getLayer() == null) return false;
        Boolean known = TRANSLATED.get(m);
        if (known == null) TRANSLATED.put(m, known = inCache(m) || hasProvenance(m));
        return known;
    }

    private static boolean hasProvenance(Module m) {
        try (java.io.InputStream in = m.getResourceAsStream(PROVENANCE)) {
            return in != null;
        } catch (java.io.IOException | RuntimeException e) {
            return false;
        }
    }

    private static boolean inCache(Module m) {
        try {
            Optional<URI> loc = m.getLayer().configuration().findModule(m.getName()).flatMap(r -> r.reference().location());
            if (loc.isEmpty()) return false;
            // FML's union file system: union:/<path>/.legacyconnector/cache/<translated jar>.jar%23<n>!/
            String u = loc.get().toString();
            int k = u.indexOf("/.legacyconnector/cache/");
            if (k < 0) return false;
            String name = u.substring(k + "/.legacyconnector/cache/".length());
            return name.contains(".jar") && !name.startsWith("legacyconnector-");
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The provenance file of the translated jar a class is from, or null. Reads the file: keep the answer. */
    public static com.google.gson.JsonObject provenance(Class<?> c) {
        if (c == null || !fromTranslatedJar(c)) return null;
        try (java.io.InputStream in = c.getModule().getResourceAsStream(PROVENANCE)) {
            return in == null ? null : com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    private static final java.util.Map<Module, String> SOURCE_VERSIONS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The Minecraft version a translated jar was written for when it is hosted as another ({@code sourceVersion} of its provenance file, e.g. "1.16.5"
     * for a jar run through the 1.20.1 chain), else the empty string. Read once per module.
     */
    public static String sourceVersion(Class<?> c) {
        if (c == null || !c.getModule().isNamed()) return "";
        return SOURCE_VERSIONS.computeIfAbsent(c.getModule(), m -> {
            if (!fromTranslatedJar(c)) return "";
            try (java.io.InputStream in = m.getResourceAsStream(PROVENANCE)) {
                if (in == null) return "";
                return exactSource(com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject());
            } catch (java.io.IOException | RuntimeException e) {
                return "";
            }
        });
    }

    /** The version of a provenance file, to the patch where the loader noted it: a 1.18 or 1.18.1 jar is hosted through the 1.18.2 stage. */
    static String exactSource(com.google.gson.JsonObject provenance) {
        if (provenance.has("sourceVersionDetail")) return provenance.get("sourceVersionDetail").getAsString();
        return provenance.has("sourceVersion") ? provenance.get("sourceVersion").getAsString() : "";
    }

    /** {@link #exactSource} of the mod's jar, or {@code otherwise} when the mod or its provenance file is not found. Reads the file: for rare paths. */
    public static String exactSource(String modId, String otherwise) {
        var mods = net.neoforged.fml.ModList.get();
        var file = mods == null ? null : mods.getModFileById(modId);
        var path = file == null ? null : file.getFile().findResource("META-INF/legacyconnector/provenance.json");
        if (path == null || !java.nio.file.Files.isRegularFile(path)) return otherwise;
        try (var in = java.nio.file.Files.newBufferedReader(path)) {
            String version = exactSource(com.google.gson.JsonParser.parseReader(in).getAsJsonObject());
            return version.isEmpty() ? otherwise : version;
        } catch (java.io.IOException | RuntimeException e) {
            return otherwise;
        }
    }

    private static final java.util.Map<Object, String> BUILT_BY = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * Notes the source version of the translated jar that is building {@code value} now (the nearest such frame), so a plain vanilla object (a
     * {@code new Item(...)} of a mod) can still be traced to the version that built it. Only called for objects built while their registry is closed.
     */
    public static void noteBuilt(Object value) {
        String v = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(s -> s.map(StackWalker.StackFrame::getDeclaringClass)
                .filter(LegacyCallers::fromTranslatedJar).findFirst().map(LegacyCallers::writtenFor).orElse(null));
        if (v != null && !v.isEmpty()) BUILT_BY.put(value, v);
    }

    /** The version the nearest translated jar on the current stack was written for ({@link #writtenFor}); empty when there is none. A stack walk. */
    public static String callerWrittenFor() {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(s -> s.map(StackWalker.StackFrame::getDeclaringClass)
                .filter(LegacyCallers::fromTranslatedJar).findFirst().map(LegacyCallers::writtenFor).orElse(""));
    }

    /** The version {@link #noteBuilt} found for the object (the one its builder's jar was written for), else that of its class's jar. */
    public static String builtBy(Object value) {
        String v = BUILT_BY.get(value);
        return v != null ? v : writtenFor(value.getClass());
    }

    private static final java.util.Map<String, String> REGISTERED_BY = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The Minecraft version the translated mod that owns a registry namespace was hosted from ({@code sourceVersion} of its provenance file), else the
     * empty string: for a plain game object ({@code new Block(...)}) whose class tells nothing. Read once per namespace, after the mods are loaded.
     */
    public static String registeredBy(String namespace) {
        return REGISTERED_BY.computeIfAbsent(namespace, id -> {
            var mods = net.neoforged.fml.ModList.get();
            var file = mods == null ? null : mods.getModFileById(id);
            if (file == null) return "";
            var path = file.getFile().findResource(PROVENANCE);
            if (path == null || !java.nio.file.Files.isRegularFile(path)) return "";
            try (var in = java.nio.file.Files.newBufferedReader(path)) {
                var o = com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
                return o.has("sourceVersion") ? o.get("sourceVersion").getAsString() : "";
            } catch (java.io.IOException | RuntimeException e) {
                return "";
            }
        });
    }

    private static final java.util.Map<Object, String> FORGE_VERSION = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The Minecraft version of the Forge a translated mod was written with (1.13.2 to 1.20.1), for what Forge itself changed in the game: {@code owner} is a
     * class of the mod's jar. The empty string for a class of no translated jar and for a Fabric mod's, which knew the plain game.
     */
    public static String forgeOf(Class<?> owner) {
        if (!owner.getModule().isNamed()) return "";
        return FORGE_VERSION.computeIfAbsent(owner.getModule(), m -> {
            if (!fromTranslatedJar(owner)) return "";
            try (java.io.InputStream in = owner.getModule().getResourceAsStream(PROVENANCE)) {
                return in == null ? "" : forgeOf(com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject());
            } catch (java.io.IOException | RuntimeException e) {
                return "";
            }
        });
    }

    /** {@link #forgeOf(Class)} of the mod that owns a registry namespace: for a plain game object whose class tells nothing. Kept only once the mods are loaded. */
    public static String forgeOf(String namespace) {
        String known = FORGE_VERSION.get(namespace);
        if (known != null) return known;
        var mods = net.neoforged.fml.ModList.get();
        if (mods == null) return "";
        String version = "";
        var file = mods.getModFileById(namespace);
        var path = file == null ? null : file.getFile().findResource(PROVENANCE);
        if (path != null && java.nio.file.Files.isRegularFile(path)) {
            try (var in = java.nio.file.Files.newBufferedReader(path)) {
                version = forgeOf(com.google.gson.JsonParser.parseReader(in).getAsJsonObject());
            } catch (java.io.IOException | RuntimeException e) {
                version = "";
            }
        }
        FORGE_VERSION.put(namespace, version);
        return version;
    }

    static String forgeOf(com.google.gson.JsonObject provenance) {
        if (provenance.has("modLoader") && provenance.get("modLoader").getAsString().equals("fabric")) return "";
        String source = exactSource(provenance);
        return !source.isEmpty() ? source : provenance.has("legacyVersion") ? provenance.get("legacyVersion").getAsString() : "";
    }

    private static final java.util.Map<String, Boolean> IN_PLACE = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * True when the mod that owns a registry namespace is a translated one hosted on Minecraft's own classes (1.13.2 to 1.20.1: {@code legacyVersion} of
     * its provenance file is 1.20.1), not a native one and not one hosted on a shim. Kept only once the mods are loaded.
     */
    public static boolean hostedInPlace(String namespace) {
        Boolean known = IN_PLACE.get(namespace);
        if (known != null) return known;
        var mods = net.neoforged.fml.ModList.get();
        if (mods == null) return false;
        boolean in = false;
        var file = mods.getModFileById(namespace);
        var path = file == null ? null : file.getFile().findResource("META-INF/legacyconnector/provenance.json");
        if (path != null && java.nio.file.Files.isRegularFile(path)) {
            try (var reader = java.nio.file.Files.newBufferedReader(path)) {
                var o = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                in = o.has("legacyVersion") && o.get("legacyVersion").getAsString().equals("1.20.1");
            } catch (java.io.IOException | RuntimeException e) {
                in = false;
            }
        }
        IN_PLACE.put(namespace, in);
        return in;
    }

    private static final java.util.Map<Module, String> WRITTEN_FOR = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The Minecraft version a translated jar was written for: its {@link #sourceVersion} when it is hosted as another, else the version it is hosted
     * as ({@code legacyVersion} of its provenance file, e.g. "1.7.10"); the empty string for a class of no translated jar. Read once per module.
     */
    public static String writtenFor(Class<?> c) {
        String source = sourceVersion(c);
        if (!source.isEmpty() || c == null || !c.getModule().isNamed()) return source;
        return WRITTEN_FOR.computeIfAbsent(c.getModule(), m -> {
            if (!fromTranslatedJar(c)) return "";
            try (java.io.InputStream in = m.getResourceAsStream(PROVENANCE)) {
                if (in == null) return "";
                var o = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                return o.has("legacyVersion") ? o.get("legacyVersion").getAsString() : "";
            } catch (java.io.IOException | RuntimeException e) {
                return "";
            }
        });
    }

    /**
     * True for a version written before intrusive holders (1.18.2): its mods could build a block or item and never register it (one their config
     * turned off, one made for a recipe or a research entry), so such an object is no reason to fail a registry's freeze. False for the empty string.
     */
    public static boolean beforeIntrusiveHolders(String version) {
        if (version == null || version.isEmpty()) return false;
        if (version.charAt(0) == 'b' || version.charAt(0) == 'a') return true; // Beta and Alpha
        String[] parts = version.split("\\.");
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            int patch = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
            return major == 1 && (minor < 18 || minor == 18 && patch < 2);
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
