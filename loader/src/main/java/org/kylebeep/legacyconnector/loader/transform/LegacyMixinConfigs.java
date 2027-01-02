package org.kylebeep.legacyconnector.loader.transform;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/**
 * Mixin configs shipped by a 1.12.2 mod (MixinBooter / Mixin 0.7 style: {@code MixinConfigs} manifest attribute, early and late
 * mixin loaders; all of them leave the config json in the jar) or a 1.7.10 mod (UniMixins / GTNH Mixin, same manifest attribute: patch
 * mods such as Solaris that rewrite other mods' methods). They are registered with NeoForge through {@code [[mixins]]} in the
 * generated {@code neoforge.mods.toml}, so Mixin applies them like any modern mod's.
 *
 * <p>Only mixins that target a class of a translated legacy jar survive: mixins aimed at vanilla Minecraft or Forge classes cannot
 * apply (the 1.12 classes are shim classes here, with other members), except for the interfaces they add ({@link MixinInterfaceParts}). The config is rewritten to be harmless: renamed to
 * {@code legacyconnector.legacy.*} (the name the runtime mixin guard recognizes as ours), not required, no refmap (the names in
 * the annotations are the mod's own deobfuscated ones) and no config plugin (it runs legacy launcher code).
 */
final class LegacyMixinConfigs {
    static final String PREFIX = "legacyconnector.legacy.";
    private static final String MIXIN_DESC = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final Gson GSON = new Gson();

    private LegacyMixinConfigs() {}

    /** Versions whose jars' mixin configs are applied. */
    static boolean handles(org.kylebeep.legacyconnector.loader.LegacyVersion version) {
        return version == org.kylebeep.legacyconnector.loader.LegacyVersion.V1_12_2 || version == org.kylebeep.legacyconnector.loader.LegacyVersion.V1_7_10;
    }

    /**
     * Moves the mixin configs found in {@code other} to their rewritten form, returning the notes to report. The resource names of
     * the rewritten configs are added to {@code jar.mixinConfigResources}.
     */
    static List<String> apply(LegacyJar jar, Map<String, byte[]> other, Map<String, ClassNode> nodes, Hierarchy hierarchy) {
        return apply(jar, other, nodes, hierarchy, null);
    }

    /** As {@link #apply(LegacyJar, Map, Map, Hierarchy)}; every mixin class that is not applied is added to {@code droppedOut} (dotted names), when given. */
    static List<String> apply(LegacyJar jar, Map<String, byte[]> other, Map<String, ClassNode> nodes, Hierarchy hierarchy, java.util.Set<String> droppedOut) {
        return apply(jar, other, nodes, hierarchy, droppedOut, java.util.function.UnaryOperator.identity());
    }

    /**
     * As above, with the translation's class renaming ({@code classMap}, internal names): the mixin classes moved with their package (default
     * package, relocated roots, a package another version's jar or a native mod also defines), so the config's {@code package} and
     * {@code plugin} must name the moved classes. Unmoved, the mixins were not found in the translated classes and all dropped, or Mixin
     * loaded the same-named classes of the other copy.
     */
    static List<String> apply(LegacyJar jar, Map<String, byte[]> other, Map<String, ClassNode> nodes, Hierarchy hierarchy, java.util.Set<String> droppedOut,
            java.util.function.UnaryOperator<String> classMap) {
        return apply(jar, other, nodes, hierarchy, droppedOut, classMap, id -> false);
    }

    /**
     * As above; {@code modPresent} answers whether a mod id (any case) is in the mod set, for configs a mod switches with annotated config
     * fields ({@link MixinToggleConfigs}): a config those fields turn off is not applied, as the mod's booter would not queue it.
     */
    static List<String> apply(LegacyJar jar, Map<String, byte[]> other, Map<String, ClassNode> nodes, Hierarchy hierarchy, java.util.Set<String> droppedOut,
            java.util.function.UnaryOperator<String> classMap, java.util.function.Predicate<String> modPresent) {
        return apply(jar, other, nodes, hierarchy, droppedOut, classMap, modPresent, new java.util.HashSet<>());
    }

    /** As above; the names of the mixin classes changed here ({@link MixinInterfaceParts}) are added to {@code reducedOut}: the caller writes those again. */
    static List<String> apply(LegacyJar jar, Map<String, byte[]> other, Map<String, ClassNode> nodes, Hierarchy hierarchy, java.util.Set<String> droppedOut,
            java.util.function.UnaryOperator<String> classMap, java.util.function.Predicate<String> modPresent, java.util.Set<String> reducedOut) {
        return apply(jar, other, nodes, hierarchy, droppedOut, classMap, LegacyModSet.of(modPresent, List.of(), null), null, reducedOut);
    }

    /** As above; {@code own}: what the mod's own code answered about its configs and mixins ({@link MixinQueue}), null when it was not asked. */
    static List<String> apply(LegacyJar jar, Map<String, byte[]> other, Map<String, ClassNode> nodes, Hierarchy hierarchy, java.util.Set<String> droppedOut,
            java.util.function.UnaryOperator<String> classMap, LegacyModSet mods, MixinQueue.Decisions own, java.util.Set<String> reducedOut) {
        return apply(jar, other, nodes, hierarchy, droppedOut, classMap, mods, own, reducedOut, new MixinsInPlace1710.Result());
    }

