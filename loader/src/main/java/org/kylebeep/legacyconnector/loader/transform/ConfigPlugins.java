package org.kylebeep.legacyconnector.loader.transform;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/**
 * Asks a mixin config's own plugin what Mixin asked it when the game started: {@code onLoad}, {@code getRefMapperConfig}, {@code acceptTargets},
 * {@code shouldApplyMixin} for each mixin the config lists, and {@code getMixins} for more of them. The plugin runs where the coremods run, before the
 * translation, over stand-ins for the few parts of Mixin such plugins use ({@link MixinQueue}, {@link LateMixinLists1710}). Its {@code preApply} and
 * {@code postApply} change the class a mixin goes into, which is another one here; they are not called.
 */
final class ConfigPlugins {
    private static final String[] SECTIONS = {"mixins", "client", "server"};

    private ConfigPlugins() {}

    /** A config that names a plugin: its package, the plugin, and what it lists itself. */
    record Config(String name, String pkg, String plugin, String phase, Set<String> listed) {}

    /**
     * {@code wanted}: the mixins (names in the config's package) the plugin adds or lets through, null when it could not be asked; {@code refused}: those it
     * does not let through; {@code failed}: why it could not be asked, or null.
     */
    record Answer(Set<String> wanted, Set<String> refused, String failed) {}

    /** The config when it names a plugin, else null. */
    static Config read(String name, byte[] json) {
        if (!name.endsWith(".json") || json.length > 512 * 1024 || !names(json)) return null;
        try {
            JsonElement parsed = JsonParser.parseString(new String(json, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) return null;
            JsonObject cfg = parsed.getAsJsonObject();
            String pkg = text(cfg, "package"), plugin = text(cfg, "plugin"), target = text(cfg, "target");
            if (pkg == null || plugin == null || plugin.isBlank()) return null;
            Set<String> listed = new TreeSet<>();
            for (String section : SECTIONS) if (cfg.get(section) instanceof JsonArray l) for (JsonElement m : l) if (m.isJsonPrimitive()) listed.add(m.getAsString());
            String phase = target != null && target.toUpperCase(Locale.ROOT).startsWith("@ENV(") && target.endsWith(")") ? target.substring(5, target.length() - 1).toUpperCase(Locale.ROOT) : "DEFAULT";
            return new Config(name, pkg, plugin.replace('/', '.'), phase, listed);
        } catch (RuntimeException e) {
            return null; // reported where the configs are rewritten
        }
    }

    static boolean names(byte[] json) {
        return AccessorCalls.indexOf(json, "\"package\"".getBytes(StandardCharsets.UTF_8)) >= 0 && AccessorCalls.indexOf(json, "\"plugin\"".getBytes(StandardCharsets.UTF_8)) >= 0;
    }

    private static String text(JsonObject o, String key) {
        return o.get(key) instanceof JsonElement e && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    /** As Mixin does: a listed mixin stays when the plugin lets it through for one of its targets; those of {@code getMixins} it is not asked about. */
    static Answer ask(Config config, MixinQueue.Plugin plugin, Map<String, byte[]> classes) {
        plugin.onLoad(config.pkg);
        plugin.getRefMapperConfig();
        Set<String> all = new TreeSet<>(config.listed), no = new TreeSet<>(), targets = new TreeSet<>();
        for (String m : config.listed) judge(config, plugin, classes, m, no, targets);
        plugin.acceptTargets(targets, new TreeSet<>());
        List<String> more = plugin.getMixins();
        if (more != null) for (String m : more) if (m != null) all.add(m);
        all.removeAll(no); // (a listed one it refused stays out, also when it names it again)
        return new Answer(all, no, null);
    }

    private static void judge(Config config, MixinQueue.Plugin plugin, Map<String, byte[]> classes, String mixin, Set<String> no, Set<String> targets) {
        String name = config.pkg + "." + mixin;
        byte[] bytes = classes.get(name.replace('.', '/') + ".class");
        if (bytes == null) return;
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
        List<String> on = MixinInterfaceParts.targets(node).stream().map(t -> t.replace('/', '.')).toList();
        boolean any = on.isEmpty();
        for (String t : on) any |= plugin.shouldApplyMixin(t, name);
        if (any) targets.addAll(on);
        else no.add(mixin);
    }
}
