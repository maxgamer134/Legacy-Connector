package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A field or method a mixin ADDS to a game class (no {@code @Shadow}, accessor, injector or overwrite) whose name and descriptor the 1.21.1 class, one of its
 * ancestors or, for a method that can be overridden, one of its subclasses has by now. In the mod's own version the name was free. Merged as written it takes
 * the game's place: a mixin of 1.15's {@code Block} keeps the block's {@code properties} in a private field, 1.21.1 has a protected field of that name in
 * {@code BlockBehaviour}, and the game's own {@code block.properties} then finds the mixin's private one ({@code IllegalAccessError} for the first block
 * state). An added method replaces or overrides the game's, or is overridden by a subclass's. Such a member gets a name of its own.
 *
 * <p>What means the member follows: references of the jar to it through the mixin or a mixin that extends it, and {@code @Shadow}, {@code @Accessor} and
 * {@code @Invoker} of the jar's other mixins on the same class. A method the mixin adds for an interface of the mod (a "duck" interface) is called through
 * that interface: the interface gets the new name as a default method that calls the old one, so its other implementors and the callers in other jars keep
 * working, and the jar's own calls take the new name.
 *
 * <p>A method the layer puts back on the target ({@code E} rows of {@code mixin-targets.tsv}: one Forge had to 1.20.1) counts as well when the mixin brings
 * its own copy of it, plain or {@code @Unique}. In the mod's own version the copy replaced Forge's and did the same; here it takes the put-back's place, which
 * the game asks for modern content too (a copy of the armor layer's {@code getArmorResource} named every modern armour's texture). It is taken for a copy
 * when the jar itself calls it; one that nothing in the jar calls can only be meant to replace the method, and so is an {@code @Overwrite}: both stay.
 *
 * <p>An override the mod meant is left alone. Its name tells: a member of the game carries its SRG id in a Forge jar, so a method with a plain name is the
 * mod's own, unless Forge itself added the method (it then sits in a NeoForge interface). A plain public method that only clashes with a name the source
 * version did not have is not decided (it may be one Forge patched in) and is reported. Reflection by name is not followed.
 */
final class MixinAddedMembers1201 {
    private static final String UNIQUE = "Lorg/spongepowered/asm/mixin/Unique;";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String ACCESSOR = "Lorg/spongepowered/asm/mixin/gen/Accessor;";
    private static final String INVOKER = "Lorg/spongepowered/asm/mixin/gen/Invoker;";
    private static final Pattern SRG_ID = Pattern.compile("(?:func|field|m|f)_\\d+_");
    /** More game classes than any one type has below it. */
    private static final int ALL = 1 << 20;

    /** The members of the jar's mixins as the jar names them: only there an SRG id tells the game's members from the mod's. */
    static final class RawNames {
        private record Srg(Set<Integer> fields, Set<Integer> methods, int fieldCount, int methodCount) {}

        /** mixin class to the places of its members with SRG names, in declaration order */
        private final Map<String, Srg> byPlace = new HashMap<>();
        /** mixin class to its members with SRG names, in their translated names */
        private final Map<String, Set<String>> srgMembers = new HashMap<>();
        /** Whether the jar's mixins use SRG names at all; a jar in Mojang's names tells nothing by a plain name. */
        private boolean srgNamed;

        /** Reads the jar's classes (internal name to bytes) before any renaming. */
        static RawNames of(Map<String, byte[]> classes) {
            RawNames out = new RawNames();
            for (var e : classes.entrySet()) {
                String text = new String(e.getValue(), java.nio.charset.StandardCharsets.ISO_8859_1);
                if (!text.contains("Lorg/spongepowered/asm/mixin/Mixin;")) continue;
                try {
                    out.read(e.getKey(), e.getValue());
                } catch (RuntimeException ex) {
                    continue; // reported where the class is read for translation
                }
                out.srgNamed |= SRG_ID.matcher(text).find();
            }
            return out;
        }