    /** As above; {@code inPlace}: takes what of the mixins on 1.7.10's own classes is applied to the layer's classes, and what is not. */
    static List<String> apply(LegacyJar jar, Map<String, byte[]> other, Map<String, ClassNode> nodes, Hierarchy hierarchy, java.util.Set<String> droppedOut,
            java.util.function.UnaryOperator<String> classMap, LegacyModSet mods, MixinQueue.Decisions own, java.util.Set<String> reducedOut, MixinsInPlace1710.Result inPlace) {
        inPlace.state.classes(nodes);
        // 1.7.10 itself, not the versions hosted on it: their mixins name other methods
        boolean gameClasses = jar.version == org.kylebeep.legacyconnector.loader.LegacyVersion.V1_7_10 && (jar.sourceVersion == null || jar.sourceVersion == jar.version);
        java.util.Set<String> placed = gameClasses ? VanillaMixinHooks.placed(jar.mixinHooks, hierarchy.shim().places(), classMap) : java.util.Set.of();
        java.util.Set<String> reportedMixins = new java.util.HashSet<>();
        for (var row : jar.mixinHooks) reportedMixins.add(classMap.apply(row.mixin()));
        List<String> notes = new ArrayList<>();
        List<MixinToggleConfigs.Group> toggleGroups = MixinToggleConfigs.scan(nodes.values());
        Map<String, Boolean> toggled = toggleGroups.isEmpty() ? Map.of() : MixinToggleConfigs.decide(toggleGroups, mods);
        int toggledOff = 0, conditionsOff = 0;
        if (own != null) notes.addAll(own.notes());
        java.util.Set<String> listedAnywhere = new java.util.HashSet<>();
        List<String> candidates = new ArrayList<>();
        // configs the manifest names are mixin configs wherever they lie (some keep theirs under assets/)
        java.util.Set<String> declared = new java.util.HashSet<>();
        if (jar.mixinConfigs != null) for (String c : jar.mixinConfigs.split(",")) if (!c.isBlank()) declared.add(c.trim());
        for (var e : other.entrySet()) {
            String name = e.getKey();
            if (!name.endsWith(".json")) continue;
            if (!declared.contains(name) && (name.startsWith("assets/") || name.startsWith("data/") || name.startsWith("META-INF/"))) continue;
            if (e.getValue().length > 512 * 1024 || !contains(e.getValue(), "\"package\"")) continue;
            candidates.add(name);
        }
        String jarKey = jar.fileName().replaceAll("(?i)\\.jar$", "").replaceAll("[^A-Za-z0-9_-]", "_");
        for (String name : candidates) listedAnywhere.addAll(listedMixins(other.get(name), classMap));
        // what the mod's own mixin loaders (early and late) add to a config of their own
        Map<String, java.util.Set<String>> late = own == null ? Map.of() : own.listed();
        for (String name : candidates) if (late.containsKey(name)) listedAnywhere.addAll(inPackage(other.get(name), late.get(name), classMap));
        for (String name : candidates) {
            try {
                JsonElement parsed = GSON.fromJson(new String(other.get(name), StandardCharsets.UTF_8), JsonElement.class);
                if (parsed == null || !parsed.isJsonObject()) continue;
                JsonObject cfg = parsed.getAsJsonObject();
                if (!cfg.has("package") || !cfg.get("package").isJsonPrimitive()) continue;
                if (Boolean.FALSE.equals(toggled.get(name))) {
                    // not queued by the mod's booter: leave it out of the translated jar, so nothing else picks it up by name
                    other.remove(name);
                    toggledOff++;
                    continue;
                }
                if (own != null && own.off().contains(name) && !Boolean.TRUE.equals(toggled.get(name))) {
                    other.remove(name);
                    conditionsOff++;
                    continue;
                }
                if (!org.kylebeep.legacyconnector.loader.transform.compat.MixinAdmissionPolicy.admit(jar, name)) {
                    notes.add("Mixin config " + name + ": disabled by its legacy configuration or the configuration could not be read; not applied");
                    continue;
                }
                String pkg = cfg.get("package").getAsString().replace('.', '/') + "/";
                String movedPkg = movedPackage(cfg, pkg, classMap);
                if (!movedPkg.equals(pkg)) {
                    pkg = movedPkg;
                    cfg.addProperty("package", pkg.substring(0, pkg.length() - 1).replace('/', '.'));
                }
                if (cfg.has("plugin") && cfg.get("plugin").isJsonPrimitive()) {
                    String plugin = cfg.get("plugin").getAsString().replace('.', '/');
                    String moved = classMap.apply(plugin);
                    if (moved != null && !moved.equals(plugin)) cfg.addProperty("plugin", moved.replace('/', '.'));
                }
                // 1.7.10: mixins on mod classes; of those on engine classes, the interfaces they add and the changes that hold whatever the method's code is
                // (MixinsInPlace1710). The 1.7.10 engine classes are the layer's own translation of the API: their bodies are not the game's.
                boolean shimTargets = jar.version != org.kylebeep.legacyconnector.loader.LegacyVersion.V1_7_10;
                int total = 0, kept = 0, refused = 0;
                java.util.Set<String> refusedNames = own == null ? java.util.Set.of() : own.refused().getOrDefault(name, java.util.Set.of());
                boolean toggles = cfg.has("plugin") && extendsBooterPlugin(cfg, nodes);
                List<String> dropped = new ArrayList<>();
                // mixins left out because of a class they name that is not there, by that class
                Map<String, List<String>> gone = new java.util.TreeMap<>();
                // which mixin classes of the jar apply: a mixin whose superclass is a mixin that does not apply cannot apply either (Mixin
                // fails the whole target class, and a failed super call is a fatal transformer error)
                java.util.Set<String> mixinClasses = new java.util.HashSet<>(), ok = new java.util.HashSet<>(), reduced = new java.util.TreeSet<>();
                if (cfg.has("plugin") && namesMixins(cfg, nodes)) addPluginMixins(cfg, pkg, nodes, listedAnywhere);
                else if (!listsMixins(cfg)) addCodeListed(cfg, pkg, nodes, hierarchy, listedAnywhere);
                if (late.containsKey(name)) {
                    int added = addNamed(cfg, pkg, nodes, late.get(name));
                    notes.add("Mixin config " + name + ": the mod's own mixin loader names " + added + " mixin(s) for this mod set and its settings");
                }
                for (String section : new String[] {"mixins", "client", "server"}) {
                    if (!cfg.has(section) || !cfg.get(section).isJsonArray()) continue;
                    for (JsonElement m : cfg.getAsJsonArray(section)) {
                        String cls = pkg + m.getAsString().replace('.', '/');
                        mixinClasses.add(cls);
                        ClassNode node = nodes.get(cls);
                        if (refusedNames.contains(m.getAsString()) || toggles && node != null && !MixinToggleConfigs.applies(node, mods)) {
                            refused++;
                            continue;
                        }
                        if (node == null || missingSpongeListenerType(node, hierarchy) || namesAbsentClass(node, hierarchy)) continue;
                        if (targetsLegacy(node, nodes, hierarchy, shimTargets)) {
                            String absent = absentInShape(node, nodes, hierarchy);
                            if (absent != null) {
                                gone.computeIfAbsent(absent, k -> new ArrayList<>()).add(m.getAsString());
                                continue;
                            }
                            ok.add(cls);
                            continue;
                        }
                        java.util.Set<org.objectweb.asm.tree.MethodNode> changes = java.util.Set.of();
                        boolean reported = reportedMixins.contains(cls);
                        if (gameClasses) {
                            java.util.Set<String> chosen = late.get(name);
                            // a mixin the mod's own list leaves out changes nothing (what it adds is kept for the casts)
                            if (chosen == null || chosen.contains(m.getAsString())) {
                                String unknown = chosen != null || jar.mixinConfigsAlways.contains(name) ? null : cfg.has("plugin") ? "its config has a plugin that decides"
                                        : "it is not known whether the mod registers its config";
                                changes = MixinsInPlace1710.changes(node, hierarchy, n -> placed.contains(cls + "." + n), unknown, reported, inPlace);
                            }
                        }
                        boolean fits = MixinInterfaceParts.reduce(node, hierarchy, changes);
                        // what is left of it may still name one
                        String absent = fits ? absentInShape(node, nodes, hierarchy) : null;
                        if (absent != null) {
                            gone.computeIfAbsent(absent, k -> new ArrayList<>()).add(m.getAsString());
                            fits = false;
                        }
                        MixinsInPlace1710.applied(node, changes, fits, reported, inPlace);
                        inPlace.state.kept(cls, fits);
                        if (fits) {
                            // the mod casts the API class to the interfaces the mixin adds, whatever becomes of its changes to the game's code
                            ok.add(cls);
                            if (changes.stream().noneMatch(node.methods::contains)) reduced.add(m.getAsString());
                            reducedOut.add(cls);
                        }
                    }
                }
                for (boolean changed = true; changed; ) {
                    changed = false;
                    for (var it = ok.iterator(); it.hasNext(); ) {
                        String cls = it.next();
                        // a mixin that implements or calls a mixin of the config that does not apply (its accessor or invoker interface)
                        // cannot apply either: loading that class is an illegal classload of an unlisted mixin, fatal to the target class
                        if (usesDroppedMixin(nodes.get(cls), mixinClasses, ok)) {
                            it.remove();
                            changed = true;
                            continue;
                        }
                        for (String sup = nodes.get(cls).superName; sup != null && mixinClasses.contains(sup); sup = nodes.containsKey(sup) ? nodes.get(sup).superName : null) {
                            if (!ok.contains(sup)) {
                                it.remove();
                                changed = true;
                                break;
                            }
                        }
                    }
                }
                for (String section : new String[] {"mixins", "client", "server"}) {
                    if (!cfg.has(section) || !cfg.get(section).isJsonArray()) continue;
                    JsonArray in = cfg.getAsJsonArray(section);
                    JsonArray out = new JsonArray();
                    for (JsonElement m : in) {
                        total++;
                        if (ok.contains(pkg + m.getAsString().replace('.', '/'))) {
                            out.add(m);
                            kept++;
                        } else {
                            inPlace.dropped(pkg + m.getAsString().replace('.', '/'));
                            inPlace.state.kept(pkg + m.getAsString().replace('.', '/'), false);
                            dropped.add(m.getAsString());
                            if (droppedOut != null) droppedOut.add((pkg + m.getAsString().replace('.', '/')).replace('/', '.'));
                        }
                    }
                    cfg.add(section, out);
                }
                if (total == 0) continue; // not a mixin config after all
                for (var e : gone.entrySet()) {
                    notes.add("Mixin config " + name + ": " + String.join(", ", e.getValue()) + " left out: a field, method signature or supertype names "
                            + e.getKey().replace('/', '.') + ", which no installed jar holds (Mixin would fail its whole target class)");
                }
                if (refused > 0) notes.add("Mixin config " + name + ": " + refused + " of " + total + " mixin(s) are not for this mod set or configuration, as the mod's own config plugin decides");
                if (kept == 0) {
                    notes.add("Mixin config " + name + ": none of its " + total + " mixin(s) target a translated mod class; not applied");
                    continue;
                }
                cfg.addProperty("required", false);
                // LaunchWrapper selected these phases before mod construction. NeoForge registers translated configs
                // in DEFAULT; retaining the old selector prevents even a valid mixin on a translated class from running.
                if (cfg.has("target") && cfg.get("target").isJsonPrimitive()) {
                    String phase = cfg.get("target").getAsString();
                    if ("@env(INIT)".equalsIgnoreCase(phase) || "@env(PREINIT)".equalsIgnoreCase(phase)) cfg.remove("target");
                }
                cfg.remove("refmap");
                // GTNH Mixin's "0.8.5-GTNH": the host's Mixin is newer than any legacy one
                cfg.remove("minVersion");
                if (!org.kylebeep.legacyconnector.loader.transform.compat.ZenUtilsPlugin1122.admit(jar, name, cfg)) cfg.remove("plugin");
                JsonObject injectors = cfg.has("injectors") && cfg.get("injectors").isJsonObject() ? cfg.getAsJsonObject("injectors") : new JsonObject();
                injectors.addProperty("defaultRequire", 0);
                cfg.add("injectors", injectors);
                String out = PREFIX + jarKey + "." + name;
                other.remove(name);
                other.put(out, GSON.toJson(cfg).getBytes(StandardCharsets.UTF_8));
                jar.mixinConfigResources.add(out);
                notes.add("Mixin config " + name + ": " + kept + " of " + total + " mixin(s) target translated mod classes or legacy API classes that have their members and are applied"
                        + (dropped.isEmpty() ? "" : "; not applied: " + String.join(", ", dropped.subList(0, Math.min(8, dropped.size()))) + (dropped.size() > 8 ? ", ..." : "")));
                reduced.removeAll(dropped);
                if (!reduced.isEmpty()) {
                    notes.add("Mixin config " + name + ": only the interfaces they add to legacy API classes are applied of " + String.join(", ", reduced)
                            + " (their changes to the game's code are not)");
                }
            } catch (RuntimeException ex) {
                inPlace.applied.clear();
                notes.add("Mixin config " + name + " could not be read: " + ex);
            }
        }
        inPlace.state.settle(inPlace);
        if (conditionsOff > 0) notes.add(conditionsOff + " mixin config(s) left out: the conditions the mod queues them with do not hold");
        if (toggledOff > 0) {
            int on = 0;
            for (Boolean b : toggled.values()) if (b) on++;
            String files = String.join(", ", toggleGroups.stream().map(g -> g.cfgName() == null ? "defaults" : "config/" + g.cfgName() + ".cfg").distinct().toList());
            notes.add(toggledOff + " mixin config(s) switched off by the mod's mixin toggles (" + files + "), as its booter would leave them; " + on + " switched on");
        }
        return notes;
    }

