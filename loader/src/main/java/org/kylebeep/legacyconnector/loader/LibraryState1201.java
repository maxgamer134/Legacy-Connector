package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Decides from the 1.20.1 library jar itself whether it is CODE ONLY: it registers no content and owns no state that add-ons and native mods have to share, so
 * a second copy of it, isolated next to the native 1.21.1 build ({@link SideBySide}), cannot clash with anything. Evidence, never a name list:
 * <ul>
 *   <li>registry entries: use of {@code DeferredRegister}, {@code RegisterEvent}, {@code NewRegistryEvent}, {@code RegistryBuilder} (Forge) or Architectury's
 *       registration classes,</li>
 *   <li>network channels ({@code net/minecraftforge/network/}, Architectury networking),</li>
 *   <li>capabilities ({@code net/minecraftforge/common/capabilities/}),</li>
 *   <li>mixins: a mixin config with at least one mixin class (they target vanilla classes, so two copies would both patch them).</li>
 * </ul>
 * A class file is searched as raw bytes: every class name a class mentions is a UTF-8 constant of its constant pool, so no code has to be parsed. The
 * table {@code libraries.tsv} can override a wrong guess (flags {@code codeOnly} / {@code stateful}).
 */
public final class LibraryState1201 {
    private LibraryState1201() {}

    /** @param codeOnly true when no evidence of shared state or content was found; @param evidence the first hits, e.g. {@code registry: Foo uses net/minecraftforge/registries/DeferredRegister} */
    public record State(boolean codeOnly, List<String> evidence) {}

    private static final String[][] MARKERS = {
            {"registry", "net/minecraftforge/registries/DeferredRegister"},
            {"registry", "net/minecraftforge/registries/RegisterEvent"},
            {"registry", "net/minecraftforge/registries/NewRegistryEvent"},
            {"registry", "net/minecraftforge/registries/RegistryBuilder"},
            {"registry", "dev/architectury/registry/registries/"},
            {"network", "net/minecraftforge/network/"},
            {"network", "dev/architectury/networking/"},
            {"capability", "net/minecraftforge/common/capabilities/"},
    };

    /** Classifies a jar. An unreadable jar is stateful (nothing is isolated on a guess). */
    public static State classify(Path jar) {
        List<String> evidence = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                String n = e.getName();
                if (n.endsWith(".class") && !n.startsWith("META-INF/")) {
                    String text = new String(zip.getInputStream(e).readAllBytes(), StandardCharsets.ISO_8859_1);
                    for (String[] m : MARKERS) {
                        if (text.contains(m[1]) && seen.add(m[0] + m[1]) && evidence.size() < 6) evidence.add(m[0] + ": " + n.substring(0, n.length() - 6) + " uses " + m[1]);
                    }
                } else if (mixinConfigCandidate(n)) {
                    // any name: "x.mixins.json", "mixins.x.json", "x.mixin.json"... A mixin config is known by its content (a "package" and class lists)
                    if (hasMixinClasses(zip.getInputStream(e).readAllBytes()) && evidence.size() < 6) evidence.add("mixin: " + n + " lists mixin classes");
                }
            }
        } catch (IOException | RuntimeException ex) {
            return new State(false, List.of("unreadable: " + ex.getMessage()));
        }
        return new State(evidence.isEmpty(), evidence);
    }

    /**
     * The first sign that a 1.20.1 jar adds game content of its own, or null for a code-only jar: registry use (the {@code registry} markers above), or a
     * resource under {@code data/} or {@code assets/} other than a language file ({@code assets/<ns>/lang/}). Such a jar is a content mod: two copies of it
     * (the 1.20.1 one and its native 1.21.1 build) would register the same content twice, so it is never hosted side by side. An unreadable jar counts as
     * content (nothing is isolated on a guess).
     */
    public static String content(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            String resource = null;
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                String n = e.getName();
                if (e.isDirectory()) continue;
                if (n.endsWith(".class") && !n.startsWith("META-INF/")) {
                    String text = new String(zip.getInputStream(e).readAllBytes(), StandardCharsets.ISO_8859_1);
                    for (String[] m : MARKERS) {
                        if (m[0].equals("registry") && text.contains(m[1])) return "registry: " + n.substring(0, n.length() - 6) + " uses " + m[1];
                    }
                } else if (resource == null && contentResource(n)) {
                    resource = "resource: " + n;
                }
            }
            return resource;
        } catch (IOException | RuntimeException ex) {
            return "unreadable: " + ex.getMessage();
        }
    }

    /** A data or asset file that is not a language file. */
    static boolean contentResource(String entry) {
        if (entry.startsWith("data/")) return true;
        if (!entry.startsWith("assets/")) return false;
        String[] parts = entry.split("/");
        return !(parts.length >= 4 && parts[2].equals("lang"));
    }

    /**
     * A JSON file that can be a mixin config: Mixin reads configs by the name the manifest ({@code MixinConfigs}) or mods.toml ({@code [[mixins]]}) gives, which
     * follows no fixed pattern, so every JSON file outside the resource folders ({@code assets/}, {@code data/}) and {@code META-INF/} is a candidate.
     */
    static boolean mixinConfigCandidate(String entry) {
        return entry.endsWith(".json") && !entry.startsWith("assets/") && !entry.startsWith("data/") && !entry.startsWith("META-INF/")
                && !entry.endsWith("refmap.json");
    }

    /** True when a mixin config names at least one class in {@code mixins}, {@code client} or {@code server}. */
    static boolean hasMixinClasses(byte[] json) {
        LenientJson.MixinConfig config = LenientJson.mixinConfig(json);
        return config != null && !config.classes().isEmpty();
    }
}
