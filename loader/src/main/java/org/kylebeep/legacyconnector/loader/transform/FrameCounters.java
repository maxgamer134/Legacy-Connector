package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Old mods count time in drawn frames: an overlay's {@code counter -= 1} in a HUD handler, a title's {@code ticks++} in a render tick. At 144
 * frames a second such a time is over in less than half of what it takes at 60, and an overlay that the game's ticks keep alive goes out
 * between two of them. The step of such a counter asks {@code FrameSteps.step}, which gives it at most 60 times a second.
 *
 * <p>Only whole numbers of the mod's own that are a time by their shape are taken: stepped by a constant in one direction only, compared for
 * more or less, and set anew elsewhere (a time left) or set back to a constant (a time passed). Everything that counts within a frame, or
 * that something else reads as more than a time, or that steps once for each game tick, is left as it is; see {@link #time}.</p>
 */
final class FrameCounters {
    static final String STEPS = "org/kylebeep/legacyconnector/core/FrameSteps";
    /** Calls followed from a drawing method into the mod's own code. */
    private static final int DEPTH = 3;

    private static final Pattern EVENT = Pattern.compile("\\(L[^;]*(net/minecraftforge/client/event/(RenderGameOverlayEvent(\\$[A-Za-z]+)?|RenderWorldLastEvent|RenderHandEvent|DrawBlockHighlightEvent"
            + "|RenderLivingEvent(\\$[A-Za-z$]+)?|RenderPlayerEvent(\\$(Pre|Post|Specials[A-Za-z$]*))?|GuiScreenEvent\\$DrawScreenEvent(\\$[A-Za-z]+)?)"
            + "|gameevent/TickEvent\\$RenderTickEvent);\\)V");
    /** What the game calls while it draws, by name and parameters. */
    private static final Map<String, Pattern> DRAWING = Map.ofEntries(
            entry("renderTileEntityAt", "\\(L[^;]+;DDDFI?\\)V"), entry("renderTileEntityFast", "\\(L[^;]+;DDDFIFL[^;]+;\\)V"),
            entry("render", "\\((L[^;]+;DDDFIF|Lnet/minecraft/entity/Entity;FFFFFF|L[^;]+/net/minecraft/entity/Entity;FFFFFF)\\)V"),
            entry("doRender", "\\(L[^;]+;DDDFF\\)V"), entry("doRenderLayer", "\\(L[^;]+;FFFFFFF\\)V"),
            entry("setRotationAngles", "\\(FFFFFFL[^;]+/Entity;\\)V"),
            entry("renderItem", "\\(L[^;]+/IItemRenderer\\$ItemRenderType;L[^;]+/ItemStack;\\[Ljava/lang/Object;\\)V"),
            entry("renderByItem", "\\(L[^;]+/ItemStack;F?\\)V"), entry("drawScreen", "\\(IIF\\)V"),
            entry("drawGuiContainerBackgroundLayer", "\\(FII\\)V"), entry("drawGuiContainerForegroundLayer", "\\(II\\)V"),
            entry("renderParticle", "\\(L[^;]+;(L[^;]+/Entity;)?FFFFFF\\)V"), entry("renderHelmetOverlay", "\\(.*\\)V"));
    /** Asked once for each press or movement of the mouse: a step beside one of these follows the player's hand, not the time. */
    static final Set<String> PRESSES = Set.of("getEventKeyState", "getEventButtonState", "getEventKey", "getEventButton", "isPressed", "getDWheel", "getEventDWheel",
            "getDX", "getDY", "getEventDX", "getEventDY");
    static final Set<String> CLOCKS = Set.of("currentTimeMillis", "nanoTime", "getSystemTime");

    private FrameCounters() {}

    private static Map.Entry<String, Pattern> entry(String name, String desc) {
        return Map.entry(name, Pattern.compile(desc));
    }

    /** One method and what is known of the way the drawing reaches it. */
    static final class Drawn {
        final ClassNode owner;
        final MethodNode method;
        /** Run more than once in a frame by a loop; run in each frame, whatever the state; run once for each change of something, as of the game's time. */
        boolean looped, always, once;
        boolean entry;

        Drawn(ClassNode owner, MethodNode method) {
            this.owner = owner;
            this.method = method;
        }
    }

    /** One field and all that the jar does with it. */
    private static final class Uses {
        final List<AbstractInsnNode> steps = new ArrayList<>();   // the constants, in drawing methods
        final Set<MethodNode> stepMethods = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        /** Methods that hand its value on, by {@code owner.name desc}. */
        final Set<String> getters = new HashSet<>();
        boolean up, down, setConstant, set, ordered, no;
    }

    /** The methods of the jar that run while something is drawn, and only then. */
    static Map<MethodNode, Drawn> drawn(Map<String, ClassNode> nodes, Hierarchy hierarchy) {
        Map<MethodNode, Drawn> drawn = reach(nodes);
        if (!drawn.isEmpty()) dropShared(nodes, hierarchy, drawn);
        return drawn;
    }

    /** The counters taken, as {@code Class.field}, in order. */
    static Set<String> apply(Map<String, ClassNode> nodes, Map<MethodNode, Drawn> drawn) {
        Map<String, Uses> fields = new HashMap<>();
        // first the steps, then all other uses of the fields that have one
        for (Drawn d : drawn.values()) {
            for (AbstractInsnNode insn : d.method.instructions) {
                if (!(insn instanceof FieldInsnNode put) || !isPut(put)) continue;
                AbstractInsnNode constant = step(put);
                String key = constant == null ? null : field(nodes, put);
                if (key != null) fields.computeIfAbsent(key, k -> new Uses());
            }
        }
        if (fields.isEmpty()) return Set.of();
        Set<String> drawnCalls = new HashSet<>();
        for (Drawn d : drawn.values()) calls(d.method, drawnCalls);
        for (ClassNode node : nodes.values()) {
            for (MethodNode m : node.methods) uses(nodes, node, m, drawn.get(m), drawnCalls.contains(m.name + m.desc), fields);
        }
        askedThroughGetters(nodes, drawn, fields);
        Set<String> taken = new TreeSet<>();
        for (Map.Entry<String, Uses> e : fields.entrySet()) {
            Uses u = e.getValue();
            if (!time(u)) continue;
            for (AbstractInsnNode constant : u.steps) {
                boolean wide = opcodeAfter(constant) == Opcodes.LADD || opcodeAfter(constant) == Opcodes.LSUB;
                method(u, constant).instructions.insert(constant, new MethodInsnNode(Opcodes.INVOKESTATIC, STEPS, "step", wide ? "(J)J" : "(I)I", false));
            }
            taken.add(e.getKey().substring(e.getKey().lastIndexOf('/') + 1));
        }
        return taken;
    }

    /** A time left: counted down, compared, set anew. A time passed: counted up, compared, set back to a constant. */
    private static boolean time(Uses u) {
        if (u.no || u.steps.isEmpty() || !u.ordered || u.up == u.down) return false;
        return u.down ? u.set || u.setConstant : u.setConstant;
    }

    private static MethodNode method(Uses u, AbstractInsnNode insn) {
        for (MethodNode m : u.stepMethods) if (m.instructions.contains(insn)) return m;
        throw new IllegalStateException("no method holds the step");
    }

    /** The drawing methods and the mod's own methods they call. */
    private static Map<MethodNode, Drawn> reach(Map<String, ClassNode> nodes) {
        Map<MethodNode, Drawn> all = new IdentityHashMap<>();
        List<Drawn> level = new ArrayList<>();
        for (ClassNode node : nodes.values()) {
            for (MethodNode m : node.methods) {
                if (m.instructions.size() == 0 || !draws(m)) continue;
                Drawn d = new Drawn(node, m);
                d.entry = d.always = true;
                all.put(m, d);
                level.add(d);
            }
        }
        for (int depth = 0; depth < DEPTH && !level.isEmpty(); depth++) {
            List<Drawn> next = new ArrayList<>();
            for (Drawn d : level) {
                Flow flow = new Flow(d.method);
                for (AbstractInsnNode insn : d.method.instructions) {
                    if (!(insn instanceof MethodInsnNode call) || call.name.startsWith("<")) continue;
                    ClassNode owner = declaring(nodes, call.owner, call.name, call.desc);
                    if (owner == null) continue;
                    MethodNode target = find(owner, call.name, call.desc);
                    if (target.instructions.size() == 0) continue;
                    Drawn t = all.get(target);
                    if (t == null) {
                        all.put(target, t = new Drawn(owner, target));
                        next.add(t);
                    }
                    boolean looped = d.looped || flow.looped(insn), always = d.always && flow.straight(insn), once = d.once || flow.once(insn, null);
                    // what a method learns late is passed on to the methods it calls
                    if ((looped && !t.looped || always && !t.always || once && !t.once) && !next.contains(t)) next.add(t);
                    t.looped |= looped;
                    t.always |= always;
                    t.once |= once;
                }
            }
            level = next;
        }
        return all;
    }

    private static boolean draws(MethodNode m) {
        if ((m.access & Opcodes.ACC_STATIC) == 0) {
            Pattern p = DRAWING.get(m.name);
            if (p != null && p.matcher(m.desc).matches()) return true;
        }
        return EVENT.matcher(m.desc).matches();
    }

    /** Takes out what is also run by something other than the drawing: called by the mod's other code, by the game or as a handler of its own. */
    private static void dropShared(Map<String, ClassNode> nodes, Hierarchy hierarchy, Map<MethodNode, Drawn> drawn) {
        ArrayDeque<Drawn> out = new ArrayDeque<>();
        Set<String> otherCalls = new HashSet<>();
        for (ClassNode node : nodes.values()) {
            for (MethodNode m : node.methods) if (!drawn.containsKey(m)) calls(m, otherCalls);
        }
        for (Drawn d : drawn.values()) {
            if (d.entry) continue;
            if (otherCalls.contains(d.method.name + d.method.desc) || handler(d.method) || ofTheGame(nodes, hierarchy, d)) out.add(d);
        }
        // the methods it calls are run by others too then
        while (!out.isEmpty()) {
            Drawn d = out.poll();
            if (drawn.remove(d.method) == null) continue;
            Set<String> calls = new HashSet<>();
            calls(d.method, calls);
            for (Drawn t : drawn.values()) if (!t.entry && calls.contains(t.method.name + t.method.desc)) out.add(t);
        }
    }

    private static void calls(MethodNode m, Set<String> out) {
        for (AbstractInsnNode insn : m.instructions) {
            if (insn instanceof MethodInsnNode call) out.add(call.name + call.desc);
            else if (insn instanceof InvokeDynamicInsnNode dynamic) {
                for (Object arg : dynamic.bsmArgs) if (arg instanceof org.objectweb.asm.Handle h) out.add(h.getName() + h.getDesc());
            }
        }
    }

    private static boolean handler(MethodNode m) {
        return m.visibleAnnotations != null && m.visibleAnnotations.stream().anyMatch(a -> a.desc.endsWith("/SubscribeEvent;"));
    }

    /** Whether a class or interface outside the jar has the method: the game or another mod may call it at any time. */
    private static boolean ofTheGame(Map<String, ClassNode> nodes, Hierarchy hierarchy, Drawn d) {
        if ((d.method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0) return false;
        ArrayDeque<String> types = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        types.add(d.owner.name);
        while (!types.isEmpty()) {
            String type = types.poll();
            if (type == null || !seen.add(type)) continue;
            ClassNode local = nodes.get(type);
            if (local != null) {
                types.add(local.superName == null ? "java/lang/Object" : local.superName);
                types.addAll(local.interfaces);
                continue;
            }
            ClassInfo info = hierarchy.find(type);
            if (info == null) {
                if (!type.startsWith("java/")) return true; // not known: taken for one that has it
                continue;
            }
            if (info.hasMethod(d.method.name, d.method.desc)) return true;
            if (info.superName != null) types.add(info.superName);
            types.addAll(info.interfaces);
        }
        return false;
    }

    /** {@code if (time() == 20)} in a drawing method, where {@code time()} answers with the field. */
    private static void askedThroughGetters(Map<String, ClassNode> nodes, Map<MethodNode, Drawn> drawn, Map<String, Uses> fields) {
        Map<String, List<Uses>> getters = new HashMap<>();
        for (Uses u : fields.values()) for (String getter : u.getters) getters.computeIfAbsent(getter, k -> new ArrayList<>()).add(u);
        if (getters.isEmpty()) return;
        for (Drawn d : drawn.values()) {
            ExactQuestions questions = null;
            for (AbstractInsnNode insn : d.method.instructions) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                ClassNode owner = declaring(nodes, call.owner, call.name, call.desc);
                List<Uses> asked = owner == null ? null : getters.get(owner.name + '.' + call.name + ' ' + call.desc);
                if (asked == null) continue;
                if (questions == null) questions = new ExactQuestions(d.method);
                if (questions.of(call, Set.of()) == ExactQuestions.Answer.NUMBER) for (Uses u : asked) u.no = true;
            }
        }
    }

    /** What method {@code m} does with the fields. */
    private static void uses(Map<String, ClassNode> nodes, ClassNode node, MethodNode m, Drawn d, boolean calledByDrawn, Map<String, Uses> fields) {
        if (m.instructions.size() == 0) return;
        Flow flow = null;
        ExactQuestions questions = null;
        Set<AbstractInsnNode> sums = null;
        boolean start = m.name.startsWith("<"), number = "IJSB".indexOf(m.desc.charAt(m.desc.length() - 1)) >= 0;
        for (AbstractInsnNode insn : m.instructions) {
            if (!(insn instanceof FieldInsnNode f)) continue;
            String key = field(nodes, f);
            Uses u = key == null ? null : fields.get(key);
            if (u == null) continue;
            if (flow == null) flow = new Flow(m);
            if (isPut(f)) {
                AbstractInsnNode constant = step(f);
                if (constant != null) {
                    boolean less = (constantOf(constant) < 0) != subtracts(constant);
                    if (less) u.down = true; else u.up = true;
                    if (d == null) { // a click or the ticks move it as well
                        u.no = true;
                        continue;
                    }
                    if (d.looped || flow.looped(f) || flow.asks(PRESSES) || flow.asks(CLOCKS) || d.once || flow.once(f, f.name)) u.no = true;
                    u.steps.add(constant);
                    u.stepMethods.add(m);
                } else if (!start) {
                    boolean plain = isConstant(previous(f));
                    if (plain) u.setConstant = true; else u.set = true;
                    // set in every frame: it counts something of one frame. Computed while drawing: more than a time. Set by a method of its own
                    // that gives a list a part or takes one: it counts the parts, and what else is done to them in each frame would no longer fit
                    if (d != null && (!plain || d.always && flow.straight(f)) || calledByDrawn && flow.collects() && !steps(m, f)) u.no = true;
                }
            }
            if (isPut(f) && !valueKept(f)) continue;
            if (d != null || number) {
                if (questions == null) {
                    questions = new ExactQuestions(m);
                    sums = stepSums(m); // the new value is looked at where it is written
                }
                AbstractInsnNode value = isPut(f) ? next(f) == null ? null : questions.top(next(f)) : f;
                if (value != null && number && questions.returns(value, sums)) u.getters.add(node.name + '.' + m.name + ' ' + m.desc);
                if (d != null && value != null) {
                    ExactQuestions.Answer asked = questions.of(value, sums);
                    if (asked == ExactQuestions.Answer.NUMBER || asked == ExactQuestions.Answer.ZERO && flow.stepBefore(f, u) && !flow.positiveBefore(nodes, key, u)) u.no = true;
                }
            }
            switch (compared(isPut(f) ? next(f) : afterRead(f), previous(owner(f)), flow)) {
                case ORDER -> u.ordered = true;
                case ZERO -> { if (d != null && flow.stepBefore(f, u) && !flow.positiveBefore(nodes, key, u)) u.no = true; }
                case BOUND -> u.no = true;
                case EQUAL -> { if (d != null) u.no = true; }
                case INDEX -> u.no = true;
                default -> { }
            }
        }
    }

    private enum Compared { NOT, ORDER, ZERO, EQUAL, INDEX, BOUND }

    /**
     * How the value on the stack before {@code insn} is asked: for more or less, for zero, for one certain number, as a place in a list, or as the number of
     * rounds of a loop. {@code before}: what stands before the read.
     */
    private static Compared compared(AbstractInsnNode insn, AbstractInsnNode before, Flow flow) {
        boolean zero = true;
        for (int i = 0; insn != null && i < 5; i++, insn = next(insn)) {
            int op = insn.getOpcode();
            if (op >= Opcodes.IALOAD && op <= Opcodes.SALOAD) return Compared.INDEX;
            if (insn instanceof MethodInsnNode call) {
                // something is looked up by it; its text is not
                boolean object = call.desc.startsWith("(I)L") && (!call.owner.startsWith("java/lang/") || call.owner.equals("java/lang/Integer"));
                return object || call.desc.startsWith("(I)") && (call.name.equals("get") || call.name.equals("charAt")) ? Compared.INDEX : Compared.NOT;
            }
            if (insn instanceof JumpInsnNode) {
                if (op >= Opcodes.IF_ICMPLT && op <= Opcodes.IF_ICMPLE && (flow.counts(before) || flow.counts(previous(insn)))) return Compared.BOUND;
                return switch (op) {
                    case Opcodes.IFLT, Opcodes.IFGE, Opcodes.IFGT, Opcodes.IFLE, Opcodes.IF_ICMPLT, Opcodes.IF_ICMPGE, Opcodes.IF_ICMPGT, Opcodes.IF_ICMPLE -> Compared.ORDER;
                    case Opcodes.IFEQ, Opcodes.IFNE -> zero ? Compared.ZERO : Compared.EQUAL;
                    case Opcodes.IF_ICMPEQ, Opcodes.IF_ICMPNE -> Compared.EQUAL;
                    default -> Compared.NOT;
                };
            }
            if (op == Opcodes.LCONST_0 || op == Opcodes.LCMP) continue;
            if (isConstant(insn) || op == Opcodes.IREM || op == Opcodes.LREM) zero = false;
            else if (op == Opcodes.ILOAD || op == Opcodes.LLOAD || op == Opcodes.GETSTATIC) zero = false;
            else if (op != Opcodes.ALOAD && op != Opcodes.GETFIELD && op != Opcodes.I2L) return Compared.NOT;
        }
        return Compared.NOT;
    }

    /** The instruction that puts the thing on the stack whose field is read, or the read itself. */
    private static AbstractInsnNode owner(FieldInsnNode f) {
        AbstractInsnNode n = f.getOpcode() == Opcodes.GETFIELD ? previous(f) : f;
        while (n instanceof FieldInsnNode g && g.getOpcode() == Opcodes.GETFIELD) n = previous(n);
        return n == null ? f : n;
    }

    /** Behind the read of a field: past the copy of its old value a {@code counter--} in an expression leaves. */
    private static AbstractInsnNode afterRead(FieldInsnNode read) {
        AbstractInsnNode n = next(read);
        if (n == null || n.getOpcode() < Opcodes.DUP || n.getOpcode() > Opcodes.DUP2_X2) return n;
        while (n != null && !(n instanceof FieldInsnNode)) n = next(n);
        return n == null ? null : next(n);
    }

    /** Whether the written value stays on the stack for an expression ({@code --counter}). */
    private static boolean valueKept(FieldInsnNode put) {
        AbstractInsnNode before = previous(put);
        return before != null && before.getOpcode() >= Opcodes.DUP && before.getOpcode() <= Opcodes.DUP2_X2;
    }

    /** The constant of {@code field = field +- constant}, or null. */
    private static AbstractInsnNode step(FieldInsnNode put) {
        char type = put.desc.length() == 1 ? put.desc.charAt(0) : 'L';
        if ("BSIJ".indexOf(type) < 0) return null;
        AbstractInsnNode add = noCast(previous(put));
        if (add == null) return null;
        int op = add.getOpcode();
        if (type == 'J' ? op != Opcodes.LADD && op != Opcodes.LSUB : op != Opcodes.IADD && op != Opcodes.ISUB) return null;
        AbstractInsnNode constant = previous(add);
        if (constant == null || !isConstant(constant) || constantOf(constant) == 0) return null;
        AbstractInsnNode read = previous(constant);
        while (read != null && read.getOpcode() >= Opcodes.DUP && read.getOpcode() <= Opcodes.DUP2_X2) read = previous(read);
        return read instanceof FieldInsnNode f && !isPut(f) && f.name.equals(put.name) && f.desc.equals(put.desc) && f.owner.equals(put.owner) ? constant : null;
    }

    /** The sums of all steps of the method. */
    private static Set<AbstractInsnNode> stepSums(MethodNode m) {
        Set<AbstractInsnNode> sums = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (AbstractInsnNode insn : m.instructions) if (insn instanceof FieldInsnNode f && isPut(f) && step(f) != null) sums.add(noCast(previous(f)));
        return sums;
    }

    private static boolean steps(MethodNode m, FieldInsnNode field) {
        for (AbstractInsnNode insn : m.instructions) if (insn instanceof FieldInsnNode f && isPut(f) && f.name.equals(field.name) && step(f) != null) return true;
        return false;
    }

    private static boolean subtracts(AbstractInsnNode constant) {
        int op = opcodeAfter(constant);
        return op == Opcodes.ISUB || op == Opcodes.LSUB;
    }

    private static int opcodeAfter(AbstractInsnNode insn) {
        AbstractInsnNode n = next(insn);
        return n == null ? -1 : n.getOpcode();
    }

    /** Back over the narrowing to byte or short and the copies made for an expression. */
    private static AbstractInsnNode noCast(AbstractInsnNode insn) {
        while (insn != null && (insn.getOpcode() == Opcodes.I2B || insn.getOpcode() == Opcodes.I2S
                || insn.getOpcode() >= Opcodes.DUP && insn.getOpcode() <= Opcodes.DUP2_X2)) insn = previous(insn);
        return insn;
    }

    static boolean isPut(FieldInsnNode f) {
        return f.getOpcode() == Opcodes.PUTFIELD || f.getOpcode() == Opcodes.PUTSTATIC;
    }

    private static boolean isConstant(AbstractInsnNode insn) {
        if (insn == null) return false;
        int op = insn.getOpcode();
        return op >= Opcodes.ICONST_M1 && op <= Opcodes.LCONST_1 || op == Opcodes.BIPUSH || op == Opcodes.SIPUSH
                || insn instanceof LdcInsnNode ldc && (ldc.cst instanceof Integer || ldc.cst instanceof Long);
    }

    private static long constantOf(AbstractInsnNode insn) {
        int op = insn.getOpcode();
        if (insn instanceof InsnNode) return op >= Opcodes.LCONST_0 ? op - Opcodes.LCONST_0 : op - Opcodes.ICONST_0;
        if (insn instanceof IntInsnNode i) return i.operand;
        return ((Number) ((LdcInsnNode) insn).cst).longValue();
    }

    /** {@code owner.name} of a field the jar itself declares, or null. */
    static String field(Map<String, ClassNode> nodes, FieldInsnNode f) {
        for (ClassNode c = nodes.get(f.owner); c != null; c = nodes.get(c.superName)) {
            for (FieldNode field : c.fields) if (field.name.equals(f.name) && field.desc.equals(f.desc)) return c.name + "." + f.name;
        }
        return null;
    }

    private static ClassNode declaring(Map<String, ClassNode> nodes, String owner, String name, String desc) {
        for (ClassNode c = nodes.get(owner); c != null; c = nodes.get(c.superName)) if (find(c, name, desc) != null) return c;
        return null;
    }

    private static MethodNode find(ClassNode node, String name, String desc) {
        for (MethodNode m : node.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    static AbstractInsnNode next(AbstractInsnNode insn) {
        do insn = insn.getNext(); while (insn != null && insn.getOpcode() < 0);
        return insn;
    }

    static AbstractInsnNode previous(AbstractInsnNode insn) {
        if (insn == null) return null;
        do insn = insn.getPrevious(); while (insn != null && insn.getOpcode() < 0);
        return insn;
    }

    /** The jumps of one method. */
    static final class Flow {
        private final MethodNode method;
        private final List<int[]> jumps = new ArrayList<>();
        private int firstSwitch = Integer.MAX_VALUE;

        Flow(MethodNode method) {
            this.method = method;
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof JumpInsnNode j) jumps.add(new int[] {at(j), at(j.label)});
                else if (insn instanceof TableSwitchInsnNode || insn instanceof LookupSwitchInsnNode) firstSwitch = Math.min(firstSwitch, at(insn));
            }
        }

        private int at(AbstractInsnNode insn) {
            return method.instructions.indexOf(insn);
        }

        boolean looped(AbstractInsnNode insn) {
            int p = at(insn);
            return jumps.stream().anyMatch(j -> j[1] <= p && p <= j[0]);
        }

        /** No jump leads past it: it runs whenever the method runs. */
        boolean straight(AbstractInsnNode insn) {
            int p = at(insn);
            return p < firstSwitch && jumps.stream().noneMatch(j -> j[0] < p && p < j[1]);
        }

        /**
         * Whether it runs only when something has changed, which is noted down at once ({@code if (time != last) last = time;}, {@code if (ticked) ticked =
         * false;}): it follows that, not the frames, and none of its runs may be left out. {@code own}: the field stepped, whose own questions are no such thing.
         */
        boolean once(AbstractInsnNode insn, String own) {
            int p = at(insn);
            for (int[] j : jumps) {
                if (j[0] >= p || j[1] < j[0]) continue;
                AbstractInsnNode asked = method.instructions.get(j[0]);
                if (asked.getOpcode() == Opcodes.GOTO) continue;
                int from = j[0], to = j[1];
                if (to <= p) { // if (unchanged) return;
                    AbstractInsnNode end = previous(method.instructions.get(to));
                    if (end == null || end.getOpcode() < Opcodes.IRETURN || end.getOpcode() > Opcodes.RETURN) continue;
                    from = to;
                    to = method.instructions.size();
                }
                Set<String> read = new HashSet<>();
                boolean call = false; // compared with something asked for: a clock the field may also follow step by step
                AbstractInsnNode n = previous(asked);
                for (int i = 0; n != null && i < 8 && !(n instanceof JumpInsnNode) && !(n instanceof FieldInsnNode f && isPut(f)); i++, n = previous(n)) {
                    if (n instanceof FieldInsnNode f && !f.name.equals(own)) read.add(f.owner + '.' + f.name);
                    call |= n instanceof MethodInsnNode;
                }
                if (read.isEmpty()) continue;
                for (int q = from + 1; q < to; q++) {
                    if (method.instructions.get(q) instanceof FieldInsnNode put && isPut(put) && read.contains(put.owner + '.' + put.name) && (call || step(put) == null)
                            && with(from, p, q)) return true;
                }
            }
            return false;
        }

        /** Whether {@code q} runs whenever {@code p} does: what leads past {@code q} behind {@code from} leads past {@code p} as well. */
        private boolean with(int from, int p, int q) {
            return jumps.stream().noneMatch(j -> j[0] > from && j[0] < q && q < j[1] && !(j[0] < p && p < j[1]));
        }

        /** Whether it reads the variable a loop of the method counts with. */
        boolean counts(AbstractInsnNode insn) {
            if (!(insn instanceof VarInsnNode v) || v.getOpcode() != Opcodes.ILOAD) return false;
            for (AbstractInsnNode n : method.instructions) if (n instanceof IincInsnNode i && i.var == v.var && looped(i)) return true;
            return false;
        }

        /** Whether the method puts something into a list or takes something out. */
        boolean collects() {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && call.owner.startsWith("java/util/") && (call.name.startsWith("add") || call.name.startsWith("remove"))) return true;
            }
            return false;
        }

        boolean asks(Set<String> names) {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && names.contains(call.name)) return true;
                // how far the mouse went since the last frame
                if (names == PRESSES && insn instanceof FieldInsnNode f && f.owner.endsWith("/MouseHelper")) return true;
            }
            return false;
        }

        /** Whether the method has stepped the field before {@code insn}. */
        boolean stepBefore(AbstractInsnNode insn, Uses u) {
            for (AbstractInsnNode s = insn; s != null; s = s.getPrevious()) if (u.steps.contains(s)) return true;
            return false;
        }

        /** Whether the first step stands behind the question for more than zero: then zero is met once, not in each frame. */
        boolean positiveBefore(Map<String, ClassNode> nodes, String key, Uses u) {
            for (AbstractInsnNode insn : method.instructions) {
                if (u.steps.contains(insn)) return false;
                if (!(insn instanceof FieldInsnNode f) || isPut(f) || !key.equals(field(nodes, f))) continue;
                AbstractInsnNode n = next(f);
                if (n != null && n.getOpcode() == Opcodes.LCONST_0) n = next(n);
                if (n != null && n.getOpcode() == Opcodes.LCMP) n = next(n);
                if (n instanceof JumpInsnNode j && j.getOpcode() == Opcodes.IFLE) {
                    int to = at(j.label);
                    return u.steps.stream().filter(s -> method.instructions.contains(s)).allMatch(s -> at(s) > at(j) && at(s) < to);
                }
            }
            return false;
        }
    }
}