    /**
     * A config plugin's {@code getMixins()} adds mixins the json does not list (Solaris lists its single-mod mixins in an enum and
     * returns those whose target mod's jar is in the mods folder). The plugin is not run here (it is legacy launcher code), so when its
     * {@code getMixins()} can return something every {@code @Mixin} class of the config's package that no config of the jar lists joins "mixins"; the target check below keeps the ones whose
     * target class is in the mod set, which is what such plugins decide.
     */
    /** The package the config's mixin classes are in after the translation: the renaming of its first listed mixin, minus the mixin's own name. */
    private static String movedPackage(JsonObject cfg, String pkg, java.util.function.UnaryOperator<String> classMap) {
        for (String section : new String[] {"mixins", "client", "server"}) {
            if (!cfg.has(section) || !cfg.get(section).isJsonArray()) continue;
            for (JsonElement m : cfg.getAsJsonArray(section)) {
                if (!m.isJsonPrimitive()) continue;
                String rel = m.getAsString().replace('.', '/');
                String moved = classMap.apply(pkg + rel);
                if (moved != null && moved.endsWith("/" + rel) && !moved.equals(pkg + rel)) return moved.substring(0, moved.length() - rel.length());
                return pkg;
            }
        }
        return pkg;
    }

    /** The mixin classes (translated internal names) a config of the jar lists. */
    private static java.util.Set<String> listedMixins(byte[] json, java.util.function.UnaryOperator<String> classMap) {
        java.util.Set<String> out = new java.util.HashSet<>();
        try {
            JsonElement parsed = GSON.fromJson(new String(json, StandardCharsets.UTF_8), JsonElement.class);
            if (parsed == null || !parsed.isJsonObject()) return out;
            JsonObject cfg = parsed.getAsJsonObject();
            if (!cfg.has("package") || !cfg.get("package").isJsonPrimitive()) return out;
            String pkg = movedPackage(cfg, cfg.get("package").getAsString().replace('.', '/') + "/", classMap);
            for (String section : new String[] {"mixins", "client", "server"}) {
                if (cfg.has(section) && cfg.get(section).isJsonArray()) for (JsonElement m : cfg.getAsJsonArray(section)) out.add(pkg + m.getAsString().replace('.', '/'));
            }
        } catch (RuntimeException e) {
            // an unreadable config is reported where it is rewritten
        }
        return out;
    }

    private static String pluginOf(JsonObject cfg) {
        return cfg.get("plugin").isJsonPrimitive() ? cfg.get("plugin").getAsString().replace('.', '/') : "";
    }

    /** Whether the config's plugin (or a superclass of it in the jar) has a {@code getMixins()} that can return something: not just null or an empty list. */
    static boolean namesMixins(JsonObject cfg, Map<String, ClassNode> nodes) {
        String start = pluginOf(cfg);
        if (!nodes.containsKey(start)) return true; // not to be read: as before
        for (ClassNode c = nodes.get(start); c != null; c = nodes.get(c.superName)) {
            for (var m : c.methods) {
                if (!m.name.equals("getMixins") || !m.desc.equals("()Ljava/util/List;")) continue;
                List<org.objectweb.asm.tree.AbstractInsnNode> code = new ArrayList<>();
                for (var insn : m.instructions) if (insn.getOpcode() >= 0) code.add(insn);
                if (code.size() != 2 || code.get(1).getOpcode() != Opcodes.ARETURN) return true;
                var value = code.get(0);
                return !(value.getOpcode() == Opcodes.ACONST_NULL
                        || value instanceof MethodInsnNode call && (call.owner.equals("java/util/Collections") && call.name.equals("emptyList")
                                || call.owner.equals("java/util/List") && call.name.equals("of") && call.desc.startsWith("()")
                                || call.owner.equals("com/google/common/collect/ImmutableList") && call.name.equals("of") && call.desc.startsWith("()")));
            }
        }
        return false;
    }

    /** Whether the config's plugin extends the booter library's, which reads the toggles on each mixin class. */
    private static boolean extendsBooterPlugin(JsonObject cfg, Map<String, ClassNode> nodes) {
        String c = pluginOf(cfg);
        for (int depth = 0; c != null && depth < 16; depth++) {
            if (c.equals(MixinQueue.BOOTER_PLUGIN)) return true;
            ClassNode node = nodes.get(c);
            c = node == null ? null : node.superName;
        }
        return false;
    }

    private static boolean listsMixins(JsonObject cfg) {
        for (String section : new String[] {"mixins", "client", "server"}) if (cfg.has(section) && cfg.get(section).isJsonArray() && !cfg.getAsJsonArray(section).isEmpty()) return true;
        return false;
    }

