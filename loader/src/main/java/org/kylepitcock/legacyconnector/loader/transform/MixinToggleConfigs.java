package org.kylepitcock.legacyconnector.loader.transform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

/**
 * Mixin configs a 1.12.2 mod switches on and off through annotated config fields ({@code @MixinConfig(name)} on a Forge {@code @Config}
 * class, {@code @MixinConfig.MixinToggle(earlyMixin, lateMixin, defaultValue)} and {@code @MixinConfig.CompatHandling(modid, desired,
 * disableMixin)} on its boolean fields). On 1.12.2 the booter library reads these before the game starts and queues only the configs whose
 * field is true in {@code config/<name>.cfg} (the field's default when the file or the line is missing), dropping a config when a mod its
 * compat handling names is present or absent against its wish. The library's loading plugin does not run here, and {@link LegacyMixinConfigs}
 * would otherwise apply every config of the jar whose targets exist: patches the player never turned on, most of them off by default.
 *
 * <p>The decision follows the original's text matching exactly: the {@code B:} lines of the file are joined, and a field counts as set when
 * {@code B:"name"=} or {@code B:name=} occurs, as true when {@code B:"name"=true} or {@code B:name=true} does ({@code name} is the field's
 * {@code @Config.Name}, else its field name). Not covered: configs a mod queues from code through the library's registry API, and the
 * library's own switch that overrides compatibility checks (off by default).
 */
public final class MixinToggleConfigs {
    private static final String CONFIG_SUFFIX = "fermiumbooter/annotations/MixinConfig;";
    private static final String TOGGLE_SUFFIX = "fermiumbooter/annotations/MixinConfig$MixinToggle;";
    private static final String COMPAT_SUFFIX = "fermiumbooter/annotations/MixinConfig$CompatHandling;";
    private static final String COMPATS_SUFFIX = "fermiumbooter/annotations/MixinConfig$CompatHandlings;";
    private static final String NAME_SUFFIX = "/common/config/Config$Name;";
    private static final byte[] MARKER = "fermiumbooter/annotations/MixinConfig$MixinToggle".getBytes(StandardCharsets.US_ASCII);

    private static volatile Path configDir;
    private static final Map<String, List<Group>> JAR_SCANS = new ConcurrentHashMap<>();

    private MixinToggleConfigs() {}

    /** One compat handling: the config is dropped when {@code modid}'s presence is not {@code desired} and {@code disableMixin} is set. */
    public record Compat(String modid, boolean desired, boolean disableMixin) {}

    /** One toggled field. */
    public record Toggle(String key, String earlyMixin, String lateMixin, boolean defaultValue, List<Compat> compat) {}

    /** The toggles of one {@code @MixinConfig} class, read from {@code config/<cfgName>.cfg}. */
    public record Group(String cfgName, List<Toggle> toggles) {}

    /** Where {@code config/} is for this launch; {@code null} (offline checks) decides by the fields' defaults, as a fresh install does. */
    public static void configure(Path gameDir) {
        configDir = gameDir == null ? null : gameDir.resolve("config");
        JAR_SCANS.clear();
    }

    /** The toggle groups declared by the given classes. */
    public static List<Group> scan(Collection<ClassNode> classes) {
        List<Group> groups = new ArrayList<>();
        for (ClassNode node : classes) {
            AnnotationNode config = find(node.visibleAnnotations, CONFIG_SUFFIX);
            if (config == null) continue;
            Object name = value(config, "name");
            List<Toggle> toggles = new ArrayList<>();
            for (FieldNode field : node.fields) {
                AnnotationNode toggle = find(field.visibleAnnotations, TOGGLE_SUFFIX);
                if (toggle == null) continue;
                AnnotationNode named = find(field.visibleAnnotations, NAME_SUFFIX);
                String key = named != null && value(named, "value") instanceof String s ? s : field.name;
                Object def = value(toggle, "defaultValue");
                toggles.add(new Toggle(key, (String) value(toggle, "earlyMixin"), (String) value(toggle, "lateMixin"),
                        Boolean.TRUE.equals(def), compat(field.visibleAnnotations)));
            }
            if (!toggles.isEmpty()) groups.add(new Group(name instanceof String s ? s : null, toggles));
        }
        return groups;
    }

