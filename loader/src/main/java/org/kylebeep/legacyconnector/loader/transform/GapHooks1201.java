package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Marks the places of a mod that the game should reach: overrides of game methods, event listeners, mixin handlers and game callbacks. Each gets one
 * {@code invokedynamic} at its start, which tells the runtime ({@code core.degraded.Reach}) that it ran and then links itself to nothing, so a method
 * that ran once costs nothing more. The marked places are listed in {@link #MANIFEST} of the translated jar; the runtime compares them with what
 * happened in the game (docs/wiki/Diagnostics.md, "Gameplay gaps").
 */
public final class GapHooks1201 {
    public static final String MANIFEST = "META-INF/legacyconnector/gap-hooks.tsv";
    static final String REACH = "org/kylebeep/legacyconnector/core/degraded/Reach";
    private static final Handle BOOTSTRAP = new Handle(Opcodes.H_INVOKESTATIC, REACH, "bootstrap",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/String;)Ljava/lang/invoke/CallSite;", false);
    private static final String SUBSCRIBE = "Lnet/neoforged/bus/api/SubscribeEvent;";
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final Set<String> OBJECT_METHODS = Set.of("equals", "hashCode", "toString", "clone", "finalize");
    /**
     * Names the game called on blocks, items, entities and screens in some old version. A method so named that overrides nothing in 1.21.1 and that the
     * jar itself never calls is most likely a hook of the old game that nothing calls now: the silent kind of gap.
     */
    private static final Set<String> OLD_NAMES = Set.of("use", "useOn", "useWithoutItem", "useItemOn", "attack", "tick", "hurt", "die", "interact",
            "mobInteract", "inventoryTick", "hurtEnemy", "mineBlock", "appendHoverText", "setPlacedBy", "playerWillDestroy", "playerDestroy", "onRemove",
            "aiStep", "baseTick", "stillValid", "init", "render", "renderBg", "renderLabels");
    /** The game classes below which a stale method of {@link #OLD_NAMES} is judged. */
    private static final List<String> HOSTS = List.of("net/minecraft/world/level/block/state/BlockBehaviour", "net/minecraft/world/item/Item",
            "net/minecraft/world/entity/Entity", "net/minecraft/world/level/block/entity/BlockEntity", "net/minecraft/world/inventory/AbstractContainerMenu",
            "net/minecraft/client/gui/screens/Screen");

    /** What the pass needs of the class tree: the direct supertypes of a class, and the methods a game class declares (null when it is none). */
    public interface Classes {
        List<String> supers(String name);

        Set<String> gameMethods(String name);

        /** Whether a library, another jar or a stand-in of the layer above the mod's class declares the method; null when that class is unknown. */
        default Boolean elsewhereDeclares(String name, String nameAndDesc) {
            return null;
        }

        /** Whether the game method is static or final: a mod method of that name and shape is not an override of it. */
        boolean sealed(String owner, String nameAndDesc);
    }

    private final Classes classes;
    private final String modId;
    private final Set<String> called = new HashSet<>();
    private final Set<String> jarClasses = new HashSet<>();
    private final StringBuilder manifest = new StringBuilder();
    private int marked;

    public GapHooks1201(Classes classes, String modId, Collection<ClassNode> jar) {
        this.classes = classes;
        this.modId = modId;
        for (ClassNode c : jar) {
            jarClasses.add(c.name);
            for (MethodNode m : c.methods) {
                for (AbstractInsnNode in : m.instructions) {
                    if (in instanceof MethodInsnNode call) called.add(call.name + call.desc);
                    else if (in instanceof InvokeDynamicInsnNode indy) {
                        for (Object arg : indy.bsmArgs) if (arg instanceof Handle h) called.add(h.getName() + h.getDesc());
                    }
                }
            }
        }
    }

    static Classes of(Mc1201Hierarchy h) {
        return new Classes() {
            @Override
            public List<String> supers(String name) {
                return h.supers(name);
            }

            @Override
            public Set<String> gameMethods(String name) {
                McMembers1201.Members members = McMembers1201.get(name);
                return members == null ? null : members.methods();
            }

            @Override
            public Boolean elsewhereDeclares(String name, String nameAndDesc) {
                return h.elsewhereDeclares(name, nameAndDesc);
            }

            @Override
            public boolean sealed(String owner, String nameAndDesc) {
                return Boolean.TRUE.equals(McMembers1201.isStatic(owner, nameAndDesc)) || Boolean.TRUE.equals(McMembers1201.isFinal(owner, nameAndDesc));
            }
        };
    }

    public int marked() {
        return marked;
    }

    /** The list of marked places, or null when nothing of the jar was marked. */
    public String manifest() {
        return marked == 0 ? null : manifest.toString();
    }

    /** Marks the places of one class. The stack and the branch targets stay as they are: no frame has to be computed again. */
    public void apply(ClassNode node) {
        if ((node.version & 0xFFFF) < Opcodes.V1_7) return; // no invokedynamic there
        List<String> mixinTargets = mixinTargets(node);
        List<String> others = new ArrayList<>();
        List<String> gameAncestors = mixinTargets == null ? gameAncestors(node, others) : List.of();
        java.util.Map<String, String[]> lambdas = callbacks(node);
        for (MethodNode m : node.methods) {
            if ((m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0 || m.name.startsWith("<")) continue;
            String[] kind = null;
            if (mixinTargets != null) kind = mixinHandler(m, mixinTargets);
            else if (subscribes(m)) {
                Type[] args = Type.getArgumentTypes(m.desc);
                if (args.length == 1 && args[0].getSort() == Type.OBJECT) kind = new String[] {"listener", args[0].getInternalName()};
            } else if (lambdas.containsKey(m.name + m.desc)) {
                kind = lambdas.get(m.name + m.desc);
            } else if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) == 0 && !OBJECT_METHODS.contains(m.name)) {
                kind = override(m, gameAncestors, others);
            }
            if (kind != null) mark(node, m, kind[0], kind[1]);
        }
    }

    private void mark(ClassNode node, MethodNode m, String kind, String detail) {
        if (m.instructions.size() == 0) return;
        m.instructions.insert(new InvokeDynamicInsnNode("reached", "()V", BOOTSTRAP, node.name + "#" + m.name + m.desc));
        manifest.append(node.name).append('\t').append(m.name).append('\t').append(m.desc).append('\t').append(kind).append('\t').append(detail)
                .append('\t').append(modId).append('\n');
        marked++;
    }

    /** The game classes above {@code node}; {@code others} gets the classes above it that are neither the game's nor the jar's. */
    private List<String> gameAncestors(ClassNode node, List<String> others) {
        List<String> out = new ArrayList<>();
        ArrayDeque<String> todo = new ArrayDeque<>(classes.supers(node.name));
        Set<String> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            String c = todo.poll();
            if (c.equals("java/lang/Object") || !seen.add(c)) continue;
            if (classes.gameMethods(c) != null) out.add(c);
            else if (!jarClasses.contains(c)) others.add(c);
            todo.addAll(classes.supers(c));
        }
        return out;
    }

    private String[] override(MethodNode m, List<String> gameAncestors, List<String> others) {
        if (gameAncestors.isEmpty()) return null;
        String key = m.name + m.desc;
        for (String a : gameAncestors) {
            if (classes.gameMethods(a).contains(key)) return classes.sealed(a, key) ? null : new String[] {"override", a};
        }
        if (OLD_NAMES.contains(m.name) && !called.contains(key)) {
            // a library or stand-in above the class may be what calls it: then it is an override like any other, and unknown ones are not judged
            boolean unknown = false;
            for (String other : others) {
                Boolean declares = classes.elsewhereDeclares(other, key);
                if (Boolean.TRUE.equals(declares)) return new String[] {"override", other};
                // the layer's own interfaces (1.17 dropped the ticking one: the layer asks the mod's tick) hide nothing
                unknown |= declares == null && !other.startsWith("org/kylebeep/legacyconnector/");
            }
            if (!unknown) for (String a : gameAncestors) if (HOSTS.contains(a)) return new String[] {"stale", a};
        }
        return null;
    }

    private static boolean subscribes(MethodNode m) {
        return has(m.visibleAnnotations, SUBSCRIBE) || has(m.invisibleAnnotations, SUBSCRIBE);
    }

    private static boolean has(List<AnnotationNode> annotations, String desc) {
        if (annotations != null) for (AnnotationNode a : annotations) if (a.desc.equals(desc)) return true;
        return false;
    }

    /** The target classes of a mixin, or null when {@code node} is none. */
    private static List<String> mixinTargets(ClassNode node) {
        for (List<AnnotationNode> list : java.util.Arrays.asList(node.visibleAnnotations, node.invisibleAnnotations)) {
            if (list == null) continue;
            for (AnnotationNode a : list) {
                if (!a.desc.equals(MIXIN)) continue;
                List<String> out = new ArrayList<>();
                for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) {
                    if (a.values.get(i + 1) instanceof List<?> values) {
                        for (Object v : values) out.add(v instanceof Type t ? t.getInternalName() : String.valueOf(v).replace('.', '/'));
                    }
                }
                return out;
            }
        }
        return null;
    }

    /**
     * An injector of a mixin whose every target is a game class. The handler is copied into its target, so the target's loader must see the runtime:
     * classes below the game layer (authlib, netty, Mojang's libraries) do not, and a handler there is left unmarked.
     */
    private static String[] mixinHandler(MethodNode m, List<String> targets) {
        if (targets.isEmpty() || !targets.stream().allMatch(t -> t.startsWith("net/minecraft/") || t.startsWith("net/neoforged/neoforge/"))) return null;
        for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (list == null) continue;
            for (AnnotationNode a : list) {
                if (!a.desc.startsWith("Lorg/spongepowered/asm/mixin/injection/") && !a.desc.startsWith("Lcom/llamalad7/mixinextras/injector/")) continue;
                Object method = null;
                for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) if ("method".equals(a.values.get(i))) method = a.values.get(i + 1);
                return new String[] {"mixin", targets.get(0) + "#" + (method instanceof List<?> l && !l.isEmpty() ? l.get(0) : "?")};
            }
        }
        return null;
    }

    /** Methods of {@code node} that are handed to the game as a callback (a lambda or method reference of a game or Fabric interface), or as a listener. */
    private static java.util.Map<String, String[]> callbacks(ClassNode node) {
        java.util.Map<String, String[]> out = new java.util.HashMap<>();
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in : m.instructions) {
                if (!(in instanceof InvokeDynamicInsnNode indy) || !indy.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")) continue;
                if (indy.bsmArgs.length < 3 || !(indy.bsmArgs[1] instanceof Handle impl) || !(indy.bsmArgs[2] instanceof Type made)) continue;
                if (!impl.getOwner().equals(node.name) || impl.getTag() == Opcodes.H_NEWINVOKESPECIAL) continue;
                String itf = Type.getReturnType(indy.desc).getInternalName();
                String[] kind = null;
                if (itf.startsWith("net/minecraft/") || itf.startsWith("net/neoforged/neoforge/") || itf.startsWith("net/fabricmc/")) {
                    kind = new String[] {"callback", itf};
                } else if (itf.equals("java/util/function/Consumer")) {
                    Type[] args = made.getArgumentTypes();
                    if (args.length == 1 && args[0].getSort() == Type.OBJECT && args[0].getInternalName().endsWith("Event")
                            && args[0].getInternalName().startsWith("net/neoforged/")) kind = new String[] {"listener", args[0].getInternalName()};
                }
                if (kind != null) out.put(impl.getName() + impl.getDesc(), kind);
            }
        }
        return out;
    }

    /** Applies the pass to a mod's classes as translated, and returns the manifest (null: nothing marked). */
    static String mark(Mc1201Hierarchy hierarchy, String modId, Collection<ClassNode> nodes, Function<ClassNode, Boolean> skip) {
        GapHooks1201 hooks = new GapHooks1201(of(hierarchy), modId, nodes);
        for (ClassNode node : nodes) if (!skip.apply(node)) hooks.apply(node);
        return hooks.manifest();
    }
}
