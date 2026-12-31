package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import org.kylebeep.legacyconnector.loader.transform.ForwardStage;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Hooks at {@code player.getAbilities().instabuild} and at the {@code stack.shrink(n)} behind it, the way mods make a thing used up or not (an endless
 * snowball, a potion that costs the creative player one too). The game's own methods ask {@code player.hasInfiniteMaterials()} now, or leave the whole
 * question to {@code stack.consume(n, entity)}; {@code creative-reads.tsv} says per method where each old read and shrink went. The handler gets a wrapper
 * of the new call that asks it about the player's abilities and, at a consume, takes from the stack as its answer says ({@link CallShape1201}).
 */
final class CreativeReads1201 {
    private static final String ABILITIES = "net/minecraft/world/entity/player/Abilities";
    private static final String STACK = "net/minecraft/world/item/ItemStack";
    private static final String CONSUME = "(ILnet/minecraft/world/entity/LivingEntity;)V";
    private static final String CONSUME_TARGET = "L" + STACK + ";consume" + CONSUME;
    private static final String UTILS = "net/minecraft/world/item/ItemUtils";
    private static final String FILLED = "(L" + STACK + ";Lnet/minecraft/world/entity/player/Player;L" + STACK + ";Z)L" + STACK + ";";
    private static final String FILLED_TARGET = "L" + UTILS + ";createFilledResult" + FILLED;
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String MODIFY_VARIABLE = "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;";

    /**
     * {@code reads}, {@code shrinks}: per old place the new one ({@code C0}, {@code I1}, {@code F0}, {@code R0}); {@code asked}: the class
     * {@code hasInfiniteMaterials} is called on; {@code guard}: where the new method comes to the place without a player too, the test whether one is there
     * ({@link TargetRemap.Entry#onlyIf}), else null.
     */
    record Row(List<String> reads, List<String> shrinks, String asked, TargetRemap.Entry guard) {}

    private static Map<String, Row> rows;

    private CreativeReads1201() {}