    /**
     * A config with neither a mixin list nor a plugin gets its list from the mod's code at launch (GTNH's early and late mixin loaders build
     * it from an enum of mixins, each with the mods it needs). What a late loader answers is added by {@link #addNamed}; here only what needs none of
     * the mod's choices joins the lists: the package's pure accessor and invoker interfaces, and its mixins on legacy API classes, of which the target check below keeps no more than
     * the interfaces they add ({@link MixinInterfaceParts}). Neither changes a behaviour, and the mod casts the classes to both (GTNHLib FML's
     * {@code ModAnnotation.EnumHolder}, the {@code Tessellator} and the {@code FontRenderer}). A mixin that changes another mod's class is left to the mod's own answer.
     */
    private static void addCodeListed(JsonObject cfg, String pkg, Map<String, ClassNode> nodes, Hierarchy hierarchy, java.util.Set<String> listedAnywhere) {
        Map<String, java.util.TreeSet<String>> added = new java.util.LinkedHashMap<>();
        for (ClassNode node : nodes.values()) {
            if (!node.name.startsWith(pkg) || !hasAnnotation(node.invisibleAnnotations, MIXIN_DESC)) continue;
            boolean access = accessorOnly(node);
            if (!access && (hierarchy.version() != org.kylebeep.legacyconnector.loader.LegacyVersion.V1_7_10 || !targetsOnlyShims(node, hierarchy))) continue;
            // the early and the late config of a mod can share their package
            if (!listedAnywhere.add(node.name)) continue;
            // a server has no use for the client's classes, and not all that they extend
            added.computeIfAbsent(!access && targetsClient(node) ? "client" : "mixins", k -> new java.util.TreeSet<>()).add(node.name.substring(pkg.length()).replace('/', '.'));
        }
        added.forEach((section, names) -> {
            JsonArray mixins = new JsonArray();
            for (String rel : names) mixins.add(rel);
            cfg.add(section, mixins);
        });
    }

    /** The names (in the config's package) as translated internal names. */
    private static java.util.Set<String> inPackage(byte[] json, java.util.Set<String> names, java.util.function.UnaryOperator<String> classMap) {
        java.util.Set<String> out = new java.util.HashSet<>();
        try {
            JsonObject cfg = GSON.fromJson(new String(json, StandardCharsets.UTF_8), JsonObject.class);
            if (cfg == null || !cfg.has("package") || !cfg.get("package").isJsonPrimitive()) return out;
            String pkg = cfg.get("package").getAsString().replace('.', '/') + "/";
            for (String n : names) {
                String mapped = classMap.apply(pkg + n.replace('.', '/'));
                out.add(mapped != null ? mapped : pkg + n.replace('.', '/'));
            }
        } catch (RuntimeException e) {
            // an unreadable config is reported where it is rewritten
        }
        return out;
    }

    /** Adds the mixins the mod's own loader named to the config's list, which that loader's library did when the game started; returns how many are new. */
    private static int addNamed(JsonObject cfg, String pkg, Map<String, ClassNode> nodes, java.util.Set<String> names) {
        java.util.Set<String> listed = new java.util.HashSet<>();
        for (String section : new String[] {"mixins", "client", "server"}) {
            if (cfg.has(section) && cfg.get(section).isJsonArray()) for (JsonElement m : cfg.getAsJsonArray(section)) listed.add(m.getAsString());
        }
        JsonArray mixins = cfg.has("mixins") && cfg.get("mixins").isJsonArray() ? cfg.getAsJsonArray("mixins") : new JsonArray();
        int added = 0;
        for (String rel : new java.util.TreeSet<>(names)) {
            if (!nodes.containsKey(pkg + rel.replace('.', '/')) || !listed.add(rel)) continue;
            mixins.add(rel);
            added++;
        }
        cfg.add("mixins", mixins);
        return added;
    }

    private static void addPluginMixins(JsonObject cfg, String pkg, Map<String, ClassNode> nodes, java.util.Set<String> listedAnywhere) {
        java.util.Set<String> listed = new java.util.HashSet<>();
        for (String section : new String[] {"mixins", "client", "server"}) {
            if (cfg.has(section) && cfg.get(section).isJsonArray()) for (JsonElement m : cfg.getAsJsonArray(section)) listed.add(m.getAsString());
        }
        JsonArray mixins = cfg.has("mixins") && cfg.get("mixins").isJsonArray() ? cfg.getAsJsonArray("mixins") : new JsonArray();
        List<String> added = new ArrayList<>();
        for (ClassNode node : nodes.values()) {
            if (!node.name.startsWith(pkg) || !hasAnnotation(node.invisibleAnnotations, MIXIN_DESC)) continue;
            String rel = node.name.substring(pkg.length()).replace('/', '.');
            if (!listed.contains(rel) && !listedAnywhere.contains(node.name)) added.add(rel);
        }
        java.util.Collections.sort(added);
        for (String rel : added) mixins.add(rel);
        cfg.add("mixins", mixins);
    }

    /**
     * Whether the mixin's code names a member of a class that is not there. Mixin looks up the owner of every member a mixin names while it applies it, and
     * one it does not find fails the whole target class. {@link AbsentDependencyStubber} has replaced such code before, but not inside a try block, which is
     * the mod's own answer to the missing class at run time. Such a mixin is one a config plugin adds beside another mod only (SpongeForge, for one).
     */
    private static boolean namesAbsentClass(ClassNode mixin, Hierarchy hierarchy) {
        for (var method : mixin.methods) {
            for (var in : method.instructions) {
                String owner = in instanceof org.objectweb.asm.tree.MethodInsnNode call ? call.owner
                        : in instanceof org.objectweb.asm.tree.FieldInsnNode field ? field.owner : null;
                if (owner != null && !owner.startsWith("[") && hierarchy.isAbsent(owner)) return true;
            }
        }
        return false;
    }

    /**
     * A class the mixin's shape names that is not there, or null: its superclass, an interface it adds, the type of a field or a class in a method's
     * signature. Mixin looks each of these up while it applies the mixin (a field of an absent mod's type: {@code ClassMetadataNotFoundException}),
     * and one it does not find fails the whole target class and with it the mod that owns the target (#942). It would fail on the original game too, so
     * such a mixin is one the mod applies only beside that mod, by a condition that was not read. A class named only in a method's code is the business
     * of {@link #namesAbsentClass}. Constructors are not merged.
     */
    private static String absentInShape(ClassNode mixin, Map<String, ClassNode> nodes, Hierarchy hierarchy) {
        java.util.function.Predicate<String> absent = n -> !nodes.containsKey(n) && hierarchy.isAbsent(n);
        if (mixin.superName != null && absent.test(mixin.superName)) return mixin.superName;
        for (String i : mixin.interfaces) if (absent.test(i)) return i;
        List<Type> types = new ArrayList<>();
        for (var field : mixin.fields) types.add(Type.getType(field.desc));
        for (var method : mixin.methods) {
            if (method.name.startsWith("<")) continue;
            types.add(Type.getReturnType(method.desc));
            java.util.Collections.addAll(types, Type.getArgumentTypes(method.desc));
        }
        for (Type t : types) {
            if (t.getSort() == Type.ARRAY) t = t.getElementType();
            if (t.getSort() == Type.OBJECT && absent.test(t.getInternalName())) return t.getInternalName();
        }
        return null;
    }

    /** A Sponge event listener merged into an otherwise usable target cannot be reflected when
     * its event API is absent.  Sponge platform mixins are optional on the Forge host: keep them
     * when the listener and event classes are available, and do not invent Sponge event classes. */
    private static boolean missingSpongeListenerType(ClassNode mixin, Hierarchy hierarchy) {
        for (var method : mixin.methods) {
            if (!hasAnnotation(method.visibleAnnotations, "Lorg/spongepowered/api/event/Listener;")
                    && !hasAnnotation(method.invisibleAnnotations, "Lorg/spongepowered/api/event/Listener;")) continue;
            for (org.objectweb.asm.Type type : org.objectweb.asm.Type.getArgumentTypes(method.desc)) {
                while (type.getSort() == org.objectweb.asm.Type.ARRAY) type = type.getElementType();
                if (type.getSort() == org.objectweb.asm.Type.OBJECT
                        && type.getInternalName().startsWith("org/spongepowered/api/")
                        && hierarchy.isAbsent(type.getInternalName())) return true;
            }
        }
        return false;
    }

