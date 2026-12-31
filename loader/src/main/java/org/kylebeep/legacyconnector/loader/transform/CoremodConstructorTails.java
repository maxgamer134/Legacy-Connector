package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Code a coremod transformer inserted at the end of a constructor of a Minecraft class the shim has (Player API: {@code
 * ClientPlayerAPI.afterLocalConstructing(this, mc, world, session, dimension)} at the end of {@code EntityPlayerSP.<init>}, which creates the
 * per-player objects every mod of the API hangs its behaviour on). Two ways to run it, chosen by {@link #places}:
 * <ul>
 * <li>The shim class has the constructor (same parameters: {@code DamageSource(String)}, most classes): the generated mixin runs the code at the end of
 * that one and hands it the constructor's own arguments. Several changed constructors of a class are fine here.</li>
 * <li>The shim class gives the arguments itself (it overrides {@code mcc$legacyConstructorArgs}: the players). The shim builds those objects through its
 * own constructors (a view of the modern player: {@code EntityPlayerSP(Player)}), so the legacy constructor may never run; the code runs at the end of
 * every constructor of the shim class, with the arguments of the legacy constructor the shim class gives for the object ({@code
 * mcc$takeLegacyConstructorArgs(descriptor)}, in the shape of that constructor: once per object, so a constructor that delegates to another runs it once; null when the class gives none).</li>
 * </ul>
 * Code whose hook a place of the runtime calls already ({@link #REPLAYED}) is left to that place, so it never runs twice.
 * The code a transformer inserted right after the super constructor call (Player API: {@code clientPlayerAPI = ClientPlayerAPI.create(this)},
 * {@code beforeLocalConstructing}) runs there too, first: the constructor's own body between them is the shim's construction.
 * So does code inserted before that call (Nether API gives the maps it adds to {@code Biome} their values ahead of the constructor's first instruction):
 * there it can only read parameters and fill fields of its own, which the shim's construction does not know, so it runs at the end like the rest.
 * Fail closed: only straight-line insertions before or right after the super constructor call and right before the constructor's one return, reading
 * nothing but {@code this} and the parameters. Where the shim class gives the arguments: one changed constructor per class, and the handler does nothing
 * unless they have the constructor's count and types.
 */
final class CoremodConstructorTails {
    static final String TAKE = "mcc$takeLegacyConstructorArgs";
    private static final String GIVES = "mcc$legacyConstructorArgs";
    static final String TAIL_PREFIX = "mcc$ctorTail$";
    private static final String CI = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    private static final String AT = "Lorg/spongepowered/asm/mixin/injection/At;";

    /** {@link #places}: the shim object gives the arguments itself. */
    static final String GIVEN = "";

    /**
     * The insertions into constructors that places of the runtime call already ({@code CoremodSites.site} keys of a {@code <init>} with {@code #tail} or
     * {@code #after:}); {@code CoremodConstructorTailsTest} compares the list with the runtime's sources.
     */
    static final Set<String> REPLAYED = Set.of(
            "net/minecraft/client/gui/GuiMainMenu.<init>()V#after:astore 2",
            "net/minecraft/client/gui/ScaledResolution.<init>(Lnet/minecraft/client/Minecraft;)V#after:istore 2",
            "net/minecraft/client/renderer/entity/RenderPlayer.<init>(Lnet/minecraft/client/renderer/entity/RenderManager;Z)V#after:pop",
            "net/minecraft/client/renderer/entity/RenderPlayer.<init>(Lnet/minecraft/client/renderer/entity/RenderManager;Z)V#tail",
            "net/minecraft/entity/effect/EntityLightningBolt.<init>(Lnet/minecraft/world/World;DDD)V#after:aload 0",
            "net/minecraft/entity/monster/EntityCreeper.<init>(Lnet/minecraft/world/World;)V#after:invokevirtual net/minecraft/entity/ai/EntityAITasks.func_75776_a(ILnet/minecraft/entity/ai/EntityAIBase;)V",
            "net/minecraft/entity/monster/EntityCreeper.<init>(Lnet/minecraft/world/World;)V#tail",
            "net/minecraft/inventory/ContainerEnchantment.<init>(Lnet/minecraft/entity/player/InventoryPlayer;Lnet/minecraft/world/World;III)V#tail",
            "net/minecraft/inventory/ContainerWorkbench.<init>(Lnet/minecraft/entity/player/InventoryPlayer;Lnet/minecraft/world/World;III)V#tail",
            "net/minecraft/item/crafting/FurnaceRecipes.<init>()V#tail",
            "net/minecraft/util/EntityDamageSource.<init>(Ljava/lang/String;Lnet/minecraft/entity/Entity;)V#tail",
            "net/minecraft/util/EntityDamageSourceIndirect.<init>(Ljava/lang/String;Lnet/minecraft/entity/Entity;Lnet/minecraft/entity/Entity;)V#tail",
            "net/minecraft/world/GameRules.<init>()V#tail",
            "net/minecraft/world/gen/structure/MapGenNetherBridge.<init>()V#tail");

    private CoremodConstructorTails() {}

    /**
     * Where the shim class {@code shimClass} runs code added to the legacy constructor of a descriptor (legacy names): {@link #GIVEN}, the injection target
     * {@code <init>(...)V} of its own constructor with those parameters, or null when it has neither. {@code selector}: {@link CoremodInPlaceSwaps#selector}.
     */
    static Function<String, String> places(ShimIndex shim, String shimClass, Function<String, String> selector) {
        ClassInfo info = shim == null ? null : shim.get(shimClass);
        if (info == null) return desc -> GIVEN;
        for (ClassInfo c = info; c != null && !declares(c, TAKE); c = c.superName == null ? null : shim.get(c.superName)) {
            if (declares(c, GIVES)) return desc -> GIVEN;
        }
        return desc -> {
            String target = selector.apply("<init>" + desc);
            return info.methods.containsKey(target) ? target : null;
        };
    }

    private static boolean declares(ClassInfo c, String method) {
        for (String m : c.methods.keySet()) if (m.startsWith(method + "(")) return true;
        return false;
    }

    /** Whether a place of the runtime calls a hook the change put into the constructor {@code desc}. */
    private static boolean replayed(ClassNode before, ClassNode after, String desc) {
        String prefix = before.name + ".<init>" + desc + "#";
        for (CoremodHookDiscovery.Hook h : CoremodHookDiscovery.hooks(before, after)) {
            if (h.site().startsWith(prefix) && REPLAYED.contains(h.site().replaceFirst("@\\d+$", ""))) return true;
        }
        return false;
    }

    /** The inserted code (copied), the constructor's descriptor and where it runs ({@link #places}). */
    record Tail(String desc, InsnList code, String place) {}

    /** {@link #find(ClassNode, ClassNode, Function, List)} for a shim class that gives the arguments itself. */
    static List<Tail> find(ClassNode before, ClassNode after, List<String> why) {
        return find(before, after, desc -> GIVEN, why);
    }

    /** The constructor-tail insertions of the change; {@code why} gets the reasons a changed constructor is left alone. */
    static List<Tail> find(ClassNode before, ClassNode after, Function<String, String> places, List<String> why) {
        return find(before, after, places, c -> false, why);
    }

    /** {@link #find(ClassNode, ClassNode, Function, List)}, not counting objects of another class made in place of the game's ({@link #built}; {@code modClass}: the classes such an object may have). */
    static List<Tail> find(ClassNode before, ClassNode after, Function<String, String> places, Predicate<String> modClass, List<String> why) {
        List<Tail> out = new ArrayList<>();
        for (MethodNode a : after.methods) {
            if (!a.name.equals("<init>")) continue;
            MethodNode b = null;
            for (MethodNode m : before.methods) if (m.name.equals("<init>") && m.desc.equals(a.desc)) b = m;
            if (b == null) continue;
            List<AbstractInsnNode> bi = real(b), ai = real(delegated(a, before, after));
            ai = asBuilt(ai, exchanged(bi, ai, modClass));
            if (bi.size() == ai.size()) continue; // unchanged (or not by insertion)
            String place = places.apply(a.desc);
            String reason = place == null ? "the layer's class has no such constructor" : replayed(before, after, a.desc) ? "its hook runs at a place of its own"
                    : tail(bi, ai, a.desc, superCall(bi, before), place, out);
            if (reason != null) why.add("<init>" + a.desc + " (" + reason + ")");
        }
        if (out.size() > 1 && out.get(0).place().equals(GIVEN)) {
            for (Tail t : out) why.add("<init>" + t.desc() + " (more than one constructor changed)");
            out.clear();
        }
        return out;
    }

    /**
     * An object a transformer had a constructor of the game make in place of the game's own (Render Player API: {@code new ModelPlayer(0.0F, "main")} for
     * {@code new ModelBiped(0.0F)} in {@code RenderPlayer.<init>}). {@code was}: the game's class, {@code desc}: its constructor's descriptor, {@code ordinal}:
     * which of the objects made with that one; {@code now}, {@code nowDesc}: the other class and its constructor, which takes {@code more} after the same arguments.
     */
    record Built(String constructor, String was, String desc, int ordinal, String now, String nowDesc, List<AbstractInsnNode> more) {}

    /** The objects of another class every changed constructor makes, where the shim class has that constructor itself ({@link #places}). */
    static List<Built> built(ClassNode before, ClassNode after, Function<String, String> places, Predicate<String> modClass) {
        List<Built> out = new ArrayList<>();
        for (MethodNode a : after.methods) {
            if (!a.name.equals("<init>")) continue;
            String place = places.apply(a.desc);
            if (place == null || place.equals(GIVEN)) continue;
            for (MethodNode b : before.methods) {
                if (!b.name.equals("<init>") || !b.desc.equals(a.desc)) continue;
                List<AbstractInsnNode> bi = real(b);
                for (Exchange e : exchanged(bi, real(a), modClass)) {
                    int ordinal = 0;
                    for (Made m : made(bi)) {
                        if (m == e.was || m.type.equals(e.was.type) && m.at.equals(e.was.at)) break;
                        if (m.type.desc.equals(e.was.type.desc) && m.call.desc.equals(e.was.call.desc)) ordinal++;
                    }
                    out.add(new Built(a.desc, e.was.type.desc, e.was.call.desc, ordinal, e.now.type.desc, e.now.call.desc, e.more));
                }
            }
        }
        return out;
    }

    /** One {@code new X(...)}: the instruction that makes it, its place and the constructor call. */
    private record Made(TypeInsnNode type, Integer at, MethodInsnNode call) {}

    private record Exchange(Made was, Made now, List<AbstractInsnNode> more) {}

    /** The objects made in straight-line code, in the order of their {@code new}. */
    private static List<Made> made(List<AbstractInsnNode> code) {
        java.util.TreeMap<Integer, Made> out = new java.util.TreeMap<>();
        java.util.ArrayDeque<Integer> open = new java.util.ArrayDeque<>();
        for (int i = 0; i < code.size(); i++) {
            if (code.get(i) instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW) open.push(i);
            else if (code.get(i) instanceof MethodInsnNode m && m.getOpcode() == Opcodes.INVOKESPECIAL && m.name.equals("<init>") && !open.isEmpty()
                    && ((TypeInsnNode) code.get(open.peek())).desc.equals(m.owner)) {
                int at = open.pop();
                out.put(at, new Made((TypeInsnNode) code.get(at), at, m));
            }
        }
        return new ArrayList<>(out.values());
    }

    /**
     * The objects of a class of the mod's ({@code modClass}) made where the original made one of the game's, with the same arguments and maybe constants after
     * them. None when the code makes more or fewer objects than the original, or another one differs in any other way.
     */
    private static List<Exchange> exchanged(List<AbstractInsnNode> bi, List<AbstractInsnNode> ai, Predicate<String> modClass) {
        List<Made> was = made(bi), now = made(ai);
        List<Exchange> out = new ArrayList<>();
        if (was.size() != now.size()) return out;
        for (int i = 0; i < was.size(); i++) {
            Made w = was.get(i), n = now.get(i);
            if (w.type.desc.equals(n.type.desc) && w.call.desc.equals(n.call.desc)) continue;
            String args = w.call.desc.substring(0, w.call.desc.indexOf(')'));
            if (w.type.desc.equals(n.type.desc) || !modClass.test(n.type.desc) || !n.call.desc.startsWith(args)) return List.of();
            int more = Type.getArgumentTypes(n.call.desc).length - Type.getArgumentTypes(w.call.desc).length;
            int call = ai.indexOf(n.call);
            List<AbstractInsnNode> constants = new ArrayList<>(ai.subList(Math.max(0, call - more), call));
            for (AbstractInsnNode c : constants) if (!constant(c)) return List.of();
            out.add(new Exchange(w, n, constants));
        }
        return out;
    }

    private static boolean constant(AbstractInsnNode c) {
        return c instanceof LdcInsnNode || c instanceof IntInsnNode && c.getOpcode() != Opcodes.NEWARRAY
                || c.getOpcode() >= Opcodes.ACONST_NULL && c.getOpcode() <= Opcodes.DCONST_1;
    }

    /** The changed code with the game's own objects made again: what is left differs only by what the transformer inserted. */
    private static List<AbstractInsnNode> asBuilt(List<AbstractInsnNode> ai, List<Exchange> exchanged) {
        if (exchanged.isEmpty()) return ai;
        List<AbstractInsnNode> out = new ArrayList<>(ai);
        for (Exchange e : exchanged) {
            out.removeAll(e.more);
            out.set(out.indexOf(e.now.type), new TypeInsnNode(Opcodes.NEW, e.was.type.desc));
            out.set(out.indexOf(e.now.call), new MethodInsnNode(Opcodes.INVOKESPECIAL, e.was.type.desc, "<init>", e.was.call.desc, false));
        }
        return out;
    }

    /**
     * Adds a handler to the mixin that makes the mod's object where the shim class's constructor makes the game's (the shim's constructors make them in the original's
     * order). Static: some are made for the super constructor's call. {@code selector}: {@link CoremodInPlaceSwaps#selector}.
     */
    static void apply(ClassNode mixin, Built b, int n, String place, Function<String, String> selector) {
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "mcc$ctorBuilt$" + n, b.desc.replace(")V", ")L" + b.was + ";"), null, null);
        h.visitTypeInsn(Opcodes.NEW, b.now);
        h.visitInsn(Opcodes.DUP);
        int slot = 0;
        for (Type t : Type.getArgumentTypes(b.desc)) {
            h.visitVarInsn(t.getOpcode(Opcodes.ILOAD), slot);
            slot += t.getSize();
        }
        for (AbstractInsnNode c : b.more) h.instructions.add(c.clone(java.util.Map.of()));
        h.visitMethodInsn(Opcodes.INVOKESPECIAL, b.now, "<init>", b.nowDesc, false);
        h.visitInsn(Opcodes.ARETURN);
        h.visitMaxs(slot + 2 * b.more.size() + 2, slot);
        AnnotationNode at = new AnnotationNode(AT);
        at.values = new ArrayList<>(List.of("value", "NEW", "target", selector.apply("<init>" + h.desc).substring("<init>".length()), "ordinal", b.ordinal, "remap", Boolean.FALSE));
        AnnotationNode redirect = new AnnotationNode(REDIRECT);
        redirect.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(place)), "at", at, "remap", Boolean.FALSE, "require", 0));
        h.visibleAnnotations = new ArrayList<>(List.of(redirect));
        mixin.methods.add(h);
    }

    /**
     * A constructor the transformer gave more parameters (Render Player API: {@code ModelPlayer(float, boolean, String)}) and kept as a call of that one with
     * constants for the new parameters: the body it calls, with the constants in place of the parameters. {@code a} itself when it is anything else.
     */
    private static MethodNode delegated(MethodNode a, ClassNode before, ClassNode after) {
        List<AbstractInsnNode> code = real(a);
        if (code.size() < 3 || code.get(code.size() - 1).getOpcode() != Opcodes.RETURN
                || !(code.get(code.size() - 2) instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESPECIAL
                || !call.owner.equals(after.name) || !call.name.equals("<init>") || !call.desc.startsWith(a.desc.substring(0, a.desc.indexOf(')')))) return a;
        for (MethodNode m : before.methods) if (m.name.equals("<init>") && m.desc.equals(call.desc)) return a;
        Type[] own = Type.getArgumentTypes(a.desc), all = Type.getArgumentTypes(call.desc);
        if (all.length <= own.length || code.size() != 1 + all.length + 2 || !(code.get(0) instanceof VarInsnNode self) || self.var != 0) return a;
        int slots = 1;
        for (int i = 0; i < own.length; i++) {
            if (!(code.get(1 + i) instanceof VarInsnNode v) || v.var != slots || v.getOpcode() != own[i].getOpcode(Opcodes.ILOAD)) return a;
            slots += own[i].getSize();
        }
        java.util.Map<Integer, AbstractInsnNode> constants = new java.util.HashMap<>();
        int slot = slots;
        for (int i = own.length; i < all.length; i++) {
            AbstractInsnNode c = code.get(1 + i);
            if (!(c instanceof LdcInsnNode) && !(c instanceof IntInsnNode) && (c.getOpcode() < Opcodes.ACONST_NULL || c.getOpcode() > Opcodes.DCONST_1)) return a;
            constants.put(slot, c);
            slot += all[i].getSize();
        }
        MethodNode target = null;
        for (MethodNode m : after.methods) if (m.name.equals("<init>") && m.desc.equals(call.desc)) target = m;
        if (target == null) return a;
        MethodNode out = new MethodNode(a.access, "<init>", a.desc, null, null);
        int shift = slot - slots;
        for (AbstractInsnNode i : real(target)) {
            AbstractInsnNode copy;
            if (i instanceof VarInsnNode v && v.var >= slots && v.var < slot) {
                if (v.getOpcode() >= Opcodes.ISTORE) return a;
                copy = constants.get(v.var).clone(java.util.Map.of());
            } else if (i instanceof VarInsnNode v && v.var >= slot) {
                copy = new VarInsnNode(v.getOpcode(), v.var - shift);
            } else if (i instanceof IincInsnNode n && n.var >= slots) {
                if (n.var < slot) return a;
                copy = new IincInsnNode(n.var - shift, n.incr);
            } else {
                copy = i;
            }
            // an instruction can be in one list only; those with labels are compared by opcode and never copied into a tail
            out.instructions.add(copy == i ? i.clone(LABELS) : copy);
        }
        return out;
    }

    /** Gives every label a place of its own: the comparison reads only opcodes of jumps. */
    private static final java.util.Map<org.objectweb.asm.tree.LabelNode, org.objectweb.asm.tree.LabelNode> LABELS = new java.util.AbstractMap<>() {
        @Override
        public org.objectweb.asm.tree.LabelNode get(Object label) {
            return new org.objectweb.asm.tree.LabelNode();
        }

        @Override
        public java.util.Set<Entry<org.objectweb.asm.tree.LabelNode, org.objectweb.asm.tree.LabelNode>> entrySet() {
            return java.util.Set.of();
        }
    };

    /** The index of the super (or this) constructor call in the original constructor, or -1. */
    private static int superCall(List<AbstractInsnNode> code, ClassNode owner) {
        for (int i = 0; i < code.size(); i++) {
            if (code.get(i) instanceof MethodInsnNode m && m.getOpcode() == Opcodes.INVOKESPECIAL && m.name.equals("<init>")
                    && (m.owner.equals(owner.superName) || m.owner.equals(owner.name))) return i;
        }
        return -1;
    }

    /**
     * The code inserted before the super constructor call, right after it (head) and right before the one return (tail), in that order, as one list;
     * the rest of the constructor must be unchanged. Null reason = found.
     */
    private static String tail(List<AbstractInsnNode> bi, List<AbstractInsnNode> ai, String desc, int sup, String place, List<Tail> out) {
        if (ai.size() < bi.size() || bi.isEmpty()) return "not an insertion";
        if (bi.get(bi.size() - 1).getOpcode() != Opcodes.RETURN || ai.get(ai.size() - 1).getOpcode() != Opcodes.RETURN) return "no return at the end";
        for (AbstractInsnNode i : bi.subList(0, bi.size() - 1)) if (i.getOpcode() == Opcodes.RETURN) return "more than one return";
        for (AbstractInsnNode i : ai.subList(0, ai.size() - 1)) if (i.getOpcode() == Opcodes.RETURN) return "more than one return";
        int n = bi.size() - 1, added = ai.size() - bi.size();
        int start = sup + 1; // the head goes right after the super call
        List<AbstractInsnNode> inserted = null;
        for (int early = 0; early <= (sup < 0 ? 0 : added) && inserted == null; early++) {
            List<AbstractInsnNode> first = beforeSuper(bi, ai, start, early, desc);
            if (first == null) continue;
            for (int h = sup < 0 ? 0 : added - early; h >= 0 && inserted == null; h--) {
                boolean match = true;
                for (int i = start; i < n && match; i++) match = same(bi.get(i), ai.get(i + early + h));
                if (!match) continue;
                inserted = new ArrayList<>(first);
                inserted.addAll(ai.subList(start + early, start + early + h));
                inserted.addAll(ai.subList(n + early + h, ai.size() - 1));
            }
        }
        if (inserted == null) return "changed before its end";
        int slots = 1;
        for (Type t : Type.getArgumentTypes(desc)) slots += t.getSize();
        InsnList code = new InsnList();
        for (AbstractInsnNode i : inserted) {
            int t = i.getType();
            if (t == AbstractInsnNode.JUMP_INSN || t == AbstractInsnNode.TABLESWITCH_INSN || t == AbstractInsnNode.LOOKUPSWITCH_INSN
                    || t == AbstractInsnNode.INVOKE_DYNAMIC_INSN || t == AbstractInsnNode.MULTIANEWARRAY_INSN) return "branches";
            if (i instanceof VarInsnNode v && (v.var >= slots || v.getOpcode() >= Opcodes.ISTORE)) return "uses locals of its own";
            if (i instanceof IincInsnNode) return "uses locals of its own";
            code.add(i.clone(java.util.Map.of()));
        }
        if (code.size() == 0) return "nothing inserted";
        out.add(new Tail(desc, code, place));
        return null;
    }

    /**
     * The {@code count} instructions inserted somewhere in the first {@code start} ones (up to and with the super constructor call), empty for a count of 0;
     * null when these differ in another way or the inserted ones are not a piece of code of their own (they change an argument of the super constructor).
     */
    private static List<AbstractInsnNode> beforeSuper(List<AbstractInsnNode> bi, List<AbstractInsnNode> ai, int start, int count, String desc) {
        for (int at = 0; at < (count == 0 ? 1 : start); at++) {
            boolean match = true;
            for (int i = 0; i < start && match; i++) match = same(bi.get(i), ai.get(i < at ? i : i + count));
            // the same instruction around the insertion lets it start at more than one place: only one of them is whole statements
            if (match && (count == 0 || standsAlone(ai.subList(at, at + count), desc))) return ai.subList(at, at + count);
        }
        return null;
    }

    /** Whether straight-line code takes nothing from the operand stack that it did not put there, and leaves nothing on it. */
    private static boolean standsAlone(List<AbstractInsnNode> code, String desc) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "code", desc, null, null);
        for (AbstractInsnNode i : code) {
            int t = i.getType();
            if (t == AbstractInsnNode.JUMP_INSN || t == AbstractInsnNode.TABLESWITCH_INSN || t == AbstractInsnNode.LOOKUPSWITCH_INSN) return false;
            m.instructions.add(i.clone(java.util.Map.of()));
        }
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.RETURN));
        m.maxLocals = 256;
        m.maxStack = 2 * code.size() + 2;
        try {
            var frames = new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicInterpreter()).analyze("code", m);
            var end = frames[frames.length - 1];
            return end != null && end.getStackSize() == 0;
        } catch (org.objectweb.asm.tree.analysis.AnalyzerException | RuntimeException e) {
            return false;
        }
    }

    /** The instructions that execute (no labels, line numbers or frames). */
    private static List<AbstractInsnNode> real(MethodNode m) {
        List<AbstractInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) if (i.getOpcode() >= 0) out.add(i);
        return out;
    }

    static boolean same(AbstractInsnNode x, AbstractInsnNode y) {
        if (x.getOpcode() != y.getOpcode() || x.getType() != y.getType()) return false;
        if (x instanceof MethodInsnNode a && y instanceof MethodInsnNode b) return a.owner.equals(b.owner) && a.name.equals(b.name) && a.desc.equals(b.desc);
        if (x instanceof FieldInsnNode a && y instanceof FieldInsnNode b) return a.owner.equals(b.owner) && a.name.equals(b.name) && a.desc.equals(b.desc);
        if (x instanceof VarInsnNode a && y instanceof VarInsnNode b) return a.var == b.var;
        if (x instanceof TypeInsnNode a && y instanceof TypeInsnNode b) return a.desc.equals(b.desc);
        if (x instanceof LdcInsnNode a && y instanceof LdcInsnNode b) return a.cst.equals(b.cst);
        if (x instanceof IntInsnNode a && y instanceof IntInsnNode b) return a.operand == b.operand;
        return true; // jumps compare by opcode (their targets may move with the insertion)
    }

    /**
     * Adds the tail's code as {@code mcc$ctorTail$<class>$<n>(constructor parameters)} and a TAIL injection that calls it: into the shim's constructor with those
     * parameters, or into every constructor of the target with the legacy arguments taken from the shim class. {@code target}: the Minecraft class (legacy name), {@code fields}: rewrites reads and
     * writes of fields the transformer added.
     */
    static void apply(ClassNode mixin, String target, Tail tail, int n, java.util.function.Consumer<InsnList> fields) {
        // the class in the name: with the same one in a class and its subclass (Nether API changes Biome and BiomeHell), the superclass's constructor
        // ran the subclass's code and never its own
        String body = TAIL_PREFIX + target.replace('/', '_') + "$" + n;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, body, tail.desc(), null, null);
        InsnList code = new InsnList();
        for (AbstractInsnNode i : tail.code()) code.add(i.clone(java.util.Map.of()));
        fields.accept(code);
        m.instructions = code;
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.RETURN));
        int slots = 1;
        Type[] args = Type.getArgumentTypes(tail.desc());
        for (Type t : args) slots += t.getSize();
        m.maxLocals = slots;
        m.maxStack = code.size() + 4;
        mixin.methods.add(m);

        if (!tail.place().equals(GIVEN)) {
            mixin.methods.add(direct(mixin.name, body, tail, args, slots));
            return;
        }
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, body + "$inject", "(L" + CI + ";)V", null, null);
        Label skip = new Label();
        h.visitVarInsn(Opcodes.ALOAD, 0);
        // the constructor's descriptor (legacy names): the shim class gives the arguments in that version's shape (1.6.4's EntityPlayerMP takes a name)
        h.visitLdcInsn(tail.desc());
        h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, target, TAKE, "(Ljava/lang/String;)[Ljava/lang/Object;", false);
        h.visitVarInsn(Opcodes.ASTORE, 2);
        h.visitVarInsn(Opcodes.ALOAD, 2);
        h.visitJumpInsn(Opcodes.IFNULL, skip);
        h.visitVarInsn(Opcodes.ALOAD, 2);
        h.visitInsn(Opcodes.ARRAYLENGTH);
        h.visitIntInsn(Opcodes.BIPUSH, args.length);
        h.visitJumpInsn(Opcodes.IF_ICMPNE, skip);
        for (int i = 0; i < args.length; i++) {
            h.visitVarInsn(Opcodes.ALOAD, 2);
            h.visitIntInsn(Opcodes.BIPUSH, i);
            h.visitInsn(Opcodes.AALOAD);
            h.visitTypeInsn(Opcodes.INSTANCEOF, boxed(args[i]));
            h.visitJumpInsn(Opcodes.IFEQ, skip);
        }
        h.visitVarInsn(Opcodes.ALOAD, 0);
        for (int i = 0; i < args.length; i++) {
            h.visitVarInsn(Opcodes.ALOAD, 2);
            h.visitIntInsn(Opcodes.BIPUSH, i);
            h.visitInsn(Opcodes.AALOAD);
            h.visitTypeInsn(Opcodes.CHECKCAST, boxed(args[i]));
            unbox(h, args[i]);
        }
        h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, mixin.name, body, tail.desc(), false);
        h.visitLabel(skip);
        h.visitInsn(Opcodes.RETURN);
        h.visitMaxs(slots + 4, 3);
        h.visibleAnnotations = new ArrayList<>(List.of(atTail("<init>")));
        mixin.methods.add(h);
    }

    /** The handler in the shim's own constructor with the tail's parameters: Mixin gives it the arguments. */
    private static MethodNode direct(String mixin, String body, Tail tail, Type[] args, int slots) {
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, body + "$inject", tail.desc().replace(")V", "L" + CI + ";)V"), null, null);
        h.visitVarInsn(Opcodes.ALOAD, 0);
        int slot = 1;
        for (Type t : args) {
            h.visitVarInsn(t.getOpcode(Opcodes.ILOAD), slot);
            slot += t.getSize();
        }
        h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, mixin, body, tail.desc(), false);
        h.visitInsn(Opcodes.RETURN);
        h.visitMaxs(slots, slots + 1);
        h.visibleAnnotations = new ArrayList<>(List.of(atTail(tail.place())));
        return h;
    }

    private static AnnotationNode atTail(String method) {
        AnnotationNode at = new AnnotationNode(AT);
        at.values = new ArrayList<>(List.of("value", "TAIL"));
        AnnotationNode inject = new AnnotationNode(INJECT);
        inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(method)), "at", new ArrayList<>(List.of(at)),
                "remap", Boolean.FALSE, "require", 0));
        return inject;
    }

    static String boxed(Type t) {
        return switch (t.getSort()) {
            case Type.BOOLEAN -> "java/lang/Boolean";
            case Type.BYTE -> "java/lang/Byte";
            case Type.CHAR -> "java/lang/Character";
            case Type.SHORT -> "java/lang/Short";
            case Type.INT -> "java/lang/Integer";
            case Type.LONG -> "java/lang/Long";
            case Type.FLOAT -> "java/lang/Float";
            case Type.DOUBLE -> "java/lang/Double";
            default -> t.getInternalName();
        };
    }

    static void unbox(MethodNode h, Type t) {
        String owner = boxed(t);
        switch (t.getSort()) {
            case Type.BOOLEAN -> h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "booleanValue", "()Z", false);
            case Type.BYTE -> h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "byteValue", "()B", false);
            case Type.CHAR -> h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "charValue", "()C", false);
            case Type.SHORT -> h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "shortValue", "()S", false);
            case Type.INT -> h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "intValue", "()I", false);
            case Type.LONG -> h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "longValue", "()J", false);
            case Type.FLOAT -> h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "floatValue", "()F", false);
            case Type.DOUBLE -> h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "doubleValue", "()D", false);
            default -> { }
        }
    }
}
