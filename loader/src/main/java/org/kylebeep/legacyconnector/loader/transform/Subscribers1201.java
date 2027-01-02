package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * {@code @Mod.EventBusSubscriber} classes whose hierarchy has <b>instance</b> {@code @SubscribeEvent} methods. Forge registered such a class for its static
 * methods only and ignored the instance ones (the object is registered by hand where the mod wants them: Citadel's {@code ServerProxy}); NeoForge's automatic
 * subscriber throws for the whole class. The annotation is removed and the constructors of the mod's {@code @Mod} class register the static methods
 * ({@code ForgeApi1201.subscribeStatics}), on the bus and for the sides the annotation named, at the end of the constructor: Forge subscribed these
 * classes after it had built the mod object, so their static initializers may read what the constructor set (UtilitiX's {@code getInstance()}).
 *
 * <p>Not so the Kotlin {@code object}s of a mod for Kotlin for Forge: that language provider registered the object itself, so its handlers are instance
 * methods. They keep the annotation, and the runtime registers the object ({@code AutoSubscribers1201}).</p>
 */
final class Subscribers1201 {
    private static final String SUBSCRIBER = "Lnet/neoforged/fml/common/EventBusSubscriber;";
    private static final String MOD = "Lnet/neoforged/fml/common/Mod;";
    private static final String SUBSCRIBE = "Lnet/neoforged/bus/api/SubscribeEvent;";
    private static final String HELPER = "legacyconnector/v1_20_1/ForgeApi1201";

    private Subscribers1201() {}

    private record Spec(String bus, String dists, String className) {}

    private static AnnotationNode find(List<AnnotationNode> list, String desc) {
        if (list != null) for (AnnotationNode a : list) if (a.desc.equals(desc)) return a;
        return null;
    }

    /**
     * Events NeoForge refuses to listen to directly (abstract); Forge delivered every subclass. Read from {@code neoforge-abstract-events.tsv}, which
     * {@code loader/tools/EventTables1201Tool} generates from the NeoForge 21.1 jars (the idea of generating the list is Retromod's).
     */
    static final java.util.Set<String> ABSTRACT_EVENTS = loadAbstractEvents();

    private static java.util.Set<String> loadAbstractEvents() {
        java.util.Set<String> out = new java.util.HashSet<>();
        try (java.io.InputStream in = ForwardStage.D_1201.open("neoforge-abstract-events.tsv")) {
            if (in != null) {
                for (String l : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                    if (l.isBlank() || l.startsWith("#")) continue;
                    out.add(l.split("\t")[0]);
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return java.util.Collections.unmodifiableSet(out);
    }

    /**
     * The layer's own abstract facade events (Forge 1.20.1 events NeoForge has no counterpart of, kept as abstract classes with their concrete subclasses).
     * NeoForge refuses a listener on them the same way; {@code Mc1201TablesAuditTest} keeps this list equal to the abstract facade event classes.
     */
    static final java.util.Set<String> LAYER_ABSTRACT_EVENTS = java.util.Set.of(
            "legacyconnector/v1_20_1/net/minecraftforge/client/event/RenderGuiOverlayEvent",
            "legacyconnector/v1_20_1/net/minecraftforge/event/TickEvent");

    /** NeoForge also refuses a class whose superclass or interface has any handler ({@code ClientProxy extends CommonProxy}; Forge registered the inherited static ones). */
    private static boolean inheritsSubscriber(ClassNode node, Map<String, ClassNode> byName) {
        List<String> parents = new ArrayList<>();
        if (node.superName != null) parents.add(node.superName);
        if (node.interfaces != null) parents.addAll(node.interfaces);
        for (String parent : parents) {
            ClassNode c = byName.get(parent);
            if (c == null) continue;
            for (MethodNode m : c.methods) if (find(m.visibleAnnotations, SUBSCRIBE) != null) return true;
            if (inheritsSubscriber(c, byName)) return true;
        }
        return false;
    }

    private static boolean hasInstanceSubscriber(ClassNode node, Map<String, ClassNode> byName) {
        for (ClassNode c = node; c != null; c = c.superName == null ? null : byName.get(c.superName)) {
            for (MethodNode m : c.methods) {
                if (find(m.visibleAnnotations, SUBSCRIBE) == null) continue;
                if ((m.access & Opcodes.ACC_STATIC) == 0) return true;
                Type[] args = Type.getArgumentTypes(m.desc);
                if (args.length == 1 && args[0].getSort() == Type.OBJECT
                        && (ABSTRACT_EVENTS.contains(args[0].getInternalName()) || LAYER_ABSTRACT_EVENTS.contains(args[0].getInternalName()))) return true;
            }
        }
        return false;
    }

    private static boolean hasAnySubscriber(ClassNode node, Map<String, ClassNode> byName) {
        for (ClassNode c = node; c != null; c = c.superName == null ? null : byName.get(c.superName))
            for (MethodNode m : c.methods) if (find(m.visibleAnnotations, SUBSCRIBE) != null) return true;
        return false;
    }

    /** Whether the jar's {@code mods.toml} asks for Kotlin for Forge, which subscribes Kotlin objects by their instance. */
    static boolean kotlinLoader(String toml) {
        return "kotlinforforge".equalsIgnoreCase(org.kylebeep.legacyconnector.loader.ModsToml.value(toml, "modLoader"));
    }

    static int apply(List<ClassNode> nodes) {
        return apply(nodes, false);
    }

    /**
     * @param kotlin the mod's language provider is Kotlin for Forge
     * @return the number of classes whose annotation was replaced
     */
    static int apply(List<ClassNode> nodes, boolean kotlin) {
        Map<String, ClassNode> byName = new LinkedHashMap<>();
        for (ClassNode n : nodes) byName.put(n.name, n);
        List<Spec> specs = new ArrayList<>();
        for (ClassNode n : nodes) {
            AnnotationNode sub = find(n.visibleAnnotations, SUBSCRIBER);
            if (sub == null) continue;
            String bus = "GAME";
            StringBuilder dists = new StringBuilder();
            if (sub.values != null) {
                for (int i = 0; i + 1 < sub.values.size(); i += 2) {
                    Object key = sub.values.get(i);
                    Object v = sub.values.get(i + 1);
                    if ("bus".equals(key) && v instanceof String[] e && e.length == 2) {
                        // Forge 1.20.1 calls its main event bus FORGE; NeoForge 1.21.1 calls it GAME.
                        bus = e[1].equals("MOD") ? "MOD" : "GAME";
                        if (!e[1].equals(bus)) sub.values.set(i + 1, new String[]{e[0], bus});
                    }
                    if ("value".equals(key) && v instanceof List<?> l) {
                        for (Object o : l) if (o instanceof String[] e && e.length == 2) dists.append(dists.isEmpty() ? "" : ",").append(e[1]);
                    }
                }
            }
            if (kotlin && ModConstructors1201.isKotlinObject(n)) continue;
            // Static-only subscribers stay annotated for NeoForge's loader, but their enum values
            // must already use NeoForge's vocabulary. Classes NeoForge would refuse are handled below.
            if (hasAnySubscriber(n, byName) && !hasInstanceSubscriber(n, byName) && !inheritsSubscriber(n, byName)) continue;
            n.visibleAnnotations.remove(sub);
            specs.add(new Spec(bus, dists.toString(), n.name.replace('/', '.')));
        }
        if (specs.isEmpty()) return 0;
        ClassNode main = null;
        for (ClassNode n : nodes) if (find(n.visibleAnnotations, MOD) != null) { main = n; break; }
        if (main == null) return 0;
        for (MethodNode m : main.methods) {
            if (!m.name.equals("<init>") || m.instructions == null) continue;
            AbstractInsnNode superCall = null;
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.name.equals("<init>") && mi.owner.equals(main.superName)) {
                    superCall = in;
                    break;
                }
            }
            if (superCall == null) continue; // delegates to another constructor of the class
            List<AbstractInsnNode> returns = new ArrayList<>();
            for (AbstractInsnNode in : m.instructions) if (in.getOpcode() == Opcodes.RETURN) returns.add(in);
            for (AbstractInsnNode ret : returns) {
                InsnList add = new InsnList();
                for (Spec s : specs) {
                    add.add(new LdcInsnNode(Type.getObjectType(main.name)));
                    add.add(new LdcInsnNode(s.bus()));
                    add.add(new LdcInsnNode(s.dists()));
                    add.add(new LdcInsnNode(s.className()));
                    add.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "subscribeStatics", "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V", false));
                }
                m.instructions.insertBefore(ret, add);
            }
            m.maxStack = Math.max(m.maxStack, 4);
        }
        return specs.size();
    }
}
