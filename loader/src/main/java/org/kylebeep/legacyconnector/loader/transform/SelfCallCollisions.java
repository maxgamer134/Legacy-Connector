package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A mod class that declares a method under a readable name ({@code write(PacketBuffer)}) and calls an inherited game method through its SRG id
 * ({@code func_148840_b(PacketBuffer)}, Mojang's {@code write}) meant two different methods on Forge, which ran with SRG ids. Renaming the id to the
 * Mojang name makes them one: the call reaches the mod's own method (it calls itself, a StackOverflowError) and the game's callers of the vanilla
 * method dispatch to the mod's. The mod's own method is renamed instead ({@link #SUFFIX}), with every jar class that overrides it and every reference the
 * jar makes to it (calls, method handles), so the SRG call still reaches the game's method after its rename. Same rule as the 1.7.10 path's
 * {@code LegacyRemapper.preventInheritedCallCollisions}; run on the jar's classes before its SRG ids are renamed.
 * <p>
 * The class need not call the game's method itself: a text field with its own {@code setCursorPosition(int)} that calls the game's {@code moveCursorTo} came
 * back to itself through the game, and a mob's own {@code getScale()} sized the mob for the game. {@link OldGameMethods} tells such a method from an override:
 * the game's method had an SRG id, which the reobfuscation would have given an override, or came with a later version (a settings list of 1.20.1 with a
 * {@code setHeight(int)} of its own, which 1.21.1's list calls). A jar that names the game's methods as Mojang does (more such methods
 * than SRG ids) is left alone, and so is a name that Forge itself declares.
 * <p>
 * Only concrete methods are separated: one that still has the Mojang name in a production jar was not an override of the game method when the mod was
 * built (the reobfuscation would have given it the SRG id). A family with an abstract declaration is separated too when every class of the jar that has it
 * gets it from a method of the jar (a routing node's interface {@code getBlockPos()} whose tiles all answer {@code getPos()}). It keeps its name when one
 * does not (a mod interface that a game class implements by name, as in a mod built with Mojang's names: the Mojang rename makes the game method its
 * implementation again). A lambda that implements the interface follows the rename. So does a method that also implements a type outside the jar and the game (a JDK or library interface that declares the same name and descriptor): renaming it there would
 * break that contract. A library in the mod set is asked whether it declares one, an absent one is taken to. Kept ones are reported ({@link #publish}: what a scan tells the others).
 * <p>
 * Across the mod set: each jar's peer scan runs the pass too and publishes what it renamed on the class's {@link ClassInfo#selfCallRenamed}. Another
 * jar's references to such a method (an add-on calling its base mod's packet's {@code write}) and its own overrides of it follow the rename; the peer
 * lookups behind that are recorded questions of the per-jar cache ({@link TranslationDeps}), so a change of the other jar re-translates this one.
 * The mixins of the jar and of the set's other jars follow too: selectors, points, shadows, overwrites and invokers that name a renamed method of a class
 * they target ({@link MixinsOfRenamed}).
 * String constants that name a renamed method (reflection by name) are not renamed; they are reported ({@link Result#reflected}).
 */
public final class SelfCallCollisions {
    /** Appended to the mod's own method name (the 1.7.10 path's suffix too). */
    public static final String SUFFIX = "$mod";

    private SelfCallCollisions() {}

    /** Once every jar is translated. */
    public static void releaseCaches() {
        OldGameMethods.releaseCaches();
    }

    /**
     * What the pass did: methods renamed ({@code owner.name+desc}, their original names; with those that follow a peer jar's rename), those kept because
     * a type outside the jar may declare them (of those, {@code undecided}: only types of other jars may, by the method's key; the set knows them), and string constants naming a renamed method ({@code class: name}: reflection by name finds the game's).
     */
    public record Result(Set<String> renamed, Set<String> kept, Set<String> reflected, Map<String, Set<String>> undecided, Map<String, Set<String>> below,
            Set<String> absent) {
        public boolean isEmpty() {
            return renamed.isEmpty() && kept.isEmpty();
        }

        /** The methods renamed in {@code owner} ({@code name+desc}, original names), for its {@link ClassInfo#selfCallRenamed}. */
        public Set<String> renamedIn(String owner) {
            Set<String> out = new HashSet<>();
            // an internal class name has no dot: the key's first dot ends the owner
            for (String k : renamed) if (k.substring(0, k.indexOf('.')).equals(owner)) out.add(k.substring(k.indexOf('.') + 1));
            return out;
        }

        /** The undecided methods of {@code owner}, for its {@link ClassInfo#selfCallUndecided}. */
        public Map<String, Set<String>> undecidedIn(String owner) {
            return in(undecided, owner);
        }

        private static Map<String, Set<String>> in(Map<String, Set<String>> all, String owner) {
            Map<String, Set<String>> out = new HashMap<>();
            for (var e : all.entrySet()) {
                int dot = e.getKey().indexOf('.');
                // in a fixed order: the text of the map is part of the cache key
                if (e.getKey().substring(0, dot).equals(owner)) out.put(e.getKey().substring(dot + 1), new java.util.TreeSet<>(e.getValue()));
            }
            return out;
        }
    }

    private static final Result NONE = new Result(Set.of(), Set.of(), Set.of(), Map.of(), Map.of(), Set.of());

    /**
     * What the scan of a jar tells the other jars of the set about one of its classes.
     *
     * @param data   the class as the jar has it
     * @param result the pass over the jar without a set
     */
    static void publish(ClassInfo info, byte[] data, Result result, Function<String, String> srgName, OldGameMethods game) {
        ClassReader reader = new ClassReader(data);
        String owner = reader.getClassName();
        info.selfCallRenamed.addAll(result.renamedIn(owner));
        info.selfCallUndecided.putAll(result.undecidedIn(owner));
        info.selfCallBelow.putAll(Result.in(result.below(), owner));
        if (game == null) return;
        info.selfCallGame = game.version();
        reader.accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                boolean instance = (access & (org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_PRIVATE)) == 0 && !name.startsWith("<");
                if (instance && game.knows(name)) info.selfCallDeclares.add(name);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    /** {@link #apply(Map, Function, Predicate, Function)} without a mod set (the jar alone). */
    public static Result apply(Map<String, byte[]> classes, Function<String, String> srgName, Predicate<String> gameType) {
        return apply(classes, srgName, gameType, null);
    }

    /**
     * @param classes  the jar's classes by internal name, renamed in place where a collision is found
     * @param srgName  the Mojang name of an SRG method id, or null when {@code name} is not one
     * @param gameType a class of the game or its loader (the side that has SRG ids); never renamed, never a reason to keep, never asked of the set
     * @param peers    the classes of the other jars of the set by name (null: none), with what their own pass renamed
     */
    public static Result apply(Map<String, byte[]> classes, Function<String, String> srgName, Predicate<String> gameType, Function<String, ClassInfo> peers) {
        return apply(classes, srgName, gameType, peers, null);
    }

    /** @param game what the game of the jar's version declared (null: only methods the jar calls through an SRG id are found) */
    static Result apply(Map<String, byte[]> classes, Function<String, String> srgName, Predicate<String> gameType, Function<String, ClassInfo> peers,
            OldGameMethods game) {
        return apply(classes, srgName, gameType, peers, game, Map::of);
    }

    /** @param refmaps the jar's refmap texts ({@link org.kylebeep.legacyconnector.loader.transform.mixin1201.Refmaps#parseNames}), asked only when a mixin is concerned */
    static Result apply(Map<String, byte[]> classes, Function<String, String> srgName, Predicate<String> gameType, Function<String, ClassInfo> peers,
            OldGameMethods game, java.util.function.Supplier<Map<String, Map<String, String>>> refmaps) {
        Map<String, ClassNode> nodes = new HashMap<>();
        for (var e : classes.entrySet()) {
            // only the structure of a class without SRG ids or lambdas is needed, unless the set may have renamed something it calls
            boolean code = peers != null || mentionsSrg(e.getValue()) || contains(e.getValue(), "LambdaMetafactory");
            ClassNode n = new ClassNode();
            try {
                new ClassReader(e.getValue()).accept(n, (code ? 0 : ClassReader.SKIP_CODE) | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            } catch (RuntimeException ex) {
                continue;
            }
            nodes.put(e.getKey(), n);
        }
        Index index = new Index(nodes);
        PeerRenames peerRenames = new PeerRenames(peers, nodes, gameType, game);

        // 1. a call through an SRG id whose Mojang name the receiver's jar class (or a jar ancestor) declares itself, with the same descriptor
        Set<String> found = new LinkedHashSet<>();
        for (ClassNode n : nodes.values()) {
            for (MethodNode m : n.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (!(insn instanceof MethodInsnNode call) || !nodes.containsKey(call.owner)) continue;
                    String mojang = srgName.apply(call.name);
                    if (mojang == null || mojang.equals(call.name)) continue;
                    String declarer = index.declarer(call.owner, mojang, call.desc);
                    if (declarer != null) found.add(declarer + "." + mojang + call.desc);
                }
            }
        }

        // those whose game class, if any, is above another jar's class: the types to ask the set about
        Map<String, String> below = new java.util.LinkedHashMap<>();
        // 1b. a method of the mod's own that would override a game method once that one's id is renamed, whoever calls it
        if (game != null) {
            Set<String> unintended = unintendedOverrides(nodes, index, srgName, gameType, game, below);
            // counted alike with and without the set, so that a jar and those that call it come to the same answer
            if (unintended.size() + below.size() > 0 && srgIds(classes.values(), srgName, unintended.size() + below.size())) found.addAll(unintended);
            else below.clear();
            if (peers != null) below.forEach((key, types) -> {
                int paren = key.indexOf('(');
                if (peerRenames.collides(types, key.substring(key.indexOf('.') + 1, paren), key.substring(paren))) found.add(key);
            });
        }

        // 2. each one with the jar's other declarations of the same method (ancestors and subclasses); kept whole when a type outside may declare it
        Set<String> renamed = new LinkedHashSet<>();
        Set<String> kept = new LinkedHashSet<>();
        Map<String, Set<String>> undecided = new HashMap<>();
        Set<String> absent = new LinkedHashSet<>();
        for (String key : found) {
            if (renamed.contains(key)) continue;
            int dot = key.indexOf('.');
            int paren = key.indexOf('(');
            String owner = key.substring(0, dot);
            String name = key.substring(dot + 1, paren);
            String desc = key.substring(paren);
            // a static method overrides and implements nothing: it is the mod's own, renamed alone (no family, nothing outside can declare it for it)
            if (index.isStatic(owner, name, desc)) {
                renamed.add(key);
                continue;
            }
            Family f = Family.of(index, owner, name, desc, gameType, game);
            // a type of another jar: asked of the set, or left to who knows the set
            boolean keep = f.outside || !peerRenames.noneDeclares(f.libraries, name, desc);
            if (keep && !f.outside && peers != null) for (String l : peerRenames.unknown(f.libraries)) absent.add(owner + "." + name + desc + " (" + l + ")");
            for (String member : f.members) {
                (keep ? kept : renamed).add(member + "." + name + desc);
                if (keep && !f.outside) undecided.put(member + "." + name + desc, f.libraries);
            }
        }
        // without a set: what a jar that knows it decides, unless it is decided already
        Map<String, Set<String>> publishedBelow = new HashMap<>();
        if (peers == null) for (var e : below.entrySet()) {
            String key = e.getKey();
            int dot = key.indexOf('.');
            int paren = key.indexOf('(');
            String name = key.substring(dot + 1, paren);
            String desc = key.substring(paren);
            Family f = Family.of(index, key.substring(0, dot), name, desc, gameType, game);
            if (f.outside) continue;
            for (String c : f.members) {
                String member = c + "." + name + desc;
                if (renamed.contains(member) || kept.contains(member)) continue;
                undecided.put(member, f.libraries);
                publishedBelow.computeIfAbsent(member, k -> new java.util.TreeSet<>()).add(e.getValue());
            }
        }

        // 2b. the jar's own overrides of a method another jar of the set renamed (a subclass of the base mod's packet): they follow it, as a subclass
        // in that jar would. So does an interface of this jar that such a subclass implements with the inherited method
        if (peers != null) {
            for (ClassNode n : nodes.values()) {
                Set<String> inherited = peerRenames.inherited(n.name);
                if (inherited.isEmpty()) continue;
                for (String above : index.ownTypes(n.name)) for (MethodNode m : nodes.get(above).methods) {
                    if (!inherited.contains(m.name + m.desc) || renamed.contains(above + "." + m.name + m.desc)) continue;
                    for (String member : index.wholeFamily(Set.of(above), m.name, m.desc)) renamed.add(member + "." + m.name + m.desc);
                }
            }
        }

        // 2c. the mixins of a class with a renamed method: their shadows and overwrites of it are the same method
        MixinsOfRenamed mixins = new MixinsOfRenamed(nodes, renamed, peerRenames, srgName, refmaps);
        renamed.addAll(mixins.members());

        // 3. the declarations and the jar's references to them renamed (references to a peer's renamed method too)
        Remapper remapper = new Remapper() {
            @Override
            public String mapMethodName(String owner, String name, String descriptor) {
                if (owner == null || owner.startsWith("[")) return name;
                if (nodes.containsKey(owner)) {
                    String declarer = index.declarer(owner, name, descriptor);
                    if (declarer != null) return renamed.contains(declarer + "." + name + descriptor) ? name + SUFFIX : name;
                }
                return peerRenames.inherits(owner, name, descriptor) ? name + SUFFIX : name;
            }

            /** A lambda names the one abstract method of the interface it implements. */
            @Override
            public String mapInvokeDynamicMethodName(String name, String descriptor) {
                Type type = Type.getReturnType(descriptor);
                if (type.getSort() != Type.OBJECT) return name;
                return index.renamesNamed(type.getInternalName(), name, renamed) || peerRenames.inheritsNamed(type.getInternalName(), name) ? name + SUFFIX : name;
            }
        };
        Set<String> touched = new HashSet<>();
        for (String key : renamed) touched.add(key.substring(0, key.indexOf('.')));
        touched.addAll(mixins.classes());
        if (peers != null) for (ClassNode n : nodes.values()) if (peerRenames.referencedBy(n)) touched.add(n.name);
        if (touched.isEmpty() && kept.isEmpty() && undecided.isEmpty()) return NONE;
        Set<String> names = new HashSet<>();
        for (String key : renamed) names.add(key.substring(key.indexOf('.') + 1, key.indexOf('(')));
        names.addAll(peerRenames.names());
        for (var e : classes.entrySet()) {
            byte[] data = e.getValue();
            if (!touched.contains(e.getKey()) && !mentionsAnyName(data, names)) continue;
            try {
                ClassReader reader = new ClassReader(data);
                ClassWriter writer = new ClassWriter(0);
                reader.accept(new ClassRemapper(writer, remapper), 0);
                e.setValue(mixins.follow(e.getKey(), writer.toByteArray()));
            } catch (RuntimeException ex) {
                // an unreadable class is reported where it is translated
            }
        }

        // 4. strings that name a renamed method: reflection by name would now find the game's method (reported, not changed)
        Set<String> reflected = new LinkedHashSet<>();
        for (var e : classes.entrySet()) {
            if (!mentionsAnyName(e.getValue(), names)) continue;
            ClassNode n = new ClassNode();
            try {
                new ClassReader(e.getValue()).accept(n, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            } catch (RuntimeException ex) {
                continue;
            }
            for (MethodNode m : n.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof String str && names.contains(str)) reflected.add(n.name + ": " + str);
                }
            }
        }
        return new Result(Set.copyOf(renamed), Set.copyOf(kept), Set.copyOf(reflected), Map.copyOf(undecided), Map.copyOf(publishedBelow), Set.copyOf(absent));
    }

    /**
     * The jar's declarations of one method.
     *
     * @param outside   a type of the JDK or Forge may declare it too, or a game class fills it: it keeps its name
     * @param libraries the types of other jars above it
     */
    private record Family(Set<String> members, boolean outside, Set<String> libraries) {
        static Family of(Index index, String owner, String name, String desc, Predicate<String> gameType, OldGameMethods game) {
            Set<String> family = index.wholeFamily(Set.of(owner), name, desc);
            // an abstract declaration an interface leaves to the game class (a mod built with Mojang's names: the Mojang rename makes the game method its
            // implementation again) is not a second method of the mod's: kept, as every member of a family with one
            boolean outside = false;
            if (family.stream().anyMatch(c -> index.isAbstract(c, name, desc))) {
                Set<String> filled = index.filledFamily(family, name, desc);
                outside = filled == null;
                if (!outside) family = filled;
            }
            Set<String> libraries = new HashSet<>();
            // a class that only inherits the method may owe it to a type outside too
            for (String member : index.under(family)) {
                for (String a : index.outsideAncestors(member)) {
                    if (a.equals("java/lang/Object") || gameType.test(a) && !(game != null && OldGameMethods.forgeDeclares(a, name, desc))) continue;
                    if (!gameType.test(a) && !a.startsWith("java/") && !a.startsWith("javax/")) {
                        libraries.add(a);
                        continue;
                    }
                    if (!gameType.test(a) && !jdkDeclares(a, name, desc, true)) continue;
                    outside = true;
                }
            }
            return new Family(family, outside, libraries);
        }
    }

    /**
     * The jar's instance methods ({@code owner.name+desc}) that a game class above theirs has today and that were the mod's own in the old game: the class had
     * the method under an SRG id, or did not have it yet.
     *
     * @param below gets those that only the set can answer, as {@link ClassInfo#selfCallBelow} has them
     */
    private static Set<String> unintendedOverrides(Map<String, ClassNode> nodes, Index index, Function<String, String> srgName, Predicate<String> gameType,
            OldGameMethods game, Map<String, String> below) {
        Set<String> out = new LinkedHashSet<>();
        for (ClassNode n : nodes.values()) {
            // a mixin's methods are added to its target under the names it gives them
            if (isMixin(n)) continue;
            List<String> above = null, outside = null;
            for (MethodNode m : n.methods) {
                if (m.name.startsWith("<") || (m.access & (org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_PRIVATE)) != 0
                        || srgName.apply(m.name) != null) continue;
                if (!game.knows(m.name, m.desc)) continue;
                if (above == null) {
                    outside = index.outsideAncestors(n.name).stream().filter(a -> !a.startsWith("java/") && !a.startsWith("javax/")).sorted().toList();
                    above = outside.stream().filter(gameType).toList();
                }
                String key = n.name + "." + m.name + m.desc;
                boolean own = false;
                for (String a : above) own |= game.hadId(a, m.name, m.desc);
                if (own) out.add(key);
                else if (above.size() < outside.size()) below.put(key, (narrowed(n, m, nodes, srgName) ? "!" : "") + String.join(",", outside));
                else if (game.isNew(above, m.name, m.desc) && !narrowed(n, m, nodes, srgName)) out.add(key);
            }
        }
        return out;
    }

    /**
     * True when the method overrides a game method with a narrower result ({@code LivingEntity getControllingPassenger()} of 1.19.2, whose game method answered
     * an {@code Entity}): the compiler left a bridge under the SRG id beside it, in the class or in the one of the jar above that has the method first.
     */
    private static boolean narrowed(ClassNode n, MethodNode m, Map<String, ClassNode> nodes, Function<String, String> srgName) {
        String arguments = m.desc.substring(0, m.desc.indexOf(')') + 1);
        Set<String> seen = new HashSet<>();
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(List.of(n.name));
        while (!todo.isEmpty()) {
            ClassNode c = nodes.get(todo.pop());
            if (c == null || !seen.add(c.name)) continue;
            for (MethodNode b : c.methods) {
                if ((b.access & org.objectweb.asm.Opcodes.ACC_BRIDGE) != 0 && b.desc.startsWith(arguments) && m.name.equals(srgName.apply(b.name))) return true;
            }
            if (c.superName != null) todo.add(c.superName);
            todo.addAll(c.interfaces);
        }
        return false;
    }

    private static boolean isMixin(ClassNode n) {
        return n.invisibleAnnotations != null && n.invisibleAnnotations.stream().anyMatch(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;"));
    }

    /** True when the classes name more than {@code least} different SRG method ids. */
    private static boolean srgIds(java.util.Collection<byte[]> classes, Function<String, String> srgName, int least) {
        Set<String> ids = new HashSet<>();
        for (byte[] data : classes) {
            if (!mentionsSrg(data)) continue;
            try {
                ClassReader r = new ClassReader(data);
                for (int i = 1; i < r.getItemCount(); i++) {
                    int at = r.getItem(i);
                    // a text constant (tag 1): its length, then the text; the ids are ASCII. The second half of a long or double has no place of its own (0)
                    if (at == 0 || r.readByte(at - 1) != 1) continue;
                    int length = r.readUnsignedShort(at), first = r.readByte(at + 2);
                    if (length > 64 || first != 'm' && first != 'f') continue;
                    String text = new String(data, at + 2, length, java.nio.charset.StandardCharsets.US_ASCII);
                    if (srgName.apply(text) != null && ids.add(text) && ids.size() > least) return true;
                }
            } catch (RuntimeException ex) {
                // an unreadable class is reported where it is translated
            }
        }
        return false;
    }

    /** What the other jars of the set renamed, as their classes publish it; asked only of classes outside the jar and the game. */
    private static final class PeerRenames implements MixinsOfRenamed.PeerView {
        private final Function<String, ClassInfo> peers;
        private final Map<String, ClassNode> nodes;
        private final Predicate<String> gameType;
        /** Per class: the renamed methods ({@code name+desc}) it has from the set (its own and inherited ones). */
        private final Map<String, Set<String>> memo = new HashMap<>();
        private final Set<String> names = new HashSet<>();

        private final OldGameMethods game;

        PeerRenames(Function<String, ClassInfo> peers, Map<String, ClassNode> nodes, Predicate<String> gameType, OldGameMethods game) {
            this.game = game;
            this.peers = peers;
            this.nodes = nodes;
            this.gameType = gameType;
        }

        boolean inherits(String owner, String name, String desc) {
            return inherited(owner).contains(name + desc);
        }

        /** The methods ({@code name+desc}) that {@code owner} has from other jars and that were renamed there. */
        Set<String> inherited(String owner) {
            return peers == null ? Set.of() : renamedOf(owner, new HashSet<>());
        }

        Set<String> names() {
            return names;
        }

        /** True when {@code owner} has a method of that name from the set that was renamed. */
        boolean inheritsNamed(String owner, String name) {
            if (peers == null) return false;
            for (String sig : renamedOf(owner, new HashSet<>())) if (sig.startsWith(name + "(")) return true;
            return false;
        }

        /** The methods of another jar's class that its translation renames ({@code name+desc}). */
        @Override
        public Set<String> renamedBy(ClassInfo info) {
            if (info.selfCallUndecided.isEmpty()) return info.selfCallRenamed;
            Set<String> out = new HashSet<>(info.selfCallRenamed);
            for (var e : info.selfCallUndecided.entrySet()) {
                int paren = e.getKey().indexOf('(');
                Set<String> below = info.selfCallBelow.get(e.getKey());
                // the game's tables at hand are those of this jar's version
                if (below != null && (game == null || !game.version().equals(info.selfCallGame)
                        || below.stream().noneMatch(b -> collides(b, e.getKey().substring(0, paren), e.getKey().substring(paren))))) continue;
                if (noneDeclares(e.getValue(), e.getKey().substring(0, paren), e.getKey().substring(paren))) out.add(e.getKey());
            }
            return out;
        }

        /** True when a game class above these types ({@link ClassInfo#selfCallBelow}) had the method under an SRG id or got it later. */
        boolean collides(String types, String name, String desc) {
            boolean narrowed = types.startsWith("!");
            List<String> above = gameTypes(Set.of(types.substring(narrowed ? 1 : 0).split(",")));
            for (String a : above) if (game.hadId(a, name, desc)) return true;
            return !narrowed && game.isNew(above, name, desc);
        }

        /** The types above {@code type}, a class of another jar or of an installed native one; null when there is no such class. */
        private List<String> above(String type) {
            ClassInfo info = peer(type);
            if (info != null) {
                List<String> out = new ArrayList<>(info.interfaces);
                if (info.superName != null) out.add(info.superName);
                return out;
            }
            if (peers == null || nodes.containsKey(type) || gameType.test(type) || type.startsWith("java/") || type.startsWith("javax/")) return null;
            var installed = NativeClasses1201.declared(type);
            return installed == null ? null : installed.supers();
        }

        /** Those of the types, and of the types above them, that no jar of the set has. */
        Set<String> unknown(Set<String> types) {
            Set<String> out = new java.util.TreeSet<>();
            Deque<String> todo = new ArrayDeque<>(types);
            Set<String> seen = new HashSet<>();
            while (!todo.isEmpty()) {
                String t = todo.pop();
                if (!seen.add(t) || gameType.test(t) || t.startsWith("java/") || t.startsWith("javax/") || nodes.containsKey(t)) continue;
                List<String> above = above(t);
                if (above == null) out.add(t);
                else todo.addAll(above);
            }
            return out;
        }

        /** The game types among {@code types} and above those of other jars (a mob of an add-on below its library's base mob). */
        List<String> gameTypes(Set<String> types) {
            Set<String> out = new LinkedHashSet<>();
            Deque<String> todo = new ArrayDeque<>(types);
            Set<String> seen = new HashSet<>();
            while (!todo.isEmpty()) {
                String t = todo.pop();
                if (!seen.add(t)) continue;
                if (gameType.test(t)) out.add(t);
                List<String> above = above(t);
                if (above != null) todo.addAll(above);
            }
            return List.copyOf(out);
        }

        /** True when the set has each of the types and neither they nor a type above them may declare such a method. */
        boolean noneDeclares(Set<String> types, String name, String desc) {
            Deque<String> todo = new ArrayDeque<>(types);
            Set<String> seen = new HashSet<>();
            while (!todo.isEmpty()) {
                String t = todo.pop();
                if (!seen.add(t) || t.equals("java/lang/Object")) continue;
                if (gameType.test(t)) {
                    // the game's own method was told apart already; Forge's names are intended
                    if (OldGameMethods.forgeDeclares(t, name, desc)) return false;
                    continue;
                }
                if (t.startsWith("java/") || t.startsWith("javax/")) {
                    if (jdkDeclares(t, name, desc, true)) return false;
                    continue;
                }
                ClassInfo info = peers == null ? null : peers.apply(t);
                // by name alone: its descriptors may name the classes of another version
                if (info == null) {
                    var installed = peers == null ? null : NativeClasses1201.declared(t);
                    if (installed == null) return false;
                    for (String m : installed.methods()) if (m.startsWith(name + "(") && !installed.statics().contains(m)) return false;
                    todo.addAll(installed.supers());
                    continue;
                }
                if (game == null || !game.version().equals(info.selfCallGame) || !game.knows(name) || info.selfCallDeclares.contains(name)) return false;
                if (info.superName != null) todo.add(info.superName);
                todo.addAll(info.interfaces);
            }
            return true;
        }

        /** The class of another jar, or null when it is the jar's own, the game's or unknown. */
        @Override
        public ClassInfo peer(String cls) {
            return peers == null || nodes.containsKey(cls) || gameType.test(cls) || cls.startsWith("java/") ? null : peers.apply(cls);
        }

        /** True when a reference in {@code n} reaches a method the set renamed. */
        boolean referencedBy(ClassNode n) {
            for (MethodNode m : n.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn instanceof MethodInsnNode call && inherits(call.owner, call.name, call.desc)) return true;
                    if (insn instanceof InvokeDynamicInsnNode indy) {
                        Type made = Type.getReturnType(indy.desc);
                        if (made.getSort() == Type.OBJECT && inheritsNamed(made.getInternalName(), indy.name)) return true;
                        for (Object arg : indy.bsmArgs) if (arg instanceof Handle h && inherits(h.getOwner(), h.getName(), h.getDesc())) return true;
                    }
                }
            }
            return false;
        }

        private Set<String> renamedOf(String cls, Set<String> seen) {
            if (cls == null || cls.startsWith("[") || gameType.test(cls) || cls.startsWith("java/") || !seen.add(cls)) return Set.of();
            Set<String> known = memo.get(cls);
            if (known != null) return known;
            Set<String> out = new HashSet<>();
            ClassNode own = nodes.get(cls);
            List<String> supers;
            if (own != null) {
                supers = Index.supers(own);
            } else {
                ClassInfo info = peers.apply(cls);
                if (info == null) {
                    memo.put(cls, Set.of());
                    return Set.of();
                }
                Set<String> own1 = renamedBy(info);
                out.addAll(own1);
                for (String sig : own1) names.add(sig.substring(0, sig.indexOf('(')));
                supers = new ArrayList<>();
                if (info.superName != null) supers.add(info.superName);
                supers.addAll(info.interfaces);
            }
            for (String s : supers) out.addAll(renamedOf(s, seen));
            Set<String> result = out.isEmpty() ? Set.of() : out;
            memo.put(cls, result);
            return result;
        }
    }

    /** The class's constant pool may name an SRG method id (a cheap filter: an id is plain text in it). */
    private static boolean mentionsSrg(byte[] data) {
        // ids are "func_" (1.16) or "m_" (1.17+); both are short ASCII prefixes
        return contains(data, "func_") || contains(data, "m_");
    }

    private static boolean mentionsAnyName(byte[] data, Set<String> names) {
        for (String name : names) if (contains(data, name)) return true;
        return false;
    }

    private static boolean contains(byte[] data, String s) {
        byte[] b = s.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        outer:
        for (int i = 0; i <= data.length - b.length; i++) {
            for (int j = 0; j < b.length; j++) if (data[i + j] != b[j]) continue outer;
            return true;
        }
        return false;
    }

    /**
     * True when a type outside the jar may declare {@code name+desc} as an overridable method: a JDK type that has it, or any other type (a library,
     * unknown here) when {@code unknownMeansYes}. Descriptors naming a non-JDK type cannot be a JDK method.
     */
    static boolean jdkDeclares(String type, String name, String desc, boolean unknownMeansYes) {
        if (!type.startsWith("java/") && !type.startsWith("javax/")) return unknownMeansYes;
        for (Type t : Type.getArgumentTypes(desc)) if (!jdkType(t)) return false;
        if (!jdkType(Type.getReturnType(desc))) return false;
        try {
            Class<?> c = Class.forName(type.replace('/', '.'), false, ClassLoader.getPlatformClassLoader());
            for (Class<?> k = c; k != null; k = k.getSuperclass()) if (declares(k, name, desc)) return true;
            Deque<Class<?>> todo = new ArrayDeque<>(List.of(c.getInterfaces()));
            while (!todo.isEmpty()) {
                Class<?> i = todo.pop();
                if (declares(i, name, desc)) return true;
                todo.addAll(List.of(i.getInterfaces()));
            }
            return false;
        } catch (ClassNotFoundException | LinkageError e) {
            return unknownMeansYes;
        }
    }

    private static boolean declares(Class<?> c, String name, String desc) {
        for (var m : c.getDeclaredMethods()) {
            if (!m.getName().equals(name) || java.lang.reflect.Modifier.isPrivate(m.getModifiers()) || java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
            if (Type.getMethodDescriptor(m).equals(desc)) return true;
        }
        return false;
    }

    private static boolean jdkType(Type t) {
        Type e = t.getSort() == Type.ARRAY ? t.getElementType() : t;
        if (e.getSort() != Type.OBJECT) return true;
        String n = e.getInternalName();
        return n.startsWith("java/") || n.startsWith("javax/");
    }

    /** The jar's class structure: supertypes, subclasses, declared methods. */
    private static final class Index {
        final Map<String, ClassNode> nodes;
        final Map<String, List<String>> subs = new HashMap<>();
        final Map<String, Set<String>> declared = new HashMap<>();

        Index(Map<String, ClassNode> nodes) {
            this.nodes = nodes;
            for (ClassNode n : nodes.values()) {
                Set<String> d = new HashSet<>();
                for (MethodNode m : n.methods) d.add(m.name + m.desc);
                declared.put(n.name, d);
                for (String s : supers(n)) subs.computeIfAbsent(s, k -> new ArrayList<>()).add(n.name);
            }
        }

        static List<String> supers(ClassNode n) {
            List<String> out = new ArrayList<>();
            if (n.superName != null) out.add(n.superName);
            out.addAll(n.interfaces);
            return out;
        }

        boolean isStatic(String cls, String name, String desc) {
            ClassNode n = nodes.get(cls);
            if (n == null) return false;
            for (MethodNode m : n.methods) if (m.name.equals(name) && m.desc.equals(desc)) return (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0;
            return false;
        }

        boolean isAbstract(String cls, String name, String desc) {
            ClassNode n = nodes.get(cls);
            if (n == null) return false;
            for (MethodNode m : n.methods) if (m.name.equals(name) && m.desc.equals(desc)) return (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0;
            return false;
        }

        boolean declares(String cls, String name, String desc) {
            Set<String> d = declared.get(cls);
            return d != null && d.contains(name + desc);
        }

        /** The nearest jar class from {@code owner} up (super classes first, then interfaces) that declares the method, or null. */
        String declarer(String owner, String name, String desc) {
            for (String c = owner; c != null && nodes.containsKey(c); c = nodes.get(c).superName) if (declares(c, name, desc)) return c;
            Deque<String> todo = new ArrayDeque<>();
            Set<String> seen = new HashSet<>();
            todo.add(owner);
            while (!todo.isEmpty()) {
                String c = todo.pop();
                if (!seen.add(c) || !nodes.containsKey(c)) continue;
                if (declares(c, name, desc)) return c;
                todo.addAll(supers(nodes.get(c)));
            }
            return null;
        }

        /**
         * The jar's declarations of the method that are one method with those of {@code start}: whatever a class below one of them has the method from,
         * above it or in it, and so on for each found. A class that inherits the method and implements a second interface with it joins that interface
         * (a toolbar that answers {@code getX()} of its own interface with its button's). A sibling that only shares a super class which does not declare
         * the method is a method of its own and stays out.
         */
        Set<String> wholeFamily(Set<String> start, String name, String desc) {
            Set<String> out = new LinkedHashSet<>();
            Deque<String> todo = new ArrayDeque<>(under(start));
            Set<String> seen = new HashSet<>();
            while (!todo.isEmpty()) {
                String c = todo.pop();
                if (!seen.add(c)) continue;
                for (String t : ownTypes(c)) if (declares(t, name, desc) && !isStatic(t, name, desc) && out.add(t)) todo.addAll(under(Set.of(t)));
            }
            return out;
        }

        /** {@code cls} and the jar's types above it. */
        Set<String> ownTypes(String cls) {
            Set<String> out = new LinkedHashSet<>();
            Deque<String> todo = new ArrayDeque<>(List.of(cls));
            while (!todo.isEmpty()) {
                String c = todo.pop();
                if (nodes.containsKey(c) && out.add(c)) todo.addAll(supers(nodes.get(c)));
            }
            return out;
        }

        /** The classes and interfaces of {@code family} and all the jar has below them. */
        Set<String> under(Set<String> family) {
            Set<String> types = new LinkedHashSet<>();
            Deque<String> down = new ArrayDeque<>(family);
            while (!down.isEmpty()) {
                String c = down.pop();
                if (types.add(c)) down.addAll(subs.getOrDefault(c, List.of()));
            }
            return types;
        }

        /**
         * {@link #wholeFamily} with every class that fills the method for one of them: a class above that has it without the interface is in no family of
         * the interface's, and brings its own. Null when a class of the jar under them has the method from the game, or a lambda implements it.
         */
        Set<String> filledFamily(Set<String> start, String name, String desc) {
            Set<String> family = wholeFamily(start, name, desc);
            for (boolean grown = true; grown; ) {
                Set<String> fillers = new LinkedHashSet<>(family);
                for (String c : under(family)) {
                    if ((nodes.get(c).access & (org.objectweb.asm.Opcodes.ACC_ABSTRACT | org.objectweb.asm.Opcodes.ACC_INTERFACE)) != 0) continue;
                    String filler = filler(c, name, desc);
                    if (filler == null) return null;
                    fillers.add(filler);
                }
                grown = fillers.size() > family.size();
                if (grown) family = wholeFamily(fillers, name, desc);
            }
            return family;
        }

        /** True when {@code type} or a jar interface above it has an abstract method of that name in {@code renamed}. */
        boolean renamesNamed(String type, String name, Set<String> renamed) {
            Deque<String> todo = new ArrayDeque<>(List.of(type));
            Set<String> seen = new HashSet<>();
            while (!todo.isEmpty()) {
                ClassNode n = nodes.get(todo.pop());
                if (n == null || !seen.add(n.name)) continue;
                for (MethodNode m : n.methods) {
                    if (m.name.equals(name) && (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0 && renamed.contains(n.name + "." + name + m.desc)) return true;
                }
                todo.addAll(supers(n));
            }
            return false;
        }

        /** The class or interface of the jar whose method {@code cls} runs, or null. */
        private String filler(String cls, String name, String desc) {
            String c = cls;
            for (; c != null && nodes.containsKey(c); c = nodes.get(c).superName) {
                if (declares(c, name, desc)) return isAbstract(c, name, desc) || isStatic(c, name, desc) ? null : c;
            }
            // a default method counts only where no class outside the jar comes first
            if (c != null && !c.equals("java/lang/Object")) return null;
            Deque<String> todo = new ArrayDeque<>(List.of(cls));
            Set<String> seen = new HashSet<>();
            while (!todo.isEmpty()) {
                String i = todo.pop();
                if (!seen.add(i) || !nodes.containsKey(i)) continue;
                if (declares(i, name, desc) && !isAbstract(i, name, desc) && !isStatic(i, name, desc)) return i;
                todo.addAll(supers(nodes.get(i)));
            }
            return null;
        }

        /** The supertypes outside the jar that {@code cls} reaches (through jar classes). */
        Set<String> outsideAncestors(String cls) {
            Set<String> out = new LinkedHashSet<>();
            Deque<String> todo = new ArrayDeque<>(List.of(cls));
            Set<String> seen = new HashSet<>();
            while (!todo.isEmpty()) {
                String c = todo.pop();
                if (!seen.add(c)) continue;
                ClassNode n = nodes.get(c);
                if (n == null) {
                    out.add(c);
                    continue;
                }
                todo.addAll(supers(n));
            }
            return out;
        }
    }
}
