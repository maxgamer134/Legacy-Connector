package org.kylepitcock.legacyconnector.loader.transform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;
import org.kylepitcock.legacyconnector.loader.transform.mixin1201.Refmaps;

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

    /** True when the build carries the tables (a jar built without them cannot host 1.16.5 mods). */
    public boolean available() {
        return !classes.isEmpty() && !members.isEmpty();
    }

    private static Map<String, String> read(String resource) {
        Map<String, String> map = new HashMap<>(resource.equals(MEMBERS) ? 64_000 : 8_000);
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
        reader.accept(new ClassRemapper(writer, remapper), 0);
        return writer.toByteArray();
    }

    /**
     * The jar's classes and resources renamed in place: every class, mixin refmaps ({@code *.json} with a {@code mappings} block), access transformers
     * ({@code META-INF/accesstransformer.cfg}) and JavaScript coremods ({@code *.js}); then the mixin annotation strings take their refmap values
     * ({@link #applyRefmaps}). Returns the number of files the renaming changed.
     */
    public int renameJar(Map<String, byte[]> classes, Map<String, byte[]> resources) {
        int changed = 0;
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            byte[] renamed = renameClass(e.getValue());
            if (!java.util.Arrays.equals(renamed, e.getValue())) changed++;
            e.setValue(renamed);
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
        String v = refmap.get(s);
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

    private final class Names extends Remapper {
        @Override
        public String map(String internalName) {
            String m = className(internalName);
            return m != null ? m : internalName;
        }

        @Override
        public String mapMethodName(String owner, String name, String descriptor) {
            return member(name);
        }

        @Override
        public String mapFieldName(String owner, String name, String descriptor) {
            return member(name);
        }

        @Override
        public String mapInvokeDynamicMethodName(String name, String descriptor) {
            return member(name);
        }

        @Override
        public Object mapValue(Object value) {
            if (value instanceof String s) return renameString(s);
            return super.mapValue(value);
        }

        private String member(String name) {
            if (name.length() > 6 && (name.startsWith("func_") || name.startsWith("field_"))) {
                String m = members.get(name);
                if (m != null) return m;
            }
            return name;
        }
    }
}
