package org.kylebeep.legacyconnector.loader.transform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.List;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.Refmaps;

/**
 * Renames a Forge 1.16.5 jar to Mojang's 1.16.5 names before the forward stages run (forward stage A1, docs/wiki/Legacy-1.16.5.md).
 *
 * <p>Forge 1.16 mods run with MCP class names ({@code net/minecraft/entity/player/PlayerEntity}, {@code com/mojang/blaze3d/matrix/MatrixStack}) and SRG
 * member ids of the {@code func_70071_h_} / {@code field_70170_p} form, which 1.17 renumbered as {@code m_}/{@code f_}. Both map completely to Mojang's
 * names of 1.16.5 (build-time tables {@code legacyconnector/mappings/1.16.5/mc-classes.tsv} and {@code srg-mojang.tsv}, joined from MCPConfig and Mojang's
 * official mappings, never committed). Once renamed, the jar is shaped like a 1.17.1 jar is after its SRG ids: Mojang names of its own version. Stage A1's
 * tables are keyed by those names, and every later stage's rows (keyed by owner and descriptor in Mojang names) match the jar's references, which they
 * would not if the descriptors still carried MCP class names.</p>
 *
 * <p>Renamed: class references, member ids (an SRG id is unique to one member, so the id alone decides), lambda method names, and the names that sit in
 * strings: string constants and annotation values (Mixin targets, reflection), mixin refmaps, access transformers and JavaScript coremods. A string is
 * renamed token by token: an MCP class name (slashes or dots, with a member after it) and an SRG id; any other text stays as it is.</p>
 */
public final class Mcp1165Names {
    static final String CLASSES = "legacyconnector/mappings/1.16.5/mc-classes.tsv";
    static final String MEMBERS = "legacyconnector/mappings/1.16.5/srg-mojang.tsv";

    private static volatile Mcp1165Names instance;
    private static final Map<String, Mcp1165Names> BY_VERSION = new java.util.concurrent.ConcurrentHashMap<>();
    /** The game version whose names this instance renames to ("1.16.5", or "1.15.2" for forward stage A0). */
    String version = "1.16.5";

    /** MCP class name to Mojang 1.16.5 class name (only where they differ). */
    final Map<String, String> classes;
    /** {@code func_}/{@code field_} id to Mojang 1.16.5 member name. */
    final Map<String, String> members;
    private final Names remapper = new Names();

    Mcp1165Names(Map<String, String> classes, Map<String, String> members) {
        this.classes = classes;
        this.members = members;
    }

    /** The tables from the loader jar; empty (renames nothing) when the build has none. */
    public static Mcp1165Names get() {
        Mcp1165Names n = instance;
        if (n == null) {
            synchronized (Mcp1165Names.class) {
                if ((n = instance) == null) instance = n = new Mcp1165Names(read(CLASSES), read(MEMBERS));
            }
        }
        return n;
    }

    /**
     * The renaming of a jar of {@code sourceVersion} ("1.16.5" is {@link #get()}; "1.15.2" reads {@code legacyconnector/mappings/1.15.2/}, the same tables
     * built from MCPConfig 1.15.2 and Mojang's 1.15.2 mappings).
     */
    public static Mcp1165Names get(String sourceVersion) {
        if (sourceVersion.equals("1.16.5")) return get();
        return BY_VERSION.computeIfAbsent(sourceVersion, v -> {
            Map<String, String> classes = withEarlier(v, read("legacyconnector/mappings/" + v + "/mc-classes.tsv", false)), members = read("legacyconnector/mappings/" + v + "/srg-mojang.tsv", true);
            // 1.16.1: 1.16.5's names beneath its own, for the id a jar taken for 1.16.1 has from a later 1.16
            if (v.equals("1.16.1") && !members.isEmpty()) {
                classes = over(get().classes, classes);
                members = over(get().members, members);
            }
            Mcp1165Names n = new Mcp1165Names(classes, members);
            n.version = v;
            return n;
        });
    }

