package org.kylebeep.legacyconnector.loader.transform;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.zip.ZipFile;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * What a mod's mixins do to Minecraft's own classes, as coremod hooks. Those classes are gone, so {@link LegacyMixinConfigs} leaves such mixins out; a
 * handler is a call at a named place of the old code all the same, which is what {@link CoremodHookDiscovery} finds for coremods and the run time's
 * {@code CoremodSites} offers on the modern game. The handlers that stand on their own are copied as static methods into a class outside the mixin package
 * (a mixin class cannot be loaded), and the jar lists them with the same place keys:
 *
 * <ul>
 * <li>{@code @Inject} at {@code HEAD}: {@code head-cancel}, answering whether the handler cancelled;</li>
 * <li>{@code @Inject} at {@code TAIL} or {@code RETURN}: {@code tail};</li>
 * <li>{@code @Redirect} of a call: {@code replace:<name><desc>};</li>
 * <li>1.7.10: {@code @ModifyReturnValue}: {@code tail}; {@code @ModifyConstant}: {@code const:<value>}; {@code @ModifyVariable} of the method's only parameter of
 * its type, at {@code HEAD}: {@code head-variable}; {@code @ModifyExpressionValue} of a call: {@code value:<name><desc>}, what the call answered and the
 * method goes on with.</li>
 * </ul>
 *
 * <p>In 1.7.10 a handler at a place the run time does not have can still be applied to the layer's own class ({@link MixinsInPlace1710}); what neither
 * serves is named in the report.
 *
 * <p>A handler that uses the patched object ({@code this}, the members it shadows or inherits) gets it as a parameter: before the method's own arguments for an
 * {@code @Inject}, after the call's for a {@code @Redirect}, as the places order their values. It is copied into a class of its own, so that the link report
 * tells which handler asks for something the layer's class does not have; such a handler is reported and not run on a placeholder.
 *
 * <p>Every other handler, and one that needs captured locals, is named in the jar's report instead of being lost without a word. A mod may leave a mixin out
 * by its config plugin or register a config under a condition; what it would decide is not known here, so the handlers of such configs are reported too and
 * never run. A config whose list a coremod hands over in code ({@code IEarlyMixinLoader}) is the exception: the run time asks the coremod for that list at every
 * start (its answer depends on the side, the mod's config file and the other coremods), so those handlers carry the name of their mixin in that list
 * ({@link Row#listing}) and the run time calls the ones the coremod named.
 */
public final class VanillaMixinHooks {
    /** The jar's list, one hook per line in the columns of the loader's coremod hook lists. */
    static final String RESOURCE = "META-INF/legacyconnector/mixin-hooks.txt";
    static final String PACKAGE = "mcc_mixinhooks/";
    private static final String SPONGE = "org/spongepowered/asm/mixin/";
    private static final String MIXIN = "L" + SPONGE + "Mixin;";
    private static final String INJECT = "L" + SPONGE + "injection/Inject;";
    private static final String REDIRECT = "L" + SPONGE + "injection/Redirect;";
    private static final String CONSTANT = "L" + SPONGE + "injection/ModifyConstant;";
    private static final String VARIABLE = "L" + SPONGE + "injection/ModifyVariable;";
    private static final String CALLED = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";
    private static final String RETURNED = "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;";
    private static final String CI = SPONGE + "injection/callback/CallbackInfo";
    private static final String CIR = SPONGE + "injection/callback/CallbackInfoReturnable";
    private static final Gson GSON = new Gson();
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("Legacy Connector");

    private VanillaMixinHooks() {}

    /**
     * A hook of a mixin on a Minecraft class (legacy names), or a handler that is not carried over ({@code reason} not null). {@code listing}: the config and
     * the mixin's name in it when the mod's code lists it, else empty. {@code object}: whether the copy uses the patched object or its class.
     */
    public record Row(String mixin, String site, String owner, String name, String desc, String reason, String listing, boolean object, boolean state) {
        public Row(String mixin, String site, String owner, String name, String desc, String reason, String listing, boolean object) {
            this(mixin, site, owner, name, desc, reason, listing, object, false);
        }

        /** The fifth column: marks a hook whose answer is the method's result (a place that would throw it away does not call it). */
        String op() {
            return site.endsWith("#tail") && !desc.endsWith(")V") ? RESULT : "";
        }
    }

    /** See {@link Row#op}; the run time's {@code CoremodSites.RESULT}. */
    private static final String RESULT = "result";

    /**
     * Places after a call whose hooks may also take the method's local variables, by name and type: the run time's place gives exactly these. A handler that
     * captures anything else is reported; it is never run with a value the layer would have to make up.
     */
    private static final Map<String, Map<String, String>> AFTER_CALLS = Map.of(
            "net/minecraft/client/renderer/RenderBlocks.func_147805_b(Lnet/minecraft/block/Block;III)Z#after:func_147775_a(Lnet/minecraft/block/Block;)V", Map.of("l", "I"));

    /**
     * Places right before (or after) a call of the method, for handlers that may end the method there, and constants of a 1.12.2 method: those the run time has.
     * A handler at another is reported.
     */
    private static final java.util.Set<String> BEFORE_CALLS = java.util.Set.of(
            "net/minecraft/server/management/PlayerList.initializeConnectionToPlayer(Lnet/minecraft/network/NetworkManager;Lnet/minecraft/entity/player/EntityPlayerMP;"
                    + "Lnet/minecraft/network/NetHandlerPlayServer;)V#before:new net/minecraft/network/play/server/SPacketHeldItemChange(I)V",
            "net/minecraft/client/Minecraft.func_147116_af()V#before:func_180511_b(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)Z",
            "net/minecraft/client/Minecraft.func_71407_l()V#after:func_184118_az()V",
            "net/minecraft/client/Minecraft.func_184117_aA()V#const:2",
            "net/minecraft/client/renderer/EntityRenderer.func_78477_e()V#const:1.0");

    private static final String LIGHTMAP = "net/minecraft/client/renderer/EntityRenderer.func_78472_g(F)V#";

    /** Places right before a field is read, with the local variables the method has there, in order: a handler may take the first of them or none. */
    private static final Map<String, String> BEFORE_FIELDS = Map.of(
            "net/minecraft/client/renderer/EntityRenderer.func_181560_a(FJ)V#before:field_74319_N:Z", "ZLnet/minecraft/client/gui/ScaledResolution;IIIIIIJJ",
            LIGHTMAP + "before:field_78513_d:Lnet/minecraft/client/renderer/texture/DynamicTexture;", "");

    /**
     * Local variables of a method the run time lets a handler change, by where the handler takes them: {@code <point>[<args>]|<index or ordinal>}. The light map's:
     * the finished red, green and blue, and the bytes made of them.
     */
    private static final Map<String, String> LOCALS = Map.of(
            LIGHTMAP + "CONSTANT[intValue=255]|ordinal=8", "local:11 F", LIGHTMAP + "CONSTANT[intValue=255]|ordinal=9", "local:12 F",
            LIGHTMAP + "CONSTANT[intValue=255]|ordinal=10", "local:13 F", LIGHTMAP + "STORE|index=19", "local:19 I", LIGHTMAP + "STORE|index=20", "local:20 I",
            LIGHTMAP + "STORE|index=21", "local:21 I");

    /** What is known about the config of a mixin: why its choice is not known (or ""), and its {@link Row#listing} (or ""). */
    private record Listed(String reason, String listing) {}

    private static final String EARLY_LOADER = "com/gtnewhorizon/gtnhmixins/IEarlyMixinLoader";

    /** Thrown for a handler that cannot be carried over; the message says why. */
    private static final class Unsupported extends Exception {
        private static final long serialVersionUID = 1L;

        Unsupported(String why) {
            super(why, null, false, false);
        }
    }

    /** Before translation (legacy names): adds the copied handlers to {@code classes}; the rows wait in the result for {@link #finish}. */
    static List<Row> extract(LegacyJar jar, Map<String, byte[]> classes, Map<String, byte[]> other) {
        if (jar.version != LegacyVersion.V1_12_2 && jar.version != LegacyVersion.V1_7_10) return List.of();
        if (jar.sourceVersion != null && jar.sourceVersion != jar.version) return List.of(); // other names and shapes than the places are keyed by
        Map<String, Listed> configOf = new java.util.TreeMap<>(); // by mixin class
        Set<String> early = jar.version == LegacyVersion.V1_7_10 ? earlyConfigs(classes) : Set.of();
        Map<String, String> inCode = new HashMap<>(); // package -> the config a coremod lists the mixins of
        for (var e : other.entrySet()) {
            if (!e.getKey().endsWith(".json") || e.getValue().length > 512 * 1024) continue;
            JsonObject cfg = object(e.getValue());
            if (cfg == null || !cfg.has("package") || !cfg.get("package").isJsonPrimitive()) continue;
            String reason = null;
            String pkg = cfg.get("package").getAsString().replace('.', '/') + "/";
            if (early.contains(e.getKey()) && !cfg.has("plugin")) inCode.put(pkg, e.getKey());
            for (String section : List.of("mixins", "client", "server")) {
                if (!cfg.has(section) || !cfg.get(section).isJsonArray()) continue;
                for (JsonElement m : cfg.getAsJsonArray(section)) {
                    if (!m.isJsonPrimitive()) continue;
                    if (reason == null) reason = cfg.has("plugin") ? "its config has a plugin that decides" : registeredUnconditionally(jar, e.getKey(), classes) ? "" : "its config is registered under a condition";
                    if (reason.isEmpty()) jar.mixinConfigsAlways.add(e.getKey());
                    configOf.put(pkg + m.getAsString().replace('.', '/'), new Listed(reason, ""));
                }
            }
        }
        if (!inCode.isEmpty()) for (var c : classes.entrySet()) inCode.forEach((pkg, config) -> {
            if (c.getKey().startsWith(pkg) && AccessorCalls.mentionsMixin(c.getValue())) {
                configOf.putIfAbsent(c.getKey(), new Listed("", config + " " + c.getKey().substring(pkg.length()).replace('/', '.')));
            }
        });
        if (configOf.isEmpty()) return List.of();
        List<Row> rows = new ArrayList<>();
        Map<String, Map<String, String>> refmaps = null;
        Map<String, byte[]> added = new HashMap<>();
        for (var e : configOf.entrySet()) {
            byte[] bytes = classes.get(e.getKey());
            if (bytes == null || !AccessorCalls.mentionsMixin(bytes)) continue;
            ClassNode mixin = new ClassNode();
            new ClassReader(bytes).accept(mixin, 0);
            List<String> targets = targets(mixin, classes);
            if (targets.isEmpty()) continue;
            if (refmaps == null) refmaps = AccessorCalls.refmaps(other);
            ClassNode hooks = new ClassNode();
            hooks.visit(mixin.version, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER,
                    PACKAGE + "j" + Integer.toHexString(jar.fileName().hashCode()) + "/" + mixin.name.replace('/', '_'), null, "java/lang/Object", null);
            Map<String, String> refs = refmaps.getOrDefault(mixin.name, Map.of());
            invokers(mixin, refs);
            List<ClassNode> made = new ArrayList<>(List.of(hooks));
            MixinFields fields = new MixinFields(mixin, hooks.name);
            String listing = e.getValue().listing();
            for (MethodNode m : List.copyOf(mixin.methods)) {
                AnnotationNode a = injector(m);
                if (a == null) continue;
                try {
                    if (!e.getValue().reason().isEmpty()) throw new Unsupported(e.getValue().reason());
                    boolean object = usesTarget(mixin, m);
                    if (object && targets.size() != 1) throw new Unsupported("the patched object, of one of several classes");
                    ClassNode into = hooks;
                    if (object) {
                        into = new ClassNode();
                        into.visit(hooks.version, hooks.access, hooks.name + "__" + made.size(), null, "java/lang/Object", null);
                    }
                    handler(mixin, m, a, targets, refs, into, rows, classes, object, listing, jar.version == LegacyVersion.V1_7_10, fields);
                    if (object) made.add(into);
                } catch (Unsupported u) {
                    rows.add(new Row(mixin.name, "", mixin.name, m.name, m.desc, u.getMessage(), listing, false));
                }
            }
            for (ClassNode n : made) {
                if (n.methods.isEmpty()) continue;
                ClassWriter w = new ClassWriter(0);
                n.accept(w);
                added.put(n.name, w.toByteArray());
            }
            added.putAll(fields.classes());
        }
        classes.putAll(added);
        return rows;
    }

    /** The configs the jar's coremods list the mixins of in code: what their {@code getMixinConfig} returns, when it is one constant. */
    private static Set<String> earlyConfigs(Map<String, byte[]> classes) {
        Set<String> out = new HashSet<>();
        byte[] api = EARLY_LOADER.getBytes(StandardCharsets.UTF_8);
        for (byte[] b : classes.values()) {
            if (AccessorCalls.indexOf(b, api) < 0) continue;
            ClassNode n = new ClassNode();
            new ClassReader(b).accept(n, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            if (!n.interfaces.contains(EARLY_LOADER)) continue;
            for (MethodNode m : n.methods) {
                if (!m.name.equals("getMixinConfig") || !m.desc.equals("()Ljava/lang/String;") || m.instructions.size() == 0) continue;
                AbstractInsnNode i = first(m);
                while (i.getNext() != null && i.getNext().getOpcode() < 0) i = i.getNext();
                if (first(m) instanceof LdcInsnNode l && l.cst instanceof String s && i.getNext() != null && i.getNext().getOpcode() == Opcodes.ARETURN) out.add(s);
            }
        }
        return out;
    }

    /**
     * After translation: writes the list of the hooks whose mixin is not applied ({@code notApplied}, dotted or internal names; a mixin that is applied to
     * the shim class runs there already, but for the calls it replaces) and returns the report's notes.
     */
    static List<String> finish(List<Row> rows, Map<String, byte[]> resources, Set<String> notApplied, UnaryOperator<String> classMap) {
        return finish(rows, resources, notApplied, classMap, new LinkReport());
    }

    /** As above; {@code links}: what the translated classes ask for that the layer does not have. */
    static List<String> finish(List<Row> rows, Map<String, byte[]> resources, Set<String> notApplied, UnaryOperator<String> classMap, LinkReport links) {
        return finish(rows, resources, notApplied, classMap, links, Set.of(), null, Map.of());
    }

    /**
     * As above; {@code places}: the places the run time has (empty: not known, every hook is listed), {@code inPlace}: what is applied to the layer's own
     * classes, or null, {@code named}: the mixins the mod's own code named for its configs, by config, when it was asked.
     */
    static List<String> finish(List<Row> rows, Map<String, byte[]> resources, Set<String> notApplied, UnaryOperator<String> classMap, LinkReport links, Set<String> places,
            MixinsInPlace1710.Result inPlace, Map<String, Set<String>> named) {
        Set<String> placed = placed(rows, places, classMap);
        Set<String> placeholders = new HashSet<>();
        Set<String> out = new HashSet<>();
        for (String n : notApplied) out.add(n.replace('.', '/'));
        StringBuilder text = new StringBuilder();
        Set<String> carried = new LinkedHashSet<>(), asked = new LinkedHashSet<>(), lost = new LinkedHashSet<>();
        for (Row r : rows) {
            // a replaced call: the shim's method need not make it (RenderGlobal.renderSky does nothing there, the modern game draws the sky), so the place gets it too
            boolean call = r.reason == null && (r.site.contains("#replace:") || r.site.contains("#value:"));
            // (of the mixins a coremod lists in code only accessors and added interfaces are applied, LegacyMixinConfigs.addCodeListed)
            if (!call && r.listing.isEmpty() && !out.contains(r.mixin) && !out.contains(classMap.apply(r.mixin))) continue;
            String handler = r.mixin.substring(r.mixin.lastIndexOf('/') + 1) + "." + (r.name.startsWith("at$") ? r.name.substring(3) : r.name);
            if (inPlace != null && (inPlace.applied.contains(classMap.apply(r.mixin) + "." + method(r)) || inPlace.stays.contains(classMap.apply(r.mixin) + "." + method(r)))) {
                continue; // it runs there, and only there
            }
            int config = r.listing.indexOf(' ');
            boolean leftOut = config > 0 && named.containsKey(r.listing.substring(0, config)) && !named.get(r.listing.substring(0, config)).contains(r.listing.substring(config + 1));
            if (r.reason != null) {
                if (!leftOut) lost.add(handler + " (" + r.reason + ")");
                continue;
            }
            if (r.state && inPlace != null && inPlace.isDropped(classMap.apply(r.mixin))) {
                if (!leftOut) lost.add(handler + " (a field of the mixin, which is not applied)");
                if (r.object) placeholders.add(classMap.apply(r.owner).replace('/', '.'));
                continue;
            }
            String site = place(r.site, places);
            if (site == null) {
                // (a handler for several methods, some of which have a place, runs there)
                if (!leftOut) lost.add(handler + (placed.contains(classMap.apply(r.mixin) + "." + method(r)) ? " (one of its places is not in the modern game)" : " (no such place in the modern game)"));
                if (r.object) placeholders.add(classMap.apply(r.owner).replace('/', '.'));
                continue;
            }
            String owner = classMap.apply(r.owner), lacks = r.object ? links.lackedBy(owner) : null;
            if (lacks != null) {
                lost.add(handler + " (it needs " + lacks + ", which the layer does not have)");
                placeholders.add(owner.replace('/', '.'));
                continue;
            }
            text.append(site).append('\t').append(owner).append('\t').append(r.name).append('\t').append(r.desc).append('\t').append(r.op());
            if (!r.listing.isEmpty()) text.append("\t\t\t").append(r.listing);
            text.append('\n');
            (r.listing.isEmpty() ? carried : asked).add(handler);
        }
        if (inPlace != null) inPlace.lost.forEach((handler, why) -> lost.add(handler + " (" + why + ")"));
        links.forgetReferencesFrom(placeholders); // never called
        List<String> notes = new ArrayList<>();
        if (inPlace != null && !inPlace.applied.isEmpty()) {
            Set<String> names = new LinkedHashSet<>();
            for (String a : inPlace.applied) names.add(a.substring(a.lastIndexOf('/') + 1));
            notes.add(names.size() + " mixin handler(s) on Minecraft's own classes are applied to the layer's classes, where mods' calls and mods' own subclasses run them "
                    + "(the modern game's own code does not): " + first(names));
        }
        if (!text.isEmpty()) resources.put(RESOURCE, text.toString().getBytes(StandardCharsets.UTF_8));
        if (!asked.isEmpty()) {
            notes.add(asked.size() + " mixin handler(s) on Minecraft's own classes are offered to the same places of the modern game when the coremod's own list names their mixin: "
                    + first(asked));
        }
        if (!carried.isEmpty()) {
            notes.add(carried.size() + " mixin handler(s) on Minecraft's own classes are offered to the same places of the modern game: " + first(carried));
        }
        if (!lost.isEmpty()) notes.add(lost.size() + " mixin handler(s) on Minecraft's own classes are not carried over: " + String.join(", ", lost));
        return notes;
    }

    /** The handler's name in its mixin (a wrapper of the copy has a prefix). */
    private static String method(Row r) {
        return r.name.startsWith("at$") ? r.name.substring(3) : r.name;
    }

    /** {@code <translated mixin>.<method>} of the handlers the run time has a place for. */
    static Set<String> placed(List<Row> rows, Set<String> places, UnaryOperator<String> classMap) {
        Set<String> out = new HashSet<>();
        if (!places.isEmpty()) for (Row r : rows) if (r.reason == null && place(r.site, places) != null) out.add(classMap.apply(r.mixin) + "." + method(r));
        return out;
    }

    /**
     * Takes the handlers the run time has a place for out of a mixin that is applied to the layer's class: the modern game's own code never goes through that
     * class, the place is asked by both. The mixin's own fields stay where they are ({@link MixinFields}), so the handlers that were taken and the others share them.
     *
     * @return whether any was taken; the other handlers' names are added to {@code stays}
     */
    static boolean takePlaced(ClassNode mixin, List<Row> rows, Set<String> places, UnaryOperator<String> classMap, Set<String> stays) {
        if (places.isEmpty()) return false;
        Set<String> placed = new HashSet<>(), partly = new HashSet<>();
        for (Row r : rows) {
            if (!classMap.apply(r.mixin).equals(mixin.name)) continue;
            (r.reason == null && place(r.site, places) != null ? placed : partly).add(method(r));
        }
        placed.removeAll(partly);
        if (!mixin.methods.removeIf(m -> injector(m) != null && placed.contains(m.name))) return false;
        for (MethodNode m : mixin.methods) if (injector(m) != null) stays.add(mixin.name + "." + m.name);
        return true;
    }

    /** The place a row's site means, null when the run time has none: one named without the method's descriptor is the only place of that name and kind. */
    private static String place(String site, Set<String> places) {
        int kind = site.indexOf('#');
        if (site.lastIndexOf('(', kind) >= 0) return places.isEmpty() || places.contains(site) || family(site, kind, places) ? site : null;
        String found = null;
        for (String p : places) {
            if (!p.startsWith(site.substring(0, kind) + "(") || !p.substring(p.indexOf('#')).equals(site.substring(kind))) continue;
            if (found != null) return null; // which one the mod meant is not known
            found = p;
        }
        return found;
    }

    /** Whether the run time has the place in every class of a package ({@code <package>/*.<method>(#<place>}): the class is under it and has that method. */
    private static boolean family(String site, int kind, Set<String> places) {
        int dot = site.indexOf('.');
        for (String p : places) {
            int star = p.indexOf('*'), at = p.indexOf('#');
            if (star > 0 && dot > star && star + 1 < at && site.startsWith(p.substring(0, star)) && site.substring(0, kind).startsWith(p.substring(star + 1, at), dot)
                    && p.substring(at).equals(site.substring(kind))) return true;
        }
        return false;
    }

    /** The hooks of all translated jars in one file for the run time; none removes it. Never throws: without it the mods load as before. */
    public static void writeList(List<Path> jars, Path file) {
        try {
            StringBuilder all = new StringBuilder();
            for (Path jar : jars) {
                try (ZipFile zip = new ZipFile(jar.toFile())) {
                    var entry = zip.getEntry(RESOURCE);
                    if (entry != null) try (var in = zip.getInputStream(entry)) {
                        all.append(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                    }
                }
            }
            if (all.isEmpty()) {
                Files.deleteIfExists(file);
                return;
            }
            Files.createDirectories(file.getParent());
            Files.writeString(file, all, StandardCharsets.UTF_8);
            LOG.info("Legacy Connector: {} handler(s) of mixins on Minecraft's own classes; the run time calls the ones it has a place for", all.chars().filter(c -> c == '\n').count());
        } catch (IOException | RuntimeException e) {
            LOG.warn("Legacy Connector: the mixin handlers on Minecraft's own classes could not be listed: {}", e.toString());
        }
    }

    private static String first(Set<String> names) {
        List<String> l = new ArrayList<>(names);
        return String.join(", ", l.subList(0, Math.min(8, l.size()))) + (l.size() > 8 ? ", ..." : "");
    }

    private static JsonObject object(byte[] json) {
        try {
            JsonElement e = GSON.fromJson(new String(json, StandardCharsets.UTF_8), JsonElement.class);
            return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** Named in the manifest, or only in methods without a branch (a coremod's constructor, a list of config names). */
    private static boolean registeredUnconditionally(LegacyJar jar, String config, Map<String, byte[]> classes) {
        if (jar.mixinConfigsRegistered.contains(config)) return true;
        if (jar.mixinConfigs != null) for (String c : jar.mixinConfigs.split(",")) if (c.trim().equals(config)) return true;
        byte[] needle = config.getBytes(StandardCharsets.UTF_8);
        boolean named = false;
        for (byte[] b : classes.values()) {
            boolean asks = AccessorCalls.indexOf(b, "shouldMixinConfigQueue".getBytes(StandardCharsets.UTF_8)) >= 0;
            if (!asks && AccessorCalls.indexOf(b, needle) < 0) continue;
            ClassNode n = new ClassNode();
            new ClassReader(b).accept(n, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            for (MethodNode m : n.methods) {
                boolean names = false, branches = false;
                int code = 0;
                for (AbstractInsnNode i : m.instructions) {
                    if (i.getOpcode() >= 0) code++;
                    if (i instanceof LdcInsnNode l && config.equals(l.cst)) names = true;
                    if (i instanceof JumpInsnNode || i.getOpcode() == Opcodes.TABLESWITCH || i.getOpcode() == Opcodes.LOOKUPSWITCH) branches = true;
                }
                // a booter's question per config: only "return true" is no condition
                if (m.name.equals("shouldMixinConfigQueue") && code > 0 && !(code == 2 && m.instructions.getLast() != null && first(m).getOpcode() == Opcodes.ICONST_1)) return false;
                if (names && branches) return false;
                named |= names;
            }
        }
        return named;
    }

    private static AbstractInsnNode first(MethodNode m) {
        AbstractInsnNode i = m.instructions.getFirst();
        while (i.getOpcode() < 0) i = i.getNext();
        return i;
    }

    /** The Minecraft classes a mixin targets (none of the jar's own). */
    private static List<String> targets(ClassNode mixin, Map<String, byte[]> classes) {
        AnnotationNode a = find(mixin.invisibleAnnotations, MIXIN);
        if (a == null) a = find(mixin.visibleAnnotations, MIXIN);
        if (a == null) return List.of();
        List<String> out = new ArrayList<>();
        for (Object v : list(value(a, "value"))) if (v instanceof Type t) out.add(t.getInternalName());
        for (Object v : list(value(a, "targets"))) if (v instanceof String s) out.add(s.replace('.', '/'));
        out.removeIf(t -> !(t.startsWith("net/minecraft/") || t.startsWith("net/minecraftforge/")) || classes.containsKey(t));
        return out;
    }

    /** The injection annotation of a method (Mixin's or MixinExtras'), or null. */
    private static AnnotationNode injector(MethodNode m) {
        for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) {
                if (a.desc.startsWith("L" + SPONGE + "injection/") || a.desc.startsWith("Lcom/llamalad7/mixinextras/injector/")) return a;
            }
        }
        return null;
    }

    private static void handler(ClassNode mixin, MethodNode m, AnnotationNode a, List<String> targets, Map<String, String> refs, ClassNode hooks, List<Row> rows,
            Map<String, byte[]> classes, boolean object, String listing, boolean values, MixinFields fields) throws Unsupported {
        String target = object ? targets.get(0) : null;
        // the copy of an instance method has the patched object as its first parameter
        Type self = object && (m.access & Opcodes.ACC_STATIC) == 0 ? Type.getObjectType(target) : null;
        boolean inject = a.desc.equals(INJECT);
        // (1.7.10, whose places the loader knows: a hook of another version that no place takes would not be reported)
        if (values && (a.desc.equals(RETURNED) || a.desc.equals(CALLED) || a.desc.equals(CONSTANT) || a.desc.equals(VARIABLE)) || !values && a.desc.equals(CONSTANT) && knownConstant(a, targets, refs)) {
            changedValue(mixin, m, a, targets, refs, hooks, rows, classes, target, self, listing, fields);
            return;
        }
        if (!inject && !a.desc.equals(REDIRECT)) throw new Unsupported("@" + a.desc.substring(a.desc.lastIndexOf('/') + 1, a.desc.length() - 1));
        if (value(a, "slice") != null) throw new Unsupported("a slice");
        List<?> ats = list(value(a, "at"));
        if (ats.size() != 1 || !(ats.get(0) instanceof AnnotationNode at)) throw new Unsupported("several places");
        String point = String.valueOf(value(at, "value"));
        boolean after = inject && point.equals("INVOKE") && value(at, "shift") instanceof String[] s && s[1].equals("AFTER");
        boolean before = inject && point.equals("INVOKE") && !after && (!(value(at, "shift") instanceof String[] s) || s[1].equals("BEFORE"));
        boolean reads = inject && point.equals("FIELD") && Integer.valueOf(Opcodes.GETFIELD).equals(value(at, "opcode"));
        for (String key : List.of("ordinal", "shift", "by", "slice", "opcode", "args")) {
            if (value(at, key) != null && !((after || before) && key.equals("shift") || reads && key.equals("opcode") || !inject && key.equals("ordinal"))) throw new Unsupported("a place with " + key);
        }
        Type[] args = Type.getArgumentTypes(m.desc);
        int info = -1;
        for (int i = 0; i < args.length; i++) if (args[i].getInternalName().equals(CI) || args[i].getInternalName().equals(CIR)) info = i;
        boolean captures = annotated(m.visibleParameterAnnotations) || annotated(m.invisibleParameterAnnotations);
        if (captures && !after) throw new Unsupported("captured values");
        List<String> methods = new ArrayList<>();
        for (Object s : list(value(a, "method"))) {
            String ref = strip(refs.getOrDefault(String.valueOf(s), String.valueOf(s)));
            if (inject && ref.matches("[\\w$]+")) ref = withDescriptor(ref, m, args, info);
            // (a replaced call in 1.7.10 tells enough: see place)
            if (!(values && !inject && ref.matches("[\\w$]+")) && ref.indexOf('(') <= 0 || ref.indexOf('*') >= 0) throw new Unsupported("a method without its descriptor");
            methods.add(ref);
        }
        if (methods.isEmpty()) throw new Unsupported("no method");
        String copied, desc, place;
        if (inject) {
            if (info < 0) throw new Unsupported("captured values");
            boolean returnable = args[info].getInternalName().equals(CIR);
            boolean head = point.equals("HEAD"), tail = point.equals("TAIL") || point.equals("RETURN");
            if (!head && !tail && !after && !before && !reads) throw new Unsupported("a place at " + point);
            // the method's result: asked for or set through the callback
            boolean result = returnable && (after || loads(m, slot(m, args, info)));
            boolean ends = head || before || reads;
            if (after) {
                String call = String.valueOf(value(at, "target"));
                place = "after:" + strip(refs.getOrDefault(call, call));
                boolean known = !returnable && info == args.length - 1;
                for (String t : targets) for (String method : methods) known &= BEFORE_CALLS.contains(t + "." + method + "#" + place);
                known = false;
                ends = known;
                if (!known) for (String t : targets) for (String method : methods) locals(m, args, info, AFTER_CALLS.get(t + "." + method + "#" + place));
                if (!returnable && !known) throw new Unsupported("a place with shift");
            } else if (reads) {
                String field = String.valueOf(value(at, "target"));
                place = "before:" + strip(refs.getOrDefault(field, field));
                String taken = Type.getMethodDescriptor(Type.VOID_TYPE, java.util.Arrays.copyOfRange(args, info + 1, args.length));
                for (String t : targets) for (String method : methods) {
                    String given = BEFORE_FIELDS.get(t + "." + method + "#" + place);
                    if (given == null) throw new Unsupported("a place with opcode");
                    if (returnable || !("(" + given + ")V").startsWith(taken.substring(0, taken.length() - 2))) throw new Unsupported("captured values");
                }
            } else if (before) {
                String call = String.valueOf(value(at, "target"));
                call = refs.getOrDefault(call, call);
                // a constructor is told apart by its class
                place = "before:" + (call.startsWith("L") && call.contains(";<init>(") ? "new " + call.substring(1).replace(";<init>", "") : strip(call));
                for (String t : targets) for (String method : methods) {
                    if (true || !BEFORE_CALLS.contains(t + "." + method + "#" + place)) throw new Unsupported(value(at, "shift") == null ? "a place at " + point : "a place with shift");
                }
                if (returnable || info != args.length - 1) throw new Unsupported("captured values");
            } else {
                if (info != args.length - 1) throw new Unsupported("captured values");
                place = !head ? "tail" : result ? "head-result" : "head-cancel";
            }
            Type value = null;
            if (result) {
                value = Type.getReturnType(methods.get(0));
                for (String method : methods) if (!Type.getReturnType(method).equals(value)) throw new Unsupported("methods with different results");
                if (value.getSort() == Type.VOID) throw new Unsupported("the result of a method that has none");
            }
            copied = copy(mixin, m, hooks, classes, target, fields);
            if (self != null) {
                List<Type> all = new ArrayList<>(List.of(self));
                all.addAll(List.of(args));
                args = all.toArray(new Type[0]);
                info++;
            }
            String handlerDesc = Type.getMethodDescriptor(Type.VOID_TYPE, args);
            if (result) {
                desc = resultWrapper(hooks, copied, handlerDesc, args, info, tail ? value : null, Boolean.TRUE.equals(value(a, "cancellable")), m.name);
            } else {
                desc = Type.getMethodDescriptor(ends ? Type.BOOLEAN_TYPE : Type.VOID_TYPE, without(args, info));
                wrapper(hooks, copied, handlerDesc, args, info, returnable, ends, desc, m.name);
            }
            copied = "at$" + copied;
        } else {
            if (!point.equals("INVOKE")) throw new Unsupported("a place at " + point);
            String call = String.valueOf(value(at, "target"));
            call = strip(refs.getOrDefault(call, call));
            if (call.indexOf('(') <= 0) throw new Unsupported("a call without its descriptor");
            place = "replace:" + call + repeat(at);
            copied = copy(mixin, m, hooks, classes, target, fields);
            desc = m.desc;
            if (self != null) {
                desc = objectLast(hooks, copied, m.desc, self);
                copied = "at$" + copied;
            }
        }
        for (String t : targets) for (String method : methods) rows.add(new Row(mixin.name, t + "." + method + "#" + place, hooks.name, copied, desc, null, listing, object, MixinFields.usedBy(hooks)));
    }

    /** Whether every place of a 1.12.2 handler that changes a constant is one the run time has. */
    private static boolean knownConstant(AnnotationNode a, List<String> targets, Map<String, String> refs) {
        List<?> of = list(value(a, "constant")), methods = list(value(a, "method"));
        if (of.size() != 1 || !(of.get(0) instanceof AnnotationNode c) || c.values == null || c.values.size() != 2) return false;
        for (String t : targets) for (Object s : methods) {
            if (!BEFORE_CALLS.contains(t + "." + strip(refs.getOrDefault(String.valueOf(s), String.valueOf(s))) + "#const:" + c.values.get(1))) return false;
        }
        return !targets.isEmpty() && !methods.isEmpty();
    }

    /** Which of several equal calls a handler names, as the places of coremods count them: the second is {@code @2}. */
    private static String repeat(AnnotationNode at) {
        return value(at, "ordinal") instanceof Integer n && n > 0 ? "@" + (n + 1) : "";
    }

    /** A handler of a local variable at a place the run time has ({@link #LOCALS}): the place, or null. */
    private static String local(AnnotationNode a, AnnotationNode at, String method, Type type) {
        if (value(at, "ordinal") != null || value(at, "by") != null || value(at, "slice") != null || value(at, "opcode") != null || Boolean.TRUE.equals(value(a, "argsOnly"))) return null;
        if (value(at, "shift") instanceof String[] s && !s[1].equals("BEFORE")) return null;
        Object index = value(a, "index"), args = value(at, "args");
        String known = LOCALS.get(method + "#" + value(at, "value") + (args == null ? "" : String.valueOf(list(args)))
                + (index != null ? "|index=" + index : "|ordinal=" + value(a, "ordinal")));
        return known != null && known.endsWith(" " + type.getDescriptor()) ? known.substring(0, known.indexOf(' ')) : null;
    }

    /** The places of a handler that changes a constant wherever the method uses it: {@code floatValue=0.03} is {@code const:0.03}. */
    private static List<String> constants(List<?> ats, Type type) throws Unsupported {
        List<String> out = new ArrayList<>();
        for (Object o : ats) {
            if (!(o instanceof AnnotationNode at) || !"CONSTANT".equals(value(at, "value"))) throw new Unsupported("several places");
            for (String key : List.of("ordinal", "shift", "by", "slice", "opcode")) if (value(at, key) != null) throw new Unsupported("a place with " + key);
            List<?> args = list(value(at, "args"));
            String one = args.size() == 1 ? String.valueOf(args.get(0)) : "";
            if (!type.equals(Type.FLOAT_TYPE) || !one.startsWith("floatValue=")) throw new Unsupported("a choice of constants");
            try {
                out.add("const:" + Float.parseFloat(one.substring(11)));
            } catch (NumberFormatException e) {
                throw new Unsupported("a choice of constants");
            }
        }
        return out;
    }

    /** The types without the one at {@code index}. */
    private static Type[] without(Type[] all, int index) {
        List<Type> out = new ArrayList<>(List.of(all));
        out.remove(index);
        return out.toArray(new Type[0]);
    }

    /** A handler that takes a value of the method and answers the one to use: its result, a call's in it, a constant, or the parameter it starts with. */
    private static void changedValue(ClassNode mixin, MethodNode m, AnnotationNode a, List<String> targets, Map<String, String> refs, ClassNode hooks, List<Row> rows,
            Map<String, byte[]> classes, String target, Type self, String listing, MixinFields fields) throws Unsupported {
        if (value(a, "slice") != null) throw new Unsupported("a slice");
        if (annotated(m.visibleParameterAnnotations) || annotated(m.invisibleParameterAnnotations)) throw new Unsupported("captured values");
        Type[] args = Type.getArgumentTypes(m.desc);
        if (args.length == 0 || !Type.getReturnType(m.desc).equals(args[0])) throw new Unsupported("captured values");
        boolean constant = a.desc.equals(CONSTANT), variable = a.desc.equals(VARIABLE);
        if ((constant || variable) && args.length != 1) throw new Unsupported("captured values");
        Object number = null;
        String called = null;
        List<String> several = null;
        AnnotationNode variableAt = null;
        if (constant) {
            List<?> of = list(value(a, "constant"));
            if (of.size() != 1 || !(of.get(0) instanceof AnnotationNode c) || c.values == null || c.values.size() != 2 || !String.valueOf(c.values.get(0)).endsWith("Value")) {
                throw new Unsupported("a choice of constants");
            }
            number = c.values.get(1);
            if (!(number instanceof Number)) throw new Unsupported("a constant that is no number");
        } else {
            List<?> ats = list(value(a, "at"));
            if (a.desc.equals(CALLED) && !ats.isEmpty() && ats.get(0) instanceof AnnotationNode first && "CONSTANT".equals(value(first, "value"))) several = constants(ats, args[0]);
            else if (ats.size() != 1) throw new Unsupported("several places");
            if (!(ats.get(0) instanceof AnnotationNode at)) throw new Unsupported("several places");
            String point = String.valueOf(value(at, "value"));
            if (several != null) {
                // (read above)
            } else if (a.desc.equals(CALLED) && point.equals("FIELD") && (value(at, "opcode") == null || Integer.valueOf(Opcodes.GETFIELD).equals(value(at, "opcode")))) {
                String field = String.valueOf(value(at, "target"));
                field = refs.getOrDefault(field, field);
                int owner = field.indexOf(';'), type = field.indexOf(':', owner);
                if (!field.startsWith("L") || owner < 0 || type < 0) throw new Unsupported("a field without its class");
                if (!field.substring(type + 1).equals(args[0].getDescriptor())) throw new Unsupported("another type than the field's");
                several = List.of("after:getfield " + field.substring(1, owner) + "." + field.substring(owner + 1, type) + " " + field.substring(type + 1));
            } else if (a.desc.equals(CALLED)) {
                if (!point.equals("INVOKE")) throw new Unsupported("a value at " + point);
                String call = String.valueOf(value(at, "target"));
                called = strip(refs.getOrDefault(call, call));
                if (called.indexOf('(') <= 0) throw new Unsupported("a call without its descriptor");
                if (!Type.getReturnType(called.substring(called.indexOf('('))).equals(args[0])) throw new Unsupported("another type than the call's");
            } else if (variable && !point.equals("HEAD") && (point.equals("STORE") || point.equals("CONSTANT"))) {
                variableAt = at;
            } else if (variable ? !point.equals("HEAD") : !point.equals("RETURN") && !point.equals("TAIL")) throw new Unsupported("a place at " + point);
            for (String key : List.of("ordinal", "shift", "by", "slice", "opcode", "args")) if (several == null && variableAt == null && value(at, key) != null && !(called != null && key.equals("ordinal"))) throw new Unsupported("a place with " + key);
            if (variable && variableAt == null && (!Boolean.TRUE.equals(value(a, "argsOnly")) || value(a, "name") != null || value(a, "index") != null)) throw new Unsupported("a local variable");
            if (variable && variableAt == null && value(a, "ordinal") instanceof Integer n && n > 0) throw new Unsupported("one of several parameters");
        }
        List<String> methods = new ArrayList<>();
        for (Object s : list(value(a, "method"))) {
            String ref = strip(refs.getOrDefault(String.valueOf(s), String.valueOf(s)));
            boolean bare = ref.matches("[\\w$]+"); // see place
            if (!bare && ref.indexOf('(') <= 0 || ref.indexOf('*') >= 0) throw new Unsupported("a method without its descriptor");
            if (variableAt != null) {
                for (String t : targets) {
                    String known = local(a, variableAt, t + "." + ref, args[0]);
                    if (known == null) throw new Unsupported("a place at " + value(variableAt, "value"));
                    several = List.of(known);
                }
            } else if (variable && !bare && java.util.Arrays.stream(Type.getArgumentTypes(ref.substring(ref.indexOf('(')))).filter(args[0]::equals).count() != 1) {
                throw new Unsupported("one of several parameters");
            }
            methods.add(ref);
        }
        if (methods.isEmpty()) throw new Unsupported("no method");
        String copied = copy(mixin, m, hooks, classes, target, fields), desc = m.desc;
        if (constant) {
            desc = Type.getMethodDescriptor(args[0], self == null ? new Type[0] : new Type[] {self});
            constantGiven(hooks, copied, self == null ? m.desc : withObject(self.getInternalName(), m.desc), desc, number, args[0], self != null);
            copied = "at$" + copied;
        } else if (self != null) {
            desc = objectLast(hooks, copied, m.desc, self);
            copied = "at$" + copied;
        }
        if (called != null && value((AnnotationNode) list(value(a, "at")).get(0), "ordinal") instanceof Integer n && n > 0) called += "@" + (n + 1);
        if (several == null) several = List.of(constant ? "const:" + number : variable ? "head-variable" : called != null ? "value:" + called : "tail");
        for (String t : targets) for (String method : methods) for (String place : several) rows.add(new Row(mixin.name, t + "." + method + "#" + place, hooks.name, copied, desc, null, listing, self != null, MixinFields.usedBy(hooks)));
    }

    /** The static method a place of a constant calls: the handler gets the constant the mixin names; it answers the one to use. */
    private static void constantGiven(ClassNode hooks, String handler, String handlerDesc, String desc, Object number, Type type, boolean object) {
        MethodNode w = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "at$" + handler, desc, null, null);
        if (object) w.visitVarInsn(Opcodes.ALOAD, 0);
        w.visitLdcInsn(number);
        w.visitMethodInsn(Opcodes.INVOKESTATIC, hooks.name, handler, handlerDesc, false);
        w.visitInsn(type.getOpcode(Opcodes.IRETURN));
        w.visitMaxs(3, object ? 1 : 0);
        hooks.methods.add(w);
    }

    /** The descriptor of a method a handler names without one: its parameters are the handler's, its result is that of the callback. */
    private static String withDescriptor(String name, MethodNode m, Type[] args, int info) {
        if (info <= 0) return name; // the handler takes none of the parameters: any method of that name
        Type result = Type.VOID_TYPE;
        if (args[info].getInternalName().equals(CIR)) {
            String signature = m.signature == null ? "" : m.signature, open = "L" + CIR + "<";
            int from = signature.indexOf(open), to = signature.indexOf(">;", from);
            if (from < 0 || to < 0) return name;
            String type = signature.substring(from + open.length(), to);
            if (type.indexOf('<') >= 0 || !(type.startsWith("L") || type.startsWith("[")) || !type.endsWith(";")) return name;
            result = switch (type) {
                case "Ljava/lang/Boolean;" -> Type.BOOLEAN_TYPE;
                case "Ljava/lang/Byte;" -> Type.BYTE_TYPE;
                case "Ljava/lang/Character;" -> Type.CHAR_TYPE;
                case "Ljava/lang/Short;" -> Type.SHORT_TYPE;
                case "Ljava/lang/Integer;" -> Type.INT_TYPE;
                case "Ljava/lang/Long;" -> Type.LONG_TYPE;
                case "Ljava/lang/Float;" -> Type.FLOAT_TYPE;
                case "Ljava/lang/Double;" -> Type.DOUBLE_TYPE;
                default -> Type.getType(type);
            };
        }
        return name + Type.getMethodDescriptor(result, java.util.Arrays.copyOf(args, info));
    }

    /** Refuses a handler whose parameters after the callback are not all local variables the place gives ({@code given}, or null for no such place). */
    private static void locals(MethodNode m, Type[] args, int info, Map<String, String> given) throws Unsupported {
        if (given == null) throw new Unsupported("a place with shift");
        for (int i = 0; i < args.length; i++) {
            List<AnnotationNode> on = new ArrayList<>();
            for (List<AnnotationNode>[] all : java.util.Arrays.asList(m.visibleParameterAnnotations, m.invisibleParameterAnnotations)) {
                if (all != null && i < all.length && all[i] != null) on.addAll(all[i]);
            }
            if (i <= info && on.isEmpty()) continue;
            AnnotationNode local = i > info && on.size() == 1 && on.get(0).desc.equals("Lcom/llamalad7/mixinextras/sugar/Local;") ? on.get(0) : null;
            boolean byName = local != null && local.values != null && local.values.size() == 2 && value(local, "name") instanceof List<?> names && names.size() == 1
                    && args[i].getDescriptor().equals(given.get(String.valueOf(names.get(0))));
            if (!byName) throw new Unsupported("captured values");
        }
    }

    /**
     * The static method the place calls for a handler that has to do with the method's result. {@code value} null (before the method's own return): it answers
     * null, or an array of one element with the result the handler set, with which the method returns. Else (at the return) it takes the result first and
     * answers the one to return. Its descriptor.
     */
    private static String resultWrapper(ClassNode hooks, String handler, String handlerDesc, Type[] args, int info, Type value, boolean cancellable, String id) {
        List<Type> given = new ArrayList<>();
        if (value != null) given.add(value);
        for (int i = 0; i < args.length; i++) if (i != info) given.add(args[i]);
        String desc = Type.getMethodDescriptor(value != null ? value : Type.getType(Object[].class), given.toArray(new Type[0]));
        MethodNode w = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "at$" + handler, desc, null, null);
        int ci = 0;
        for (Type t : given) ci += t.getSize();
        boolean primitive = value != null && value.getSort() < Type.ARRAY;
        w.visitTypeInsn(Opcodes.NEW, CIR);
        w.visitInsn(Opcodes.DUP);
        w.visitLdcInsn(id);
        w.visitInsn(cancellable ? Opcodes.ICONST_1 : Opcodes.ICONST_0);
        if (value != null) w.visitVarInsn(value.getOpcode(Opcodes.ILOAD), 0);
        w.visitMethodInsn(Opcodes.INVOKESPECIAL, CIR, "<init>", "(Ljava/lang/String;Z" + (value == null ? "" : primitive ? value.getDescriptor() : "Ljava/lang/Object;") + ")V", false);
        w.visitVarInsn(Opcodes.ASTORE, ci);
        int slot = value == null ? 0 : value.getSize();
        for (int i = 0; i < args.length; i++) {
            if (i == info) {
                w.visitVarInsn(Opcodes.ALOAD, ci);
                continue;
            }
            w.visitVarInsn(args[i].getOpcode(Opcodes.ILOAD), slot);
            slot += args[i].getSize();
        }
        w.visitMethodInsn(Opcodes.INVOKESTATIC, hooks.name, handler, handlerDesc, false);
        var cancelled = new org.objectweb.asm.Label();
        w.visitVarInsn(Opcodes.ALOAD, ci);
        w.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CIR, "isCancelled", "()Z", false);
        w.visitJumpInsn(Opcodes.IFNE, cancelled);
        if (value == null) {
            w.visitInsn(Opcodes.ACONST_NULL);
            w.visitInsn(Opcodes.ARETURN);
        } else {
            w.visitVarInsn(value.getOpcode(Opcodes.ILOAD), 0);
            w.visitInsn(value.getOpcode(Opcodes.IRETURN));
        }
        w.visitLabel(cancelled);
        w.visitFrame(Opcodes.F_APPEND, 1, new Object[] {CIR}, 0, null);
        if (value == null) {
            w.visitInsn(Opcodes.ICONST_1);
            w.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
            w.visitInsn(Opcodes.DUP);
            w.visitInsn(Opcodes.ICONST_0);
        }
        w.visitVarInsn(Opcodes.ALOAD, ci);
        w.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CIR, "getReturnValue" + (primitive ? value.getDescriptor() : ""), primitive ? "()" + value.getDescriptor() : "()Ljava/lang/Object;", false);
        if (value == null) {
            w.visitInsn(Opcodes.AASTORE);
            w.visitInsn(Opcodes.ARETURN);
        } else {
            if (!primitive) w.visitTypeInsn(Opcodes.CHECKCAST, value.getInternalName());
            w.visitInsn(value.getOpcode(Opcodes.IRETURN));
        }
        int sizes = 0;
        for (Type t : args) sizes += t.getSize();
        w.visitMaxs(Math.max(6, sizes), ci + 1);
        hooks.methods.add(w);
        return desc;
    }

    /** The static method a place of a replaced call calls: the call's values first, then the patched object; its descriptor. */
    private static String objectLast(ClassNode hooks, String handler, String handlerDesc, Type self) {
        Type[] args = Type.getArgumentTypes(handlerDesc);
        Type result = Type.getReturnType(handlerDesc);
        Type[] last = java.util.Arrays.copyOf(args, args.length + 1);
        last[args.length] = self;
        String desc = Type.getMethodDescriptor(result, last);
        MethodNode w = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "at$" + handler, desc, null, null);
        int slots = 0;
        for (Type t : args) slots += t.getSize();
        w.visitVarInsn(Opcodes.ALOAD, slots);
        int slot = 0;
        for (Type t : args) {
            w.visitVarInsn(t.getOpcode(Opcodes.ILOAD), slot);
            slot += t.getSize();
        }
        w.visitMethodInsn(Opcodes.INVOKESTATIC, hooks.name, handler, withObject(self.getInternalName(), handlerDesc), false);
        w.visitInsn(result.getOpcode(Opcodes.IRETURN));
        w.visitMaxs(Math.max(slots + 1, result.getSize()), slots + 1);
        hooks.methods.add(w);
        return desc;
    }

    private static String withObject(String target, String desc) {
        return "(L" + target + ";" + desc.substring(1);
    }

    /** Whether a handler, or a method of the mixin it reaches, uses the patched object or a member of its class through the mixin. */
    private static boolean usesTarget(ClassNode mixin, MethodNode start) {
        Set<MethodNode> seen = new HashSet<>(Set.of(start));
        Deque<MethodNode> todo = new ArrayDeque<>(seen);
        while (!todo.isEmpty()) {
            MethodNode m = todo.poll();
            boolean instance = (m.access & Opcodes.ACC_STATIC) == 0;
            for (AbstractInsnNode i : m.instructions) {
                if (instance && i instanceof VarInsnNode v && v.var == 0) return true;
                if (i instanceof FieldInsnNode f && f.owner.equals(mixin.name) && (instance || declared(mixin, f) == null)) return true;
                List<MethodNode> next = new ArrayList<>();
                if (i instanceof MethodInsnNode c && c.owner.equals(mixin.name)) {
                    MethodNode callee = declared(mixin, c.name, c.desc);
                    if (ofTarget(callee)) return true;
                    next.add(callee);
                }
                if (i instanceof InvokeDynamicInsnNode d) for (Object arg : d.bsmArgs) if (arg instanceof Handle h && h.getOwner().equals(mixin.name)) {
                    MethodNode callee = declared(mixin, h.getName(), h.getDesc());
                    if (ofTarget(callee)) return true;
                    next.add(callee);
                }
                for (MethodNode n : next) if (seen.add(n)) todo.add(n);
            }
        }
        return false;
    }

    private static MethodNode declared(ClassNode mixin, String name, String desc) {
        for (MethodNode m : mixin.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    private static org.objectweb.asm.tree.FieldNode declared(ClassNode mixin, FieldInsnNode access) {
        for (var f : mixin.fields) if (f.name.equals(access.name) && f.desc.equals(access.desc)) return f;
        return null;
    }

    /** Whether a method named on the mixin is one of the patched class: shadowed, or inherited through the class the mixin extends. */
    /** An {@code @Invoker} of a mixin class is the patched class's method under a name of the mixin: calls of it become calls of that method. */
    private static void invokers(ClassNode mixin, Map<String, String> refs) {
        for (MethodNode m : mixin.methods) {
            AnnotationNode a = find(m.visibleAnnotations, INVOKER);
            if (a == null) a = find(m.invisibleAnnotations, INVOKER);
            if (a == null || (m.access & Opcodes.ACC_ABSTRACT) == 0 || !(value(a, "value") instanceof String named) || named.startsWith("<")) continue;
            String target = strip(refs.getOrDefault(named, named)), old = m.name;
            int desc = target.indexOf('(');
            if (desc >= 0 && !target.substring(desc).equals(m.desc)) continue;
            String name = desc < 0 ? target : target.substring(0, desc);
            for (MethodNode from : mixin.methods) for (AbstractInsnNode i : from.instructions) {
                if (i instanceof MethodInsnNode c && c.owner.equals(mixin.name) && c.name.equals(old) && c.desc.equals(m.desc)) c.name = name;
            }
            m.name = name;
            if (m.visibleAnnotations == null) m.visibleAnnotations = new ArrayList<>();
            m.visibleAnnotations.add(new AnnotationNode(SHADOW));
        }
    }

    private static final String INVOKER = "L" + SPONGE + "gen/Invoker;";

    private static boolean ofTarget(MethodNode declared) {
        return declared == null || find(declared.visibleAnnotations, SHADOW) != null || find(declared.invisibleAnnotations, SHADOW) != null;
    }

    private static final String SHADOW = "L" + SPONGE + "Shadow;";

    /** The static method the place calls: the handler with a callback object of its own; at the head it answers whether the handler cancelled. */
    private static void wrapper(ClassNode hooks, String handler, String handlerDesc, Type[] args, int info, boolean returnable, boolean head, String desc, String id) {
        MethodNode w = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "at$" + handler, desc, null, null);
        int slot = 0;
        for (int i = 0; i < args.length; i++) if (i != info) slot += args[i].getSize();
        int ci = slot, stack = 4;
        if (returnable) {
            w.visitInsn(Opcodes.ACONST_NULL); // the handler does not look at it
        } else {
            w.visitTypeInsn(Opcodes.NEW, CI);
            w.visitInsn(Opcodes.DUP);
            w.visitLdcInsn(id);
            w.visitInsn(Opcodes.ICONST_1);
            w.visitMethodInsn(Opcodes.INVOKESPECIAL, CI, "<init>", "(Ljava/lang/String;Z)V", false);
        }
        w.visitVarInsn(Opcodes.ASTORE, ci);
        slot = 0;
        for (int i = 0; i < args.length; i++) {
            if (i == info) {
                w.visitVarInsn(Opcodes.ALOAD, ci);
                continue;
            }
            w.visitVarInsn(args[i].getOpcode(Opcodes.ILOAD), slot);
            slot += args[i].getSize();
        }
        w.visitMethodInsn(Opcodes.INVOKESTATIC, hooks.name, handler, handlerDesc, false);
        if (!head) {
            w.visitInsn(Opcodes.RETURN);
        } else {
            if (returnable) {
                w.visitInsn(Opcodes.ICONST_0);
            } else {
                w.visitVarInsn(Opcodes.ALOAD, ci);
                w.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CI, "isCancelled", "()Z", false);
            }
            w.visitInsn(Opcodes.IRETURN);
        }
        w.visitMaxs(Math.max(stack, slot + 1), ci + 1);
        hooks.methods.add(w);
    }

    /**
     * Copies a method, with the methods of the mixin it calls, into {@code hooks}; its name there. {@code target}: the patched class when they use its object
     * or members (their copies take the object as the first parameter), else null.
     */
    private static String copy(ClassNode mixin, MethodNode start, ClassNode hooks, Map<String, byte[]> classes, String target, MixinFields fields) throws Unsupported {
        List<MethodNode> copies = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (MethodNode m : hooks.methods) seen.add(m.name + m.desc);
        if (seen.contains(start.name + start.desc)) return start.name;
        Deque<MethodNode> todo = new ArrayDeque<>(List.of(start));
        seen.add(start.name + start.desc);
        while (!todo.isEmpty()) {
            MethodNode from = todo.poll();
            if ((from.access & Opcodes.ACC_ABSTRACT) != 0) throw new Unsupported("a member of the patched class");
            boolean instance = (from.access & Opcodes.ACC_STATIC) == 0, keepsObject = instance && target != null;
            if (target != null && from.desc.contains("L" + mixin.name + ";")) throw new Unsupported("the mixin's own type");
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, from.name, keepsObject ? withObject(target, from.desc) : from.desc, null,
                    from.exceptions == null ? null : from.exceptions.toArray(new String[0]));
            from.accept(m);
            m.visibleAnnotations = m.invisibleAnnotations = null;
            m.localVariables = null;
            m.visibleLocalVariableAnnotations = null;
            m.invisibleLocalVariableAnnotations = null;
            m.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
            boolean deeper = false;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (instance && !keepsObject) dropThis(i);
                if (target != null) targetTyped(mixin, i, target);
                reachable(mixin, i, classes);
                if (i instanceof FieldInsnNode f && f.owner.equals(mixin.name)) {
                    var own = declared(mixin, f);
                    if (own == null) {
                        f.owner = target;
                    } else if (!keepsObject) {
                        throw new Unsupported("a field of the mixin, in a method without its object");
                    } else {
                        if ((own.access & Opcodes.ACC_STATIC) != 0) {
                            m.instructions.insertBefore(i, new VarInsnNode(Opcodes.ALOAD, 0)); // the object the field's value is asked through
                            deeper = true;
                        }
                        m.instructions.set(i, fields.access(f, hooks, target));
                    }
                }
                if (i instanceof MethodInsnNode c) {
                    if (c.owner.equals(mixin.name)) {
                        MethodNode callee = declared(mixin, c.name, c.desc);
                        if (ofTarget(callee)) {
                            if (c.name.startsWith("shadow$")) throw new Unsupported("a member shadowed under another name");
                            c.owner = target;
                            if (c.getOpcode() == Opcodes.INVOKESPECIAL) c.setOpcode(Opcodes.INVOKEVIRTUAL);
                        } else {
                            follow(callee, seen, todo);
                            c.owner = hooks.name;
                            if (c.getOpcode() != Opcodes.INVOKESTATIC) {
                                c.setOpcode(Opcodes.INVOKESTATIC);
                                c.desc = withObject(target, c.desc);
                            }
                            c.itf = false;
                        }
                    } else if (c.getOpcode() == Opcodes.INVOKESPECIAL && !c.name.equals("<init>")) {
                        throw new Unsupported("a call of the overridden method");
                    }
                }
                if (i instanceof InvokeDynamicInsnNode d) {
                    if (target != null) d.desc = d.desc.replace("L" + mixin.name + ";", "L" + target + ";");
                    for (int k = 0; k < d.bsmArgs.length; k++) {
                        if (!(d.bsmArgs[k] instanceof Handle h) || !h.getOwner().equals(mixin.name)) continue;
                        MethodNode callee = declared(mixin, h.getName(), h.getDesc());
                        boolean isStatic = h.getTag() == Opcodes.H_INVOKESTATIC;
                        if (ofTarget(callee)) {
                            d.bsmArgs[k] = new Handle(isStatic ? h.getTag() : Opcodes.H_INVOKEVIRTUAL, target, h.getName(), h.getDesc(), false);
                        } else {
                            follow(callee, seen, todo);
                            d.bsmArgs[k] = new Handle(Opcodes.H_INVOKESTATIC, hooks.name, h.getName(), isStatic ? h.getDesc() : withObject(target, h.getDesc()), false);
                        }
                    }
                }
            }
            if (instance && !keepsObject) m.maxLocals--;
            if (deeper) m.maxStack++;
            copies.add(m);
        }
        hooks.methods.addAll(copies);
        return start.name;
    }

    /**
     * Refuses what the copy could not reach: it lives in another package than the mixin. (A class inside the mixin is one Mixin itself makes anew beside
     * the patched class; it cannot be loaded from the mixin package.)
     */
    private static void reachable(ClassNode mixin, AbstractInsnNode i, Map<String, byte[]> classes) throws Unsupported {
        if (i instanceof MethodInsnNode c) {
            reachable(mixin, c.owner, c.name, c.desc, classes);
        } else if (i instanceof FieldInsnNode f) {
            reachable(mixin, f.owner, f.name, f.desc, classes);
        } else if (i instanceof TypeInsnNode t) {
            reachable(mixin, t.desc, null, null, classes);
        } else if (i instanceof LdcInsnNode l && l.cst instanceof Type t && t.getSort() != Type.METHOD) {
            reachable(mixin, t.getInternalName(), null, null, classes);
        } else if (i instanceof InvokeDynamicInsnNode d) {
            for (Object arg : d.bsmArgs) if (arg instanceof Handle h) reachable(mixin, h.getOwner(), h.getName(), h.getDesc(), classes);
        }
    }

    private static void reachable(ClassNode mixin, String owner, String name, String desc, Map<String, byte[]> classes) throws Unsupported {
        if (owner.startsWith("[")) {
            owner = owner.substring(owner.lastIndexOf('[') + 1);
            if (!owner.startsWith("L")) return;
            owner = owner.substring(1, owner.length() - 1);
            name = null; // an array's own clone()
        }
        if (owner.equals(mixin.name)) return; // copied along, or refused by the caller
        if (owner.startsWith(mixin.name + "$")) throw new Unsupported("a class inside the mixin");
        String pkg = mixin.name.substring(0, mixin.name.lastIndexOf('/') + 1);
        for (String at = owner; at != null && at.startsWith(pkg) && at.indexOf('/', pkg.length()) < 0 && classes.containsKey(at);) {
            ClassNode n = new ClassNode();
            new ClassReader(classes.get(at)).accept(n, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            if (at.equals(owner) && (n.access & Opcodes.ACC_PUBLIC) == 0) throw new Unsupported("a class only its package sees");
            if (name == null) return;
            int access = -1;
            for (MethodNode m : n.methods) if (m.name.equals(name) && m.desc.equals(desc)) access = m.access;
            for (var f : n.fields) if (f.name.equals(name) && f.desc.equals(desc)) access = f.access;
            if (access >= 0) {
                if ((access & Opcodes.ACC_PUBLIC) == 0) throw new Unsupported("a member only its package sees");
                return;
            }
            at = n.superName;
        }
    }

    private static void follow(MethodNode callee, Set<String> seen, Deque<MethodNode> todo) {
        if (seen.add(callee.name + callee.desc)) todo.add(callee);
    }

    /** The patched object has the patched class's type in the copy, not the mixin's. */
    private static void targetTyped(ClassNode mixin, AbstractInsnNode i, String target) throws Unsupported {
        if (i instanceof TypeInsnNode t && t.desc.contains(mixin.name) || i instanceof LdcInsnNode l && l.cst instanceof Type c && c.getDescriptor().contains("L" + mixin.name + ";")) {
            throw new Unsupported("the mixin's own type");
        }
        if (i instanceof FrameNode f) {
            if (f.local != null) f.local = new ArrayList<>(f.local);
            if (f.stack != null) f.stack = new ArrayList<>(f.stack);
            if (f.local != null) f.local.replaceAll(v -> mixin.name.equals(v) ? target : v);
            if (f.stack != null) f.stack.replaceAll(v -> mixin.name.equals(v) ? target : v);
        }
    }

    /** Takes local 0 (the patched object) out of an instruction of an instance method. */
    private static void dropThis(AbstractInsnNode i) throws Unsupported {
        if (i instanceof VarInsnNode v) {
            if (v.var == 0) throw new Unsupported("the patched object");
            v.var--;
        } else if (i instanceof IincInsnNode c) {
            c.var--;
        } else if (i instanceof FrameNode f && (f.type == Opcodes.F_FULL || f.type == Opcodes.F_NEW) && f.local != null && !f.local.isEmpty()) {
            f.local = new ArrayList<>(f.local.subList(1, f.local.size()));
        }
    }

    private static int slot(MethodNode m, Type[] args, int index) {
        int slot = (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (int i = 0; i < index; i++) slot += args[i].getSize();
        return slot;
    }

    private static boolean loads(MethodNode m, int slot) {
        for (AbstractInsnNode i : m.instructions) if (i instanceof VarInsnNode v && v.var == slot) return true;
        return false;
    }

    private static boolean annotated(List<AnnotationNode>[] parameters) {
        if (parameters != null) for (List<AnnotationNode> p : parameters) if (p != null && !p.isEmpty()) return true;
        return false;
    }

    /** {@code Lowner;name(desc)} -> {@code name(desc)}. */
    static String strip(String ref) {
        int semi = ref.indexOf(';'), paren = ref.indexOf('(');
        return ref.startsWith("L") && semi > 0 && (paren < 0 || semi < paren) ? ref.substring(semi + 1) : ref;
    }

    static List<?> list(Object value) {
        return value == null ? List.of() : value instanceof List<?> l ? l : List.of(value);
    }

    static Object value(AnnotationNode a, String key) {
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if (a.values.get(i).equals(key)) return a.values.get(i + 1);
        return null;
    }

    private static AnnotationNode find(List<AnnotationNode> list, String desc) {
        if (list != null) for (AnnotationNode a : list) if (a.desc.equals(desc)) return a;
        return null;
    }
}