        private void read(String name, byte[] raw) {
            Set<Integer> fields = new HashSet<>(), methods = new HashSet<>();
            int[] at = new int[2];
            new ClassReader(raw).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public FieldVisitor visitField(int access, String n, String desc, String signature, Object value) {
                    if (SRG_ID.matcher(n).lookingAt()) fields.add(at[0]);
                    at[0]++;
                    return null;
                }

                @Override
                public MethodVisitor visitMethod(int access, String n, String desc, String signature, String[] exceptions) {
                    if (SRG_ID.matcher(n).lookingAt()) methods.add(at[1]);
                    at[1]++;
                    return null;
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES | ClassReader.SKIP_CODE);
            byPlace.put(name, new Srg(fields, methods, at[0], at[1]));
        }

        /** {@code node} is the class the jar calls {@code rawName}, its names translated and its members still in the jar's order. */
        void translated(String rawName, ClassNode node) {
            Srg s = byPlace.get(rawName);
            if (s == null || s.fieldCount != node.fields.size() || s.methodCount != node.methods.size()) return;
            Set<String> srg = new HashSet<>();
            for (int i : s.fields) srg.add(node.fields.get(i).name + ":" + node.fields.get(i).desc);
            for (int i : s.methods) srg.add(node.methods.get(i).name + node.methods.get(i).desc);
            srgMembers.put(node.name, srg);
        }

        boolean srgNamed() {
            return srgNamed;
        }

        /** Whether the member had an SRG name (it is the game's), or its class came through in a shape that does not tell. */
        boolean isGames(String mixin, String key) {
            Set<String> srg = srgMembers.get(mixin);
            return srg == null || srg.contains(key);
        }
    }

    private final Map<String, ClassNode> jar = new HashMap<>();
    private final Map<String, ClassNode> mixins = new LinkedHashMap<>();
    private final Mc1201Hierarchy h;
    private final RawNames raw;
    private final java.util.function.Supplier<Set<String>> gameNames;
    private Set<String> gameNameSet;
    private final Map<String, Map<String, String>> refmap;
    private final List<String> notes;
    /** class to member key to new name */
    private final Map<String, Map<String, String>> renamed = new TreeMap<>();
    /** interface of the jar to method key to the name of the added default method */
    private final Map<String, Map<String, String>> ducks = new TreeMap<>();

    private MixinAddedMembers1201(List<ClassNode> nodes, Mc1201Hierarchy h, RawNames raw, java.util.function.Supplier<Set<String>> gameNames,
            Map<String, Map<String, String>> refmap, List<String> notes) {
        for (ClassNode n : nodes) {
            jar.put(n.name, n);
            if (Mixin1201.isMixin(n) && !Mixin1201.targetsOf(n).isEmpty()) mixins.put(n.name, n);
        }
        this.h = h;
        this.raw = raw;
        this.gameNames = gameNames;
        this.refmap = refmap;
        this.notes = notes;
    }

    /**
     * {@code gameNames}: the method names the source version's game had (Mojang's); {@code refmap}: per mixin class what its refmap translates. Returns the
     * number of members renamed, one note each.
     */
    static int apply(List<ClassNode> nodes, Mc1201Hierarchy h, RawNames raw, java.util.function.Supplier<Set<String>> gameNames,
            Map<String, Map<String, String>> refmap, List<String> notes) {
        return new MixinAddedMembers1201(nodes, h, raw, gameNames, refmap, notes).run();
    }

    private int run() {
        for (ClassNode n : mixins.values()) {
            for (FieldNode f : n.fields) field(n, f);
            for (MethodNode m : n.methods) method(n, m);
        }
        if (renamed.isEmpty()) return 0;
        followShadows();
        references();
        int n = 0;
        for (var e : renamed.entrySet()) {
            ClassNode c = jar.get(e.getKey());
            for (FieldNode f : c.fields) {
                String to = e.getValue().get(f.name + ":" + f.desc);
                if (to != null) {
                    f.name = to;
                    n++;
                }
            }
            for (MethodNode m : c.methods) {
                String to = e.getValue().get(m.name + m.desc);
                if (to != null) {
                    m.name = to;
                    n++;
                }
            }
        }
        for (var e : ducks.entrySet()) for (var d : e.getValue().entrySet()) duckDefault(jar.get(e.getKey()), d.getKey(), d.getValue());
        return n;
    }

    // ---- which members

