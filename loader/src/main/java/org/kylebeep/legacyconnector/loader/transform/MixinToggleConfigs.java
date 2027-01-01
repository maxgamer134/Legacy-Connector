package org.kylebeep.legacyconnector.loader.transform;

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
 * class, {@code @MixinConfig.MixinToggle(mixinJson, earlyMixin, lateMixin, defaultValue)} and {@code @MixinConfig.CompatHandling(modid, desired,
 * disableMixin)} on its boolean fields). On 1.12.2 the booter library reads these before the game starts and queues only the configs whose
 * field is true in {@code config/<name>.cfg} (the field's default when the file or the line is missing), dropping a config when a mod its
 * compat handling names is present or absent against its wish. The library's loading plugin does not run here, and {@link LegacyMixinConfigs}
 * would otherwise apply every config of the jar whose targets exist: patches the player never turned on, most of them off by default.
 *
 * <p>The decision follows the original's text matching exactly: the {@code B:} lines of the file are joined, and a field counts as set when
 * {@code B:"name"=} or {@code B:name=} occurs, as true when {@code B:"name"=true} or {@code B:name=true} does ({@code name} is the field's
 * {@code @Config.Name}, else its field name). Newer booters name the config in {@code mixinJson} (the early and late names are deprecated there; all
 * that are set are switched) and may ask for the opposite value ({@code condition = FALSE}) or compare it ({@link ForgeConfigText#meets}). Single
 * mixin classes carry {@code @MixinConfig.ConfigToggle(file, category, name, defaultEnabled, condition, toCompare)} and compat handlings of their own,
 * which the library's config plugin reads ({@link #applies}). Not covered: the library's own switch that overrides compatibility checks (off by default).
 * Configs a mod queues from code through the library's registry API are asked for where the coremods run ({@link MixinQueue}).
 */
public final class MixinToggleConfigs {
    private static final String CONFIG_SUFFIX = "fermiumbooter/annotations/MixinConfig;";
    private static final String TOGGLE_SUFFIX = "fermiumbooter/annotations/MixinConfig$MixinToggle;";
    private static final String COMPAT_SUFFIX = "fermiumbooter/annotations/MixinConfig$CompatHandling;";
    private static final String COMPATS_SUFFIX = "fermiumbooter/annotations/MixinConfig$CompatHandlings;";
    private static final String COMPAT_CONTAINER_SUFFIX = "fermiumbooter/annotations/MixinConfig$CompatHandlingContainer;";
    private static final String NAME_SUFFIX = "/common/config/Config$Name;";
    private static final String CONFIG_TOGGLE_SUFFIX = "fermiumbooter/annotations/MixinConfig$ConfigToggle;";
    private static final String CONFIG_TOGGLES_SUFFIX = "fermiumbooter/annotations/MixinConfig$ConfigToggleContainer;";
    private static final byte[] MARKER = "fermiumbooter/annotations/MixinConfig".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] QUEUE = "fermiumbooter/FermiumRegistryAPI".getBytes(StandardCharsets.US_ASCII);

    private static volatile Path configDir;
    private static final Map<String, JarScan> JAR_SCANS = new ConcurrentHashMap<>();
    /**
     * The lines of each config file as first read in this launch. A coremod plugin runs while jars are translated and may create or
     * rewrite its config then (#717): the cache key and the decision of one launch have to come from the same text, or the jar is written under
     * one name and looked for under another.
     */
    private static final Map<String, List<String>> TEXTS = new ConcurrentHashMap<>();
    private static final Map<String, ForgeConfigText> VALUES = new ConcurrentHashMap<>();

    private MixinToggleConfigs() {}

    /**
     * One compat handling: the config (or mixin) is dropped when {@code modid}'s presence is not {@code desired} and {@code disableMixin} is set; a mod
     * of another name, or a version outside the range, counts the other way round.
     */
    public record Compat(String modid, String modName, String versionRange, boolean desired, boolean disableMixin) {}

    /** The condition of one mixin class on a property of {@code config/<file>.cfg}. */
    record ClassToggle(String file, String category, String name, boolean defaultEnabled, String condition, String toCompare) {}

    /** What of a jar depends on config files: its toggle groups, its mixin classes' toggles, and the files read by code that queues configs. */
    private record JarScan(List<Group> groups, List<ClassToggle> classes, List<String> queueFiles) {
        static final JarScan NONE = new JarScan(List.of(), List.of(), List.of());
    }

    /** One toggled field: the mixin configs it switches, and the {@code condition} its value has to meet ({@code TRUE} unless the mod names another). */
    public record Toggle(String key, List<String> configs, boolean defaultValue, String condition, String toCompare, List<Compat> compat) {}

    /** The toggles of one {@code @MixinConfig} class, read from {@code config/<cfgName>.cfg}. */
    public record Group(String cfgName, List<Toggle> toggles) {}

    /** Where {@code config/} is for this launch; {@code null} (offline checks) decides by the fields' defaults, as a fresh install does. */
    public static void configure(Path gameDir) {
        configDir = gameDir == null ? null : gameDir.resolve("config");
        JAR_SCANS.clear();
        TEXTS.clear();
        VALUES.clear();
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
                List<String> configs = new ArrayList<>();
                for (String member : new String[] {"mixinJson", "earlyMixin", "lateMixin"}) {
                    if (value(toggle, member) instanceof String s && !s.isEmpty()) configs.add(s);
                }
                // ASM gives an enum constant as {descriptor, name}
                String condition = value(toggle, "condition") instanceof String[] c ? c[1] : "TRUE";
                toggles.add(new Toggle(key, configs, Boolean.TRUE.equals(def), condition, text(toggle, "toCompare"), compat(field.visibleAnnotations)));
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
        return decide(groups, LegacyModSet.of(modPresent, List.of(), null));
    }

    public static Map<String, Boolean> decide(List<Group> groups, LegacyModSet mods) {
        Map<String, Boolean> out = new HashMap<>();
        for (Group g : groups) {
            for (Toggle t : g.toggles) {
                boolean on = switchedOn(g.cfgName, t) && compatible(t.compat, mods);
                for (String config : t.configs) out.merge(config, on, Boolean::logicalOr);
            }
        }
        return out;
    }

    private static boolean compatible(List<Compat> handlings, LegacyModSet mods) {
        for (Compat c : handlings) {
            if (!c.disableMixin || c.modid == null) continue;
            boolean there = mods.present(c.modid), issue = there != c.desired;
            if (there && (c.modName != null && !mods.named(c.modid, c.modName)
                    || c.versionRange != null && LegacyModSet.validRange(c.versionRange) && !mods.inRange(c.modid, c.versionRange))) issue = !issue;
            if (issue) return false;
        }
        return true;
    }

    /** Whether the field's value in the config text meets its condition; the field's default when the text does not set it. */
    private static boolean switchedOn(String cfgName, Toggle t) {
        if (!t.condition.equals("FALSE") && !t.condition.equals("TRUE")) {
            ForgeConfigText.Entry e = values(cfgName).find(null, t.key, ForgeConfigText.aboutEmptiness(t.condition));
            return e == null ? t.defaultValue : Boolean.TRUE.equals(ForgeConfigText.meets(e, t.condition, t.toCompare));
        }
        String text = bLines(cfgName);
        if (!text.contains("B:\"" + t.key + "\"=") && !text.contains("B:" + t.key + "=")) return t.defaultValue;
        return t.condition.equals("FALSE") != (text.contains("B:\"" + t.key + "\"=true") || text.contains("B:" + t.key + "=true"));
    }

    private static boolean switchedOn(ClassToggle t) {
        ForgeConfigText.Entry e = values(t.file).find(t.category, t.name, ForgeConfigText.aboutEmptiness(t.condition));
        return e == null ? t.defaultEnabled : Boolean.TRUE.equals(ForgeConfigText.meets(e, t.condition, t.toCompare));
    }

    /** What the library's config plugin answers for a mixin class: every toggle on the class is met and no compat handling on it objects. */
    static boolean applies(ClassNode mixin, LegacyModSet mods) {
        for (ClassToggle t : classToggles(mixin)) if (!switchedOn(t)) return false;
        return compatible(compat(annotations(mixin)), mods);
    }

    private static List<AnnotationNode> annotations(ClassNode node) {
        List<AnnotationNode> out = new ArrayList<>();
        if (node.visibleAnnotations != null) out.addAll(node.visibleAnnotations);
        if (node.invisibleAnnotations != null) out.addAll(node.invisibleAnnotations);
        return out;
    }

    private static List<ClassToggle> classToggles(ClassNode node) {
        List<ClassToggle> out = new ArrayList<>();
        for (AnnotationNode a : annotations(node)) {
            if (a.desc.endsWith(CONFIG_TOGGLE_SUFFIX)) add(out, a);
            else if (a.desc.endsWith(CONFIG_TOGGLES_SUFFIX) && value(a, "value") instanceof List<?> list) {
                for (Object o : list) if (o instanceof AnnotationNode n) add(out, n);
            }
        }
        return out;
    }

    private static void add(List<ClassToggle> out, AnnotationNode a) {
        String file = text(a, "file"), name = text(a, "name"), category = text(a, "category");
        if (file.isEmpty() || name.isEmpty()) return; // the original logs it and ignores the toggle
        out.add(new ClassToggle(file, category.isEmpty() ? null : category, name, !Boolean.FALSE.equals(value(a, "defaultEnabled")),
                value(a, "condition") instanceof String[] c ? c[1] : "TRUE", text(a, "toCompare")));
    }

    private static String text(AnnotationNode a, String name) {
        return value(a, name) instanceof String s ? s : "";
    }

    /**
     * Adds the value of each toggle of {@code jar} to a translation cache key, so turning a toggle on or off translates the jar again. The
     * values count, not the text: a missing file and the file of defaults the mod writes on its first launch give the same key. Only jars with a mixin config json at their root are scanned for the annotations.
     */
    public static void updateDigest(MessageDigest md, Path jar) {
        JarScan scan = JAR_SCANS.computeIfAbsent(jar.toAbsolutePath().toString(), k -> scanJar(jar));
        if (scan == JarScan.NONE) return;
        StringBuilder sb = new StringBuilder("|mixin-toggles");
        for (Group g : scan.groups) {
            sb.append('|').append(g.cfgName);
            for (Toggle t : g.toggles) sb.append(',').append(t.key).append('=').append(switchedOn(g.cfgName, t));
        }
        for (ClassToggle t : scan.classes) sb.append('|').append(t).append('=').append(switchedOn(t));
        // the mod's own code decides from any value of its file: every line that sets one counts (comments and order do not)
        for (String file : scan.queueFiles) {
            sb.append("|queue ").append(file);
            lines(file).stream().map(String::trim).filter(l -> !l.isEmpty() && !l.startsWith("#") && !l.startsWith("~")).sorted().forEach(l -> sb.append('\n').append(l));
        }
        md.update(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static JarScan scanJar(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            boolean rootJson = zip.stream().anyMatch(e -> !e.isDirectory() && e.getName().indexOf('/') < 0 && e.getName().endsWith(".json"));
            if (!rootJson) return JarScan.NONE;
            List<ClassNode> nodes = new ArrayList<>();
            boolean queues = false;
            for (var it = zip.entries().asIterator(); it.hasNext(); ) {
                ZipEntry e = it.next();
                if (e.isDirectory() || !e.getName().endsWith(".class") || e.getSize() > 4 * 1024 * 1024) continue;
                byte[] bytes;
                try (InputStream in = zip.getInputStream(e)) {
                    bytes = in.readAllBytes();
                }
                if (!queues && !e.getName().startsWith("fermiumbooter/") && contains(bytes, QUEUE)) queues = true;
                if (!contains(bytes, MARKER)) continue;
                ClassNode node = new ClassNode();
                new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                nodes.add(node);
            }
            List<ClassToggle> classes = new ArrayList<>();
            List<String> files = new ArrayList<>();
            for (ClassNode node : nodes) {
                classes.addAll(classToggles(node));
                AnnotationNode config = find(node.visibleAnnotations, CONFIG_SUFFIX);
                if (queues && config != null && value(config, "name") instanceof String s && !files.contains(s)) files.add(s);
            }
            List<Group> groups = scan(nodes);
            return groups.isEmpty() && classes.isEmpty() && files.isEmpty() ? JarScan.NONE : new JarScan(groups, classes, files);
        } catch (IOException | RuntimeException e) {
            return JarScan.NONE;
        }
    }

    /** The {@code B:} lines of {@code config/<name>.cfg} joined with commas, as the original reads them (empty without a file). */
    private static String bLines(String cfgName) {
        return String.join(",", lines(cfgName).stream().filter(l -> l.trim().startsWith("B:")).toList());
    }

    private static ForgeConfigText values(String cfgName) {
        return cfgName == null ? ForgeConfigText.parse(List.of()) : VALUES.computeIfAbsent(cfgName, name -> ForgeConfigText.parse(lines(name)));
    }

    /** The lines of {@code config/<name>.cfg}, read once per launch. */
    private static List<String> lines(String cfgName) {
        Path dir = configDir;
        if (dir == null || cfgName == null) return List.of();
        return TEXTS.computeIfAbsent(cfgName, name -> readLines(dir.resolve(name + ".cfg")));
    }

    private static List<String> readLines(Path file) {
        if (!Files.isRegularFile(file)) return List.of();
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return List.of(); // the original logs the read error and decides on an empty text, which leaves every field at its default
        }
    }

    private static List<Compat> compat(List<AnnotationNode> annotations) {
        if (annotations == null) return List.of();
        List<Compat> out = new ArrayList<>();
        for (AnnotationNode a : annotations) {
            if (a.desc.endsWith(COMPAT_SUFFIX)) out.add(compatOf(a));
            else if ((a.desc.endsWith(COMPATS_SUFFIX) || a.desc.endsWith(COMPAT_CONTAINER_SUFFIX)) && value(a, "value") instanceof List<?> list) {
                for (Object o : list) if (o instanceof AnnotationNode n) out.add(compatOf(n));
            }
        }
        return out;
    }

    // the original's defaults: desired = true, disableMixin = true
    private static Compat compatOf(AnnotationNode a) {
        Object modid = value(a, "modid"), desired = value(a, "desired"), disable = value(a, "disableMixin");
        String name = text(a, "modName"), range = text(a, "targetVersionRange");
        return new Compat(modid instanceof String s ? s : null, name.isEmpty() ? null : name, range.isEmpty() ? null : range, !Boolean.FALSE.equals(desired), !Boolean.FALSE.equals(disable));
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