    /** The renaming a jar of {@code source} starts with: the Forge versions up to 1.16.5 have MCP names. Null for a newer jar and for a Fabric one. */
    static Mcp1165Names of(String source) {
        List<ForwardStage> chain = ForwardStage.chainFrom(source);
        // a Fabric jar has Mojang's names of its version already (FabricNames)
        if (source.startsWith("fabric-") || !chain.contains(ForwardStage.A1_1165)) return null;
        return get(chain.contains(ForwardStage.Y0_1132) ? "1.13.2" : chain.contains(ForwardStage.Z0_1144) ? "1.14.4"
                : chain.contains(ForwardStage.A0_1152) ? "1.15.2" : chain.contains(ForwardStage.A01_1161) ? "1.16.1" : "1.16.5");
    }

    /**
     * The class table with the names of the releases before {@code version} that belong to it ({@code forward/<version>/names-early.tsv}: MCP name of the earlier
     * release, MCP name of {@code version}): a 1.14.2 jar says {@code net/minecraft/world/ServerWorld}, which 1.14.4 moved to {@code world/server}.
     */
    private static Map<String, String> withEarlier(String version, Map<String, String> classes) {
        Map<String, String> early = read("legacyconnector/forward/" + version + "/names-early.tsv", false);
        if (early.isEmpty() || classes.isEmpty()) return classes;
        Map<String, String> all = new HashMap<>(classes);
        early.forEach((old, now) -> all.putIfAbsent(old, classes.getOrDefault(now, now)));
        return Collections.unmodifiableMap(all);
    }

    private static Map<String, String> over(Map<String, String> base, Map<String, String> own) {
        Map<String, String> map = new HashMap<>(base);
        map.putAll(own);
        return Collections.unmodifiableMap(map);
    }

    /** True when {@code mcp} is a class name of these MCP names that Mojang names differently. */
    public boolean namesClass(String mcp) {
        return classes.containsKey(mcp);
    }

    /** True when the build carries the tables (a jar built without them cannot host 1.16.5 mods). */
    public boolean available() {
        return !classes.isEmpty() && !members.isEmpty();
    }

    private static Map<String, String> read(String resource) {
        return read(resource, resource.equals(MEMBERS));
    }