    private static final String LOCAL_CAPTURE = "Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;";

    /**
     * Makes the injectors of a legacy mixin class soft: one that cannot apply to the translated or shim class is skipped. The config's
     * {@code defaultRequire: 0} does not reach an injector with its own {@code require}, nor a local capture that fails hard; either made
     * Mixin fail the whole target class (MalisisCore's mixins took CodeChickenLib and every mod after it down, #393). Returns the number
     * of annotation values changed.
     */
    static int relaxInjectors(ClassNode mixin) {
        if (mixin.invisibleAnnotations == null || mixin.invisibleAnnotations.stream().noneMatch(a -> MIXIN_DESC.equals(a.desc))) return 0;
        int changed = 0;
        for (var m : mixin.methods) {
            for (AnnotationNode a : anns(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (!a.desc.startsWith("Lorg/spongepowered/asm/mixin/injection/") && !a.desc.startsWith("Lcom/llamalad7/mixinextras/injector/")) continue;
                if (a.values == null) continue;
                for (int i = 0; i + 1 < a.values.size(); i += 2) {
                    Object key = a.values.get(i), value = a.values.get(i + 1);
                    if ("require".equals(key) && value instanceof Integer n && n > 0) {
                        a.values.set(i + 1, 0);
                        changed++;
                    } else if ("locals".equals(key) && value instanceof String[] e && e.length == 2 && LOCAL_CAPTURE.equals(e[0])
                            && !"CAPTURE_FAILSOFT".equals(e[1]) && !"NO_CAPTURE".equals(e[1])) {
                        a.values.set(i + 1, new String[] {LOCAL_CAPTURE, "CAPTURE_FAILSOFT"});
                        changed++;
                    }
                }
            }
        }
        return changed;
    }

    private static final String ENVIRONMENT = "org/spongepowered/asm/mixin/MixinEnvironment";

    static void redirectRegistration(ClassNode node) {
        for (var method : node.methods) {
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode boot && boot.getOpcode() == Opcodes.INVOKESTATIC
                        && boot.owner.equals("org/spongepowered/asm/launch/MixinBootstrap") && boot.name.equals("init") && boot.desc.equals("()V")) {
                    // LaunchWrapper plugins started Mixin themselves; here it runs already, and a second init throws ("wrong classloader")
                    boot.owner = "org/kylebeep/legacyconnector/mixinplugin/LegacyMixinRegistration";
                    continue;
                }
                if (insn instanceof MethodInsnNode env && env.getOpcode() == Opcodes.INVOKEVIRTUAL && env.owner.equals(ENVIRONMENT)
                        && env.name.equals("setObfuscationContext") && env.desc.equals("(Ljava/lang/String;)V")) {
                    // "searge" was right for the plugin's own refmaps; here the environment is the whole game's, and the other mods' refmaps are read by it
                    env.setOpcode(Opcodes.INVOKESTATIC);
                    env.owner = "org/kylebeep/legacyconnector/mixinplugin/LegacyMixinRegistration";
                    env.desc = "(L" + ENVIRONMENT + ";Ljava/lang/String;)V";
                    continue;
                }
                if (!(insn instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC
                        || !call.owner.equals("org/spongepowered/asm/mixin/Mixins")) continue;
                String argument;
                if (call.name.equals("addConfiguration")) argument = "Ljava/lang/String;";
                else if (call.name.equals("addConfigurations")) argument = "[Ljava/lang/String;";
                else continue;
                if (call.desc.equals("(" + argument + ")V")
                        || call.desc.equals("(" + argument + "Lorg/spongepowered/asm/mixin/extensibility/IMixinConfigSource;)V")) {
                    call.owner = "org/kylebeep/legacyconnector/mixinplugin/LegacyMixinRegistration";
                }
            }
        }
    }

    /** ASM relocates annotation class literals, but member selectors store JVM descriptors as ordinary strings. */
    static void relocateSelectors(ClassNode node, LegacyRemapper remapper) {
        if (!hasAnnotation(node.invisibleAnnotations, MIXIN_DESC)) return;
        for (var method : node.methods) {
            for (var annotation : anns(method.visibleAnnotations, method.invisibleAnnotations)) {
                if (annotation.desc.startsWith("Lorg/spongepowered/asm/mixin/injection/") || annotation.desc.startsWith("Lcom/llamalad7/mixinextras/injector/")) {
                    relocateSelectorValues(annotation, remapper);
                }
            }
        }
    }

    private static final java.util.regex.Pattern JVM_OBJECT = java.util.regex.Pattern.compile("L([\\w$/]+);");

    private static void relocateSelectorValues(AnnotationNode annotation, LegacyRemapper remapper) {
        if (annotation.values == null) return;
        for (int i = 0; i < annotation.values.size(); i += 2) {
            String key = (String) annotation.values.get(i);
            Object value = annotation.values.get(i + 1);
            if (value instanceof List<?> list) {
                List<Object> replacements = new ArrayList<>(list.size());
                for (Object item : list) replacements.add(relocateSelectorValue(key, item, remapper));
                annotation.values.set(i + 1, replacements);
            } else {
                annotation.values.set(i + 1, relocateSelectorValue(key, value, remapper));
            }
        }
    }

    private static Object relocateSelectorValue(String key, Object value, LegacyRemapper remapper) {
        if (value instanceof AnnotationNode nested) relocateSelectorValues(nested, remapper);
        if (!(value instanceof String text) || !("method".equals(key) || "target".equals(key)) || text.startsWith("/") || text.startsWith("@")) return value;
        return JVM_OBJECT.matcher(text).replaceAll(match -> java.util.regex.Matcher.quoteReplacement("L" + remapper.mapType(match.group(1)) + ";"));
    }

    /**
     * A shim implements the same member with different bytecode. Mixin itself compares the locals at the injection site:
     * matching captures still run, while a mismatch must not prevent the entire target class from loading.
     */
    static int softenShimLocalCapture(ClassNode mixin, Hierarchy hierarchy) {
        if (!targetsOnlyShims(mixin, hierarchy)) return 0;
        int changed = 0;
        boolean captures = false;
        for (var method : mixin.methods) {
            for (AnnotationNode a : anns(method.visibleAnnotations, method.invisibleAnnotations)) {
                if (!"Lorg/spongepowered/asm/mixin/injection/Inject;".equals(a.desc) || a.values == null) continue;
                int locals = -1, require = -1;
                for (int i = 0; i < a.values.size(); i += 2) {
                    if ("locals".equals(a.values.get(i))) locals = i + 1;
                    if ("require".equals(a.values.get(i))) require = i + 1;
                }
                if (locals < 0 || !(a.values.get(locals) instanceof String[] capture) || capture.length != 2
                        || !"Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;".equals(capture[0])
                        || !capture[1].startsWith("CAPTURE_")) continue;
                boolean required = require >= 0 && a.values.get(require) instanceof Integer n && n > 0;
                captures = true;
                if ("CAPTURE_FAILSOFT".equals(capture[1]) && !required) continue;
                a.values.set(locals, new String[] {capture[0], "CAPTURE_FAILSOFT"});
                if (required) a.values.set(require, 0);
                changed++;
            }
        }
        // a shim method without any local at the point is a mismatch Mixin does not skip
        if (captures) org.kylebeep.legacyconnector.loader.transform.mixin1201.CaptureSurrogates.add(mixin);
        return changed;
    }

    /** Whether a class the mixin targets is one only the client's game has. */
    private static boolean targetsClient(ClassNode mixin) {
        for (AnnotationNode a : mixin.invisibleAnnotations) {
            if (!MIXIN_DESC.equals(a.desc) || a.values == null) continue;
            for (Object value : a.values) {
                if (!(value instanceof List<?> targets)) continue;
                for (Object target : targets) {
                    String name = target instanceof Type t ? t.getInternalName() : String.valueOf(target).replace('.', '/');
                    if (name.contains("/client/")) return true;
                }
            }
        }
        return false;
    }

