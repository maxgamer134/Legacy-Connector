package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Native mods that back a legacy mod's API with another mod (a provider: legacy add-ons call the original API, the provider answers with
 * a modern mod's content). Such a jar names the legacy mod in its {@code neoforge.mods.toml}:
 *
 * <pre>[modproperties.&lt;its mod id&gt;]
 * legacyconnector-legacy-api-for = "&lt;legacy mod id&gt;"</pre>
 *
 * When the pack also holds that legacy mod itself, the add-ons run on the real one: the provider is kept out of the game (it would claim the
 * same mod id, and as a native mod of that id it would make {@link NativeSuccessorApis1122} demote the real mod to an API library).
 *
 * <p>Unless a native successor replaces that legacy mod: then its jar is only a class library that never runs (the successor owns the game
 * content), and the provider stays. A successor is a native mod of the pack that declares the legacy mod's id itself, or one the provider
 * names, comma separated:
 *
 * <pre>legacyconnector-legacy-api-successors = "&lt;native mod id&gt;, ..."</pre>
 */
public final class LegacyApiProviders {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    static final String KEY = "legacyconnector-legacy-api-for";
    static final String SUCCESSORS_KEY = "legacyconnector-legacy-api-successors";
    /** Jars kept out by the last {@link #standDown} call: their mod ids are not native mods of the pack. */
    private static final Set<Path> KEPT_OUT = ConcurrentHashMap.newKeySet();

    private LegacyApiProviders() {}

    /** The legacy mod id whose API this native jar provides, or null. */
    static String providedFor(Path jar) {
        String toml = toml(jar);
        if (toml == null) return null;
        return providedFor(toml);
    }

    private static String providedFor(String toml) {
        String id = toml == null ? null : ModsToml.value(toml, KEY);
        return id == null || id.isBlank() ? null : id.strip();
    }

    /** The native mods a provider names as successors of its legacy mod (lower case). */
    static Set<String> successorsOf(String toml) {
        Set<String> out = new java.util.LinkedHashSet<>();
        String ids = toml == null ? null : ModsToml.value(toml, SUCCESSORS_KEY);
        if (ids != null) {
            for (String id : ids.split(",")) if (!id.isBlank()) out.add(id.strip().toLowerCase(Locale.ROOT));
        }
        return out;
    }

    private static String toml(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry e = zip.getEntry("META-INF/neoforge.mods.toml");
            if (e == null) return null;
            try (InputStream in = zip.getInputStream(e)) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /**
     * Removes from {@code nativeArchives} every provider whose legacy mod a jar of {@code legacy} holds, hands each to {@code claim} (so
     * NeoForge's own scan of the mods folder leaves it alone) and returns them.
     */
    public static List<Path> standDown(List<LegacyJar> legacy, List<Path> nativeArchives, Consumer<Path> claim) {
        KEPT_OUT.clear();
        List<Path> out = new ArrayList<>();
        // the mod ids of the pack's other native mods: a successor among them replaces the legacy mod
        Set<String> nativeIds = new java.util.HashSet<>();
        for (Path p : nativeArchives) {
            String toml = toml(p);
            if (toml == null || providedFor(toml) != null) continue;
            for (String id : StandIns.declaredModIds(toml)) nativeIds.add(id.toLowerCase(Locale.ROOT));
        }
        for (Path p : List.copyOf(nativeArchives)) {
            String toml = toml(p);
            String id = providedFor(toml);
            if (id == null) continue;
            LegacyJar real = holder(legacy, id);
            if (real == null) continue;
            String successor = successor(id, real, successorsOf(toml), nativeIds);
            if (successor != null) {
                LOG.info("Legacy Connector: {} backs the API of '{}': the pack holds the legacy '{}' ({}), but the native mod '{}' replaces it, so "
                        + "that jar only lends its classes and add-ons of '{}' run on the provider", p.getFileName(), id, id, real.fileName(), successor, id);
                continue;
            }
            nativeArchives.remove(p);
            KEPT_OUT.add(p.toAbsolutePath().normalize());
            claim.accept(p);
            out.add(p);
            LOG.info("Legacy Connector: {} is not loaded: it backs the API of '{}' with another mod, and the pack holds the real '{}' ({}), "
                    + "so add-ons of '{}' run on that one", p.getFileName(), id, id, real.fileName(), id);
        }
        return out;
    }

    /**
     * The native mod that replaces the legacy mod {@code id} (held by {@code real}): one of the pack's native mods that declares the same id
     * (or the modern id of the jar's mod), or one of the provider's named successors; null when none is installed.
     */
    static String successor(String id, LegacyJar real, Set<String> named, Set<String> nativeIds) {
        String want = id.toLowerCase(Locale.ROOT);
        if (nativeIds.contains(want)) return want;
        for (LegacyModDecl m : real.mods) {
            if (m.legacyId != null && (m.legacyId.equalsIgnoreCase(want) || m.modernId().equalsIgnoreCase(want))
                    && nativeIds.contains(m.modernId().toLowerCase(Locale.ROOT))) {
                return m.modernId().toLowerCase(Locale.ROOT);
            }
        }
        for (String s : named) if (nativeIds.contains(s)) return s;
        return null;
    }

    /** Whether the last {@link #standDown} call kept this jar out. */
    static boolean keptOut(Path jar) {
        return !KEPT_OUT.isEmpty() && KEPT_OUT.contains(jar.toAbsolutePath().normalize());
    }

    private static LegacyJar holder(List<LegacyJar> legacy, String id) {
        String want = id.toLowerCase(Locale.ROOT);
        for (LegacyJar j : legacy) {
            for (LegacyModDecl m : j.mods) {
                if (m.legacyId != null && (m.legacyId.equalsIgnoreCase(want) || m.modernId().equalsIgnoreCase(want))) return j;
            }
        }
        return null;
    }
}
