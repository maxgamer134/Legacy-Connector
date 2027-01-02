package org.kylebeep.legacyconnector.loader.mapping;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.kylebeep.legacyconnector.loader.LegacyVersion;

/**
 * Class renames of a forward version (see {@link LegacyVersion#forward()}): a 1.6.4 name to the 1.7.10 name the shim
 * implements ({@code Icon} to {@code IIcon}). The tables are {@code legacyconnector/forward/<id>/class-renames.tsv}
 * (old, tab, new; internal names). Versions without a table (every other one) rename nothing.
 */
public final class ForwardRenames {
    private static final Map<LegacyVersion, Map<String, String>> CACHE = new EnumMap<>(LegacyVersion.class);

    private ForwardRenames() {}

    /** The 1.7.10 name of a legacy class, or {@code legacyName} itself when the version does not rename it. */
    public static String map(LegacyVersion version, String legacyName) {
        if (version.forward() == null) return legacyName;
        String name = flat(version, legacyName);
        return forVersion(version).getOrDefault(name, name);
    }

    private static final Map<LegacyVersion, Map<String, String>> FLAT = new EnumMap<>(LegacyVersion.class);

    /**
     * The packaged (1.5.2) name of a flat {@code net/minecraft/src/<Name>} class of a version with flat names (1.4.7), {@code legacyName} itself otherwise or
     * when the class has no packaged name (the ModLoader emulation: {@code BaseMod}, {@code ModLoader}, ...). A nested class follows its outer class.
     */
    public static String flat(LegacyVersion version, String legacyName) {
        if (!mayNameFlat(version) || !legacyName.startsWith("net/minecraft/src/")) return legacyName;
        int nested = legacyName.indexOf('$');
        String outer = nested < 0 ? legacyName : legacyName.substring(0, nested);
        String packaged = version.flatNames() ? flatTable(version).get(outer) : NotchNames.get(version.id()).packagedBySimpleName(outer.substring("net/minecraft/src/".length()));
        if (packaged == null) return legacyName;
        return nested < 0 ? packaged : packaged + legacyName.substring(nested);
    }

    /**
     * Whether a jar of the version may name game classes {@code net/minecraft/src/<Name>}: 1.4.7 and older do, and so do some 1.5.2 and 1.6.4 jars that were
     * rebuilt with newer tools (flat class names beside SRG member names).
     */
    public static boolean mayNameFlat(LegacyVersion version) {
        return version.flatNames() || version == LegacyVersion.V1_5_2 || version == LegacyVersion.V1_6_4;
    }

    private static synchronized Map<String, String> flatTable(LegacyVersion version) {
        return FLAT.computeIfAbsent(version, v -> readTable("legacyconnector/forward/" + v.id() + "/flat-names.tsv"));
    }

    private static Map<String, String> readTable(String resource) {
        Map<String, String> out = new HashMap<>();
        try (InputStream in = ForwardRenames.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) return out;
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.isBlank() || line.startsWith("#")) continue;
                int tab = line.indexOf('	');
                if (tab > 0) out.put(line.substring(0, tab), line.substring(tab + 1).strip());
            }
        } catch (IOException e) {
            throw new IllegalStateException("Corrupt rename table " + resource, e);
        }
        return Map.copyOf(out);
    }

    /**
     * The other way round: the name {@code source} had for a class of the hosting version. When several stages renamed it, the name of the table closest to the
     * source counts ({@code BufferBuilder} was {@code VertexBuffer} in 1.10.2 and {@code WorldRenderer} in 1.8.9). Unmodifiable, read once per version: a scan
     * asks for every class of the game and every transformer.
     */
    public static Map<String, String> oldNames(LegacyVersion source) {
        return OLD_NAMES.computeIfAbsent(source, ForwardRenames::readOldNames);
    }

    private static final Map<LegacyVersion, Map<String, String>> OLD_NAMES = new ConcurrentHashMap<>();
    private static final Map<LegacyVersion, Map<String, String>> OLD_METHOD_IDS = new ConcurrentHashMap<>();

    private static Map<String, String> readOldNames(LegacyVersion source) {
        Map<String, String> out = new HashMap<>();
        java.util.List<String> ids = new java.util.ArrayList<>(source.forwardTableIds());
        java.util.Collections.reverse(ids);
        for (String id : ids) {
            Map<String, String> inverse = new HashMap<>();
            readTable("legacyconnector/forward/" + id + "/class-renames.tsv").forEach((old, now) -> {
                // Minecraft's own classes only: Forge's IPerspectiveAwareModel became part of IBakedModel, which existed before
                if (!old.startsWith("net/minecraft/") || !now.startsWith("net/minecraft/")) return;
                inverse.merge(now, old, (a, b) -> now); // two old classes that became one: no single old name, 1.12.2's stays
            });
            inverse.forEach(out::putIfAbsent);
        }
        out.entrySet().removeIf(e -> e.getKey().equals(e.getValue()));
        return Map.copyOf(out);
    }

    /**
     * The methods 1.12 gave a new SRG id although nothing else about them changed: new id to old id ({@code forward/<stage>/coremod-methods.tsv}). Unmodifiable,
     * read once per version.
     */
    public static Map<String, String> oldMethodIds(LegacyVersion source) {
        return OLD_METHOD_IDS.computeIfAbsent(source, ForwardRenames::readOldMethodIds);
    }

    private static Map<String, String> readOldMethodIds(LegacyVersion source) {
        Map<String, String> out = new HashMap<>();
        for (String id : source.forwardTableIds()) {
            readTable("legacyconnector/forward/" + id + "/coremod-methods.tsv").forEach((old, now) -> out.put(now, old));
        }
        return Map.copyOf(out);
    }

    public static synchronized Map<String, String> forVersion(LegacyVersion version) {
        return CACHE.computeIfAbsent(version, v -> {
            Map<String, String> out = new HashMap<>();
            for (String id : v.forwardTableIds()) {
                String resource = "legacyconnector/forward/" + id + "/class-renames.tsv";
                try (InputStream in = ForwardRenames.class.getClassLoader().getResourceAsStream(resource)) {
                    if (in == null) continue;
                    BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                    for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                        if (line.isBlank() || line.startsWith("#")) continue;
                        int tab = line.indexOf('\t');
                        if (tab > 0) out.put(line.substring(0, tab), line.substring(tab + 1).strip());
                    }
                } catch (IOException e) {
                    throw new IllegalStateException("Corrupt rename table " + resource, e);
                }
            }
            return Map.copyOf(out);
        });
    }
}