    private static boolean targetsOnlyShims(ClassNode mixin, Hierarchy hierarchy) {
        if (mixin.invisibleAnnotations == null) return false;
        for (AnnotationNode a : mixin.invisibleAnnotations) {
            if (!MIXIN_DESC.equals(a.desc) || a.values == null) continue;
            boolean found = false;
            for (int i = 0; i < a.values.size(); i += 2) {
                if (!("value".equals(a.values.get(i)) || "targets".equals(a.values.get(i)))) continue;
                if (!(a.values.get(i + 1) instanceof List<?> targets)) return false;
                for (Object target : targets) {
                    String name = target instanceof Type t ? t.getInternalName() : String.valueOf(target).replace('.', '/');
                    if (!hierarchy.isShim(name)) return false;
                    found = true;
                }
            }
            return found;
        }
        return false;
    }

    /** An interface mixin whose every instance method is an @Accessor or @Invoker: it adds access, never changes behaviour. */
    static boolean accessorOnly(ClassNode mixin) {
        if ((mixin.access & Opcodes.ACC_INTERFACE) == 0 || (mixin.fields != null && !mixin.fields.isEmpty())) return false;
        boolean any = false;
        for (var method : mixin.methods) {
            if ((method.access & Opcodes.ACC_STATIC) != 0 || method.name.startsWith("<")) continue;
            boolean gen = false;
            for (AnnotationNode a : anns(method.visibleAnnotations, method.invisibleAnnotations)) {
                if (ACCESSOR_DESC.equals(a.desc) || INVOKER_DESC.equals(a.desc)) { gen = true; break; }
            }
            if (!gen) return false;
            any = true;
        }
        return any;
    }

    /**
     * 1.7.10's rules of a world that a mod may replace as a whole ({@code @Overwrite}, Serene Seasons' snow in winter): the API class has them under these names
     * and the modern game's weather asks it for them once they are replaced (runtime {@code v1_7_10/bridge/WorldRules1710}, which lists the same names).
     */
    private static final Map<String, java.util.Set<String>> WORLD_RULES = Map.of("net/minecraft/world/World", java.util.Set.of("canSnowAtBody(IIIZ)Z", "canBlockFreezeBody(IIIZ)Z", "canLightningStrikeAt(III)Z"));

    /** A mixin that does nothing but replace {@link #WORLD_RULES}: other code it brings would run among the layer's own bodies, which are not the game's. */
    private static boolean overwritesRulesOnly(ClassNode mixin, String target) {
        java.util.Set<String> rules = java.util.Set.of();
        for (var e : WORLD_RULES.entrySet()) if (target.endsWith("/" + e.getKey())) rules = e.getValue();
        boolean any = false;
        for (var m : mixin.methods) {
            List<AnnotationNode> of = anns(m.visibleAnnotations, m.invisibleAnnotations);
            if (hasAnnotation(of, OVERWRITE_DESC)) {
                if (!rules.contains(m.name + m.desc)) return false;
                any = true;
            } else if (!hasAnnotation(of, SHADOW_DESC) && !m.name.equals("<init>")) {
                return false;
            }
        }
        return any && mixin.interfaces.isEmpty();
    }

    private static boolean targetsLegacy(ClassNode mixin, Map<String, ClassNode> nodes, Hierarchy hierarchy, boolean shimTargets) {
        List<AnnotationNode> annotations = mixin.invisibleAnnotations;
        if (annotations == null) return false;
        for (AnnotationNode a : annotations) {
            if (!MIXIN_DESC.equals(a.desc) || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                String key = (String) a.values.get(i);
                Object value = a.values.get(i + 1);
                if (!(value instanceof List<?> list)) continue;
                for (Object o : list) {
                    String target = o instanceof Type t ? t.getInternalName() : key.equals("targets") ? String.valueOf(o).replace('.', '/') : null;
                    if (target == null) continue;
                    if (nodes.containsKey(target) || hierarchy.isLocal(target) || hierarchy.isPeer(target)) return true;
                    // a mixin on a vanilla class the shim has (EntityWolf: Wolf Armor and Storage makes it implement its IArmoredWolf):
                    // the shim class is what the mod sees at run time, so the mixin applies there when its @Shadow/@Accessor members exist
                    // 1.7.10 jars: only pure accessor/invoker interfaces (they change no body; GTNHLib casts FML's EnumHolder to one)
                    // and those that replace a whole rule the modern game asks the API class for
                    if ((shimTargets || accessorOnly(mixin) || overwritesRulesOnly(mixin, target)) && hierarchy.isShim(target) && shadowsExist(mixin, target, hierarchy)
                            && injectorsResolve(mixin, target, hierarchy)) return true;
                }
            }
        }
        return false;
    }

    /**
     * Before translation (legacy names): a mixin on a vanilla class reads and writes that class's fields through {@code @Shadow} copies
     * ({@code this.isDead}, {@code this.motionX}). Most of those are virtual on the shim class (a view of a vanilla wolf answers the
     * modern wolf's position, not a field), so the copies would read stale values. Every access of a shadowed field in the jar's mixin
     * classes is made an access of the target class instead, which the translation turns into the shim's accessor like any mod code,
     * and the {@code @Shadow} field declarations are dropped (no shadow is left for Mixin to look up). Mixins on the jar's own classes are
     * left alone. Returns the notes for the report.
     */
    static List<String> retargetShadowFields(Map<String, byte[]> classes) {
        Map<String, ClassNode> mixins = new java.util.HashMap<>();
        Map<String, String> target = new java.util.HashMap<>();
        for (var e : classes.entrySet()) {
            byte[] b = e.getValue();
            if (!contains(b, MIXIN_DESC) || !contains(b, SHADOW_DESC)) {
                if (contains(b, MIXIN_DESC)) {
                    // a mixin without shadows of its own can still inherit some from a mixin superclass: keep it for the chain walk
                    ClassNode n = read(b);
                    String t = n == null ? null : vanillaTarget(n, classes);
                    if (t != null) {
                        mixins.put(n.name, n);
                        target.put(n.name, t);
                    }
                }
                continue;
            }
            ClassNode n = read(b);
            if (n == null) continue;
            String t = vanillaTarget(n, classes);
            if (t == null) continue;
            mixins.put(n.name, n);
            target.put(n.name, t);
        }
        if (mixins.isEmpty()) return List.of();
        // the shadow fields each mixin sees: its own and its mixin superclasses'
        Map<String, java.util.Set<String>> shadows = new java.util.HashMap<>();
        for (ClassNode n : mixins.values()) {
            java.util.Set<String> names = new java.util.HashSet<>();
            for (ClassNode c = n; c != null; c = mixins.get(c.superName)) {
                for (var f : c.fields) if (hasAnnotation(anns(f.visibleAnnotations, f.invisibleAnnotations), SHADOW_DESC)) names.add(f.name);
            }
            shadows.put(n.name, names);
        }
        int moved = 0;
        java.util.Set<String> changed = new java.util.HashSet<>();
        for (ClassNode n : mixins.values()) {
            for (var m : n.methods) {
                for (var insn : m.instructions) {
                    if (!(insn instanceof org.objectweb.asm.tree.FieldInsnNode f)) continue;
                    var seen = shadows.get(f.owner);
                    if (seen == null || !seen.contains(f.name)) continue;
                    f.owner = target.get(f.owner);
                    moved++;
                    changed.add(n.name);
                }
            }
        }
        for (ClassNode n : mixins.values()) {
            if (n.fields.removeIf(f -> hasAnnotation(anns(f.visibleAnnotations, f.invisibleAnnotations), SHADOW_DESC))) changed.add(n.name);
        }
        for (String name : changed) {
            org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(0);
            mixins.get(name).accept(w);
            classes.put(name, w.toByteArray());
        }
        return moved == 0 ? List.of() : List.of("Mixins on vanilla classes: " + moved + " access(es) of @Shadow fields in " + changed.size()
                + " mixin class(es) go to the vanilla class's fields (translated like the mod's own code)");
    }

