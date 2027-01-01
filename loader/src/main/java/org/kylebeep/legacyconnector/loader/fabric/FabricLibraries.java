package org.kylebeep.legacyconnector.loader.fabric;

import com.google.gson.JsonElement;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import org.kylebeep.legacyconnector.loader.ArchiveBudget;

/**
 * What Fabric jars carry and need besides their own mod: the ids of the mods in {@code META-INF/jars/}, and the libraries whose copy for 1.20.1 cannot be used on
 * 1.21.1 ({@code replaced-libraries.tsv}).
 */
final class FabricLibraries {
    private static final int MAX_DEPTH = 4;
    private static final long MAX_ENTRY = 64L << 20, MAX_JAR = 1L << 30;

    /** A row of {@code replaced-libraries.tsv}. */
    record Library(boolean nested, Pattern id, String name) {}

    static final List<Library> REPLACED = new ArrayList<>();

    static {
        try (InputStream in = FabricLibraries.class.getClassLoader().getResourceAsStream("legacyconnector/fabric/replaced-libraries.tsv")) {
            if (in == null) throw new IllegalStateException("replaced-libraries.tsv is missing");
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] p = l.split("\t");
                REPLACED.add(new Library(p[0].equals("nested"), Pattern.compile(p[1]), p[2]));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private FabricLibraries() {}

    /** The row for a mod id, or null. */
    static Library replaced(String id) {
        for (Library l : REPLACED) if (l.id.matcher(id).matches()) return l;
        return null;
    }

    /** A Fabric mod without a NeoForge part, which Connector loads. */
    static boolean is(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return zip.getEntry(FabricMetadata.FILE) != null && (zip.getEntry("META-INF/neoforge.mods.toml") == null && zip.getEntry("META-INF/mods.toml") == null
                    || org.kylebeep.legacyconnector.loader.ConnectorPlaceholder.is(zip));
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** The mod ids inside a jar's nested jars, at any depth; what cannot be read has none. */
    static Set<String> nestedIds(Path jar) {
        Set<String> out = new LinkedHashSet<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ArchiveBudget budget = new ArchiveBudget(MAX_ENTRY, MAX_JAR);
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (!e.getName().endsWith(".jar")) continue;
                try (InputStream in = zip.getInputStream(e)) {
                    ids(budget.read(in), 1, budget, out);
                }
            }
        } catch (IOException | RuntimeException e) {
            // the jar's own reader reports it
        }
        return out;
    }

    private static void ids(byte[] jar, int depth, ArchiveBudget budget, Set<String> out) throws IOException {
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(jar))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                if (e.getName().equals(FabricMetadata.FILE)) out.addAll(ids(FabricMetadata.parse(budget.read(in))));
                else if (e.getName().endsWith(".jar") && depth < MAX_DEPTH) ids(budget.read(in), depth + 1, budget, out);
            }
        }
    }

    /** The ids of the mods a jar nests, NeoForge's ({@code jarjar}) as well as Fabric's. */
    static Set<String> nestedModIds(Path jar) {
        Set<String> out = nestedIds(jar);
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ArchiveBudget budget = new ArchiveBudget(MAX_ENTRY, MAX_JAR);
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (!e.getName().endsWith(".jar")) continue;
                try (InputStream in = zip.getInputStream(e)) {
                    tomlIds(budget.read(in), 1, budget, out);
                }
            }
        } catch (IOException | RuntimeException e) {
            // the jar's own reader reports it
        }
        return out;
    }

    private static void tomlIds(byte[] jar, int depth, ArchiveBudget budget, Set<String> out) throws IOException {
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(jar))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                if (e.getName().equals("META-INF/neoforge.mods.toml")) {
                    out.addAll(org.kylebeep.legacyconnector.loader.ModsToml.modIds(new String(budget.read(in), java.nio.charset.StandardCharsets.UTF_8)));
                } else if (e.getName().endsWith(".jar") && depth < MAX_DEPTH) tomlIds(budget.read(in), depth + 1, budget, out);
            }
        }
    }

    /** A mod's id and the ids it stands in for ({@code provides}). */
    static List<String> ids(FabricMetadata meta) {
        List<String> out = new ArrayList<>();
        if (meta == null) return out;
        if (!meta.id().isEmpty()) out.add(meta.id());
        if (meta.json.has("provides") && meta.json.get("provides").isJsonArray()) {
            for (JsonElement e : meta.json.getAsJsonArray("provides")) if (e.isJsonPrimitive()) out.add(e.getAsString());
        }
        return out;
    }
}
