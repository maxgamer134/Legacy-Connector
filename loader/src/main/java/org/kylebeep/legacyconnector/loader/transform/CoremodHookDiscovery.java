package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Finds the hooks a legacy coremod put into one of Minecraft's classes: the class before and after its transformer are compared method by method, and every
 * static call to a class outside Minecraft that the transformer added is a hook, described by where it sits (its {@link Hook#site site}). The site names the
 * place in 1.7.10's code in SRG names and nothing of the mod, so the run time can offer the same place on the modern game to any mod that hooked it
 * ({@code CoremodHooks}); a site the run time does not offer is reported instead of silently lost.
 *
 * <p>Site forms, after {@code <class>.<method><desc>#}:
 * <ul>
 * <li>{@code head-cancel}: called first; the method returns on the hook's answer (true, or false where the list's op column says {@code ifne_return});</li>
 * <li>{@code replace:<name><desc>}: stands in for that call (the hook takes the receiver first);</li>
 * <li>{@code const:<value>}: receives or replaces that constant of the method (a static field read in its place is listed with the field's descriptor;
 * one the transformer itself pushes as an argument of its hook names no
 * place: the hook is keyed like any other, and the constant is kept in {@link Hook#pushed});</li>
 * <li>{@code tail}: called before the method's last return;</li>
 * <li>{@code before:<instruction>} / {@code after:<instruction>}: anything else, by its neighbour.</li>
 * </ul>
 * The same site repeated in a method gets {@code @2}, {@code @3}...
 */
public final class CoremodHookDiscovery {
    private CoremodHookDiscovery() {}

    /** One hook call: where it is, what is called, and the other instructions of the same edit. */
    /** {@link Hook#combineOp()} of a hook after which the method returns when the hook answers false. */
    public static final String RETURNS_ON_FALSE = "ifne_return";

    /**
     * {@link Hook#combineOp()} prefix of a hook that answers true or false in a method that does too, and after which the transformer returned: what
     * follows is {@code itself} (the hook's answer is the method's), or {@code <answer>:<constant>} (on that answer the method returns 0 or 1), for both
     * answers {@code true:<constant>,false:<constant>}. In a method that returns a number the constant is that number, and a hook that answers one can be
     * {@code itself} too.
     */
    public static final String ANSWERS = "answers:";

    /**
     * {@link Hook#combineOp()} prefix of an instance hook: the transformer added a static call that returns an object of the mod's own class (a
     * singleton getter, {@code Handler.get()}) and then called a method on it; the hook is that method, and the rest of the op names the getter
     * ({@code instance:<owner>.<name><desc>}), which the place calls for the receiver every time. A static field that holds the object is named
     * {@code instance:<owner>.<name>:<desc>}. What the method did on the hook's answer follows after a space ({@link #ANSWERS}, {@link #RETURNS_ON_FALSE}).
     */
    public static final String INSTANCE = "instance:";

    /**
     * {@code raw}: the key the instruction diff gave before {@link #canonical} moved the insertion to its real place, or "" when it is the same as
     * {@code site}. Places written against such a key before the move keep their hook through it (the run time's fallback).
     *
     * <p>{@code pushed}: the constants the transformer passes for the last parameters of the hook (an id that tells one hook method which place calls it), or
     * "" when there are none; see {@link #pushed(List, List, int, String)} for the form.
     *
     * <p>{@code ends}: what the patched method does on the answers of a hook that says true or false, as {@link CoremodHookAnswer} reads it, or "".
     */
    public record Hook(String site, String owner, String name, String desc, List<String> added, List<String> removed, String raw, String via, String pushed, String ends) {
        public Hook(String site, String owner, String name, String desc, List<String> added, List<String> removed, String raw, String via, String pushed) {
            this(site, owner, name, desc, added, removed, raw, via, pushed, "");
        }

        public Hook(String site, String owner, String name, String desc, List<String> added, List<String> removed, String raw, String via) {
            this(site, owner, name, desc, added, removed, raw, via, "");
        }

        public Hook(String site, String owner, String name, String desc, List<String> added, List<String> removed) {
            this(site, owner, name, desc, added, removed, "", "");
        }

        public Hook(String site, String owner, String name, String desc, List<String> added, List<String> removed, String raw) {
            this(site, owner, name, desc, added, removed, raw, "");
        }

        /**
         * The arithmetic instruction the transformer put right after the call ({@code fmul}: the value on the stack is combined with the hook's result
         * without a helper method), or "" when there is none.
         */
        public String combineOp() {
            // an instance hook: the place calls the getter for the receiver
            if (!via.isEmpty()) return INSTANCE + via + (ends.isEmpty() ? "" : " " + ends);
            if (!ends.isEmpty()) return ends;
            int at = added.indexOf("invokestatic " + owner + "." + name + desc);
            if (at < 0 || at + 1 >= added.size()) return "";
            String next = added.get(at + 1);
            // a head hook that jumps over the return when it answers true: the method returns when it answers false
            if (next.equals("ifne") && at + 2 < added.size() && added.get(at + 2).endsWith("return") && desc.endsWith(")Z")) return RETURNS_ON_FALSE;
            // the same in a method that answers an object: it returns null or the empty stack
            if (next.equals("ifne") && site.endsWith("#head") && at + 3 < added.size() && added.get(at + 3).equals("areturn") && desc.endsWith(")Z")
                    && (added.get(at + 2).equals("aconst_null") || added.get(at + 2).startsWith("getstatic net/minecraft/item/ItemStack."))) return RETURNS_ON_FALSE;
            if (desc.endsWith(")Z") && site.contains(")Z#")) {
                if (next.equals("ireturn")) return ANSWERS + "itself";
                if ((next.equals("ifeq") || next.equals("ifne")) && at + 3 < added.size() && added.get(at + 3).equals("ireturn")
                        && (added.get(at + 2).equals("iconst_0") || added.get(at + 2).equals("iconst_1"))) {
                    return ANSWERS + next.equals("ifeq") + ":" + added.get(at + 2).substring("iconst_".length());
                }
            }
            char returned = site.contains(")I#") ? 'i' : site.contains(")J#") ? 'l' : site.contains(")F#") ? 'f' : site.contains(")D#") ? 'd' : 0;
            if (returned != 0) {
                String end = returned + "return";
                if (next.equals(end) && desc.endsWith(")" + (returned == 'l' ? 'J' : Character.toUpperCase(returned)))) return ANSWERS + "itself";
                if (desc.endsWith(")Z") && (next.equals("ifeq") || next.equals("ifne")) && at + 3 < added.size() && added.get(at + 3).equals(end)
                        && isConstant(added.get(at + 2)) && !added.get(at + 2).startsWith("ldc \"")) {
                    return ANSWERS + next.equals("ifeq") + ":" + constant(added.get(at + 2));
                }
            }
            if (!removed.isEmpty()) return "";
            if (!next.matches("[ifd](mul|div|add|sub)|iand|ior|ixor")) return "";
            // Only record the simple proven shape: DUP, reference-argument loads, hook, operation. Other stack edits are not inferred.
            boolean duplicate = !added.isEmpty() && added.getFirst().equals("dup")
                    && added.subList(1, at).stream().allMatch(s -> s.matches("aload \\d+"));
            return duplicate ? next + "_dup" : next;
        }

        /**
         * The field of the patched class the transformer stores the hook's result into ({@code putfield} right after the call, e.g. a field the same
         * transformer added), as {@code <simple class name>.<field>} (the run time's state key of an added field), or "" when the result goes elsewhere.
         */
        public String store() {
            int at = added.indexOf("invokestatic " + owner + "." + name + desc);
            if (at < 0 || at + 1 >= added.size() || desc.endsWith(")V")) return "";
            int dot = site.indexOf('.');
            if (dot <= 0) return "";
            String cls = site.substring(0, dot);
            String prefix = "putfield " + cls + ".";
            String next = added.get(at + 1);
            if (!next.startsWith(prefix)) return "";
            String rest = next.substring(prefix.length());
            int space = rest.indexOf(' ');
            return space <= 0 ? "" : cls.substring(cls.lastIndexOf('/') + 1) + "." + rest.substring(0, space);
        }

        @Override
        public String toString() {
            return site + " -> " + owner + "." + name + desc;
        }
    }

    /** One edit of a method: the instructions removed and added between two instructions the transformer kept. */
    public record Run(int index, String previous, String next, List<String> removed, List<String> added) {}

    /**
     * One structural addition a transformer made to a Minecraft class: {@code kind} is {@code interface}, {@code annotation}, {@code field} or
     * {@code method}; {@code desc} is empty for the first two; {@code access} is the member's access flags.
     */
    public record Addition(String className, String kind, String name, String desc, int access) {
        @Override
        public String toString() {
            return kind + "\t" + className + "\t" + name + "\t" + desc + "\t" + access;
        }
    }

    /** The interfaces, fields and methods {@code after} has and {@code before} lacks (a coremod that extends a game class, e.g. adds state to {@code Chunk}); SRG names. */
    public static List<Addition> additions(ClassNode before, ClassNode after) {
        List<Addition> out = new ArrayList<>();
        for (String i : after.interfaces) if (!before.interfaces.contains(i)) out.add(new Addition(before.name, "interface", i, "", 0));
        for (var a : annotations(before, after)) out.add(new Addition(before.name, "annotation", org.objectweb.asm.Type.getType(a.desc).getInternalName(), "", 0));
        java.util.Set<String> fields = new java.util.HashSet<>();
        for (var f : before.fields) fields.add(f.name + ":" + f.desc);
        for (var f : after.fields) if (!fields.contains(f.name + ":" + f.desc)) out.add(new Addition(before.name, "field", f.name, f.desc, f.access));
        java.util.Set<String> methods = new java.util.HashSet<>();
        for (MethodNode m : before.methods) methods.add(m.name + m.desc);
        for (MethodNode m : after.methods) if (!methods.contains(m.name + m.desc)) out.add(new Addition(before.name, "method", m.name, m.desc, m.access));
        return out;
    }

    /** The annotations (kept at run time) {@code after} has on the class itself and {@code before} lacks. */
    static List<org.objectweb.asm.tree.AnnotationNode> annotations(ClassNode before, ClassNode after) {
        if (after.visibleAnnotations == null) return List.of();
        java.util.Set<String> had = new java.util.HashSet<>();
        if (before.visibleAnnotations != null) for (var a : before.visibleAnnotations) had.add(a.desc);
        return after.visibleAnnotations.stream().filter(a -> !had.contains(a.desc)).toList();
    }

    /** The place of a hook that a transformer put in front of every return of a method with more than one: what the method does last, whichever way it goes. */
    static final String EVERY_RETURN = "every-return";
    private static final java.util.regex.Pattern ONE_ARGUMENT = java.util.regex.Pattern.compile("[ailfd]load \\d+");

    /**
     * Hooks that stand in front of every return of a method, each once. {@link #hooks} lists such a hook at each return, by the instruction in front of it: dozens
     * of places for the one thing the transformer meant, and none of them tells a hook of a single return from one of all. Listed besides those, never instead.
     */
    public static List<Hook> everyReturn(ClassNode before, ClassNode after) {
        List<Hook> out = new ArrayList<>();
        Map<String, MethodNode> methods = new HashMap<>();
        for (MethodNode m : before.methods) methods.put(m.name + m.desc, m);
        for (MethodNode m : after.methods) {
            MethodNode old = methods.get(m.name + m.desc);
            if (old == null || m.name.startsWith("<") || m.instructions.size() == old.instructions.size()) continue;
            Set<String> was = Set.copyOf(text(old));
            List<String> now = text(m);
            Map<String, String> all = null; // the call, and the instruction that joins its answer with the method's
            int returns = 0;
            for (int i = 0; i < now.size(); i++) {
                if (!now.get(i).endsWith("return")) continue;
                returns++;
                Map<String, String> here = beforeReturn(now, i, was, org.objectweb.asm.Type.getReturnType(m.desc));
                if (all == null) all = here;
                else all.entrySet().retainAll(here.entrySet());
                if (all.isEmpty()) break;
            }
            if (returns < 2 || all.isEmpty()) continue;
            for (var found : all.entrySet()) {
                String target = found.getKey().substring("invokestatic ".length());
                int dot = target.indexOf('.'), paren = target.indexOf('(');
                out.add(new Hook(before.name + "." + m.name + m.desc + "#" + EVERY_RETURN, target.substring(0, dot), target.substring(dot + 1, paren), target.substring(paren),
                        found.getValue().isEmpty() ? List.of(found.getKey()) : List.of(found.getKey(), found.getValue()), List.of()));
            }
        }
        return out;
    }

    /** The mods' static calls right in front of the return at {@code at}, the last one first, each with the instruction that joins its answer with the value below it. */
    private static Map<String, String> beforeReturn(List<String> now, int at, Set<String> was, org.objectweb.asm.Type returned) {
        Map<String, String> out = new java.util.LinkedHashMap<>();
        for (int i = at - 1; i >= 0;) {
            String joins = now.get(i).matches("[ilfd](mul|div|add|sub|and|or|xor)") ? now.get(i--) : "";
            if (i < 0 || !now.get(i).startsWith("invokestatic ") || was.contains(now.get(i))) break;
            String call = now.get(i--), target = call.substring("invokestatic ".length());
            if (isPlatform(target.substring(0, target.indexOf('.')))) break;
            org.objectweb.asm.Type[] params = org.objectweb.asm.Type.getArgumentTypes(target.substring(target.indexOf('(')));
            int loaded = 0;
            while (loaded < params.length && i >= 0 && ONE_ARGUMENT.matcher(now.get(i)).matches()) {
                i--;
                loaded++;
            }
            // what is not a variable of the method may only be the value it returns; a constant of the transformer's own is another kind of hook
            if (loaded < params.length && !(loaded == params.length - 1 && params[0].equals(returned))) break;
            out.put(call, joins);
            if (loaded < params.length) break;
        }
        return out;
    }

    /** The hooks {@code after} has and {@code before} lacks; both in SRG names. */
    public static List<Hook> hooks(ClassNode before, ClassNode after) {
        List<Hook> out = new ArrayList<>();
        Map<String, MethodNode> methods = new HashMap<>();
        for (MethodNode m : before.methods) methods.put(m.name + m.desc, m);
        for (MethodNode m : after.methods) {
            MethodNode old = methods.get(m.name + m.desc);
            if (old == null) old = inherited(after, m);
            if (old == null) continue;
            Map<String, Integer> seen = new HashMap<>();
            Map<String, Integer> seenRaw = new HashMap<>();
            List<String> was = text(old);
            String method = before.name + "." + m.name + m.desc + "#";
            List<String> now = text(m);
            List<Run> all = whole(runs(was, now));
            boolean[] added = added(all, now.size());
            Map<String, Integer> calls = new HashMap<>();
            for (int k = 0; k < all.size(); k++) {
                Run found = all.get(k);
                fields(found, method, seen, out);
                Run run = canonical(found, was);
                Map<String, Integer> occurrence = new HashMap<>();
                for (int i = 0; i < run.added.size(); i++) {
                    String insn = run.added.get(i);
                    boolean field = insn.startsWith("getstatic ");
                    if (!field && !insn.startsWith("invokestatic ")) continue;
                    String target = insn.substring(insn.indexOf(' ') + 1);
                    int dot = target.indexOf('.');
                    int paren = target.indexOf(field ? ' ' : '(');
                    String owner = target.substring(0, dot);
                    if (isPlatform(owner)) continue;
                    String name = target.substring(dot + 1, paren);
                    // a static field that holds the mod's handler is a getter without a call; any other field is no hook
                    String desc = field ? "()" + target.substring(paren + 1) : target.substring(paren);
                    int called = nthIndex(now, insn, calls.merge(insn, 1, Integer::sum));
                    String[] call = instanceCall(all, k, run, i, desc);
                    if (field && call == null) continue;
                    // a constant the transformer pushes for its own hook is no constant of the method: the hook sits where the edit does
                    Run edit = run;
                    int at = i;
                    boolean passes = passesConstant(all, run, i, desc);
                    if (!passes) {
                        Run back = constantBack(run, i, desc, was);
                        if (back != null && passesConstant(all, back, i + 1, desc)) {
                            passes = true;
                            edit = canonical(back, was);
                            at = i + run.index - edit.index;
                        }
                    }
                    String site = method + anchor(edit, at, passes);
                    int n = seen.merge(site, 1, Integer::sum);
                    if (n > 1) site += "@" + n;
                    // the same call in the run as the diff found it: its key there, counted as the diff's keys were
                    int nth = occurrence.merge(insn, 1, Integer::sum);
                    int j = nthIndex(found.added, insn, nth);
                    String raw = "";
                    if (j >= 0) {
                        raw = method + anchor(found, j, false);
                        int r = seenRaw.merge(raw, 1, Integer::sum);
                        if (r > 1) raw += "@" + r;
                        if (raw.equals(site)) raw = "";
                    }
                    if (call != null) {
                        String asked = " " + call[0] + "." + call[1] + call[2];
                        while (called >= 0 && called < now.size() && !(now.get(called).startsWith("invoke") && now.get(called).endsWith(asked))) called++;
                        out.add(new Hook(site, call[0], call[1], call[2], List.copyOf(run.added), List.copyOf(run.removed), raw,
                                owner + "." + name + (field ? ":" + desc.substring(2) : desc), "", ends(m, added, called, call[2])));
                    } else {
                        out.add(new Hook(site, owner, name, desc, List.copyOf(run.added), List.copyOf(run.removed), raw, "",
                                passes ? pushed(all, edit.added, at, desc) : "", ends(m, added, called, desc)));
                    }
                }
            }
        }
        return out;
    }

    /**
     * The same insertion, moved to the place its {@code after:} key names. The diff matches the first instruction a transformer inserted (often
     * {@code aload 0}, the hook's first argument) with an equal instruction the method has right after the insertion, so the run starts one later and
     * its key says {@code after:aload 0}; such a key without {@code @n} names the first {@code aload 0} of the method, the head, while the call runs
     * further down (a hook put right after a call in the method's body was replayed before it). Only then is the insertion moved back over the
     * instructions it repeats, to the instruction the transformer put it after; a key that already names the right place stays as it is.
     */
    /**
     * The method a coremod called on the object its argument-less static call returned ({@code get()} then {@code invokevirtual} on the same class): owner, name, desc;
     * null when the call returns no object of a mod class or nothing is called on it. The call may sit in a later edit of the same method (the diff
     * splits an edit where it kept an instruction of the method between the getter and the call, e.g. an argument load); a second call of a static
     * method of that class first ends the search.
     */
    static String[] instanceCall(List<Run> all, int k, Run run, int at, String getterDesc) {
        // a getter takes nothing (Handler.get()); a static call with arguments that returns an object of the mod's class is the hook itself
        // (AppleCore's fireExhaustedEvent(...) returns its event, on which the edit then calls isCanceled)
        if (!getterDesc.startsWith("()")) return null;
        String ret = getterDesc.substring(getterDesc.indexOf(')') + 1);
        if (!ret.startsWith("L") || !ret.endsWith(";")) return null;
        String type = ret.substring(1, ret.length() - 1);
        if (isPlatform(type)) return null;
        List<String> insns = run.added().subList(at + 1, run.added().size());
        for (int r = k; r <= k + 4 && r < all.size(); r++) {
            if (r > k) insns = all.get(r).added();
            for (String insn : insns) {
                if (insn.startsWith("invokestatic " + type + ".")) return null;
                for (String kind : new String[] {"invokevirtual ", "invokeinterface "}) {
                    if (!insn.startsWith(kind + type + ".")) continue;
                    String target = insn.substring(kind.length());
                    int dot = target.indexOf('.');
                    int paren = target.indexOf('(');
                    return new String[] {type, target.substring(dot + 1, paren), target.substring(paren)};
                }
            }
        }
        return null;
    }

    /** Which instructions of the patched method the edits added. */
    private static boolean[] added(List<Run> all, int size) {
        boolean[] out = new boolean[size];
        int moved = 0;
        for (Run r : all) {
            for (int i = 0; i < r.added().size(); i++) out[r.index() + moved + i] = true;
            moved += r.added().size() - r.removed().size();
        }
        return out;
    }

    /** {@link Hook#ends()} of the hook called at instruction {@code at} of the patched method. */
    private static String ends(MethodNode m, boolean[] added, int at, String desc) {
        if (at < 0 || at >= added.length || !desc.endsWith(")Z")) return "";
        int goesOn = at + 1;
        while (goesOn < added.length && added[goesOn]) goesOn++;
        return CoremodHookAnswer.op(m, at, goesOn);
    }

    /**
     * Static fields of the mod's own that the transformer reads in place of a constant ({@code ldc 50} became {@code getstatic Rate.millis J}), one for one: each
     * is a hook at that constant that takes nothing, with the field's type as its descriptor. Listed with the static calls' keys, counted alike.
     */
    private static void fields(Run run, String method, Map<String, Integer> seen, List<Hook> out) {
        if (run.removed.isEmpty() || run.removed.size() != run.added.size()) return;
        for (int i = 0; i < run.added.size(); i++) {
            String insn = run.added.get(i), gone = run.removed.get(i);
            if (!insn.startsWith("getstatic ") || !isConstant(gone)) continue;
            int dot = insn.indexOf('.'), space = insn.lastIndexOf(' ');
            String owner = insn.substring("getstatic ".length(), dot), desc = insn.substring(space + 1);
            if (isPlatform(owner) || !fits(org.objectweb.asm.Type.getType(desc), gone)) continue;
            String site = method + "const:" + constant(gone);
            int n = seen.merge(site, 1, Integer::sum);
            out.add(new Hook(n > 1 ? site + "@" + n : site, owner, insn.substring(dot + 1, space), desc, List.copyOf(run.added), List.copyOf(run.removed)));
        }
    }

    /** The index of the {@code nth} (from 1) occurrence of {@code insn} in {@code list}, or -1. */
    private static int nthIndex(List<String> list, String insn, int nth) {
        int k = 0;
        for (int i = 0; i < list.size(); i++) if (list.get(i).equals(insn) && ++k == nth) return i;
        return -1;
    }

    /**
     * A jump over {@code return true} (or false, nothing, the empty stack) that the diff cut in two, because the method goes on with the same constant after the insertion and the diff
     * kept the inserted one: the two edits joined again, so what the method returns on the hook's answer stays with the hook. The place is the same.
     */
    static List<Run> whole(List<Run> runs) {
        List<Run> out = new ArrayList<>(runs);
        for (int k = 0; k + 1 < out.size(); k++) {
            Run a = out.get(k), b = out.get(k + 1);
            if (!a.removed().isEmpty() || !b.removed().isEmpty() || a.added().isEmpty() || b.added().isEmpty() || b.index() != a.index() + 1) continue;
            String jump = a.added().getLast();
            if (!jump.equals("ifeq") && !jump.equals("ifne") || a.next() == null) continue;
            String ends = a.next().equals("iconst_0") || a.next().equals("iconst_1") ? "ireturn"
                    : a.next().equals("aconst_null") || a.next().startsWith("getstatic net/minecraft/item/ItemStack.") ? "areturn" : null;
            if (!b.added().getFirst().equals(ends) || !b.added().getLast().equals(a.next())) continue;
            if (b.added().stream().anyMatch(s -> s.startsWith("invokestatic "))) continue; // a second hook keeps the place it has
            List<String> added = new ArrayList<>(a.added());
            added.add(a.next());
            added.addAll(b.added().subList(0, b.added().size() - 1));
            out.set(k, new Run(a.index(), a.previous(), a.next(), List.of(), List.copyOf(added)));
            out.remove(k + 1);
        }
        return out;
    }

    static Run canonical(Run run, List<String> was) {
        Run r = run;
        while (r.removed().isEmpty() && r.previous() != null && !r.added().isEmpty() && r.added().getLast().equals(r.previous())
                && was.indexOf(r.previous()) < r.index() - 1) {
            List<String> added = new ArrayList<>(r.added().size());
            added.add(r.previous());
            added.addAll(r.added().subList(0, r.added().size() - 1));
            int at = r.index() - 1;
            r = new Run(at, at == 0 ? null : was.get(at - 1), was.get(at), List.of(), List.copyOf(added));
        }
        return r;
    }

    private static boolean isPlatform(String owner) {
        return owner.startsWith("net/minecraft/") || owner.startsWith("java/") || owner.startsWith("javax/") || owner.startsWith("org/lwjgl/")
                || owner.startsWith("cpw/mods/fml/") || owner.startsWith("net/minecraftforge/") || owner.startsWith("com/google/") || owner.startsWith("org/apache/");
    }

    /**
     * Whether the instruction right before the call at {@code at} is a constant the transformer pushes for the hook's last parameter: added by this edit,
     * unlike the constant of the method it follows (a hook that is given the method's own number once more adjusts that one), and removed nowhere in the
     * method (then the diff only moved the method's own constant).
     */
    private static boolean passesConstant(List<Run> all, Run run, int at, String desc) {
        if (at == 0) return false;
        String constant = run.added.get(at - 1);
        org.objectweb.asm.Type[] params = org.objectweb.asm.Type.getArgumentTypes(desc);
        return params.length > 0 && isConstant(constant) && fits(params[params.length - 1], constant) && !constant.equals(run.previous) && !removedAnywhere(all, constant);
    }

    private static boolean removedAnywhere(List<Run> all, String insn) {
        for (Run r : all) if (r.removed.contains(insn)) return true;
        return false;
    }

    /**
     * An insertion that starts with the call, because the diff matched the constant pushed for it with an equal one the method has right after the insertion
     * (which then ends it): the same insertion one instruction earlier, with the constant in it. Null for any other edit.
     */
    private static Run constantBack(Run run, int at, String desc, List<String> was) {
        if (at != 0 || !run.removed.isEmpty() || run.previous == null || !isConstant(run.previous) || !run.added.getLast().equals(run.previous)) return null;
        List<String> added = new ArrayList<>(run.added.size());
        added.add(run.previous);
        added.addAll(run.added.subList(0, run.added.size() - 1));
        int index = run.index - 1;
        return new Run(index, index == 0 ? null : was.get(index - 1), was.get(index), List.of(), List.copyOf(added));
    }

    /**
     * The constants the transformer pushes right before the call at {@code at}, for the hook's last parameters: in their order, separated by a space, numbers
     * as they are and strings as {@code "} and the URL-encoded text (no tab or line end of a string reaches the list).
     */
    private static String pushed(List<Run> all, List<String> added, int at, String desc) {
        org.objectweb.asm.Type[] params = org.objectweb.asm.Type.getArgumentTypes(desc);
        java.util.ArrayDeque<String> out = new java.util.ArrayDeque<>();
        for (int k = 1; k <= params.length && at - k >= 0; k++) {
            String insn = added.get(at - k);
            if (!isConstant(insn) || !fits(params[params.length - k], insn) || removedAnywhere(all, insn)) break;
            String value = constant(insn);
            out.addFirst(value.startsWith("\"") ? "\"" + java.net.URLEncoder.encode(value.substring(1, value.length() - 1), java.nio.charset.StandardCharsets.UTF_8) : value);
        }
        return String.join(" ", out);
    }

    /** Whether a constant can be passed for a parameter of this type (a class or method type constant is left out). */
    private static boolean fits(org.objectweb.asm.Type param, String insn) {
        boolean text = insn.startsWith("ldc \"");
        if (param.getSort() == org.objectweb.asm.Type.OBJECT) return text && (param.getInternalName().equals("java/lang/String") || param.getInternalName().equals("java/lang/Object")
                || param.getInternalName().equals("java/lang/CharSequence"));
        if (param.getSort() == org.objectweb.asm.Type.ARRAY || text) return false;
        return constant(insn).matches("-?(\\d.*|Infinity)|NaN");
    }

    /** {@code passes}: the constant before the call is an argument of the hook's own ({@link #passesConstant}). */
    private static String anchor(Run run, int at, boolean passes) {
        List<String> added = run.added;
        boolean cancels = at + 2 < added.size() && (added.get(at + 1).equals("ifeq") || added.get(at + 1).equals("ifne")) && added.get(at + 2).endsWith("return");
        if (cancels && run.index <= 1) return "head-cancel";
        for (String gone : run.removed) {
            if (gone.startsWith("invoke")) {
                String target = gone.substring(gone.indexOf(' ') + 1);
                return "replace:" + target.substring(target.indexOf('.') + 1);
            }
        }
        for (String gone : run.removed) if (isConstant(gone)) return "const:" + constant(gone);
        // A constant pushed just before the call is the value the hook adjusts.
        String before = at > 0 ? added.get(at - 1) : run.previous;
        if (!passes && before != null && isConstant(before)) return "const:" + constant(before);
        if (cancels) return "cancel-after:" + run.previous;
        if (run.next != null && run.next.endsWith("return") && at == added.size() - 1) return "tail";
        if (run.previous == null) return "head";
        return at == added.size() - 1 && run.next != null && !run.removed.isEmpty() ? "before:" + run.next : "after:" + run.previous;
    }

    private static boolean isConstant(String insn) {
        return insn.startsWith("ldc ") || insn.startsWith("bipush ") || insn.startsWith("sipush ") || insn.matches("[ilfd]const_(m1|\\d)");
    }

    private static String constant(String insn) {
        int space = insn.indexOf(' ');
        if (space > 0) return insn.substring(space + 1);
        String v = insn.substring(insn.indexOf('_') + 1);
        return v.equals("m1") ? "-1" : v;
    }

    /**
     * Whether two versions of a class are the same for everything the scan reads: super class, interfaces, added annotations, fields (name, descriptor, access) and methods
     * (name, descriptor, access, instruction text). Constant pool order, debug info and frames do not count.
     */
    public static boolean sameStructure(ClassNode a, ClassNode b) {
        if (!java.util.Objects.equals(a.superName, b.superName) || a.access != b.access || !new java.util.HashSet<>(a.interfaces).equals(new java.util.HashSet<>(b.interfaces))) return false;
        if (!annotations(a, b).isEmpty()) return false;
        if (a.fields.size() != b.fields.size() || a.methods.size() != b.methods.size()) return false;
        Map<String, Integer> fields = new HashMap<>();
        a.fields.forEach(f -> fields.put(f.name + ":" + f.desc, f.access));
        for (var f : b.fields) if (!java.util.Objects.equals(fields.get(f.name + ":" + f.desc), f.access)) return false;
        Map<String, org.objectweb.asm.tree.MethodNode> methods = new HashMap<>();
        a.methods.forEach(m -> methods.put(m.name + m.desc, m));
        for (var m : b.methods) {
            var old = methods.get(m.name + m.desc);
            if (old == null || old.access != m.access || !text(old).equals(text(m))) return false;
        }
        return true;
    }

    /** The edits that turn instruction list {@code a} into {@code b} (longest common subsequence). */
    public static List<Run> runs(List<String> a, List<String> b) {
        int n = a.size();
        int m = b.size();
        int[][] lcs = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                lcs[i][j] = a.get(i).equals(b.get(j)) ? lcs[i + 1][j + 1] + 1 : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }
        List<Run> out = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < n || j < m) {
            if (i < n && j < m && a.get(i).equals(b.get(j))) {
                i++;
                j++;
                continue;
            }
            int start = i;
            List<String> removed = new ArrayList<>();
            List<String> added = new ArrayList<>();
            while ((i < n || j < m) && !(i < n && j < m && a.get(i).equals(b.get(j)))) {
                if (j < m && (i == n || lcs[i][j + 1] >= lcs[i + 1][j])) added.add(b.get(j++));
                else removed.add(a.get(i++));
            }
            out.add(new Run(start, start == 0 ? null : a.get(start - 1), i < n ? a.get(i) : null, removed, added));
        }
        return out;
    }

    /** A method's instructions as text, one per instruction; labels, line numbers and jump targets are left out (they move with every insertion). */
    /**
     * A game method the transformer added to the class as an override (an SRG {@code func_} name, returning nothing; it asks the mod's hook and then,
     * or instead, calls the inherited one): before, the class inherited it. Compared with an empty body, the override's hook is a place at the head of
     * that method ({@code Class.func_x(...)#head}), which the layer offers where its class declares the method;
     * mods' own added methods have other names and stay structural additions. Null for anything else.
     */
    static MethodNode inherited(ClassNode after, MethodNode m) {
        if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0 || !m.name.startsWith("func_") || !m.desc.endsWith(")V")) return null;
        MethodNode empty = new MethodNode(m.access, m.name, m.desc, null, null);
        empty.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.RETURN));
        return empty;
    }

    public static List<String> text(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode insn : m.instructions) {
            int op = insn.getOpcode();
            if (op < 0) continue;
            String name = OPCODES[op];
            out.add(switch (insn) {
                case VarInsnNode v -> name + " " + v.var;
                case FieldInsnNode f -> name + " " + f.owner + "." + f.name + " " + f.desc;
                case MethodInsnNode mi -> name + " " + mi.owner + "." + mi.name + mi.desc;
                case TypeInsnNode t -> name + " " + t.desc;
                case LdcInsnNode l -> name + " " + (l.cst instanceof String s ? "\"" + s + "\"" : String.valueOf(l.cst));
                case IntInsnNode in -> name + " " + in.operand;
                case IincInsnNode ii -> name + " " + ii.var + " " + ii.incr;
                case JumpInsnNode jn -> name;
                case InvokeDynamicInsnNode d -> name + " " + d.name + d.desc;
                case MultiANewArrayInsnNode ma -> name + " " + ma.desc + " " + ma.dims;
                default -> name;
            });
        }
        return out;
    }

    private static final String[] OPCODES = new String[256];

    static {
        // Opcodes declares the instruction constants last, after the access flags, frame types and handle kinds that share small values.
        try {
            boolean instructions = false;
            for (var f : Opcodes.class.getFields()) {
                if (f.getName().equals("NOP")) instructions = true;
                if (!instructions || f.getType() != int.class) continue;
                int v = f.getInt(null);
                if (v >= 0 && v < 256 && OPCODES[v] == null) OPCODES[v] = f.getName().toLowerCase(Locale.ROOT);
            }
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }
}