    private static ClassNode read(byte[] b) {
        try {
            ClassNode n = new ClassNode();
            new org.objectweb.asm.ClassReader(b).accept(n, 0);
            return n;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The single vanilla Minecraft/Forge class a mixin targets (not one of the jar's own classes), or null. */
    private static String vanillaTarget(ClassNode mixin, Map<String, byte[]> classes) {
        if (mixin.invisibleAnnotations == null) return null;
        String found = null;
        for (AnnotationNode a : mixin.invisibleAnnotations) {
            if (!MIXIN_DESC.equals(a.desc) || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                String key = (String) a.values.get(i);
                if (!(a.values.get(i + 1) instanceof List<?> list)) continue;
                for (Object o : list) {
                    String t = o instanceof Type type ? type.getInternalName() : key.equals("targets") ? String.valueOf(o).replace('.', '/') : null;
                    if (t == null) continue;
                    if (classes.containsKey(t) || !(t.startsWith("net/minecraft/") || t.startsWith("net/minecraftforge/"))) return null;
                    if (found != null && !found.equals(t)) return null; // several targets: a shadow access has no single owner
                    found = t;
                }
            }
        }
        return found;
    }

    private static final String SHADOW_DESC = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String ACCESSOR_DESC = "Lorg/spongepowered/asm/mixin/gen/Accessor;";
    private static final String INVOKER_DESC = "Lorg/spongepowered/asm/mixin/gen/Invoker;";

    /**
     * An accessor of a virtual shim field must call its live instance bridge, not the phantom
     * storage field. Keep the original accessor interface and callers: Mixin adds it to the
     * actual shim class, including when another jar casts a value to that interface.
     */
    static int bridgeVirtualAccessors(ClassNode mixin, Hierarchy hierarchy) {
        if (mixin.invisibleAnnotations == null) return 0;
        String target = null;
        for (AnnotationNode a : mixin.invisibleAnnotations) {
            if (!MIXIN_DESC.equals(a.desc) || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                String key = (String) a.values.get(i);
                if (!("value".equals(key) || "targets".equals(key)) || !(a.values.get(i + 1) instanceof List<?> list)) continue;
                for (Object value : list) {
                    String name = value instanceof Type t ? t.getInternalName() : String.valueOf(value).replace('.', '/');
                    if (target != null && !target.equals(name)) return 0;
                    target = name;
                }
            }
        }
        if (target == null || !hierarchy.isShim(target)) return 0;
        var targetInfo = hierarchy.find(target);
        if (targetInfo == null) return 0;
        int changed = 0;
        for (var method : mixin.methods) {
            if ((method.access & Opcodes.ACC_STATIC) != 0) continue;
            AnnotationNode accessor = null;
            for (AnnotationNode a : anns(method.visibleAnnotations, method.invisibleAnnotations)) {
                if (ACCESSOR_DESC.equals(a.desc)) { accessor = a; break; }
            }
            if (accessor == null) continue;
            Type[] args = Type.getArgumentTypes(method.desc);
            Type ret = Type.getReturnType(method.desc);
            String operation;
            if (args.length == 0 && ret.getSort() != Type.VOID) operation = "get";
            else if (args.length == 1 && ret.getSort() == Type.VOID) operation = "set";
            else continue;
            String field = annotationValue(List.of(accessor));
            if (field == null || field.isEmpty()) field = accessorName(method.name);
            if (field == null) continue;
            String bridge = "mcc$" + operation + "$" + field;
            Integer access = targetInfo.methods.get(bridge + method.desc);
            if (access == null || (access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;
            accessor.desc = INVOKER_DESC;
            if (accessor.values == null) accessor.values = new ArrayList<>();
            boolean named = false;
            for (int i = 0; i + 1 < accessor.values.size(); i += 2) {
                if ("value".equals(accessor.values.get(i))) { accessor.values.set(i + 1, bridge); named = true; break; }
            }
            if (!named) { accessor.values.add("value"); accessor.values.add(bridge); }
            changed++;
        }
        return changed;
    }

    private static final String AT_DESC = "Lorg/spongepowered/asm/mixin/injection/At;";

    /**
     * An injection point on a field access ({@code @At(value = "FIELD", target = "...EntityPlayerSP;experienceLevel:I")}) of a virtual shim
     * field: the shim's own code and the translated mods read such a field through its static accessor, so the point becomes that call.
     * Without an opcode the read is taken. An injector whose handler receives the field's owner keeps its point when the accessor takes
     * another type than the one the target names (the handler would not fit).
     */
    static int bridgeVirtualFieldPoints(ClassNode mixin, Hierarchy hierarchy) {
        int changed = 0;
        for (var method : mixin.methods) {
            for (AnnotationNode a : anns(method.visibleAnnotations, method.invisibleAnnotations)) {
                if (!a.desc.startsWith("Lorg/spongepowered/asm/mixin/injection/") && !a.desc.startsWith("Lcom/llamalad7/mixinextras/injector/")) continue;
                boolean takesOwner = a.desc.endsWith("/Redirect;") || a.desc.endsWith("/WrapOperation;") || a.desc.endsWith("/WrapWithCondition;")
                        || a.desc.endsWith("/ModifyReceiver;");
                changed += bridgeFieldPoints(a, takesOwner, hierarchy);
            }
        }
        return changed;
    }

    private static int bridgeFieldPoints(Object value, boolean takesOwner, Hierarchy hierarchy) {
        int changed = 0;
        if (value instanceof List<?> list) {
            for (Object o : list) changed += bridgeFieldPoints(o, takesOwner, hierarchy);
            return changed;
        }
        if (!(value instanceof AnnotationNode a) || a.values == null) return 0;
        if (!AT_DESC.equals(a.desc)) {
            for (int i = 1; i < a.values.size(); i += 2) changed += bridgeFieldPoints(a.values.get(i), takesOwner, hierarchy);
            return changed;
        }
        int point = -1, target = -1, opcode = -1;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            switch ((String) a.values.get(i)) {
                case "value" -> point = i + 1;
                case "target" -> target = i + 1;
                case "opcode" -> opcode = i + 1;
                case "args" -> { return 0; } // an element or the length of an array field
                default -> { }
            }
        }
        if (point < 0 || target < 0 || !"FIELD".equals(a.values.get(point)) || !(a.values.get(target) instanceof String text)) return 0;
        int semi = text.indexOf(';'), colon = text.indexOf(':', semi + 1);
        if (!text.startsWith("L") || semi < 0 || colon < 0) return 0;
        String owner = text.substring(1, semi), field = text.substring(semi + 1, colon), desc = text.substring(colon + 1);
        boolean write = opcode >= 0 && a.values.get(opcode) instanceof Integer op && (op == Opcodes.PUTFIELD || op == Opcodes.PUTSTATIC);
        String call = fieldAccessor(owner, field, desc, write, hierarchy);
        if (call == null || takesOwner && !call.contains("(L" + owner + ";")) return 0;
        a.values.set(point, "INVOKE");
        a.values.set(target, call);
        if (opcode >= 0) a.values.subList(opcode - 1, opcode + 1).clear();
        return 1;
    }

    /** The static accessor of a virtual shim field, as a selector without owner; null when the field is a real one or unknown. */
    private static String fieldAccessor(String owner, String field, String desc, boolean write, Hierarchy hierarchy) {
        for (String c = owner; c != null && hierarchy.isShim(c); ) {
            var info = hierarchy.find(c);
            if (info == null) return null;
            String accessor = write ? "mcc$set$" + field + "(L" + c + ";" + desc + ")V" : "mcc$get$" + field + "(L" + c + ";)" + desc;
            Integer access = info.methods.get(accessor);
            if (access != null && (access & Opcodes.ACC_STATIC) != 0) return accessor;
            if (info.hasFieldNamed(field)) return null;
            c = info.superName;
        }
        return null;
    }

    /** Match Mixin's inflection: an entirely uppercase target, such as getHASH, stays uppercase. */
    private static String accessorName(String method) {
        for (String prefix : new String[] {"get", "set", "is", "call", "invoke"}) {
            if (!method.startsWith(prefix) || method.length() <= prefix.length()) continue;
            String suffix = method.substring(prefix.length());
            return suffix.equals(suffix.toUpperCase(java.util.Locale.ROOT)) ? suffix
                    : Character.toLowerCase(suffix.charAt(0)) + suffix.substring(1);
        }
        return null;
    }

    /** True when every @Shadow, @Accessor and @Invoker of the mixin names a member the shim class (or a shim supertype) has. */
    static boolean shadowsExist(ClassNode mixin, String target, Hierarchy hierarchy) {
        for (var f : mixin.fields) {
            if (hasAnnotation(anns(f.visibleAnnotations, f.invisibleAnnotations), SHADOW_DESC) && !hasField(target, f.name, hierarchy)) return false;
        }
        for (var m : mixin.methods) {
            if (hasAnnotation(anns(m.visibleAnnotations, m.invisibleAnnotations), SHADOW_DESC)) {
                if (!hasMethod(target, m.name, hierarchy)) return false;
            } else if (hasAnnotation(anns(m.visibleAnnotations, m.invisibleAnnotations), ACCESSOR_DESC) || hasAnnotation(anns(m.visibleAnnotations, m.invisibleAnnotations), INVOKER_DESC)) {
                String name = annotationValue(anns(m.visibleAnnotations, m.invisibleAnnotations));
                boolean invoker = hasAnnotation(anns(m.visibleAnnotations, m.invisibleAnnotations), INVOKER_DESC);
                // an object-factory invoker (Mixin's "new"/"create" prefixes, or the value "<init>") calls a constructor of the target
                if (invoker && ("<init>".equals(name) || name == null && factoryInvoker(m.name))) {
                    if (!hasConstructor(target, Type.getArgumentTypes(m.desc), hierarchy)) return false;
                    continue;
                }
                if (name == null) {
                    name = accessorName(m.name);
                    if (name == null) return false;
                }
                if (invoker ? !hasMethod(target, name, hierarchy) : !hasField(target, name, hierarchy)) return false;
            }
        }
        return true;
    }

    private static final String OVERWRITE_DESC = "Lorg/spongepowered/asm/mixin/Overwrite;";

    /**
     * True when every injector of the mixin (Mixin's own, and MixinExtras') names methods the shim class declares itself, and every
     * {@code @Overwrite} overwrites one: Mixin only injects into methods the target class declares, not inherited ones. The names in
     * the annotations are the mod's deobfuscated (MCP) ones, as the shim uses them. A mixin that fails this stays dropped.
     */
    static boolean injectorsResolve(ClassNode mixin, String target, Hierarchy hierarchy) {
        var info = hierarchy.find(target);
        if (info == null) return false;
        for (var m : mixin.methods) {
            for (AnnotationNode a : anns(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (OVERWRITE_DESC.equals(a.desc)) {
                    if (!declares(info, m.name)) return false;
                    continue;
                }
                if (!a.desc.startsWith("Lorg/spongepowered/asm/mixin/injection/") && !a.desc.startsWith("Lcom/llamalad7/mixinextras/injector/")) continue;
                if (a.values == null) continue;
                for (int i = 0; i + 1 < a.values.size(); i += 2) {
                    if (!"method".equals(a.values.get(i))) continue;
                    Object v = a.values.get(i + 1);
                    if (!(v instanceof List<?> list) || list.isEmpty()) return false;
                    for (Object o : list) {
                        String name = methodName(String.valueOf(o));
                        if (name.isEmpty() || !declares(info, name)) return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean declares(org.kylebeep.legacyconnector.loader.shim.ClassInfo info, String name) {
        for (String k : info.methods.keySet()) if (k.startsWith(name + "(")) return true;
        return false;
    }

    /** The bare method name of a Mixin selector: {@code Lowner;name(desc)ret}, {@code name(desc)ret}, {@code name}. */
    private static String methodName(String selector) {
        String s = selector.trim();
        if (s.startsWith("L")) {
            int semi = s.indexOf(';');
            if (semi > 0 && semi < s.length() - 1) s = s.substring(semi + 1);
        }
        int paren = s.indexOf('(');
        if (paren >= 0) s = s.substring(0, paren);
        return s;
    }

    /** Both annotation lists of a member (Mixin's @Shadow, @Inject, @Accessor are runtime-visible, @Mixin is not). */
    private static List<AnnotationNode> anns(List<AnnotationNode> visible, List<AnnotationNode> invisible) {
        if (visible == null) return invisible == null ? List.of() : invisible;
        if (invisible == null) return visible;
        List<AnnotationNode> all = new ArrayList<>(visible);
        all.addAll(invisible);
        return all;
    }

    private static boolean hasAnnotation(List<AnnotationNode> list, String desc) {
        if (list == null) return false;
        for (AnnotationNode a : list) if (desc.equals(a.desc)) return true;
        return false;
    }

    private static String annotationValue(List<AnnotationNode> list) {
        if (list == null) return null;
        for (AnnotationNode a : list) {
            if (!ACCESSOR_DESC.equals(a.desc) && !INVOKER_DESC.equals(a.desc)) continue;
            if (a.values == null) return null;
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String s) return s;
            }
        }
        return null;
    }

    private static boolean hasField(String owner, String name, Hierarchy hierarchy) {
        for (String c = owner; c != null && c.startsWith("legacyconnector/"); ) {
            var info = hierarchy.find(c);
            if (info == null) return false;
            if (info.hasFieldNamed(name)) return true;
            if (hierarchy.shim().contains(c) && info.methods.keySet().stream().anyMatch(k -> k.startsWith("mcc$get$" + name + "("))) return true;
            c = info.superName;
        }
        return false;
    }

    private static boolean usesDroppedMixin(ClassNode node, java.util.Set<String> mixinClasses, java.util.Set<String> ok) {
        if (node == null) return false;
        for (String i : node.interfaces) if (mixinClasses.contains(i) && !ok.contains(i)) return true;
        for (var m : node.methods) {
            if (m.instructions == null) continue;
            for (var insn : m.instructions) {
                String owner = insn instanceof org.objectweb.asm.tree.MethodInsnNode mi ? mi.owner
                        : insn instanceof org.objectweb.asm.tree.FieldInsnNode fi ? fi.owner
                        : insn instanceof org.objectweb.asm.tree.TypeInsnNode ti ? ti.desc : null;
                if (owner != null && !owner.equals(node.name) && mixinClasses.contains(owner) && !ok.contains(owner)) return true;
            }
        }
        return false;
    }

    private static boolean factoryInvoker(String method) {
        for (String prefix : new String[] {"new", "create"}) {
            if (method.startsWith(prefix) && method.length() > prefix.length() && Character.isUpperCase(method.charAt(prefix.length()))) return true;
        }
        return false;
    }

    /** The target class declares a constructor with these parameters (a class whose members are not known is given the benefit of the doubt). */
    private static boolean hasConstructor(String owner, Type[] args, Hierarchy hierarchy) {
        var info = hierarchy.find(owner);
        if (info == null) return false;
        StringBuilder key = new StringBuilder("<init>(");
        for (Type t : args) key.append(t.getDescriptor());
        key.append(")V");
        boolean anyConstructor = false;
        for (String k : info.methods.keySet()) {
            if (k.equals(key.toString())) return true;
            if (k.startsWith("<init>(")) anyConstructor = true;
        }
        return !anyConstructor;
    }

    private static boolean hasMethod(String owner, String name, Hierarchy hierarchy) {
        for (String c = owner; c != null && c.startsWith("legacyconnector/"); ) {
            var info = hierarchy.find(c);
            if (info == null) return false;
            for (String k : info.methods.keySet()) if (k.startsWith(name + "(")) return true;
            c = info.superName;
        }
        return false;
    }

    private static boolean contains(byte[] data, String needle) {
        return new String(data, StandardCharsets.ISO_8859_1).contains(needle);
    }
}