    private void field(ClassNode n, FieldNode f) {
        String key = f.name + ":" + f.desc;
        if ((f.access & Opcodes.ACC_SYNTHETIC) != 0 || has(f.visibleAnnotations, f.invisibleAnnotations, SHADOW) || raw.isGames(n.name, key)) return;
        String at = clash(n, key, false, true);
        if (at != null) rename(n, key, f.name + "$lc$" + simple(n.name), at);
    }

    private void method(ClassNode n, MethodNode m) {
        String key = m.name + m.desc;
        if (renamed.getOrDefault(n.name, Map.of()).containsKey(key) || !added(m) || raw.isGames(n.name, key)) return;
        boolean unique = has(m.visibleAnnotations, m.invisibleAnnotations, UNIQUE);
        if ((m.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) != 0) {
            // in a jar of Mojang's names a private copy of the target's own private method may be an overwrite without the annotation
            if (!unique && !raw.srgNamed() && targets(n).stream().anyMatch(t -> declares(t, key, true))) return;
            String at = clash(n, key, true, false);
            if (at == null) at = putBack(n, m, unique, false);
            if (at != null) rename(n, key, m.name + "$lc$" + simple(n.name), at);
            return;
        }
        String at = clash(n, key, true, true), copied = putBack(n, m, unique, true);
        if (at == null) at = copied;
        if (at == null) return;
        Set<String> interfaces = new LinkedHashSet<>();
        if (!jarInterfaces(n, interfaces)) {
            notes.add("Mixin " + n.name + ": its method " + key + " has the name of one of " + at + " and may belong to an interface of another mod; left as it is");
            return;
        }
        for (String i : interfaces) {
            // the implementation of an interface of the game or the JDK
            if (!jar.containsKey(i) && !Boolean.FALSE.equals(Mixin1201.targetChainHas(i, key, true, h))) return;
        }
        List<String> duck = interfaces.stream().filter(i -> jar.containsKey(i) && declaresMethod(jar.get(i), key)).toList();
        if (!unique) {
            // plain in a jar of SRG names: not an override of a method the source version's game had
            if (!raw.srgNamed()) return;
            if (duck.isEmpty() && copied == null && !isGameName(m.name)) {
                notes.add("Mixin " + n.name + ": its method " + key + " has the name of one of " + at + "; whether it means that one is not known, left as it is");
                return;
            }
        }
        if (duck.isEmpty()) {
            String root = root(n, key).name;
            String to = m.name + "$lc$" + simple(root);
            for (ClassNode o : mixins.values()) if (declaresAdded(o, key) && root(o, key).name.equals(root)) rename(o, key, to, at);
            return;
        }
        // every mixin of the jar that answers the interface takes the new name, whichever of their targets clashes: one may be the other's subclass
        String to = m.name + "$lc$" + simple(duck.get(0));
        for (String i : duck) ducks.computeIfAbsent(i, k -> new TreeMap<>()).put(key, to);
        for (ClassNode o : mixins.values()) {
            if (!declaresAdded(o, key)) continue;
            Set<String> theirs = new LinkedHashSet<>();
            jarInterfaces(o, theirs);
            if (theirs.stream().anyMatch(duck::contains)) rename(o, key, to, at);
        }
    }

    private boolean isGameName(String name) {
        if (gameNameSet == null) gameNameSet = gameNames.get();
        return gameNameSet.contains(name);
    }

    private void rename(ClassNode n, String key, String to, String at) {
        if (renamed.computeIfAbsent(n.name, k -> new TreeMap<>()).putIfAbsent(key, to) == null) {
            notes.add("Mixin " + n.name + ": the member " + key + " it adds has the name of one of " + at + " in 1.21.1; it is " + to + " now");
        }
    }

    private static boolean added(MethodNode m) {
        if ((m.access & (Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE)) != 0 || !SoftLink1201.addedByMixin(m)) return false;
        for (List<AnnotationNode> as : Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (as != null) for (AnnotationNode a : as) if (a.desc.contains("mixinextras")) return false;
        }
        return true;
    }

    private static boolean declaresAdded(ClassNode n, String key) {
        for (MethodNode m : n.methods) if ((m.name + m.desc).equals(key)) return (m.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) == 0 && added(m);
        return false;
    }