    /**
     * Mixin config resource name -> whether the toggles turn it on. Configs no toggle names are absent (not governed). A config named by
     * several toggles is on when any of them is.
     */
    public static Map<String, Boolean> decide(List<Group> groups, Predicate<String> modPresent) {
        Map<String, Boolean> out = new HashMap<>();
        for (Group g : groups) {
            String text = bLines(g.cfgName);
            for (Toggle t : g.toggles) {
                boolean on = t.defaultValue;
                if (text != null && (text.contains("B:\"" + t.key + "\"=") || text.contains("B:" + t.key + "="))) {
                    on = text.contains("B:\"" + t.key + "\"=true") || text.contains("B:" + t.key + "=true");
                }
                if (on) {
                    for (Compat c : t.compat) {
                        if (c.disableMixin && c.modid != null && modPresent.test(c.modid) != c.desired) on = false;
                    }
                }
                if (t.earlyMixin != null) out.merge(t.earlyMixin, on, Boolean::logicalOr);
                if (t.lateMixin != null) out.merge(t.lateMixin, on, Boolean::logicalOr);
            }
        }
        return out;
    }

    /**
     * Adds what the toggles of {@code jar} read (each config file's {@code B:} lines) to a translation cache key, so turning a toggle on
     * or off translates the jar again. Only jars with a mixin config json at their root are scanned for the annotations.
     */
    public static void updateDigest(MessageDigest md, Path jar) {
        List<Group> groups = JAR_SCANS.computeIfAbsent(jar.toAbsolutePath().toString(), k -> scanJar(jar));
        if (groups.isEmpty()) return;
        StringBuilder sb = new StringBuilder("|mixin-toggles");
        for (Group g : groups) {
            String text = bLines(g.cfgName);
            sb.append('|').append(g.cfgName).append('=').append(text == null ? "<none>" : text);
        }
        md.update(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static List<Group> scanJar(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            boolean rootJson = zip.stream().anyMatch(e -> !e.isDirectory() && e.getName().indexOf('/') < 0 && e.getName().endsWith(".json"));
            if (!rootJson) return List.of();
            List<ClassNode> nodes = new ArrayList<>();
            for (var it = zip.entries().asIterator(); it.hasNext(); ) {
                ZipEntry e = it.next();
                if (e.isDirectory() || !e.getName().endsWith(".class") || e.getSize() > 4 * 1024 * 1024) continue;
                byte[] bytes;
                try (InputStream in = zip.getInputStream(e)) {
                    bytes = in.readAllBytes();
                }
                if (!contains(bytes, MARKER)) continue;
                ClassNode node = new ClassNode();
                new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                nodes.add(node);
            }
            return scan(nodes);
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    /** The {@code B:} lines of {@code config/<name>.cfg} joined with commas, as the original reads them; {@code null} when it has no file. */
    private static String bLines(String cfgName) {
        Path dir = configDir;
        if (dir == null || cfgName == null) return null;
        Path file = dir.resolve(cfgName + ".cfg");
        if (!Files.isRegularFile(file)) return null;
        try {
            List<String> kept = new ArrayList<>();
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) if (line.trim().startsWith("B:")) kept.add(line);
            return String.join(",", kept);
        } catch (IOException | RuntimeException e) {
            return ""; // the original logs the read error and decides on an empty text, which leaves every field at its default
        }
    }

    private static List<Compat> compat(List<AnnotationNode> annotations) {
        if (annotations == null) return List.of();
        List<Compat> out = new ArrayList<>();
        for (AnnotationNode a : annotations) {
            if (a.desc.endsWith(COMPAT_SUFFIX)) out.add(compatOf(a));
            else if (a.desc.endsWith(COMPATS_SUFFIX) && value(a, "value") instanceof List<?> list) {
                for (Object o : list) if (o instanceof AnnotationNode n) out.add(compatOf(n));
            }
        }
        return out;
    }

    // the original's defaults: desired = true, disableMixin = true
    private static Compat compatOf(AnnotationNode a) {
        Object modid = value(a, "modid"), desired = value(a, "desired"), disable = value(a, "disableMixin");
        return new Compat(modid instanceof String s ? s : null, !Boolean.FALSE.equals(desired), !Boolean.FALSE.equals(disable));
    }

    private static AnnotationNode find(List<AnnotationNode> list, String suffix) {
        if (list == null) return null;
        for (AnnotationNode a : list) if (a.desc.endsWith(suffix)) return a;
        return null;
    }

    private static Object value(AnnotationNode a, String name) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (name.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    private static boolean contains(byte[] hay, byte[] needle) {
        outer:
        for (int i = 0, n = hay.length - needle.length; i <= n; i++) {
            for (int j = 0; j < needle.length; j++) if (hay[i + j] != needle[j]) continue outer;
            return true;
        }
        return false;
    }
}