    private static Map<String, String> read(String resource, boolean members) {
        Map<String, String> map = new HashMap<>(members ? 64_000 : 8_000);
        try (InputStream in = Mcp1165Names.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) return Map.of();
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String l; (l = r.readLine()) != null; ) {
                int tab = l.indexOf('\t');
                if (tab <= 0 || tab == l.length() - 1 || l.startsWith("#")) continue;
                map.put(l.substring(0, tab), l.substring(tab + 1).strip());
            }
        } catch (IOException e) {
            throw new IllegalStateException("cannot read " + resource, e);
        }
        return Collections.unmodifiableMap(map);
    }

    // ---- what is renamed ----------------------------------------------------------------------------------------------------

    /** A class file renamed to Mojang's 1.16.5 names (the same bytes when nothing in it is MCP-named). */
    public byte[] renameClass(byte[] data) {
        ClassReader reader = new ClassReader(data);
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(org.objectweb.asm.Opcodes.ASM9, new ClassRemapper(writer, remapper)) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                return new MethodVisitor(org.objectweb.asm.Opcodes.ASM9, super.visitMethod(access, name, descriptor, signature, exceptions)) {
                    @Override
                    public void visitLdcInsn(Object value) {
                        super.visitLdcInsn(value instanceof String s && s.contains("field_") ? forwardConstant(s) : value);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }

    /**
     * A string constant of method code with each 1.16 field id that a later version renamed (with certainty, {@link #forwardField}) replaced by
     * the field's 1.21.1 name; other ids stay for {@link #renameString}. A mod may compare such a constant with {@code Field.getName()} of the
     * running game (Xaero's minimap matches model part ids that way); a lookup by it finds the field as well. Annotation values (mixin selectors),
     * refmaps, access transformers and coremods keep the 1.16.5 names, which the stages rename by owner.
     */
    String forwardConstant(String s) {
        Matcher m = MEMBER_TOKEN.matcher(s);
        StringBuilder sb = null;
        int last = 0;
        while (m.find()) {
            String id = m.group();
            if (!id.startsWith("field_") || REFLECTED_STAND_INS.containsKey(id)) continue;
            String name = members.get(id);
            if (name == null) continue;
            String forward = forwardField(name);
            if (forward.equals(name)) continue;
            if (sb == null) sb = new StringBuilder(s.length());
            sb.append(s, last, m.start()).append(forward);
            last = m.end();
        }
        return sb == null ? s : sb.append(s, last, s.length()).toString();
    }

    /**
     * The jar's classes and resources renamed in place: every class, mixin refmaps ({@code *.json} with a {@code mappings} block), access transformers
     * ({@code META-INF/accesstransformer.cfg}) and JavaScript coremods ({@code *.js}); then the mixin annotation strings take their refmap values
     * ({@link #applyRefmaps}). Returns the number of files the renaming changed.
     */
    public int renameJar(Map<String, byte[]> classes, Map<String, byte[]> resources) {
        int changed = 0;
        // the superclasses of the jar's own classes (MCP names): a mod class that extends a game class asks the game class's rows for a conflicting id
        Map<String, String> supers = new java.util.HashMap<>();
        if (members.keySet().stream().anyMatch(k -> k.indexOf(org.kylebeep.legacyconnector.loader.mapping.SrgMojangTable.OWNER_KEY) > 0)) {
            for (byte[] data : classes.values()) {
                ClassReader r = new ClassReader(data);
                if (r.getSuperName() != null) supers.put(r.getClassName(), r.getSuperName());
            }
        }
        JAR_SUPERS.set(supers);
        OWN_NAMES.set(ownNames(classes));
        try {
            for (Map.Entry<String, byte[]> e : classes.entrySet()) {
                byte[] renamed = renameClass(e.getValue());
                if (!java.util.Arrays.equals(renamed, e.getValue())) changed++;
                e.setValue(renamed);
            }
        } finally {
            JAR_SUPERS.remove();
            OWN_NAMES.remove();
        }
        for (Map.Entry<String, byte[]> e : resources.entrySet()) {
            String name = e.getKey();
            boolean text = name.endsWith(".cfg") && name.startsWith("META-INF/") || name.endsWith(".js") || name.endsWith(".json") && name.indexOf('/') < 0;
            if (!text) continue;
            String s = new String(e.getValue(), StandardCharsets.UTF_8);
            if (name.endsWith(".json") && !s.contains("\"mappings\"")) continue; // a mixin config or another JSON file: no names of the game (refmaps sit at the root)
            String r = renameString(s);
            if (!r.equals(s)) {
                e.setValue(r.getBytes(StandardCharsets.UTF_8));
                changed++;
            }
        }
        applyRefmaps(classes, resources);
        return changed;
    }

    /**
     * The jar's mixin annotation strings replaced by their refmap values, as Mixin did when it loaded the mod with its refmap in Forge 1.16.5. A 1.16
     * mod's annotations carry MCP names ({@code @Inject(method = "livingTick")}, {@code target = "Lnet/...;getItemStackFromSlot(...)..."}); only its
     * refmap (renamed to Mojang's 1.16.5 names by {@link #renameJar} first) names the real member ({@code Lnet/minecraft/client/player/LocalPlayer;aiStep()V}).
     * The later stages run with Mojang names and no refmap (the config's refmap entry is removed), like a 1.17+ mod whose annotations already carry
     * them, so without this step every MCP-named selector would name a member 1.21.1 lacks and the target proof would drop the injection.
     *
     * <p>Only strings of Mixin and MixinExtras annotations of the mixin classes a refmap lists are replaced. A {@code method} selector loses the
     * refmap's owner (Mixin's own selectors match it against every target of the mixin; the owner the annotation processor wrote is only the first);
     * an {@code @Accessor}/{@code @Invoker} value keeps only the member name; any other string (an {@code @At} target) takes the value as it is.</p>
     *
     * @return the number of annotation strings replaced
     */
    public static int applyRefmaps(Map<String, byte[]> classes, Map<String, byte[]> resources) {
        Map<String, Map<String, String>> refmaps = Refmaps.parseNames(resources);
        if (refmaps.isEmpty()) return 0;
        int replaced = 0;
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            Map<String, String> refmap = refmaps.get(e.getKey());
            if (refmap == null || refmap.isEmpty()) continue;
            ClassNode node = new ClassNode();
            try {
                new ClassReader(e.getValue()).accept(node, 0);
            } catch (RuntimeException ex) {
                continue; // reported where the class is translated
            }
            int n = replaceAll(node.visibleAnnotations, refmap) + replaceAll(node.invisibleAnnotations, refmap);
            for (MethodNode m : node.methods) n += replaceAll(m.visibleAnnotations, refmap) + replaceAll(m.invisibleAnnotations, refmap);
            for (FieldNode f : node.fields) n += replaceAll(f.visibleAnnotations, refmap) + replaceAll(f.invisibleAnnotations, refmap);
            if (n == 0) continue;
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            e.setValue(writer.toByteArray());
            replaced += n;
        }
        return replaced;
    }

    private static int replaceAll(java.util.List<AnnotationNode> list, Map<String, String> refmap) {
        int n = 0;
        if (list != null) for (AnnotationNode a : list) n += replace(a, refmap);
        return n;
    }

    @SuppressWarnings("unchecked")
    private static int replace(AnnotationNode a, Map<String, String> refmap) {
        if (a.values == null || !(a.desc.startsWith("Lorg/spongepowered/") || a.desc.startsWith("Lcom/llamalad7/"))) return 0;
        int n = 0;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            String key = (String) a.values.get(i);
            Object v = a.values.get(i + 1);
            if (v instanceof String s) {
                String r = refmapped(a.desc, key, s, refmap);
                if (r != null) {
                    a.values.set(i + 1, r);
                    n++;
                }
            } else if (v instanceof AnnotationNode inner) {
                n += replace(inner, refmap);
            } else if (v instanceof java.util.List<?> items) {
                java.util.List<Object> list = (java.util.List<Object>) items;
                for (int j = 0; j < list.size(); j++) {
                    Object item = list.get(j);
                    if (item instanceof String s) {
                        String r = refmapped(a.desc, key, s, refmap);
                        if (r != null) {
                            list.set(j, r);
                            n++;
                        }
                    } else if (item instanceof AnnotationNode inner) {
                        n += replace(inner, refmap);
                    }
                }
            }
        }
        return n;
    }

    /** The refmap value of an annotation string in the form its annotation attribute takes, or null when the refmap does not change it. */
    static String refmapped(String annotation, String key, String s, Map<String, String> refmap) {
        String v = refmap.get(Refmaps.spec(s));
        if (v == null || v.isEmpty() || v.equals(s)) return null;
        boolean accessor = annotation.equals("Lorg/spongepowered/asm/mixin/gen/Accessor;") || annotation.equals("Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (key.equals("method") || accessor && key.equals("value")) {
            int semi = v.indexOf(';');
            int stop = firstOf(v, '(', ':');
            if (v.startsWith("L") && semi > 0 && (stop < 0 || semi < stop)) v = v.substring(semi + 1);
            if (accessor) {
                int end = firstOf(v, '(', ':');
                if (end >= 0) v = v.substring(0, end);
            }
        }
        return v.isEmpty() || v.equals(s) ? null : v;
    }

    private static int firstOf(String s, char a, char b) {
        int i = s.indexOf(a), j = s.indexOf(b);
        return i < 0 ? j : j < 0 ? i : Math.min(i, j);
    }

    /**
     * A class name in a string: after a non-name character, or after the {@code L} of a descriptor ({@code Lnet/minecraft/entity/LivingEntity;stopRiding()V}
     * in a Mixin {@code @At} target, {@code (ILnet/...;)V} in a refmap), where only array brackets and primitive letters may sit between the {@code L} and
     * the character before them. Without the second branch a descriptor kept its MCP class names, since its {@code L} is a letter.
     */
    private static final Pattern CLASS_TOKEN = Pattern.compile("(?:(?<![A-Za-z0-9_$])|(?<=(?<![A-Za-z0-9_$/.])[\\[BCDFIJSZ]{0,64}L))"
            + "(?:net([/.])minecraft|com([/.])mojang)[/.][A-Za-z0-9_$/.]*[A-Za-z0-9_$]");
    /**
     * Fields a 1.16 mod reads by reflection (an SRG id in a string) whose type changed: the Mojang name would find the 1.21.1 field, holding a value the
     * mod casts to the old type. The string names a field the class does not have, and the failed lookup gets the layer's stand-in field
     * ({@code v1_16_5/migrate/ReflectedFields1165}), which answers in the old type. {@code MinecraftServer.resources}: 1.16's {@code ServerResources}.
     */
    static final java.util.Map<String, String> REFLECTED_STAND_INS = java.util.Map.of("field_195576_ac", "legacy$serverResources");

    /**
     * The names {@code ReflectedFields1165} answers a failed lookup of by name (its public static fields; kept equal to them by
     * {@code ReflectedFieldStandIns1165Test}): a reflection on one of these is not missing even though the game class has no such field.
     */
    public static final java.util.Set<String> REFLECTED_FIELD_STAND_INS = java.util.Set.of("legacy$serverResources", "capNBT", "tooltipFont",
            "blockRenderChecks", "locations", "STRUCTURE_FEATURES", "legacy$accessor", "toolClasses", "ister", "dataPackRegistries", "effects");

    /** A whole 1.16 SRG id ({@code field_202247_j}, {@code func_70071_h_}). */
    public static final Pattern SRG_ID = Pattern.compile("(?:func|field)_\\d+_[A-Za-z]+_?");

    /** The 1.16 Mojang name of an SRG id, its reflected stand-in name, or null when the table has none (not available: null too). */
    public String memberName(String srgId) {
        String standIn = REFLECTED_STAND_INS.get(srgId);
        return standIn != null ? standIn : members.get(srgId);
    }

    /** Field renames of the stages after 1.16.5's names: per stage, a 1.16.5-chain field name to the names its rows rename it to. */
    private volatile List<Map<String, Set<String>>> fieldRenames;

    /** The stages' field rename rows, for tests: {@code {name, newName}} pairs per stage in chain order. */
    void fieldRenames(List<Map<String, Set<String>>> renames) {
        fieldRenames = renames;
    }

    private List<Map<String, Set<String>>> fieldRenames() {
        List<Map<String, Set<String>>> r = fieldRenames;
        if (r != null) return r;
        List<Map<String, Set<String>>> out = new ArrayList<>();
        for (ForwardStage stage : ForwardStage.ALL) {
            // a stage in front of the jar's own version renames names the jar's strings never meet
            if (!ForwardStage.chainFrom(version).contains(stage)) { out.add(new HashMap<>()); continue; }
            Map<String, Set<String>> renames = new HashMap<>();
            byte[] table = stage.read("mc-members.tsv");
            if (table != null) {
                for (String l : new String(table, StandardCharsets.UTF_8).split("\\R")) {
                    if (l.isBlank() || l.startsWith("#")) continue;
                    String[] p = l.split("\t");
                    if (p.length >= 4 && p[2].startsWith(":") && !p[1].equals(p[3])) renames.computeIfAbsent(p[1], k -> new HashSet<>()).add(p[3]);
                }
            }
            out.add(renames);
        }
        fieldRenames = out;
        return out;
    }

    /** The 1.21.1 fields' names (McMembers1201), for tests. */
    private volatile Set<String> fieldNames1211;

    void fieldNames1211(Set<String> names) {
        fieldNames1211 = names;
    }

    /**
     * The name a Minecraft field of 1.16.5 name {@code name} has in 1.21.1, through the member renames of every later stage. The tables key a rename
     * by owner and a string has none, so the name moves only where it is certain: no 1.21.1 class has a field of the old name (none kept it), every
     * stage that renames that name renames it to one name, and the result is a 1.21.1 field. Otherwise the 1.16.5 name, as before.
     */
    String forwardField(String name) {
        Set<String> fields = fieldNames1211;
        if (fields == null) fieldNames1211 = fields = McMembers1201.allNames()[1];
        if (fields.isEmpty() || fields.contains(name)) return name;
        String n = name;
        for (Map<String, Set<String>> stage : fieldRenames()) {
            Set<String> to = stage.get(n);
            if (to == null) continue;
            if (to.size() != 1) return name;
            n = to.iterator().next();
        }
        return fields.contains(n) ? n : name;
    }

    private static final Pattern MEMBER_TOKEN = Pattern.compile("(?<![A-Za-z0-9_$])(?:func|field)_\\d+_[A-Za-z]+_*(?![A-Za-z0-9$])");

    /**
     * A string with its MCP class names and SRG ids renamed. A class name is found by the longest prefix of the token that names an MCP class (the rest,
     * {@code .func_70071_h_} or {@code ;}, follows unchanged), in the token's own separator: {@code net.minecraft.entity.Entity} stays dotted.
     */
    public String renameString(String s) {
        if (s.isEmpty()) return s;
        String out = s;
        if (s.contains("minecraft") || s.contains("mojang")) {
            Matcher m = CLASS_TOKEN.matcher(s);
            StringBuilder sb = null;
            int last = 0;
            while (m.find()) {
                String token = m.group();
                char sep = m.group(1) != null ? m.group(1).charAt(0) : m.group(2).charAt(0);
                String renamed = renameClassToken(token, sep);
                if (renamed == null) continue;
                if (sb == null) sb = new StringBuilder(s.length() + 16);
                sb.append(s, last, m.start()).append(renamed);
                last = m.end();
            }
            if (sb != null) out = sb.append(s, last, s.length()).toString();
        }
        if (out.contains("func_") || out.contains("field_")) {
            Matcher m = MEMBER_TOKEN.matcher(out);
            StringBuilder sb = null;
            int last = 0;
            while (m.find()) {
                String name = REFLECTED_STAND_INS.getOrDefault(m.group(), members.get(m.group()));
                if (name == null) continue;
                if (sb == null) sb = new StringBuilder(out.length());
                sb.append(out, last, m.start()).append(name);
                last = m.end();
            }
            if (sb != null) out = sb.append(out, last, out.length()).toString();
        }
        return out;
    }

    /** The token with the MCP class at its start renamed, or null when no prefix of it is an MCP class that Mojang names differently. */
    private String renameClassToken(String token, char sep) {
        int end = token.length();
        while (end > 0) {
            String candidate = token.substring(0, end);
            String mapped = className(sep == '.' ? candidate.replace('.', '/') : candidate);
            if (mapped != null) return (sep == '.' ? mapped.replace('/', '.') : mapped) + token.substring(end);
            // slashes: a dot starts the member after the class; dots: one package step shorter
            end = candidate.lastIndexOf('.');
        }
        return null;
    }

    /** The Mojang name of an MCP class (nested classes the table does not list follow their outer class), or null when the name is not MCP's. */
    String className(String name) {
        String m = classes.get(name);
        if (m != null) return m;
        int dollar = name.indexOf('$');
        if (dollar > 0) {
            String outer = classes.get(name.substring(0, dollar));
            if (outer != null) return outer + name.substring(dollar);
        }
        return null;
    }

    /**
     * The name of a conflicting id for the class {@code owner} (an MCP name): the row {@code id@owner}, else the first superclass that has one ({@link #superOf}); null
     * when the id has no owner rows or the owner cannot decide (the caller falls back to the bare id's first name).
     */
    String byOwner(String owner, String id) {
        for (int depth = 0; owner != null && depth < 32; depth++) {
            String m = members.get(id + org.kylebeep.legacyconnector.loader.mapping.SrgMojangTable.OWNER_KEY + owner);
            if (m != null) return m;
            java.util.function.Function<String, String> sup = superOf;
            owner = sup != null ? sup.apply(owner) : JAR_SUPERS.get() == null ? null : JAR_SUPERS.get().get(owner);
        }
        return null;
    }

    /** Superclass lookup (MCP names) for {@link #byOwner}; null: the owner must match the declaring class exactly. */
    volatile java.util.function.Function<String, String> superOf;

    /** The superclasses of the jar being renamed (its own classes only), per thread. */
    private static final ThreadLocal<Map<String, String>> JAR_SUPERS = new ThreadLocal<>();

    /** New names of a mod's own methods that would meet a renamed game method ({@link #ownNames}): {@code owner.name(desc)}, and {@code owner.name} for lambdas; per thread. */
    private static final ThreadLocal<Map<String, String>> OWN_NAMES = new ThreadLocal<>();

    /**
     * A mod class that overrides {@code func_73866_w_()} and has a method {@code init()} of its own holds two methods {@code init()V} once the id has Mojang's
     * name, and does not load ({@code ClassFormatError}). The mod's own method moves out of the way ({@code mod$init}), in that class, its subclasses and every
     * class of the jar it shares the method with (an interface that declares it, that interface's other implementations), so overriding and calls stay as they were.
     */
    Map<String, String> ownNames(Map<String, byte[]> classes) {
        record Methods(List<String> parents, Set<String> own) {}
        Map<String, Methods> jar = new HashMap<>();
        Map<String, Set<String>> clashes = new HashMap<>();   // "init()V" to the classes that have both methods
        for (byte[] data : classes.values()) {
            ClassReader r = new ClassReader(data);
            Set<String> own = new HashSet<>(), renamed = new HashSet<>();
            r.accept(new ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    String to = remapper.member(r.getClassName(), name);
                    if (to.equals(name)) own.add(name + descriptor);
                    else renamed.add(to + remapper.mapMethodDesc(descriptor));
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            List<String> parents = new ArrayList<>(List.of(r.getInterfaces()));
            if (r.getSuperName() != null) parents.add(r.getSuperName());
            jar.put(r.getClassName(), new Methods(parents, own));
            if (!renamed.isEmpty()) {
                for (String m : own) {
                    int paren = m.indexOf('(');
                    if (renamed.contains(m.substring(0, paren) + remapper.mapMethodDesc(m.substring(paren)))) clashes.computeIfAbsent(m, k -> new HashSet<>()).add(r.getClassName());
                }
            }
        }
        Map<String, String> out = new HashMap<>();
        clashes.forEach((method, in) -> {
            Set<String> family = new HashSet<>(in);
            for (int size = 0; size != family.size(); ) {
                size = family.size();
                jar.forEach((c, m) -> { if (m.parents.stream().anyMatch(family::contains)) family.add(c); });
                List<String> up = new ArrayList<>(family);
                Set<String> seen = new HashSet<>(up);
                for (int i = 0; i < up.size(); i++) {
                    Methods m = jar.get(up.get(i));
                    if (m == null) continue;
                    if (m.own.contains(method)) family.add(up.get(i));
                    for (String parent : m.parents) if (seen.add(parent)) up.add(parent);
                }
            }
            String name = method.substring(0, method.indexOf('('));
            for (String c : family) {
                out.put(c + "." + method, "mod$" + name);
                out.put(c + "." + name, "mod$" + name);
            }
        });
        return out;
    }

    private final class Names extends Remapper {
        @Override
        public String map(String internalName) {
            String m = className(internalName);
            return m != null ? m : internalName;
        }

        @Override
        public String mapMethodName(String owner, String name, String descriptor) {
            Map<String, String> own = OWN_NAMES.get();
            String moved = own == null || own.isEmpty() ? null : own.get(owner + "." + name + descriptor);
            return moved != null ? moved : member(owner, name);
        }

        @Override
        public String mapFieldName(String owner, String name, String descriptor) {
            return member(owner, name);
        }

        @Override
        public String mapInvokeDynamicMethodName(String name, String descriptor) {
            Map<String, String> own = OWN_NAMES.get();
            if (own != null && !own.isEmpty()) {
                org.objectweb.asm.Type made = org.objectweb.asm.Type.getReturnType(descriptor);   // a lambda's interface
                String moved = made.getSort() == org.objectweb.asm.Type.OBJECT ? own.get(made.getInternalName() + "." + name) : null;
                if (moved != null) return moved;
            }
            return member(name);
        }

        @Override
        public Object mapValue(Object value) {
            if (value instanceof String s) return renameString(s);
            return super.mapValue(value);
        }

        private String member(String name) {
            return member(null, name);
        }

        /** The Mojang name of an id; a conflicting id (one id, different names per declaring class, MCPConfig 1.14.4 and 1.15.2) by the call's owner and its superclasses. */
        private String member(String owner, String name) {
            if (name.length() > 6 && (name.startsWith("func_") || name.startsWith("field_"))) {
                String m = owner == null ? null : byOwner(owner, name);
                if (m == null) m = members.get(name);
                if (m != null) return m;
            }
            return name;
        }
    }
}