    private static boolean declaresMethod(ClassNode n, String key) {
        for (MethodNode m : n.methods) if ((m.name + m.desc).equals(key)) return (m.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) == 0;
        return false;
    }

    /** The top-most mixin above {@code n} (itself included) that adds the overridable method: overrides among mixins stay overrides. */
    private ClassNode root(ClassNode n, String key) {
        ClassNode top = n;
        Set<String> seen = new HashSet<>();
        for (ClassNode c = n; c != null && seen.add(c.name); c = mixins.get(c.superName)) if (declaresAdded(c, key)) top = c;
        return top;
    }

    /** Adds every interface of the mixin and of the mixins above it; false when one is neither the jar's, the game's nor the JDK's. */
    private boolean jarInterfaces(ClassNode n, Set<String> out) {
        boolean known = true;
        List<String> todo = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ClassNode c = n; c != null && seen.add(c.name); c = mixins.get(c.superName)) if (c.interfaces != null) todo.addAll(c.interfaces);
        while (!todo.isEmpty()) {
            String i = todo.remove(todo.size() - 1);
            if (!out.add(i)) continue;
            ClassNode c = jar.get(i);
            if (c != null) todo.addAll(c.interfaces);
            else if (!i.startsWith("java/") && !h.isMinecraft(i)) known = false;
        }
        return known;
    }

    /** The mixin's targets among the game's classes, with the stand-ins aside: their members are the layer's. */
    private static List<String> targets(ClassNode n) {
        return Mixin1201.targetsOf(n).stream().filter(McMembers1201::hasClass).toList();
    }

    private static boolean declares(String type, String key, boolean method) {
        McMembers1201.Members mm = McMembers1201.get(type);
        return mm != null && (method ? mm.methods() : mm.fields()).contains(key);
    }

    /**
     * The game class whose member the added one clashes with, or null: the target, a game class above it, or ({@code below}) one below it. A method of a
     * NeoForge interface is none: Forge had it as well, so the mod's method of that name is the override it wrote, unless it is {@code @Unique}.
     */
    private String clash(ClassNode n, String key, boolean method, boolean below) {
        for (String target : targets(n)) {
            if (declares(target, key, method)) return target;
            for (String s : Mc1201Hierarchy.minecraftSupersOf(target)) {
                if (declares(s, key, method)) {
                    if (method && s.startsWith("net/neoforged/") && !isUnique(n, key)) return null;
                    return s;
                }
            }
            if (!below) continue;
            Set<String> subs = Mc1201Hierarchy.minecraftSubtypes(target, ALL);
            if (subs != null) for (String s : subs) if (declares(s, key, method)) return s;
        }
        return null;
    }

    /**
     * The game class on which the layer puts back the method the mixin brings its own copy of, or null. A {@code @Unique} one is the mod's own also when the
     * put-back is on a class above or ({@code below}) below the target; a plain one only on the target itself, when the jar calls it.
     */
    private String putBack(ClassNode n, MethodNode m, boolean unique, boolean below) {
        if (!unique && !raw.srgNamed()) return null;
        for (String target : targets(n)) {
            if (isPutBack(target, m) && (unique || !TargetRemap.emulatedOverride(target, m.name, m.desc) && called(n, m))) return target;
            if (!unique) continue;
            for (String s : Mc1201Hierarchy.minecraftSupersOf(target)) if (isPutBack(s, m)) return s;
            Set<String> subs = below ? Mc1201Hierarchy.minecraftSubtypes(target, ALL) : null;
            if (subs != null) for (String s : subs) if (isPutBack(s, m)) return s;
        }
        return null;
    }

    private static boolean isPutBack(String type, MethodNode m) {
        return TargetRemap.emulated(type, m.name).contains(m.desc);
    }

    /** Whether the jar calls the mixin's method (other than from itself): through the mixin or one that extends it, or through an interface of the jar. */
    private boolean called(ClassNode n, MethodNode added) {
        String key = added.name + added.desc;
        Set<String> interfaces = new LinkedHashSet<>();
        jarInterfaces(n, interfaces);
        for (String i : interfaces) if (jar.containsKey(i) && declaresMethod(jar.get(i), key)) return true;
        for (ClassNode c : mixins.values()) {
            if (!extendsOrIs(c, n)) continue;
            for (MethodNode m : c.methods) {
                if (m == added || m.instructions == null) continue;
                for (AbstractInsnNode in : m.instructions) {
                    if (in instanceof MethodInsnNode i && (i.name + i.desc).equals(key) && extendsOrIs(mixins.get(i.owner), n)) return true;
                    if (!(in instanceof InvokeDynamicInsnNode d) || d.bsmArgs == null) continue;
                    for (Object a : d.bsmArgs) if (a instanceof Handle x && (x.getName() + x.getDesc()).equals(key) && extendsOrIs(mixins.get(x.getOwner()), n)) return true;
                }
            }
        }
        return false;
    }

    private boolean extendsOrIs(ClassNode c, ClassNode n) {
        Set<String> seen = new HashSet<>();
        for (; c != null && seen.add(c.name); c = mixins.get(c.superName)) if (c == n) return true;
        return false;
    }

    private static boolean isUnique(ClassNode n, String key) {
        for (MethodNode m : n.methods) if ((m.name + m.desc).equals(key)) return has(m.visibleAnnotations, m.invisibleAnnotations, UNIQUE);
        return false;
    }

    // ---- what means them

    /** {@code @Shadow}s, accessors and invokers of other mixins on the same class (or one below it) that name an added member. */
    private void followShadows() {
        Map<String, Map<String, String>> first = new LinkedHashMap<>();
        renamed.forEach((k, v) -> first.put(k, Map.copyOf(v)));
        for (ClassNode other : mixins.values()) {
            for (var e : first.entrySet()) {
                if (e.getKey().equals(other.name) || !meets(targets(jar.get(e.getKey())), targets(other))) continue;
                for (FieldNode f : other.fields) {
                    String key = f.name + ":" + f.desc;
                    String to = e.getValue().get(key);
                    if (to != null && has(f.visibleAnnotations, f.invisibleAnnotations, SHADOW) && !raw.isGames(other.name, key)) rename(other, key, to, e.getKey());
                }
                for (MethodNode m : other.methods) {
                    String key = m.name + m.desc;
                    String to = e.getValue().get(key);
                    if (to != null && has(m.visibleAnnotations, m.invisibleAnnotations, SHADOW) && !raw.isGames(other.name, key)) rename(other, key, to, e.getKey());
                    accessor(other, m, e.getValue());
                }
            }
        }
    }

    private void accessor(ClassNode n, MethodNode m, Map<String, String> names) {
        AnnotationNode a = find(m, ACCESSOR), i = a == null ? find(m, INVOKER) : null;
        if (a == null && i == null) return;
        AnnotationNode an = a != null ? a : i;
        String value = null;
        for (int k = 0; an.values != null && k + 1 < an.values.size(); k += 2) if ("value".equals(an.values.get(k))) value = String.valueOf(an.values.get(k + 1));
        if (value == null || value.isEmpty()) value = implied(m.name, a != null ? List.of("get", "set", "is") : List.of("call", "invoke"));
        // a name the refmap translates is the game's member
        if (value == null || refmap.getOrDefault(n.name, Map.of()).containsKey(value)) return;
        Type[] args = Type.getArgumentTypes(m.desc);
        String key = a == null ? value + m.desc : value + ":" + (args.length == 0 ? Type.getReturnType(m.desc) : args[args.length - 1]).getDescriptor();
        String to = names.get(key);
        if (to == null) return;
        an.values = new ArrayList<>(List.of("value", to));
        notes.add("Mixin " + n.name + ": " + m.name + " reaches the renamed member " + to);
    }

    private static String implied(String method, List<String> prefixes) {
        for (String p : prefixes) {
            if (method.length() > p.length() && method.startsWith(p)) {
                String rest = method.substring(p.length());
                return rest.toUpperCase(java.util.Locale.ROOT).equals(rest) ? rest : Character.toLowerCase(rest.charAt(0)) + rest.substring(1);
            }
        }
        return null;
    }

    private static boolean meets(List<String> targets, List<String> others) {
        for (String o : others) {
            if (targets.contains(o)) return true;
            List<String> up = Mc1201Hierarchy.minecraftSupersOf(o);
            for (String t : targets) if (up.contains(t)) return true;
        }
        return false;
    }

    private void references() {
        for (ClassNode c : jar.values()) {
            for (MethodNode m : c.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode in : m.instructions) {
                    if (in instanceof FieldInsnNode f) {
                        String to = newName(f.owner, f.name + ":" + f.desc);
                        if (to != null) f.name = to;
                    } else if (in instanceof MethodInsnNode i) {
                        // I.super.m() asks for the interface's own body
                        if (i.getOpcode() == Opcodes.INVOKESPECIAL && i.itf && !mixins.containsKey(i.owner)) continue;
                        String to = newName(i.owner, i.name + i.desc);
                        if (to != null) i.name = to;
                    } else if (in instanceof InvokeDynamicInsnNode d && d.bsmArgs != null) {
                        for (int k = 0; k < d.bsmArgs.length; k++) {
                            if (!(d.bsmArgs[k] instanceof Handle x)) continue;
                            String to = newName(x.getOwner(), x.getTag() <= Opcodes.H_PUTSTATIC ? x.getName() + ":" + x.getDesc() : x.getName() + x.getDesc());
                            if (to != null) d.bsmArgs[k] = new Handle(x.getTag(), x.getOwner(), to, x.getDesc(), x.isInterface());
                        }
                    }
                }
            }
        }
    }

    /** The new name of what {@code owner.key} resolves to in the jar's classes; null when it is not renamed. */
    private String newName(String owner, String key) {
        Set<String> seen = new HashSet<>();
        for (ClassNode c = mixins.get(owner); c != null && seen.add(c.name); c = mixins.get(c.superName)) {
            String to = renamed.getOrDefault(c.name, Map.of()).get(key);
            if (to != null) return to;
            for (FieldNode f : c.fields) if ((f.name + ":" + f.desc).equals(key)) return null;
            for (MethodNode m : c.methods) if ((m.name + m.desc).equals(key)) return null;
        }
        if (ducks.isEmpty()) return null;
        List<String> todo = new ArrayList<>(List.of(owner));
        Set<String> met = new HashSet<>();
        while (!todo.isEmpty()) {
            ClassNode c = jar.get(todo.remove(0));
            if (c == null || !met.add(c.name) || (c.access & Opcodes.ACC_INTERFACE) == 0) continue;
            String to = ducks.getOrDefault(c.name, Map.of()).get(key);
            if (to != null) return to;
            todo.addAll(c.interfaces);
        }
        return null;
    }

    /** {@code default R to(args) { return this.old(args); }} */
    private static void duckDefault(ClassNode i, String key, String to) {
        String name = key.substring(0, key.indexOf('(')), desc = key.substring(key.indexOf('('));
        if (declaresMethod(i, to + desc)) return;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, to, desc, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        int slot = 1;
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, i.name, name, desc, true));
        Type r = Type.getReturnType(desc);
        m.instructions.add(new InsnNode(r.getOpcode(Opcodes.IRETURN)));
        m.maxLocals = slot;
        m.maxStack = Math.max(slot, r.getSize());
        i.methods.add(m);
    }

    private static String simple(String name) {
        return name.substring(name.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9_]", "_");
    }

    private static AnnotationNode find(MethodNode m, String desc) {
        AnnotationNode a = Mixin1201.find(m.visibleAnnotations, desc);
        return a != null ? a : Mixin1201.find(m.invisibleAnnotations, desc);
    }

    private static boolean has(List<AnnotationNode> visible, List<AnnotationNode> invisible, String desc) {
        return Mixin1201.find(visible, desc) != null || Mixin1201.find(invisible, desc) != null;
    }

    /** The method names a source version's game had, from its name tables. */
    @SafeVarargs
    static Set<String> names(Map<String, String>... tables) {
        Set<String> out = new HashSet<>();
        for (Map<String, String> t : tables) if (t != null) for (String v : t.values()) out.add(v.indexOf('(') < 0 ? v : v.substring(0, v.indexOf('(')));
        return out;
    }
}