    static synchronized Map<String, Row> rows() {
        if (rows != null) return rows;
        Map<String, Row> out = new HashMap<>();
        try (InputStream in = ForwardStage.D_1201.open("creative-reads.tsv")) {
            if (in != null) {
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line; (line = r.readLine()) != null; ) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    String[] f = line.trim().split("\t");
                    out.put(f[0] + "." + f[1], new Row(places(f[2]), places(f[3]), f[4], f.length > 6 ? TargetRemap.guarded(f[6], f[5]) : null));
                }
            }
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return rows = out;
    }

    private static List<String> places(String text) {
        return text.equals("-") ? List.of() : List.of(text.split(","));
    }

    /** Moves the hook of {@code annotation} to where its read or shrink went; true when it did. */
    static boolean move(ClassNode node, MethodNode handler, AnnotationNode annotation, List<String> hosts, String id, InjectionRepair.Counts counts) {
        List<AnnotationNode> ats = CallShape1201.ats(annotation);
        String target = ats.size() == 1 ? InjectionRepair.string(ats.get(0), "target") : null;
        if (target == null) return false;
        boolean read = target.startsWith("L" + ABILITIES + ";instabuild");
        if (!read && !target.startsWith("L" + STACK + ";shrink")) return false;
        Row row = row(annotation, hosts);
        List<String> places = row == null ? List.of() : read ? row.reads : row.shrinks;
        int ordinal = CallShape1201.ordinalOf(annotation);
        if (places.isEmpty() || ordinal >= places.size()) return false;
        if (ordinal >= 0) {
            String place = places.get(ordinal);
            if (place.charAt(0) == 'R') {
                CallShape1201.set(ats.get(0), "ordinal", at(place));
                return ordinal != at(place);
            }
            return done(moveTo(node, handler, annotation, read, place.charAt(0), at(place), row, ""), handler, annotation, place, id, counts);
        }
        // every read or shrink of the method: one hook for each call they became
        List<Character> kinds = places.stream().map(p -> p.charAt(0)).distinct().toList();
        boolean moved = false;
        for (int i = 0; i < kinds.size(); i++) {
            char kind = kinds.get(i);
            if (kind == 'R') continue;
            boolean last = i == kinds.size() - 1 && !kinds.contains('R');
            AnnotationNode hook = last ? annotation : InstanceToStatic.copy(annotation);
            if (!last) {
                if (handler.visibleAnnotations == null) handler.visibleAnnotations = new ArrayList<>();
                handler.visibleAnnotations.add(hook);
            }
            boolean ok = moveTo(node, handler, hook, read, kind, null, row, i == 0 ? "" : String.valueOf(i));
            if (!ok && !last) handler.visibleAnnotations.remove(hook);
            moved |= done(ok, handler, hook, String.valueOf(kind), id, counts);
        }
        return moved;
    }

    private static boolean done(boolean ok, MethodNode handler, AnnotationNode hook, String place, String id, InjectionRepair.Counts counts) {
        if (!ok) return false;
        counts.atRepaired++;
        counts.notes.add("Mixin " + id + ": the hook " + handler.name + " at the creative mode question stands at "
                + (place.charAt(0) == 'C' ? "ItemStack.consume" : place.charAt(0) == 'F' ? "ItemUtils.createFilledResult" : "hasInfiniteMaterials") + " in 1.21.1, which asks it");
        // a handler that keeps a hook of its own is no left-over
        if (!InjectionRepair.injectorAnnotations(handler).isEmpty()) for (List<AnnotationNode> l : Arrays.asList(handler.invisibleAnnotations, handler.visibleAnnotations))
            if (l != null) l.removeIf(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Unique;"));
        return true;
    }

    private static int at(String place) {
        return Integer.parseInt(place.substring(1));
    }

    /** The row of every method the hook names, when they all have the same. */
    private static Row row(AnnotationNode annotation, List<String> hosts) {
        List<Object> methods = InjectionRepair.stringList(annotation, "method");
        if (methods == null || methods.isEmpty() || hosts.size() != 1) return null;
        Row found = null;
        for (Object o : methods) {
            Matcher m = InjectionRepair.SELECTOR.matcher(String.valueOf(o));
            Row row = m.matches() ? rows().get(hosts.get(0) + "." + m.group(2)) : null;
            if (row == null || found != null && !found.equals(row)) return null;
            found = row;
        }
        return found;
    }

    private static boolean moveTo(ClassNode node, MethodNode handler, AnnotationNode hook, boolean read, char kind, Integer ordinal, Row row, String nth) {
        boolean consume = kind == 'C', filled = kind == 'F';
        String target = consume ? CONSUME_TARGET : filled ? FILLED_TARGET : "L" + row.asked + ";hasInfiniteMaterials()Z";
        String suffix = "$mcc1201call" + nth;
        if (hook.desc.equals(CallShape1201.REDIRECT) || hook.desc.equals(CallShape1201.WRAP_OPERATION) || !read && CallShape1201.WRAP_WITH_CONDITION.contains(hook.desc)) {
            CallShape1201.Row shape = !read ? shape(STACK, "consume", CONSUME, List.of("0", "1"), "CreativeReads1201.shrink@2", null, ordinal, "CreativeReads1201.spared@2")
                    : consume ? shape(STACK, "consume", CONSUME, List.of("CreativeReads1201.abilities@2"), "CreativeReads1201.read@", "CreativeReads1201.take", ordinal, "CreativeReads1201.noPlayer@2")
                    : filled ? new CallShape1201.Row(UTILS, "createFilledResult", FILLED, List.of("CreativeReads1201.abilities@1"), "CreativeReads1201.read@", null, true, null, null, null, Map.of(),
                            "CreativeReads1201.filled", Map.of(), List.of(), false, ordinal, null)
                    : shape(row.asked, "hasInfiniteMaterials", "()Z", List.of("CreativeReads1201.abilities@0"), "CreativeReads1201.asked@0", null, ordinal, "CreativeReads1201.noPlayer@0");
            return CallShape1201.wrap(node, handler, hook, read ? ABILITIES : STACK, read ? ":Z" : "(I)V", shape, suffix);
        }
        if (read && (consume || filled) && hook.desc.equals(CallShape1201.MODIFY_EXPRESSION)) return answer(node, handler, hook, filled, ordinal, suffix);
        // these stand at the place or see the plain answer; one before a shrink ran for the players it was done for only, which a consume does not tell apart
        boolean follows = read ? hook.desc.equals(CallShape1201.MODIFY_EXPRESSION) || (hook.desc.equals(INJECT) || hook.desc.equals(MODIFY_VARIABLE)) && !InjectionRepair.hasLocalsCapture(hook)
                : hook.desc.equals(CallShape1201.MODIFY_ARG);
        if (!follows) return false;
        // the old place was reached for a player only, this one also when a fox eats or a dispenser places a block
        if (read && row.guard != null) {
            if (hook.desc.equals(INJECT)) TargetRemap.guard(hook, row.guard);
            else if (!guardValue(node, handler, hook, row.guard, suffix)) return false;
        }
        CallShape1201.setTarget(hook, target);
        // behind the read was still before the shrink, which the consume does as well
        if (read && !target.contains("hasInfiniteMaterials")) for (String key : List.of("shift", "by")) unset(CallShape1201.ats(hook).get(0), key);
        if (ordinal != null) CallShape1201.set(CallShape1201.ats(hook).get(0), "ordinal", ordinal);
        return true;
    }

    private static CallShape1201.Row shape(String owner, String name, String desc, List<String> operands, String operation, String combine, Integer ordinal, String unless) {
        return new CallShape1201.Row(owner, name, desc, operands, operation, null, false, null, null, null, Map.of(), combine, Map.of(), List.of(), false, ordinal, unless);
    }

    private static void unset(AnnotationNode a, String key) {
        for (int i = a.values == null ? -1 : a.values.size() - 2; i >= 0; i -= 2) if (key.equals(a.values.get(i))) a.values.subList(i, i + 2).clear();
    }

    /**
     * A handler {@code (value) -> value} gets a wrapper that also takes the method's parameters and leaves the value alone where the guard says no. False for a
     * handler that takes more than the value.
     */
    private static boolean guardValue(ClassNode node, MethodNode handler, AnnotationNode hook, TargetRemap.Entry guard, String suffix) {
        Type[] ha = Type.getArgumentTypes(handler.desc), params = Type.getArgumentTypes(guard.newDesc());
        if (ha.length != 1 || !Type.getReturnType(handler.desc).equals(ha[0])) return false;
        String name = handler.name + suffix;
        for (MethodNode m : node.methods) if (m.name.equals(name)) return false;
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        int value = isStatic ? 0 : 1, slot = value + ha[0].getSize();
        int[] slots = new int[params.length];
        StringBuilder desc = new StringBuilder("(").append(ha[0].getDescriptor());
        for (int i = 0; i < params.length; i++) {
            slots[i] = slot;
            slot += params[i].getSize();
            desc.append(params[i].getDescriptor());
        }
        MethodNode w = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | (isStatic ? Opcodes.ACC_STATIC : 0), name, desc.append(')').append(ha[0].getDescriptor()).toString(), null, null);
        LabelNode skip = new LabelNode();
        if (!TargetRemap.tests(w.instructions, guard.onlyIf(), params, slots, isStatic, skip)) return false;
        if (!isStatic) w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        w.instructions.add(new VarInsnNode(ha[0].getOpcode(Opcodes.ILOAD), value));
        w.instructions.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc, (node.access & Opcodes.ACC_INTERFACE) != 0));
        w.instructions.add(new InsnNode(ha[0].getOpcode(Opcodes.IRETURN)));
        w.instructions.add(skip);
        w.instructions.add(new VarInsnNode(ha[0].getOpcode(Opcodes.ILOAD), value));
        w.instructions.add(new InsnNode(ha[0].getOpcode(Opcodes.IRETURN)));
        w.maxLocals = slot;
        w.maxStack = 4;
        for (List<AnnotationNode> l : Arrays.asList(handler.invisibleAnnotations, handler.visibleAnnotations)) if (l != null) l.remove(hook);
        TargetRemap.retire(handler);
        w.visibleAnnotations = new ArrayList<>(List.of(hook));
        node.methods.add(w);
        return true;
    }

    /**
     * A {@code @ModifyExpressionValue} of the read, at a consume or (with {@code filled}) at {@code ItemUtils.createFilledResult}: a {@code @WrapOperation} of
     * it that hands the handler the answer and takes from the stack by what it says. A consume for anything but a player is the game's own.
     */
    private static boolean answer(ClassNode node, MethodNode handler, AnnotationNode hook, boolean filled, Integer ordinal, String suffix) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        if (ha.length < 1 || !ha[0].equals(Type.BOOLEAN_TYPE) || !Type.getReturnType(handler.desc).equals(Type.BOOLEAN_TYPE)) return false;
        String name = handler.name + suffix;
        for (MethodNode m : node.methods) if (m.name.equals(name)) return false;
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        String living = "Lnet/minecraft/world/entity/LivingEntity;", call = filled ? FILLED : CONSUME;
        // the new call's operands, then its Operation; the player is the last operand of a consume and the second of createFilledResult
        String made = filled ? FILLED.substring(1, FILLED.indexOf(')')) : "L" + STACK + ";I" + living;
        Type[] ops = Type.getArgumentTypes("(" + made + "L" + CallShape1201.OPERATION + ";)V");
        Type ret = Type.getReturnType(call);
        String take = "(Z" + made + "L" + CallShape1201.OPERATION + ";)" + ret.getDescriptor(), helper = filled ? "CreativeReads1201.filled" : "CreativeReads1201.take";
        StringBuilder desc = new StringBuilder("(").append(made).append("L").append(CallShape1201.OPERATION).append(";");
        for (int i = 1; i < ha.length; i++) desc.append(ha[i].getDescriptor());
        MethodNode w = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | (isStatic ? Opcodes.ACC_STATIC : 0), name, desc.append(")").append(ret.getDescriptor()).toString(), null, null);
        int first = isStatic ? 0 : 1, entity = first + (filled ? 1 : 2);
        if (!filled) {
            LabelNode asks = new LabelNode();
            w.instructions.add(new VarInsnNode(Opcodes.ALOAD, entity));
            w.instructions.add(CallShape1201.helper("CreativeReads1201.noPlayer", "(" + living + ")Z"));
            w.instructions.add(new JumpInsnNode(Opcodes.IFEQ, asks));
            w.instructions.add(new InsnNode(Opcodes.ICONST_0));
            load(w, ops, first);
            w.instructions.add(CallShape1201.helper(helper, take));
            w.instructions.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
            w.instructions.add(asks);
        }
        if (!isStatic) w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        w.instructions.add(new VarInsnNode(Opcodes.ALOAD, entity));
        w.instructions.add(CallShape1201.helper("CreativeReads1201.creative", "(" + living + ")Z"));
        int slot = first + ops.length;
        for (int i = 1; i < ha.length; i++) {
            w.instructions.add(new VarInsnNode(ha[i].getOpcode(Opcodes.ILOAD), slot));
            slot += ha[i].getSize();
        }
        boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        w.instructions.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc, itf));
        load(w, ops, first);
        w.instructions.add(CallShape1201.helper(helper, take));
        w.instructions.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        w.maxLocals = slot;
        w.maxStack = slot + 6;
        for (List<AnnotationNode> l : Arrays.asList(handler.invisibleAnnotations, handler.visibleAnnotations)) if (l != null) l.remove(hook);
        if (ha.length > 1) TargetRemap.moveSugar(handler, 0, w, ops.length);
        TargetRemap.retire(handler);
        hook.desc = CallShape1201.WRAP_OPERATION;
        CallShape1201.setTarget(hook, filled ? FILLED_TARGET : CONSUME_TARGET);
        if (ordinal != null) CallShape1201.set(CallShape1201.ats(hook).get(0), "ordinal", ordinal);
        w.visibleAnnotations = new ArrayList<>(List.of(hook));
        node.methods.add(w);
        return true;
    }

    /** The operands (none takes two slots), from variable {@code first} on. */
    private static void load(MethodNode w, Type[] ops, int first) {
        for (int i = 0; i < ops.length; i++) w.instructions.add(new VarInsnNode(ops[i].getOpcode(Opcodes.ILOAD), first + i));
    }
}
