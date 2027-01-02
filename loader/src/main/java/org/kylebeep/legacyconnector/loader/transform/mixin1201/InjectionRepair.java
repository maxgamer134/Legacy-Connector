package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Proves every injector of a mixin class against the 1.21.1 classes and repairs or removes the ones that cannot apply.
 *
 * <p>For each {@code method} selector (and each {@code @At(target)}) of an {@code @Inject}, {@code @Redirect}, {@code @ModifyArg(s)}, {@code @ModifyVariable},
 * {@code @ModifyConstant} or MixinExtras injector, the target is looked up in the {@link HostIndex}:
 * <ul>
 *   <li><b>exact</b>: the method exists as written, or (name only) the handler's captured parameters are a prefix of one overload: untouched;</li>
 *   <li><b>signature changed</b>: the name exists but not with that signature. When the old parameters reappear in order among the new ones, in one way only
 *       and with the return type unchanged (parameters were added), the selector gets the new descriptor and the {@code @Inject} handler gets the added
 *       parameters (ignored), see {@link HandlerResigner}. Anything else (removed, reordered or retyped parameters) cannot be repaired;</li>
 *   <li><b>gone</b>: the member (or its class) does not exist in 1.21.1, proven by a complete chain of indexed classes.</li>
 * </ul>
 * A gone or unrepairable selector is removed from its annotation, an annotation without selectors is removed from its handler and a handler without
 * injectors is removed from the class, each with one line in the report; the rest of the mixin and of the mod stays.
 *
 * <p>Portions adapted from Retromod (https://github.com/Bownlux/Retromod), MIT License, Copyright (c) 2026 Bownlux
 * ({@code AutomaticMixinTranslator}: unique same-name target, ordered-subsequence parameter addition, handler layout checks, coupled selector and handler repair).
 */
public final class InjectionRepair {
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    private static final String MODIFY_VARIABLE = "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;";
    private static final String MODIFY_RETURN = "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;";
    private static final String AT = "Lorg/spongepowered/asm/mixin/injection/At;";
    /** Injectors whose handler does not mirror the parameters of the call an {@code @At(target)} names: the target descriptor can change alone. */
    private static final Set<String> AT_SELECTOR_ONLY = Set.of(INJECT, "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;",
            "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", MODIFY_VARIABLE);
    /**
     * Injectors that may follow a call to a layer stand-in's static copy of it ({@code T} rows of {@link TargetRemap#standInCall}): they see the
     * arguments or the result, not the receiver (a {@code @Redirect} or {@code @WrapOperation} handler takes the receiver and cannot).
     */
    private static final Set<String> STAND_IN_CALL_OK = Set.of(INJECT, "Lorg/spongepowered/asm/mixin/injection/ModifyArg;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;", "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;");
    private static final Set<String> INJECTORS = Set.of(INJECT, REDIRECT, "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;",
            MODIFY_VARIABLE, "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;", "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;",
            "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", "Lcom/llamalad7/mixinextras/injector/ModifyReceiver;",
            "Lcom/llamalad7/mixinextras/injector/WrapWithCondition;", "Lcom/llamalad7/mixinextras/injector/v2/WrapWithCondition;",
            "Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;", "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;");
    static final Pattern SELECTOR = Pattern.compile("^(L[^;]+;)?([A-Za-z0-9_$<>]+)(\\(.*)?$");
    private static final Pattern AT_TARGET = Pattern.compile("^L([^;]+);([A-Za-z0-9_$<>]+)(\\(.*|:.*)?$");

    /** What the proof found, summed over the mod. */
    public static final class Counts {
        /** The game version the jar was built for ({@code S} rows with a {@code source=} condition). */
        public String source = "1.20.1";
        public int exact;
        public int repaired;
        public int dropped;
        public int unproven;
        public int atExact;
        public int atRepaired;
        public int atDropped;
        /** Injections whose gone target a {@code covered} row names: removed, but 1.21.1 does their work itself (no loss). */
        public int covered;
        /** One line per covered injection: {@code owner.name+descriptor TAB 1.21.1 member: proof}. */
        public final List<String> coveredTargets = new ArrayList<>();
        /** Handlers that got parameters inserted (their class needs its frames recomputed). */
        public int handlersChanged;
        /** One line per repaired or dropped injection, for the compatibility report. */
        public final List<String> notes = new ArrayList<>();
        /** One entry per dropped injection or injection point: {@code kind TAB owner.name+descriptor TAB reason} (kind: method, at), for the census tool. */
        public final List<String> droppedTargets = new ArrayList<>();

        public String summary() {
            return exact + " injection selector(s) exact in 1.21.1, " + repaired + " re-signed for added parameters, " + dropped + " dropped (target gone or not repairable), " + (covered > 0 ? covered + " covered by 1.21.1 (removed, no loss), " : "")
                    + unproven + " not provable (kept); @At targets: " + atExact + " exact, " + atRepaired + " repaired, " + atDropped + " dropped";
        }
    }

    private enum Kind { EXACT, REPAIR, DEAD, KEEP, REMAP }

    private record Outcome(Kind kind, String selector, List<ParamAlignment.Insert> inserts, String reason, TargetRemap.Entry entry, String target) {
        Outcome(Kind kind, String selector, List<ParamAlignment.Insert> inserts, String reason) {
            this(kind, selector, inserts, reason, null, null);
        }

        /** The same outcome, remembering the 1.20.1 member ({@code owner.name+descriptor}) it concerns (census of dropped targets). */
        Outcome at(String member) {
            return new Outcome(kind, selector, inserts, reason, entry, member);
        }

        static Outcome remap(String selector, TargetRemap.Entry entry) {
            return new Outcome(Kind.REMAP, selector, List.of(), null, entry, null);
        }

        static final Outcome EXACT = new Outcome(Kind.EXACT, null, List.of(), null);
        static final Outcome KEEP = new Outcome(Kind.KEEP, null, List.of(), null);

        static Outcome dead(String why) {
            return new Outcome(Kind.DEAD, null, List.of(), why);
        }

        /** Kept, but proven to apply nowhere unless another mixin supplies the target (the reason goes to the report). */
        static Outcome silent(String why) {
            return new Outcome(Kind.KEEP, null, List.of(), why);
        }

        static Outcome repair(String selector, List<ParamAlignment.Insert> inserts) {
            return new Outcome(Kind.REPAIR, selector, inserts, null);
        }
    }

    private InjectionRepair() {}

    public static boolean isInjector(String desc) {
        return INJECTORS.contains(desc);
    }

    /**
     * The 1.20.1 descriptors the refmap gives for the {@code method} selectors of this class, by annotation (read before the annotation strings are rewritten).
     *
     * @param refmap annotation string to old descriptor (from {@link Refmaps}); may be null
     * @param mapDesc moves class names of a descriptor to their 1.21.1 names
     */
    public static Map<AnnotationNode, List<String>> refmapHints(ClassNode node, Map<String, String> refmap, java.util.function.UnaryOperator<String> mapDesc) {
        Map<AnnotationNode, List<String>> out = new IdentityHashMap<>();
        if (refmap == null || refmap.isEmpty()) return out;
        for (MethodNode m : node.methods) {
            for (AnnotationNode a : injectorAnnotations(m)) {
                List<Object> methods = stringList(a, "method");
                if (methods == null) continue;
                List<String> hints = new ArrayList<>();
                for (Object o : methods) {
                    String h = o instanceof String s ? refmap.get(s) : null;
                    hints.add(h == null ? null : mapDesc.apply(h));
                }
                out.put(a, hints);
            }
        }
        return out;
    }

    /**
     * Proves and repairs the injectors of {@code node}. {@code targets} are the (already renamed) mixin target classes. Returns true when something changed.
     */
    public static boolean run(ClassNode node, List<String> targets, HostIndex idx, Map<AnnotationNode, List<String>> hints, Counts counts) {
        List<String> hosts = new ArrayList<>();
        for (String t : targets) if (idx.hasClass(t)) hosts.add(t);
        if (hosts.isEmpty()) {
            return standInSelectors(node, targets, hints, counts) | librarySelectors(node, targets, counts) | libraryAddedParameters(node, targets, counts) | standInCalls(node, targets, counts) | libraryCallShapes(node, counts) | libraryRenamedCalls(node, targets, counts);
        }
        boolean changed = false;
        SharedHooks shared = SharedHooks.of(node);
        int firstNote = counts.notes.size();
        for (MethodNode handler : new ArrayList<>(node.methods)) {
            List<String> hooks = hookLines(handler);
            if (hooks.isEmpty()) continue;
            List<MethodNode> before = new ArrayList<>(node.methods);
            try {
                changed |= repair(node, handler, hosts, idx, hints, counts);
            } catch (RuntimeException e) {
                changed = true;
                dropBroken(node, handler, hooks, before, e, counts);
            }
        }
        changed |= shared.settle(counts, firstNote);
        changed |= CapturedLocals1201.apply(node, hosts, idx, counts);
        for (MethodNode m : node.methods) if (TargetRemap.retired(m)) changed |= renameRetired(node, m, hosts, idx);
        return changed;
    }

    /**
     * A selector of a lambda that 1.21.1 only numbers otherwise ({@code lambda} rows of mixin-targets.tsv) gets the new name before anything is proven: the old
     * name can be another lambda of the same shape there (the item properties: 1.18.2's fishing rod has the number of 1.21.1's crossbow).
     */
    private static boolean renumberedLambdas(ClassNode node, MethodNode handler, List<AnnotationNode> injectors, List<String> hosts,
            Map<AnnotationNode, List<String>> hints, Counts counts) {
        boolean changed = false;
        for (AnnotationNode a : injectors) {
            List<Object> methods = stringList(a, "method");
            if (methods == null) continue;
            List<String> hs = hints.getOrDefault(a, List.of());
            List<Object> out = new ArrayList<>(methods);
            boolean moved = false;
            for (int i = 0; i < out.size(); i++) {
                if (!(out.get(i) instanceof String sel) || !sel.contains("lambda$")) continue;
                Matcher m = SELECTOR.matcher(sel);
                if (!m.matches()) continue;
                String desc = m.group(3) != null ? m.group(3) : i < hs.size() ? hs.get(i) : null;
                if (desc == null) continue;
                for (String owner : m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts) {
                    String now = TargetRemap.renumberedLambda(owner, m.group(2), desc, counts.source);
                    if (now == null) continue;
                    out.set(i, (m.group(1) == null ? "" : m.group(1)) + now + desc);
                    counts.notes.add("Mixin " + node.name + "." + handler.name + ": the lambda " + m.group(2) + " of " + counts.source + " is " + now + " in 1.21.1");
                    moved = true;
                    break;
                }
            }
            if (!moved) continue;
            setList(a, "method", out);
            changed = true;
        }
        return changed;
    }

    /**
     * A {@code @ModifyConstant} of a constant that 1.21.1's method does not have, because the layer draws or computes there what the old method did: it goes to
     * the layer's method that holds the constant ({@code constant} rows). The slice named places of the old body around the constant and goes. Only for a
     * hook of one method that takes nothing but the constant.
     */
    private static boolean movedConstants(ClassNode node, MethodNode handler, List<String> hosts, Map<AnnotationNode, List<String>> hints, Counts counts) {
        if (hosts.size() != 1 || Type.getArgumentTypes(handler.desc).length != 1) return false;
        boolean changed = false;
        for (AnnotationNode a : injectorAnnotations(handler)) {
            List<Object> methods = stringList(a, "method");
            if (!a.desc.equals(MODIFY_CONSTANT) || methods == null || methods.size() != 1) continue;
            Matcher m = SELECTOR.matcher(String.valueOf(methods.get(0)));
            if (!m.matches()) continue;
            List<String> hs = hints.getOrDefault(a, List.of());
            String desc = m.group(3) != null ? m.group(3) : hs.isEmpty() ? null : hs.get(0);
            if (desc == null || !(value(a, "constant") instanceof List<?> constants) || constants.isEmpty()) continue;
            String now = null;
            for (Object c : constants) {
                Object value = c instanceof AnnotationNode k && k.values != null && k.values.size() == 2 ? k.values.get(1) : null;
                now = value == null ? null : TargetRemap.constantAt(hosts.get(0), m.group(2) + desc, value);
                if (now == null) break;
            }
            if (now == null) continue;
            setList(a, "method", new ArrayList<>(List.of(now)));
            int slice = a.values.indexOf("slice");
            if (slice >= 0) a.values.subList(slice, slice + 2).clear();
            counts.notes.add("Mixin " + node.name + "." + handler.name + ": the constant of " + m.group(2) + " is asked of the layer's " + now.substring(0, now.indexOf('(')));
            changed = true;
        }
        return changed;
    }

    private static boolean repair(ClassNode node, MethodNode handler, List<String> hosts, HostIndex idx, Map<AnnotationNode, List<String>> hints, Counts counts) {
        boolean changed = movedConstants(node, handler, hosts, hints, counts);
        changed |= renumberedLambdas(node, handler, injectorAnnotations(handler), hosts, hints, counts);
        changed |= headCaptures(node, handler, injectorAnnotations(handler), hosts, idx, hints, counts);
        List<AnnotationNode> injectors = injectorAnnotations(handler);
        if (injectors.isEmpty()) return changed;
        for (MethodNode bridge : InstanceToStatic.bridge(node, handler, injectors, hosts, idx, hints, counts)) {
            changed = true;
            repairHandler(node, bridge, injectorAnnotations(bridge), hosts, idx, hints, counts);
        }
        injectors = injectorAnnotations(handler);
        return injectors.isEmpty() ? changed : changed | repairHandler(node, handler, injectors, hosts, idx, hints, counts);
    }

    /** {@code selector TAB injector} of every injection of a handler, as the mod wrote them. */
    static List<String> hookLines(MethodNode handler) {
        List<String> out = new ArrayList<>();
        for (AnnotationNode a : injectorAnnotations(handler)) {
            List<Object> methods = stringList(a, "method");
            String kind = a.desc.substring(a.desc.lastIndexOf('/') + 1);
            if (methods == null || methods.isEmpty()) out.add("?\t" + kind);
            else for (Object o : methods) out.add(o + "\t" + kind);
        }
        return out;
    }

    /**
     * The repair of one handler failed on something it did not expect: that handler alone goes, with what the repair added for it, and is reported as
     * lost. An exception from here would fail the translation of the whole jar.
     */
    static void dropBroken(ClassNode node, MethodNode handler, List<String> hooks, List<MethodNode> before, RuntimeException e, Counts counts) {
        String id = node.name + "." + handler.name + simple(handler.desc);
        List<AnnotationNode> injectors = injectorAnnotations(handler);
        node.methods.removeIf(m -> before.stream().noneMatch(b -> b == m));
        for (List<AnnotationNode> l : Arrays.asList(handler.invisibleAnnotations, handler.visibleAnnotations)) {
            if (l != null) l.removeIf(a -> injectors.contains(a) || a.desc.equals("Lorg/spongepowered/asm/mixin/injection/Group;"));
        }
        if (node.methods.contains(handler) && !hasMixinAnnotation(handler)) {
            if (referenced(node, handler)) TargetRemap.retire(handler);
            else node.methods.remove(handler);
        }
        for (String hook : hooks) {
            String[] h = hook.split("\t");
            String reason = "the repair of the handler " + handler.name + " failed (" + e + ")";
            counts.dropped++;
            counts.notes.add("Mixin " + id + ": injection into " + h[0] + " dropped: " + reason);
            counts.droppedTargets.add("method\t" + h[0] + "\t" + reason.replace('\t', ' ').replace('\n', ' ') + "\t" + h[1]);
        }
    }

    /**
     * A handler whose annotation moved to a wrapper is merged into the target class as a plain method. When it is called like a method of that class (a
     * hook of {@code renderLevel} that is itself called {@code setupRender}), every other mixin that selects the class's method by name alone may take it
     * instead ("Invalid descriptor", the game does not start); {@code @Unique} does not help, as the descriptors differ. It gets a name of its own.
     */
    private static boolean renameRetired(ClassNode node, MethodNode handler, List<String> hosts, HostIndex idx) {
        if (handler.name.startsWith("<")) return false;
        boolean clash = false;
        for (String host : hosts) {
            HostIndex.Lookup l = idx.methods(host, handler.name);
            clash |= l != null && !l.chain().isEmpty();
        }
        if (!clash) return false;
        String old = handler.name;
        String name = old + "$mcc1201old";
        for (MethodNode m : node.methods) if (m.name.equals(name) && m.desc.equals(handler.desc)) return false;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof MethodInsnNode mi && mi.owner.equals(node.name) && mi.name.equals(old) && mi.desc.equals(handler.desc)) mi.name = name;
                if (in instanceof InvokeDynamicInsnNode d) {
                    for (int i = 0; i < d.bsmArgs.length; i++) {
                        if (d.bsmArgs[i] instanceof Handle h && h.getOwner().equals(node.name) && h.getName().equals(old) && h.getDesc().equals(handler.desc)) {
                            d.bsmArgs[i] = new Handle(h.getTag(), h.getOwner(), name, h.getDesc(), h.isInterface());
                        }
                    }
                }
            }
        }
        handler.name = name;
        return true;
    }

    /**
     * A mixin into a class the host index does not hold (a library the pack runs as its NeoForge 1.21.1 build: TerraBlender's {@code TerraBlenderConfig}):
     * nothing about the target method is proven, but a {@code W} row names the exact old call and the new one, whichever class makes it, so a wrapped or
     * redirected call of the old shape still gets the wrapper of the new shape ({@link #callShape}). Only rows over a library's own API: the class may
     * also be another hosted mod's, whose Minecraft calls the layer rewrites its own way.
     */
    private static boolean libraryCallShapes(ClassNode node, Counts counts) {
        boolean changed = false;
        for (MethodNode handler : new ArrayList<>(node.methods)) {
            for (AnnotationNode injector : injectorAnnotations(handler)) {
                String owner = atTargetOwner(injector);
                if (owner == null || owner.startsWith("net/minecraft/") || owner.startsWith("com/mojang/") || owner.startsWith("net/neoforged/")
                        || owner.startsWith("net/minecraftforge/")) continue;
                changed |= callShape(node, handler, injector, node.name + "." + handler.name + simple(handler.desc), null, counts);
            }
        }
        return changed;
    }

    /**
     * The same for a call of Minecraft's that only has another name in 1.21.1 ({@code A} row, class and descriptor kept): a library's 1.21.1 build makes it under
     * the new name ({@code ItemStack.isSameItemSameComponents} in EMI's recipe filler), where the hook found nothing. The target may also be another hosted mod's
     * class, whose call keeps what the layer makes of the old name: an injector that takes several points keeps the old one and gets the new one beside it.
     */
    private static boolean libraryRenamedCalls(ClassNode node, List<String> targets, Counts counts) {
        for (String t : targets) if (t.startsWith("org/kylebeep/legacyconnector/")) return false; // a stand-in makes the old calls
        boolean changed = false;
        for (MethodNode handler : node.methods) {
            for (AnnotationNode injector : injectorAnnotations(handler)) {
                if (injector.values == null) continue;
                for (int i = 0; i + 1 < injector.values.size(); i += 2) {
                    if (!"at".equals(injector.values.get(i))) continue;
                    Object v = injector.values.get(i + 1);
                    List<Object> points = new ArrayList<>();
                    boolean moved = false;
                    for (Object o : v instanceof List<?> l ? l : List.of(v)) {
                        points.add(o);
                        String now = o instanceof AnnotationNode at && AT.equals(at.desc) ? renamedCall(at) : null;
                        if (now == null) continue;
                        moved = true;
                        counts.atRepaired++;
                        counts.notes.add("Mixin " + node.name + "." + handler.name + ": " + string((AnnotationNode) o, "target") + " is " + now + " in a library's 1.21.1 build");
                        if (!(v instanceof List<?>)) {
                            setString((AnnotationNode) o, "target", now);
                            continue;
                        }
                        AnnotationNode also = new AnnotationNode(AT);
                        ((AnnotationNode) o).accept(also);
                        setString(also, "target", now);
                        points.add(also);
                    }
                    if (!moved) continue;
                    if (v instanceof List<?>) injector.values.set(i + 1, points);
                    changed = true;
                }
            }
        }
        return changed;
    }

    /** The {@code @At(target)} of a Minecraft call that 1.21.1 only names otherwise, or null. */
    private static String renamedCall(AnnotationNode at) {
        String kind = string(at, "value"), target = string(at, "target");
        if (target == null || !("INVOKE".equals(kind) || "INVOKE_ASSIGN".equals(kind))) return null;
        Matcher m = AT_TARGET.matcher(target);
        if (!m.matches() || m.group(3) == null || !m.group(3).startsWith("(")) return null;
        String owner = m.group(1), name = m.group(2), desc = m.group(3);
        String now = owner.startsWith("net/minecraft/") || owner.startsWith("com/mojang/") ? TargetRemap.at(owner, name, desc) : null;
        return now == null || now.startsWith(name + "(") || !now.endsWith(desc) || now.indexOf('(') != now.length() - desc.length()
                || !owner.equals(TargetRemap.atOwner(owner, name, desc)) ? null : "L" + owner + ";" + now;
    }

    /**
     * An {@code @Inject} into a class of a native library whose method the library's 1.21.1 build reshaped (Sodium's {@code DefaultChunkRenderer.render}
     * gained a flag): the {@code M} row of that very class and of the arguments the handler captures gives the handler a wrapper of the new shape. The
     * library is not in the host index, so the selector takes the row's full descriptor: with a build that has another shape the hook finds nothing,
     * where a name alone fails "Invalid descriptor" and leaves the class half woven, which then does not verify.
     */
    private static boolean librarySelectors(ClassNode node, List<String> targets, Counts counts) {
        if (targets.size() != 1) return false;
        String owner = targets.get(0);
        boolean changed = false;
        for (MethodNode handler : new ArrayList<>(node.methods)) {
            for (AnnotationNode a : injectorAnnotations(handler)) {
                List<Object> methods = INJECT.equals(a.desc) ? stringList(a, "method") : null;
                if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String sel)) continue;
                Matcher m = SELECTOR.matcher(sel);
                String old = capturedVoidDesc(handler);
                if (!m.matches() || old == null) continue;
                TargetRemap.Entry row = TargetRemap.method(owner, m.group(2), old);
                if (row == null) continue;
                String id = node.name + "." + handler.name + simple(handler.desc);
                String now = m.group(2) + row.newDesc();
                if (TargetRemap.wrap(node, handler, a, row)) {
                    changed = true;
                    setList(a, "method", new ArrayList<>(List.of(now)));
                    counts.repaired++;
                    counts.notes.add("Mixin " + id + ": injection into " + sel + " moved to " + now + " through a wrapper handler (the library's 1.21.1 build)");
                    String[] kept = TargetRemap.perCall(owner, now);
                    if (kept != null && emptyKeptResult(node, kept)) {
                        counts.notes.add("Mixin " + id + ": " + kept[0].substring(0, kept[0].indexOf('(')) + " empties the result it keeps, so that " + m.group(2)
                                + " runs every time as the mod expects");
                    }
                }
                // left as it is: LibraryMixinFit1201 then gives the whole mixin class up, with one line in the report
            }
        }
        return changed;
    }

    /**
     * The hooks {@link #librarySelectors} does not wrap, of a library's method that gained parameters at its end ({@code M} rows whose new descriptor begins
     * with the old one: Sodium's {@code SodiumWorldRenderer.renderBlockEntities}):
     * <ul>
     *   <li>a selector or an {@code @At} spelled with the old descriptor takes the new one. An injector whose handler captures parameters captures the
     *   first ones, which stayed; {@code @WrapMethod} and {@code @WrapOperation} repeat all of them and are left as they are;</li>
     *   <li>a {@code @Redirect} of a call of such a method gets the added arguments after the old ones, and hands them on where it calls the method itself
     *   through a {@code @Shadow}, which gets the new descriptor. A shadow that anything else calls keeps its shape, and the redirect with it.</li>
     * </ul>
     */
    public static boolean libraryAddedParameters(ClassNode node, List<String> targets, Counts counts) {
        if (targets.size() != 1) return false;
        String owner = targets.get(0);
        boolean changed = false;
        for (MethodNode handler : new ArrayList<>(node.methods)) {
            for (AnnotationNode a : injectorAnnotations(handler)) {
                if (WRAP_METHOD.equals(a.desc) || WRAP_OPERATION.equals(a.desc) || INJECT.equals(a.desc)) continue;
                List<Object> methods = stringList(a, "method");
                if (methods == null) continue;
                Object v = null;
                for (int i = 0; i + 1 < a.values.size(); i += 2) if ("at".equals(a.values.get(i))) v = a.values.get(i + 1);
                AnnotationNode at = v instanceof AnnotationNode one ? one : v instanceof List<?> l && l.size() == 1 && l.get(0) instanceof AnnotationNode one ? one : null;
                String point = at == null ? null : string(at, "target");
                Matcher call = point == null ? null : AT_TARGET.matcher(point);
                String added = call == null || !call.matches() || call.group(3) == null ? null : addedParameters(call.group(1), call.group(2), call.group(3));
                if (added != null && REDIRECT.equals(a.desc) && !handOn(node, handler, call.group(1), call.group(2), call.group(3), added)) continue;
                List<Object> now = new ArrayList<>();
                for (Object o : methods) {
                    Matcher m = SELECTOR.matcher(String.valueOf(o));
                    String gained = !m.matches() || m.group(3) == null ? null : addedParameters(owner, m.group(2), m.group(3));
                    now.add(gained == null ? o : (m.group(1) == null ? "" : m.group(1)) + m.group(2) + gained);
                }
                if (added == null && now.equals(methods)) continue;
                if (added != null) setString(at, "target", "L" + call.group(1) + ";" + call.group(2) + added);
                setList(a, "method", now);
                counts.repaired++;
                counts.notes.add("Mixin " + node.name + "." + handler.name + simple(handler.desc) + ": follows the parameters the library's 1.21.1 build added to "
                        + (added != null ? call.group(2) : String.valueOf(methods.get(0)).replaceAll("\\(.*", "")));
                changed = true;
            }
        }
        return changed;
    }

    /** The new descriptor of a library's method that only gained parameters at its end, by its {@code M} row; null otherwise. */
    private static String addedParameters(String owner, String name, String old) {
        if (!old.startsWith("(")) return null;
        TargetRemap.Entry row = TargetRemap.method(owner, name, old);
        if (row == null || row.newDesc().equals(old)) return null;
        int end = old.indexOf(')');
        return row.newDesc().startsWith(old.substring(0, end)) && row.newDesc().charAt(end) != ')' && row.newDesc().endsWith(old.substring(end)) ? row.newDesc() : null;
    }

    /** Gives a {@code @Redirect} handler of the call the arguments it gained, and its own calls of the method with them; false: nothing was changed. */
    private static boolean handOn(ClassNode node, MethodNode handler, String owner, String name, String old, String now) {
        Type[] had = Type.getArgumentTypes(old), has = Type.getArgumentTypes(now), args = Type.getArgumentTypes(handler.desc);
        int first = startsWith(args, 0, had) ? 0 : args.length > 0 && args[0].getInternalName().equals(owner) && startsWith(args, 1, had) ? 1 : -1;
        if (first < 0) return false;
        MethodNode shadow = null;
        for (MethodNode m : node.methods) {
            if (!m.name.equals(name) || !m.desc.equals(old)) continue;
            for (List<AnnotationNode> l : Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (l != null && l.stream().anyMatch(s -> s.desc.equals("Lorg/spongepowered/asm/mixin/Shadow;"))) shadow = m;
            }
        }
        List<MethodInsnNode> calls = new ArrayList<>();
        if (shadow != null) {
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode in : m.instructions) {
                    if (in instanceof InvokeDynamicInsnNode d) {
                        for (Object o : d.bsmArgs) if (o instanceof Handle h && h.getOwner().equals(node.name) && h.getName().equals(name) && h.getDesc().equals(old)) return false;
                    }
                    if (!(in instanceof MethodInsnNode c) || !c.owner.equals(node.name) || !c.name.equals(name) || !c.desc.equals(old)) continue;
                    if (m != handler) return false;
                    calls.add(c);
                }
            }
        }
        List<ParamAlignment.Insert> inserts = new ArrayList<>();
        for (int i = had.length; i < has.length; i++) inserts.add(new ParamAlignment.Insert(first + had.length, has[i].getDescriptor()));
        if (!HandlerResigner.resign(handler, inserts)) return false;
        int slot = (handler.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (int i = 0; i < first + had.length; i++) slot += args[i].getSize();
        int width = 0;
        for (MethodInsnNode c : calls) {
            int at = slot;
            for (int i = had.length; i < has.length; at += has[i].getSize(), i++) {
                handler.instructions.insertBefore(c, new VarInsnNode(has[i].getOpcode(Opcodes.ILOAD), at));
            }
            width = at - slot;
            c.desc = now;
        }
        handler.maxStack += width;
        if (shadow != null && !calls.isEmpty()) {
            shadow.desc = now;
            shadow.signature = null;
            shadow.parameters = null;
        }
        return true;
    }

    private static boolean startsWith(Type[] args, int from, Type[] with) {
        if (args.length < from + with.length) return false;
        for (int i = 0; i < with.length; i++) if (!args[from + i].equals(with[i])) return false;
        return true;
    }

    private static final String EMPTY_KEPT = "legacyconnector$emptyKept$";

    /**
     * The hooked method runs only while the result its caller keeps is empty (Sodium 0.8 fills a region's draw batch once and draws it until the region
     * changes; a mod that counted the frames there saw one): the mixin empties the result as its caller fetches it, which is what the old build did.
     */
    private static boolean emptyKeptResult(ClassNode node, String[] kept) {
        String call = kept[1], reset = kept[2];
        String type = Type.getReturnType(call.substring(call.indexOf('('))).getDescriptor();
        String name = EMPTY_KEPT + call.substring(call.indexOf(';') + 1, call.indexOf('('));
        for (MethodNode m : node.methods) if (m.name.equals(name)) return false;
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, name, "(" + type + ")" + type, null, null);
        h.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        h.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, Type.getType(type).getInternalName(), reset, "()V", false));
        h.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        h.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.ARETURN));
        h.maxStack = 1;
        h.maxLocals = 1;
        AnnotationNode at = new AnnotationNode(AT);
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", call));
        AnnotationNode a = new AnnotationNode("Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(kept[0])), "at", new ArrayList<Object>(List.of(at))));
        h.visibleAnnotations = new ArrayList<>(List.of(a));
        node.methods.add(h);
        return true;
    }

    /** The owner class of an injector's single {@code @At(target)} call, or null. */
    private static String atTargetOwner(AnnotationNode injector) {
        if (injector.values == null) return null;
        for (int i = 0; i + 1 < injector.values.size(); i += 2) {
            if (!"at".equals(injector.values.get(i))) continue;
            Object v = injector.values.get(i + 1);
            AnnotationNode at = v instanceof AnnotationNode a ? a : v instanceof List<?> l && l.size() == 1 && l.get(0) instanceof AnnotationNode a ? a : null;
            String target = at == null ? null : string(at, "target");
            Matcher m = target == null ? null : AT_TARGET.matcher(target);
            return m != null && m.matches() ? m.group(1) : null;
        }
        return null;
    }

    /**
     * A mixin whose targets are only the layer's stand-ins of removed classes (1.19.2 {@code LootTables} is {@code LegacyLootData}): a stand-in keeps the
     * old methods beside the new ones under one name (1.19.2's {@code apply(json, resources, profiler)} and 1.20.1's {@code apply(collected)}), so a
     * name-only {@code @Inject} takes Mixin's first overload and fails "Invalid descriptor". The refmap's descriptor, when the arguments the handler
     * captures before its callback are exactly its parameters, is the overload meant: the selector takes it. (The stand-in is outside the 1.21.1 index,
     * so the descriptor is not proven: a translated injector applies where it exists.)
     *
     * <p>A name-only {@code @Inject} into a constructor has no refmap descriptor (refmaps list obfuscated names only): Forge 36's
     * {@code ModFileResourcePack(ModFile)} is the layer's {@code PathPackResources}, which also has {@code (String, Path)} constructors. A callback
     * captures all target arguments or none, so the arguments it captures name the constructor meant; one that captures none fits every constructor.
     */
    private static boolean standInSelectors(ClassNode node, List<String> targets, Map<AnnotationNode, List<String>> hints, Counts counts) {
        boolean layer = false;
        for (String t : targets) layer |= t.startsWith("org/kylebeep/legacyconnector/") || t.startsWith("legacyconnector/");
        if (!layer) return false;
        boolean changed = false;
        for (MethodNode handler : node.methods) {
            for (AnnotationNode a : injectorAnnotations(handler)) {
                if (!INJECT.equals(a.desc)) continue;
                List<Object> methods = stringList(a, "method");
                List<String> hs = hints.getOrDefault(a, List.of());
                if (methods == null) continue;
                List<Object> out = new ArrayList<>(methods);
                boolean pinned = false;
                for (int i = 0; i < methods.size(); i++) {
                    if ("<init>".equals(methods.get(i))) {
                        String captured = capturedVoidDesc(handler);
                        if (captured == null || captured.startsWith("()")) continue;
                        out.set(i, "<init>" + captured);
                        pinned = true;
                        counts.notes.add("Mixin " + node.name + "." + handler.name + ": @Inject <init> pinned to the constructor it captures <init>" + captured);
                        continue;
                    }
                    String hint = i < hs.size() ? hs.get(i) : null;
                    if (!(methods.get(i) instanceof String sel) || hint == null || !SIMPLE_NAME.matcher(sel).matches()) continue;
                    if (overloadOfCallback(handler, List.of(hint)) == null) continue;
                    out.set(i, sel + hint);
                    pinned = true;
                    counts.notes.add("Mixin " + node.name + "." + handler.name + ": @Inject " + sel + " pinned to the stand-in's overload " + sel + hint);
                }
                if (!pinned) continue;
                for (int i = 0; i + 1 < a.values.size(); i += 2) if ("method".equals(a.values.get(i))) a.values.set(i + 1, out);
                changed = true;
            }
        }
        return changed;
    }

    private static final Pattern SIMPLE_NAME = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");

    /**
     * A mixin whose targets are only the layer's stand-ins of removed classes (1.16 {@code DataPackRegistries} is {@code ServerResources1165}): the
     * stand-in has the old shape, so nothing is proven against 1.21.1; only the calls a {@code T} row moves into it ({@link TargetRemap#standInCall})
     * are followed, by the injectors that may ({@link #STAND_IN_CALL_OK}).
     */
    private static boolean standInCalls(ClassNode node, List<String> targets, Counts counts) {
        boolean layer = false;
        for (String t : targets) layer |= t.startsWith("org/kylebeep/legacyconnector/");
        if (!layer) return false;
        boolean changed = false;
        for (MethodNode handler : node.methods) {
            for (AnnotationNode injector : injectorAnnotations(handler)) {
                if (injector.values == null) continue;
                for (int i = 0; i + 1 < injector.values.size(); i += 2) {
                    if (!"at".equals(injector.values.get(i))) continue;
                    Object v = injector.values.get(i + 1);
                    List<Object> ats = v instanceof AnnotationNode single ? List.of(single) : v instanceof List<?> l ? castList(l) : List.of();
                    for (Object o : ats) {
                        if (!(o instanceof AnnotationNode at) || !AT.equals(at.desc)) continue;
                        String kind = string(at, "value");
                        String target = string(at, "target");
                        if (target == null || !("INVOKE".equals(kind) || "INVOKE_ASSIGN".equals(kind))) continue;
                        Matcher m = AT_TARGET.matcher(target);
                        if (!m.matches() || m.group(3) == null || !m.group(3).startsWith("(")) continue;
                        String moved = TargetRemap.standInCall(m.group(1), m.group(2), m.group(3));
                        if (moved == null) continue;
                        if (!STAND_IN_CALL_OK.contains(injector.desc)) {
                            String kindOf = injector.desc.substring(injector.desc.lastIndexOf('/') + 1, injector.desc.length() - 1);
                            counts.atDropped++;
                            counts.notes.add("Mixin " + node.name + "." + handler.name + ": @" + kindOf + " at " + target
                                    + " is lost: the layer's stand-in makes this call without the object the handler takes");
                            counts.droppedTargets.add("at\t" + m.group(1) + "." + m.group(2) + m.group(3) + "\tthe stand-in makes this call without its receiver\t" + kindOf);
                            continue;
                        }
                        setString(at, "target", moved);
                        counts.atRepaired++;
                        counts.notes.add("Mixin " + node.name + "." + handler.name + ": @At " + target + " follows the call to the stand-in: " + moved);
                        changed = true;
                    }
                }
            }
        }
        return changed;
    }

    private static boolean repairHandler(ClassNode node, MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx,
            Map<AnnotationNode, List<String>> hints, Counts counts) {
        String id = node.name + "." + handler.name + simple(handler.desc);
        boolean trimmed = scopedRetarget(node, handler, injectors, hosts, hints, id, counts) || scopedByStandIns(node, handler, injectors, hosts, idx, hints, id, counts);
        trimmed |= slicesFollowMovedPoints(injectors, idx, id, counts);
        trimmed |= sliceBounds(handler, injectors, idx, id, counts);
        trimmed |= trimUnreadCaptures(handler, injectors, hosts, idx, id, counts);
        trimmed |= retypedOverload(handler, injectors, hosts, idx, id, counts);
        trimmed |= graphicsCaptures(handler, injectors, hosts, idx, id, counts);
        trimmed |= restoreLostLocals(handler, injectors, hosts, idx, id, counts);
        trimmed |= ReplacedConstructor.apply(handler, injectors, hosts, idx, id, counts);
        if (retypedLocal(node, handler, injectors, hosts, idx, id, counts)) {
            // the injector sits on the wrapper now, whose method and point may have moved as well (ChatComponent.render); the wrapper's type has no V row
            MethodNode w = node.methods.get(node.methods.size() - 1);
            if (injectorAnnotations(w).contains(injectors.get(0))) repairHandler(node, w, injectors, hosts, idx, hints, counts);
            return true;
        }
        if (removedParameter(node, handler, injectors, hosts, idx, hints, id, counts)) return true;
        // pass 1: judge every selector and @At; the handler is re-signed once, so all repairs of it must agree on the inserted parameters
        record Item(AnnotationNode a, List<Object> methods, List<Outcome> outcomes) {}
        List<Item> items = new ArrayList<>();
        List<ParamAlignment.Insert> handlerInserts = null;
        boolean conflict = false;
        for (AnnotationNode a : injectors) {
            List<Object> methods = stringList(a, "method");
            if (methods == null) continue;
            List<String> hs = hints.getOrDefault(a, List.of());
            List<Outcome> outs = new ArrayList<>();
            for (int i = 0; i < methods.size(); i++) {
                Outcome o = methods.get(i) instanceof String s ? selectorOutcome(a, handler, s, i < hs.size() ? hs.get(i) : null, hosts, idx, MOVED_INTO_HOST.containsKey(a)) : Outcome.KEEP;
                if (o.kind != Kind.DEAD && methods.get(i) instanceof String text && hooksGoneCall(a, text, hosts, idx))
                    o = Outcome.dead("the call the injector hooks is not made in 1.21.1's method");
                outs.add(o);
                if (o.kind == Kind.REPAIR && !o.inserts.isEmpty()) {
                    if (handlerInserts == null) handlerInserts = o.inserts;
                    else if (!handlerInserts.equals(o.inserts)) conflict = true;
                }
            }
            items.add(new Item(a, methods, outs));
        }
        if (handlerInserts != null) {
            // a handler that also serves a selector that stays as it is cannot take the new parameters
            for (Item it : items) for (Outcome o : it.outcomes) if (o.kind == Kind.EXACT || o.kind == Kind.KEEP || o.kind == Kind.REPAIR && o.inserts.isEmpty()) conflict = true;
        }
        // a target that 1.21.1 made static (calculateState of the trip wire hook) needs a static handler: one that never reads the mixin instance
        // (local 0) becomes static; one that does cannot be served without faking an instance, so that injection is dropped
        // an M row's new target may be static where the old one was not (Screen.getTooltipFromItem(ItemStack) is the static
        // getTooltipFromItem(Minecraft, ItemStack)): the same rule, applied before the wrapper is built, as the wrapper takes the handler's modifier
        boolean makeStatic = false;
        boolean remapStatic = false;
        if ((handler.access & Opcodes.ACC_STATIC) == 0) {
            boolean usesThis = readsThis(handler);
            for (Item it : items) {
                for (int i = 0; i < it.outcomes.size(); i++) {
                    Outcome o = it.outcomes.get(i);
                    if (o.kind == Kind.DEAD) continue;
                    String sel = o.kind == Kind.REPAIR || o.kind == Kind.REMAP ? o.selector : it.methods.get(i) instanceof String s ? s : null;
                    if (sel == null || !staticTarget(sel, hosts, idx)) continue;
                    if (usesThis) it.outcomes.set(i, Outcome.dead("target " + sel + " is static in 1.21.1 and the handler " + handler.name + " reads the mixin instance"));
                    else {
                        makeStatic = true;
                        remapStatic |= o.kind == Kind.REMAP;
                    }
                }
            }
        }
        if (makeStatic && remapStatic) {
            makeStatic(handler);
            makeStatic = false;
            counts.handlersChanged++;
            counts.notes.add("Mixin " + id + ": handler made static, as its target is static in 1.21.1 (the handler never reads the mixin instance)");
        }
        boolean resign = handlerInserts != null && !conflict;
        if (resign && !HandlerResigner.canResign(handler, handlerInserts)) {
            resign = false;
            conflict = true;
        }
        boolean changed = false;
        List<AnnotationNode> dead = new ArrayList<>();
        Map<AnnotationNode, TargetRemap.Entry> remaps = new IdentityHashMap<>();
        for (Item it : items) {
            List<Object> kept = new ArrayList<>();
            for (int i = 0; i < it.methods.size(); i++) {
                Outcome o = it.outcomes.get(i);
                Object sel = it.methods.get(i);
                Outcome eff = o.kind == Kind.REPAIR && !o.inserts.isEmpty() && conflict
                        ? (hasLocalsCapture(it.a) ? Outcome.KEEP : Outcome.dead("signature changed and the handler " + handler.name + " cannot be re-signed (position-bound parameter annotations or conflicting repairs)")) : o;
                switch (eff.kind) {
                    case EXACT -> {
                        counts.exact++;
                        kept.add(sel);
                    }
                    case KEEP -> {
                        counts.unproven++;
                        kept.add(sel);
                        if (eff.reason != null) {
                            // a silent drop: Mixin finds no such method in the class and the mod's config asks for no injection count
                            counts.notes.add("Mixin " + id + ": injection into " + sel + " applies nowhere in 1.21.1: " + eff.reason);
                            counts.droppedTargets.add("silent\t" + (eff.target != null ? eff.target : sel) + "\t" + eff.reason + "\t" + it.a.desc.substring(it.a.desc.lastIndexOf('/') + 1));
                        }
                    }
                    case REPAIR -> {
                        counts.repaired++;
                        counts.notes.add("Mixin " + id + ": injection into " + sel + " re-signed for 1.21.1: " + (eff.inserts.isEmpty() ? "" : "parameter(s) " + describe(eff.inserts) + " inserted into the handler, ")
                                + "target is now " + eff.selector);
                        kept.add(eff.selector);
                        changed = true;
                    }
                    case REMAP -> {
                        counts.repaired++;
                        counts.notes.add("Mixin " + id + ": injection into " + sel + " moved to " + eff.selector + " through a wrapper handler (parameters of 1.21.1 rebuilt for the old handler)");
                        kept.add(eff.selector);
                        remaps.put(it.a, eff.entry);
                        changed = true;
                    }
                    case DEAD -> {
                        String cover = TargetRemap.covered(eff.target, null, handler, node);
                        if (cover != null) {
                            counts.covered++;
                            counts.notes.add("Mixin " + id + ": injection into " + sel + " removed, covered by 1.21.1 (" + cover + ")");
                            counts.coveredTargets.add(eff.target + "\t" + cover);
                            changed = true;
                            break;
                        }
                        counts.dropped++;
                        counts.notes.add("Mixin " + id + ": injection into " + sel + " dropped: " + eff.reason);
                        counts.droppedTargets.add("method	" + (eff.target != null ? eff.target : String.valueOf(sel)) + "	" + eff.reason + "	" + it.a.desc.substring(it.a.desc.lastIndexOf('/') + 1));
                        changed = true;
                    }
                }
            }
            if (kept.isEmpty() && !it.methods.isEmpty()) {
                dead.add(it.a);
                continue;
            }
            if (kept.size() != it.methods.size() || changed) setList(it.a, "method", kept);
            // a wrapped or redirected call 1.21.1 makes on another receiver (W rows): a wrapper of the new call's shape takes the annotation
            if (!dead.contains(it.a) && CreativeReads1201.move(node, handler, it.a, hosts, id, counts)) changed = true;
            else if (!dead.contains(it.a) && callShape(node, handler, it.a, id, idx, counts)) changed = true;
            // the injection points
            if (atProof(it.a, handler, id, idx, counts, hosts)) changed = true;
            if (isDeadByAt(it.a)) dead.add(it.a);
            TargetRemap.Entry re = remaps.get(it.a);
            // the point is reached where the old one was not: the wrapper asks first
            TargetRemap.Entry guard = dead.contains(it.a) ? null : TargetRemap.guard(it.a);
            if (guard != null && re != null) re = re.onlyIfToo(guard.onlyIf());
            else if (guard != null) {
                changed = true;
                if (it.methods.size() != 1 || !TargetRemap.wrap(node, handler, it.a, guard)) {
                    String reason = "1.21.1 comes to this point where the old game did not, and the handler " + handler.name + " cannot be wrapped to ask";
                    counts.dropped++;
                    counts.notes.add("Mixin " + id + ": injection into " + kept + " dropped: " + reason);
                    counts.droppedTargets.add("method\t" + kept.get(0) + "\t" + reason + "\t" + it.a.desc.substring(it.a.desc.lastIndexOf('/') + 1));
                    dead.add(it.a);
                }
            }
            if (re != null && !dead.contains(it.a) && (it.methods.size() != 1
                    || !TargetRemap.wrap(node, handler, it.a, re))) {
                // the selector moved but no wrapper fits the handler (parameters after the callback the row does not carry, or an annotation that names
                // other methods too, which keep the handler): say so, never drop silently
                String reason = "the handler " + handler.name + " cannot be wrapped for " + re.newDesc()
                        + (it.methods.size() != 1 ? " (its annotation names several methods)" : " (its parameters after the callback do not fit the change)");
                List<Object> rest = new ArrayList<>(kept);
                for (int i = 0; i < it.outcomes.size(); i++) {
                    Outcome o = it.outcomes.get(i);
                    if (o.kind != Kind.REMAP || !rest.remove(o.selector)) continue;
                    counts.repaired--;
                    counts.dropped++;
                    counts.notes.add("Mixin " + id + ": injection into " + o.selector + " dropped: " + reason);
                    counts.droppedTargets.add("method\t" + o.selector + "\t" + reason + "\t" + it.a.desc.substring(it.a.desc.lastIndexOf('/') + 1));
                }
                if (rest.isEmpty()) dead.add(it.a);
                else setList(it.a, "method", rest);
            }
            // the method kept its shape, the point an S row named has other locals: a wrapper takes those and hands the handler its own
            TargetRemap.Entry moved = re != null || dead.contains(it.a) || !capturesLocals(handler, it.a) ? null : TargetRemap.movedCaptures(it.a);
            if (moved != null) {
                changed = true;
                if (it.methods.size() == 1 && TargetRemap.wrap(node, handler, it.a, moved)) {
                    counts.repaired++;
                    counts.notes.add("Mixin " + id + ": the locals it captures come from their new places through a wrapper handler");
                } else {
                    counts.dropped++;
                    counts.notes.add("Mixin " + id + ": injection into " + kept + " dropped: the locals it captures are not those the table names");
                    dead.add(it.a);
                }
            }
            List<TargetRemap.Entry> extraHeads = EXTRA_HEADS.remove(it.a);
            if (extraHeads != null && re != null && it.methods.size() == 1 && !dead.contains(it.a)) wrapExtraHeads(node, handler, it.a, re, extraHeads, id, counts);
        }
        if (resign && changed && HandlerResigner.resign(handler, handlerInserts)) counts.handlersChanged++;
        // the mirror case: a static handler of a target 1.21.1 made an instance method (DamageSource.playerAttack is DamageSources.playerAttack):
        // a static handler never reads an instance, so it becomes an instance method of the same body (callback injectors need the same modifier)
        if ((handler.access & Opcodes.ACC_STATIC) != 0 && !makeStatic && !remapStatic) {
            boolean instance = false;
            for (Item it : items) {
                if (!INJECT.equals(it.a.desc)) continue;
                for (int i = 0; i < it.outcomes.size(); i++) {
                    Outcome o = it.outcomes.get(i);
                    if (o.kind == Kind.DEAD || o.kind == Kind.REMAP) continue;
                    String sel = o.kind == Kind.REPAIR ? o.selector : it.methods.get(i) instanceof String s ? s : null;
                    if (sel != null && instanceTarget(sel, hosts, idx)) instance = true;
                }
            }
            if (instance) {
                makeInstance(handler);
                counts.handlersChanged++;
                counts.repaired++;
                counts.notes.add("Mixin " + id + ": handler made an instance method, as its target is an instance method in 1.21.1 (a static handler reads no instance)");
                changed = true;
            }
        }
        if (makeStatic) {
            makeStatic(handler);
            counts.handlersChanged++;
            counts.repaired++;
            counts.notes.add("Mixin " + id + ": handler made static, as its target is static in 1.21.1 (the handler never reads the mixin instance)");
            changed = true;
        }
        for (AnnotationNode d : dead) {
            if (handler.invisibleAnnotations != null) handler.invisibleAnnotations.remove(d);
            if (handler.visibleAnnotations != null) handler.visibleAnnotations.remove(d);
            changed = true;
        }
        if (!dead.isEmpty() && injectorAnnotations(handler).isEmpty()) {
            // @Group only counts injectors: left alone it kept a dropped handler in the class, under a name that may be one of the target's own methods
            for (List<AnnotationNode> l : Arrays.asList(handler.invisibleAnnotations, handler.visibleAnnotations)) {
                if (l != null) l.removeIf(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/injection/Group;"));
            }
            if (!hasMixinAnnotation(handler)) {
                if (referenced(node, handler)) TargetRemap.retire(handler);
                else node.methods.remove(handler);
            }
        }
        return changed || trimmed;
    }

    // ---- a @ModifyVariable at HEAD of a parameter of a reshaped method ------------------------------------------------------------

    /**
     * A {@code @ModifyVariable} at {@code HEAD} that selects a parameter by its type (implicitly, or by {@code ordinal}) or its variable {@code index} (no name) of a method whose
     * parameters 1.21.1 changed ({@code M} row of mixin-targets.tsv). The one path for this case of every version that ends at stage D.
     * <ul>
     * <li>The row keeps the parameter, and the new parameters hold its type in the same order: the same selection picks it, so only the selector moves.</li>
     * <li>The row rebuilds it from the new parameters (a fresh PoseStack, the partial tick of a DeltaTracker; libraries keep the render pose and partial
     * tick of {@code LevelRenderer.renderLevel} that way): Mixin would fail the whole class ("implicit variable modifier injection failed"), so the
     * injection becomes an {@code @Inject} at the head of the new method. Its added handler ({@link TargetRemap#headCaptureWrapper}) calls the mod's
     * handler with the old value rebuilt by the row; the answer replaces nothing (the variable is gone), which the report notes, unless the row's
     * {@code answer} flag names a helper that applies it where 1.21.1 uses the value ({@link TargetRemap.Entry#answer}). The {@code @Inject}
     * keeps the injector's {@code require} and is visible or invisible as the injector was.</li>
     * <li>The row names the expression the new method takes the value from instead ({@code expr} flag, {@link TargetRemap.Entry#expression}): the
     * injector becomes a MixinExtras {@code @ModifyExpressionValue} of that expression (the handler's {@code (T)T} shape is the same), so the handler
     * replaces the value again.</li>
     * <li>The row says how a replaced value goes back into the new parameter it is rebuilt from ({@code rewrap} flag, {@link TargetRemap.Entry#rewrap}):
     * the injector becomes a {@code @ModifyVariable} of that new parameter on an added method ({@link TargetRemap#rewrapWrapper}), so the answer reaches
     * every use of the value.</li>
     * </ul>
     */
    static boolean headCaptures(ClassNode node, MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx,
            Map<AnnotationNode, List<String>> hints, Counts counts) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        Type ret = Type.getReturnType(handler.desc);
        if (ha.length != 1 || !ha[0].equals(ret)) return false;
        boolean changed = false;
        for (AnnotationNode a : injectors) {
            if (!MODIFY_VARIABLE.equals(a.desc) || has(a, "name")) continue;
            Integer index = intValue(a, "index");
            if (index == null && has(a, "index")) continue;
            List<Object> methods = stringList(a, "method");
            AnnotationNode at = singleAt(a);
            if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String sel) || at == null) continue;
            // a parameter-only selection (argsOnly) picks the same parameter at any point of the method: the kept-parameter case below applies to it too
            boolean head = "HEAD".equals(string(at, "value"));
            // (a variable index names a parameter for certain at the head only)
            if (!head && (index != null || !Boolean.TRUE.equals(value(a, "argsOnly")))) continue;
            Matcher m = SELECTOR.matcher(sel);
            if (!m.matches()) continue;
            Integer ordinal = intValue(a, "ordinal");
            int ord = ordinal == null ? -1 : ordinal;
            List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
            List<String> hs = hints.getOrDefault(a, List.of());
            for (String owner : owners) {
                List<String> supers = idx.allSupers(owner);
                String old = m.group(3) != null ? m.group(3) : !hs.isEmpty() && hs.get(0) != null ? hs.get(0) : TargetRemap.uniqueOldDescriptor(owner, m.group(2), List.of(), supers);
                TargetRemap.Entry e = old == null ? null : TargetRemap.method(owner, m.group(2), old, supers);
                if (e == null) continue;
                String newName = e.newName() != null ? e.newName() : TargetRemap.renamed(owner, m.group(2), supers);
                HostIndex.Lookup lk = idx.methods(owner, newName);
                if (lk.gone() || !lk.declared().contains(e.newDesc())) continue;
                Type[] oldArgs = Type.getArgumentTypes(old);
                if (e.argMap().size() != oldArgs.length) continue;
                boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
                int p = index != null ? argumentAt(oldArgs, index, isStatic) : nthOfType(oldArgs, ret, ord);
                if (p < 0 || !oldArgs[p].equals(ret)) continue;
                // a row that also converts the return value (Camera.getMaxZoom: double -> float) leaves a parameter a helper makes to its rewrap flag; without
                // one the @ModifyVariable is not repaired here. A parameter the new method takes as it was does not depend on what the method answers
                if ((e.valueAdapted() || e.returnConverted()) && e.rewrap(p) == null && e.rewrapSelf(p) == null && e.argMap().get(p).indexOf('@') >= 0) continue;
                String prefix = m.group(1) == null ? "" : m.group(1);
                String newSel = prefix + newName + e.newDesc();
                String tok = e.argMap().get(p).trim();
                String id = "Mixin " + node.name + "." + handler.name + ": @ModifyVariable " + (head ? "at the head of " : "of a parameter of ") + sel;
                if (tok.equals(TargetRemap.THIS)) continue;
                if (tok.indexOf('@') < 0) {
                    // the parameter is still there: the same selection picks it when the new parameters hold the type in the same order; where 1.21.1 put
                    // parameters of that type before it (AnimatedTexture.uploadFrame(frame) -> (x, y, frame)), the ordinal follows it
                    Type[] na = Type.getArgumentTypes(e.newDesc());
                    int i = Integer.parseInt(tok);
                    if (i < 0 || i >= na.length || !na[i].equals(ret)) continue;
                    if (index != null) {
                        setList(a, "method", new ArrayList<>(List.of(newSel)));
                        setValue(a, "index", slotOf(na, i, isStatic));
                        counts.repaired++;
                        counts.notes.add(id + " reads parameter " + p + " (" + ret.getClassName() + ") by its variable, which 1.21.1 keeps as parameter " + i + "; it follows to "
                                + newSel + " (variable " + slotOf(na, i, isStatic) + ")");
                        changed = true;
                        break;
                    }
                    int newOrd = 0;
                    for (int j = 0; j < i; j++) if (na[j].equals(ret)) newOrd++;
                    boolean reordinal = nthOfType(na, ret, ord) != i;
                    // only a parameter-only selection (argsOnly) is re-counted; a plain one also sees locals, so it stays unmoved (as before)
                    if (reordinal && !Boolean.TRUE.equals(value(a, "argsOnly"))) continue;
                    setList(a, "method", new ArrayList<>(List.of(newSel)));
                    if (reordinal) setValue(a, "ordinal", newOrd);
                    counts.repaired++;
                    counts.notes.add(id + " reads parameter " + p + " (" + ret.getClassName() + "), which 1.21.1 keeps as parameter " + i + "; it follows to " + newSel
                            + (reordinal ? " (ordinal " + newOrd + ")" : ""));
                    changed = true;
                    break;
                }
                if (!head) continue;
                String[] expr = e.expression(p);
                // (an instance handler: the targets with such rows are instance methods, and a static handler keeps the wrapper of its own)
                if (expr != null && !e.instance() && (handler.access & Opcodes.ACC_STATIC) == 0 && ret.equals(TargetRemap.Entry.expressionType(expr))) {
                    // the new method takes the old value at one expression: the handler modifies that value, so its answer is what the method uses
                    AnnotationNode point = new AnnotationNode(AT);
                    point.values = new ArrayList<>(List.of("value", expr[0], "target", expr[1], "ordinal", Integer.parseInt(expr[2])));
                    List<Object> values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(newSel)), "at", point));
                    Object require = value(a, "require");
                    if (require != null) values.addAll(List.of("require", require));
                    a.desc = MODIFY_EXPRESSION;
                    a.values = values;
                    counts.repaired++;
                    counts.notes.add(id + " read parameter " + p + " (" + ret.getClassName() + "), which 1.21.1 takes from " + expr[1] + " instead; it modifies that value in "
                            + newSel + " (@ModifyExpressionValue), so its answer is what the method goes on with");
                    changed = true;
                    break;
                }
                MethodNode rw = TargetRemap.rewrapWrapper(node, handler, e, p);
                if (rw != null) {
                    // the new parameter carries the value on: the handler's answer goes back into it, so every use sees it as with the old parameter
                    Type[] na = Type.getArgumentTypes(e.newDesc());
                    int n = e.source(p);
                    int newOrdinal = 0;
                    for (int j = 0; j < n; j++) if (na[j].equals(na[n])) newOrdinal++;
                    AnnotationNode mv = new AnnotationNode(MODIFY_VARIABLE);
                    mv.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(newSel)), "at", atHead(), "argsOnly", true, "ordinal", newOrdinal));
                    Object require = value(a, "require");
                    if (require != null) mv.values.addAll(List.of("require", require));
                    moveAnnotation(handler, a, rw, mv);
                    counts.repaired++;
                    counts.notes.add(id + " read parameter " + p + " (" + ret.getClassName() + "), which 1.21.1 carries in parameter " + n + " (" + na[n].getClassName()
                            + "); it modifies that parameter of " + newSel + ", so its answer reaches every use of the value");
                    changed = true;
                    break;
                }
                MethodNode w = TargetRemap.headCaptureWrapper(node, handler, e, p);
                if (w == null) continue;
                AnnotationNode inject = new AnnotationNode(INJECT);
                inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(newSel)), "at", new ArrayList<>(List.of(atHead()))));
                Object require = value(a, "require");
                if (require != null) inject.values.addAll(List.of("require", require));
                moveAnnotation(handler, a, w, inject);
                counts.repaired++;
                counts.notes.add(id + " read parameter " + p + " (" + ret.getClassName() + "), which 1.21.1 removed; it runs at the head of " + newSel
                        + " with the value rebuilt for it, and its answer " + (e.answer(p) != null ? "goes to " + e.answer(p) + ", which applies it where 1.21.1 uses the value"
                                : "replaces nothing"));
                changed = true;
                break;
            }
        }
        return changed;
    }

    /** The parameter in local variable {@code slot} of a method, -1 when none starts there. */
    private static int argumentAt(Type[] args, int slot, boolean isStatic) {
        for (int i = 0; i < args.length; i++) if (slotOf(args, i, isStatic) == slot) return i;
        return -1;
    }

    /** The local variable of parameter {@code i}. */
    private static int slotOf(Type[] args, int i, boolean isStatic) {
        int slot = isStatic ? 0 : 1;
        for (int j = 0; j < i; j++) slot += args[j].getSize();
        return slot;
    }

    /** Takes the injector {@code from} off the handler and puts {@code to} on the added method, visible or invisible as the injector was. */
    private static void moveAnnotation(MethodNode handler, AnnotationNode from, MethodNode added, AnnotationNode to) {
        boolean visible = handler.visibleAnnotations != null && handler.visibleAnnotations.remove(from);
        if (!visible && handler.invisibleAnnotations != null) handler.invisibleAnnotations.remove(from);
        if (visible) added.visibleAnnotations = new ArrayList<>(List.of(to));
        else added.invisibleAnnotations = new ArrayList<>(List.of(to));
    }

    private static AnnotationNode atHead() {
        AnnotationNode at = new AnnotationNode(AT);
        at.values = new ArrayList<>(List.of("value", "HEAD"));
        return at;
    }

    private static Object value(AnnotationNode a, String key) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    // ---- S rows: a @ModifyArg whose method and call both moved -----------------------------------------------------------------

    private static final String MODIFY_ARG = "Lorg/spongepowered/asm/mixin/injection/ModifyArg;";

    /**
     * A {@code @ModifyArg} into a method that 1.21.1 replaced by an overload of another name doing the same call ({@code S} rows of mixin-targets.tsv):
     * the selector and the {@code @At} target move together. Only with an explicit {@code index} whose argument in the new call has the handler's type,
     * so the handler still modifies the same value.
     */
    static boolean scopedRetarget(MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, String id, Counts counts) {
        return scopedRetarget(handler, injectors, hosts, Map.of(), id, counts);
    }

    /** {@code hints}: the refmap's descriptors of the selectors ({@link #refmapHints}), for a name-only selector. */
    static boolean scopedRetarget(MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, Map<AnnotationNode, List<String>> hints, String id,
            Counts counts) {
        return scopedRetarget(null, handler, injectors, hosts, hints, id, counts);
    }

    /**
     * {@link #scopedRetarget} once more with the classes the layer stands in for under the layer's names. An annotation keeps their old names
     * ({@code OptionsList.addSmall(Option[])} of 1.18.2, see {@link HostIndex#classOf}), while an {@code S} row whose old method or call takes one, and the
     * handler, name the stand-in. An injector that no row moves gets its own strings back.
     */
    private static boolean scopedByStandIns(ClassNode node, MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx,
            Map<AnnotationNode, List<String>> hints, String id, Counts counts) {
        record Kept(AnnotationNode a, List<Object> methods, List<Object> mapped, AnnotationNode at, String target, String mappedTarget) {}
        Map<AnnotationNode, List<String>> standInHints = new IdentityHashMap<>(hints);
        List<Kept> kept = new ArrayList<>();
        for (AnnotationNode a : injectors) {
            List<Object> methods = stringList(a, "method");
            if (methods == null) continue;
            List<Object> mapped = new ArrayList<>(methods.size());
            for (Object o : methods) mapped.add(o instanceof String s ? standInMember(s, idx) : o);
            AnnotationNode at = singleAt(a);
            String target = at == null ? null : string(at, "target"), mappedTarget = target == null ? null : standInMember(target, idx);
            List<String> hs = hints.get(a), mappedHints = hs == null ? null : new ArrayList<>(hs);
            if (mappedHints != null) mappedHints.replaceAll(h -> h == null ? null : standInNames(h, idx));
            if (mapped.equals(methods) && java.util.Objects.equals(target, mappedTarget) && java.util.Objects.equals(hs, mappedHints)) continue;
            kept.add(new Kept(a, new ArrayList<>(methods), mapped, at, target, mappedTarget));
            if (mappedHints != null) standInHints.put(a, mappedHints);
            setList(a, "method", new ArrayList<>(mapped));
            if (target != null) setString(at, "target", mappedTarget);
        }
        if (kept.isEmpty()) return false;
        boolean changed = scopedRetarget(node, handler, injectors, hosts, standInHints, id, counts);
        for (Kept k : kept) {
            if (!k.mapped.equals(stringList(k.a, "method")) || k.at != null && !java.util.Objects.equals(k.mappedTarget, string(k.at, "target"))) continue;
            setList(k.a, "method", k.methods);
            if (k.target != null) setString(k.at, "target", k.target);
        }
        return changed;
    }

    /** A selector or an {@code @At} target ({@code Lowner;name(desc)} in all its parts, or {@code owner.name(desc)}) with the layer's stand-ins for the classes it names. */
    private static String standInMember(String member, HostIndex idx) {
        int open = member.indexOf('('), colon = member.indexOf(':'), end = open < 0 ? colon : colon < 0 ? open : Math.min(open, colon);
        String head = end < 0 ? member : member.substring(0, end), rest = end < 0 ? "" : standInNames(member.substring(end), idx);
        int semi = head.startsWith("L") ? head.indexOf(';') : -1, dot = head.indexOf('.');
        String owner = semi > 0 ? head.substring(1, semi) : dot > 0 ? head.substring(0, dot) : null, standIn = owner == null ? null : idx.classOf(owner);
        if (standIn != null && standIn.startsWith("org/kylebeep/")) head = semi > 0 ? "L" + standIn + head.substring(semi) : standIn + head.substring(dot);
        return head + rest;
    }

    /** {@code desc} with the layer's stand-ins only: its other classes already have today's names, which may be an old name of another class. */
    private static String standInNames(String desc, HostIndex idx) {
        return withClasses(desc, c -> {
            String now = idx.classOf(c);
            return now != null && now.startsWith("org/kylebeep/") ? now : null;
        });
    }

    private static boolean scopedRetarget(ClassNode node, MethodNode handler, List<AnnotationNode> injectors, List<String> hosts,
            Map<AnnotationNode, List<String>> hints, String id, Counts counts) {
        boolean changed = false;
        Type modified = Type.getReturnType(handler.desc);
        for (AnnotationNode a : injectors) {
            // a call named by its place alone gets its name first: a row may move it
            AnnotationNode counted = singleAt(a);
            if (counted != null && nameCountedCall(a, counted, hosts, counts.source)) {
                counts.atRepaired++;
                counts.notes.add("Mixin " + id + ": @At INVOKE counted all calls of the old method; it names the one it meant now, " + string(counted, "target"));
                changed = true;
            }
            if (INJECT.equals(a.desc)) {
                List<String> hs = hints.getOrDefault(a, List.of());
                changed |= scopedInject(a, node, handler, hosts, hs.size() == 1 ? hs.get(0) : null, id, counts, capturesLocals(handler, a));
                continue;
            }
            if (REDIRECT.equals(a.desc) || MODIFY_EXPRESSION.equals(a.desc) || WRAP_OPERATION.equals(a.desc) || CallShape1201.WRAP_WITH_CONDITION.contains(a.desc)
                    || MODIFY_ARGS.equals(a.desc) && Type.getArgumentTypes(handler.desc).length == 1) {
                List<String> hs = hints.getOrDefault(a, List.of());
                String hint = hs.size() == 1 ? hs.get(0) : null;
                // into a method the layer puts back (scopedCall), else a @Redirect into another method 1.21.1 itself makes the call in (scopedRedirect)
                changed |= scopedCall(handler, a, hosts, hint, id, counts) || !MODIFY_EXPRESSION.equals(a.desc) && scopedRedirect(handler, a, hosts, hint, id, counts)
                        || MODIFY_EXPRESSION.equals(a.desc) && scopedValue(handler, a, hosts, hint, id, counts);
                continue;
            }
            if (MODIFY_VARIABLE.equals(a.desc)) {
                if (movedSlot(a, handler, hosts, id, counts)) {
                    changed = true;
                    continue;
                }
                // only into a put-back with the old method's own parameters: the handler may capture them, and argsOnly reads them
                List<String> hs = hints.getOrDefault(a, List.of());
                if (!STORE.equals(point(a)) || Type.getArgumentTypes(handler.desc).length == 1) changed |= scopedVariable(a, hosts, hs.size() == 1 ? hs.get(0) : null, id, counts);
                continue;
            }
            if (!MODIFY_ARG.equals(a.desc)) continue;
            List<Object> methods = stringList(a, "method");
            AnnotationNode at = singleAt(a);
            Integer index = intValue(a, "index");
            if (at == null) continue;
            String target = string(at, "target");
            String sel = onlySelector(methods, hosts, target);
            if (target != null && sel == null && methods != null && methods.size() > 1) {
                // one handler for several methods, each put back with the same call: the call keeps its arguments, so Mixin picks the same one
                changed |= scopedCall(a, hosts, null, id, counts);
                continue;
            }
            if (target == null || sel == null) continue;
            Matcher m = SELECTOR.matcher(sel);
            if (!m.matches()) continue;
            // a name-only selector: the refmap's descriptor picks the row, when the call moves into a method the layer adds (E row)
            List<String> hs = hints.getOrDefault(a, List.of());
            String known = m.group(3) != null ? m.group(3) : hs.size() == 1 ? hs.get(0) : null;
            List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
            for (String owner : owners) {
                // a bare name the refmap does not know (remap=false, a method of the loader): the one row of that name and call says which method it was
                List<TargetRemap.Scoped> only = known != null ? List.of() : TargetRemap.scopedAll(owner, m.group(2), null, target, intValue(at, "ordinal"));
                // (rows of one call per game version name the same method)
                String desc = known != null ? known : only.stream().map(TargetRemap.Scoped::oldDesc).distinct().count() == 1 ? only.get(0).oldDesc() : null;
                if (desc == null) continue;
                TargetRemap.Scoped s = TargetRemap.scoped(owner, m.group(2), desc, target, intValue(at, "ordinal"));
                // rows of one call per game version: the one of this jar's
                if (s != null && !TargetRemap.holds(s, counts.source, false)) s = TargetRemap.scopedAll(owner, m.group(2), desc, target, intValue(at, "ordinal")).stream()
                        .filter(r -> TargetRemap.holds(r, counts.source, false)).findFirst().orElse(null);
                // (the new method has other parameters and other variables than the ones a @Local names)
                if (s == null || TargetRemap.argumentsOf(s) != null && takesLocals(handler)) continue;
                // (a row of the same method: the name-only selector still names it)
                if (m.group(3) == null && !s.anyLambda() && !s.newName().equals(m.group(2)) && !TargetRemap.emulated(owner, s.newName()).contains(s.newDesc())
                        && !hostDeclares(owner, s.newName())) continue;
                int open = s.atNew().indexOf('(');
                if (open < 0) continue;
                Type[] args = Type.getArgumentTypes(s.atNew().substring(open));
                int oldOpen = target.indexOf('(');
                Type[] oldArgs = oldOpen < 0 ? null : Type.getArgumentTypes(target.substring(oldOpen));
                Integer newIndex = index;
                if (oldArgs != null && receiverFirst(target, oldArgs, args)) {
                    // the layer's static call takes the receiver before the same arguments: one place later, or the only one of its type
                    if (index != null ? index >= oldArgs.length || !oldArgs[index].equals(modified)
                            : java.util.Arrays.stream(args).filter(modified::equals).count() != 1) continue;
                    if (index != null) newIndex = index + 1;
                } else if (index == null) {
                    // without an index Mixin picks the argument by its type: the same pick only when the call keeps its arguments
                    if (oldArgs == null || !java.util.Arrays.equals(oldArgs, args)) continue;
                } else {
                    // a call that lost leading arguments and kept the rest in order (1.16's static fill(PoseStack, x0, y0, x1, y1, colour) is
                    // GuiGraphics.fill(x0, y0, x1, y1, colour)): the same argument is that many places earlier
                    if (oldArgs != null && oldArgs.length > args.length && index >= oldArgs.length - args.length && index < oldArgs.length
                            && java.util.Arrays.equals(java.util.Arrays.copyOfRange(oldArgs, oldArgs.length - args.length, oldArgs.length), args))
                        newIndex = index - (oldArgs.length - args.length);
                    if (newIndex < 0 || newIndex >= args.length || !args[newIndex].equals(modified)) continue;
                }
                String prefix = m.group(1) == null ? "" : m.group(1);
                setList(a, "method", new ArrayList<>(List.of(s.anyLambda() ? s.lambdaSelector() : prefix + s.newName() + declaredDesc(owner, s))));
                setString(at, "target", s.atNew());
                if (newIndex != null && !newIndex.equals(index)) setValue(a, "index", newIndex);
                if (s.ordinal() != null) {
                    // the row's point in the new body (1.21.1 draws the loading bar's fill before its four borders, 1.16 after them)
                    for (int i = 0; at.values != null && i + 1 < at.values.size(); i += 2) {
                        if (!"ordinal".equals(at.values.get(i))) continue;
                        at.values.remove(i + 1);
                        at.values.remove(i);
                        break;
                    }
                    if (!"-".equals(s.ordinal())) at.values.addAll(List.of("ordinal", Integer.valueOf(s.ordinal())));
                }
                counts.notes.add("Mixin " + id + ": @ModifyArg into " + sel + " moved with its call to " + s.newName() + s.newDesc() + " at " + s.atNew());
                String sources = TargetRemap.argsOnlySources(s);
                if (sources != null && injectors.size() == 1) supplyArgsOnly(handler, sources, id, counts);
                changed = true;
                break;
            }
        }
        return changed;
    }

    /**
     * The 1.21.1 descriptor of the method an {@code S} row moves a point into: an {@code M} row of that method rebuilds the row's parameters for an
     * {@code @Inject}, whose handler takes them; a handler of the call alone only needs the method named as it is.
     */
    private static String declaredDesc(String owner, TargetRemap.Scoped s) {
        TargetRemap.Entry e = TargetRemap.method(owner, s.newName(), s.newDesc());
        return e == null || e.newName() != null || e.uncalled() ? s.newDesc() : e.newDesc();
    }

    /** An injector at the head of an old method with several {@code at=HEAD} rows: the rows after the first, until its main wrapper is made. */
    private static final Map<AnnotationNode, List<TargetRemap.Entry>> EXTRA_HEADS = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /**
     * The other {@code at=HEAD} rows of an injector already wrapped for the first: a copy of its annotation on one more wrapper of the same handler per row
     * (1.19.2's {@code ChatComponent.addMessage(..., refresh)} head is 1.21.1's {@code addMessage(content, signature, tag)} head for a new message and
     * {@code addMessageToDisplayQueue}'s during a rebuild, which its {@code onlyIf=} test keeps the second wrapper to).
     */
    private static void wrapExtraHeads(ClassNode node, MethodNode handler, AnnotationNode a, TargetRemap.Entry main, List<TargetRemap.Entry> extra, String id, Counts counts) {
        List<Object> methods = stringList(a, "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String sel)) return;
        int paren = sel.indexOf('(');
        int semi = sel.indexOf(';');
        String prefix = sel.startsWith("L") && semi > 0 && semi < paren ? sel.substring(0, semi + 1) : "";
        String mainName = sel.substring(prefix.length(), paren < 0 ? sel.length() : paren);
        MethodNode wrapper = null;
        for (MethodNode m : node.methods) {
            for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) if (l != null && l.contains(a)) wrapper = m;
        }
        if (wrapper == null) return;
        boolean visible = wrapper.visibleAnnotations != null && wrapper.visibleAnnotations.contains(a);
        int k = 2;
        for (TargetRemap.Entry e : extra) {
            AnnotationNode copy = new AnnotationNode(a.desc);
            a.accept(copy);
            String target = prefix + (e.newName() != null ? e.newName() : mainName) + e.newDesc();
            setList(copy, "method", new ArrayList<>(List.of(target)));
            if (visible) {
                if (handler.visibleAnnotations == null) handler.visibleAnnotations = new ArrayList<>();
                handler.visibleAnnotations.add(copy);
            } else {
                if (handler.invisibleAnnotations == null) handler.invisibleAnnotations = new ArrayList<>();
                handler.invisibleAnnotations.add(copy);
            }
            if (TargetRemap.wrap(node, handler, copy, e, "$mcc1201h" + k++)) {
                counts.notes.add("Mixin " + id + ": injection at the head of " + handler.name + "'s old target also runs at the head of " + target
                        + (e.onlyIf() != null ? " (only when " + e.onlyIf() + ")" : "") + " through a second wrapper");
            } else {
                if (visible) handler.visibleAnnotations.remove(copy);
                else handler.invisibleAnnotations.remove(copy);
                counts.notes.add("Mixin " + id + ": injection at the head of " + target + " not added: the handler " + handler.name + " cannot be wrapped for it");
            }
        }
    }

    /**
     * A {@code @ModifyExpressionValue} of a call in a method whose work 1.21.1 moved to another method making the same call ({@code S} row): the selector and
     * the point move together when the handler takes the call's value alone (no target parameters; MixinExtras sugar that is not {@code argsOnly}) and
     * the new call answers the same type.
     */
    static boolean scopedValue(MethodNode handler, AnnotationNode a, List<String> hosts, String hint, String id, Counts counts) {
        List<Object> methods = stringList(a, "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String sel)) return false;
        AnnotationNode at = singleAt(a);
        String target = at == null ? null : string(at, "target");
        Matcher m = SELECTOR.matcher(sel);
        if (target == null || !m.matches() || m.group(3) == null && hint == null) return false;
        Type[] ha = Type.getArgumentTypes(handler.desc);
        if (ha.length == 0 || !TargetRemap.sugarOnly(handler, 0, ha.length)) return false;
        for (int p = 1; p < ha.length; p++) {
            AnnotationNode local = paramAnnotation(handler, p, "Lcom/llamalad7/mixinextras/sugar/Local;");
            if (local != null && Boolean.TRUE.equals(value(local, "argsOnly"))) return false;
        }
        String desc = m.group(3) != null ? m.group(3) : hint;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        for (String owner : owners) {
            TargetRemap.Scoped s = TargetRemap.scoped(owner, m.group(2), desc, target);
            if (s == null || s.head() || TargetRemap.injectOnly(s) || !TargetRemap.holds(s, counts.source, false)) continue;
            int open = s.atNew().indexOf('('), oldOpen = target.indexOf('('), colon = target.indexOf(':');
            // a field read that is a getter's call now (Options.renderDebug): the handler takes the same value
            boolean read = "FIELD".equals(string(at, "value")) && oldOpen < 0 && colon > 0;
            if (open < 0 || oldOpen < 0 && !read) continue;
            Type was = read ? Type.getType(target.substring(colon + 1)) : Type.getReturnType(target.substring(oldOpen));
            if (!Type.getReturnType(s.atNew().substring(open)).equals(was)) continue;
            String prefix = m.group(1) == null ? "" : m.group(1);
            String newDesc = declaredDesc(owner, s);
            setList(a, "method", new ArrayList<>(List.of(s.anyLambda() ? s.lambdaSelector() : prefix + s.newName() + newDesc)));
            setString(at, "target", s.atNew());
            if (read) {
                setString(at, "value", "INVOKE");
                for (int k = 0; at.values != null && k + 1 < at.values.size(); k += 2) {
                    if (!"opcode".equals(at.values.get(k))) continue;
                    at.values.remove(k + 1);
                    at.values.remove(k);
                    break;
                }
            }
            counts.notes.add("Mixin " + id + ": @ModifyExpressionValue in " + sel + " moved with its call to " + s.newName() + newDesc + " at " + s.atNew());
            return true;
        }
        return false;
    }

    /**
     * A moved handler's {@code @Local(argsOnly = true)} parameters (no index, ordinal or name) of a type the row's {@code argsOnly} sources name
     * ({@code T:Helper.method;...}) become body variables set from the helper: the new method has no such parameter (1.19.2's
     * {@code ChatComponent.addMessage(..., refresh)}: 1.21.1's {@code addMessageToDisplayQueue(message)} has no flag, which the layer tracks).
     */
    static void supplyArgsOnly(MethodNode handler, String sources, String id, Counts counts) {
        for (String src : sources.split(";")) {
            int colon = src.indexOf(':');
            if (colon < 0) continue;
            Type t = Type.getType(src.substring(0, colon).trim());
            String helper = src.substring(colon + 1).trim();
            Type[] ha = Type.getArgumentTypes(handler.desc);
            for (int p = ha.length - 1; p >= 0; p--) {
                if (!ha[p].equals(t)) continue;
                AnnotationNode local = paramAnnotation(handler, p, "Lcom/llamalad7/mixinextras/sugar/Local;");
                if (local == null || !Boolean.TRUE.equals(value(local, "argsOnly")) || has(local, "index") || has(local, "ordinal") || has(local, "name")) continue;
                if (TargetRemap.replaceParameter(handler, p, helper)) {
                    counts.notes.add("Mixin " + id + ": the handler's argument " + t.getClassName() + " (a parameter of the old method) comes from " + helper);
                    ha = Type.getArgumentTypes(handler.desc);
                }
            }
        }
    }

    /** Whether a handler's {@code @Local} names a variable of the old method by more than its type, or one of its parameters. */
    private static boolean readsOldParameters(MethodNode handler) {
        for (int p = 0; p < Type.getArgumentTypes(handler.desc).length; p++) {
            AnnotationNode local = paramAnnotation(handler, p, "Lcom/llamalad7/mixinextras/sugar/Local;");
            if (local != null && local.values != null && !local.values.isEmpty()) return true;
        }
        return false;
    }

    /** Whether the handler has a {@code @Local} parameter of any kind. */
    private static boolean takesLocals(MethodNode handler) {
        for (int p = 0; p < Type.getArgumentTypes(handler.desc).length; p++) if (paramAnnotation(handler, p, SUGAR_LOCAL) != null) return true;
        return false;
    }

    private static AnnotationNode paramAnnotation(MethodNode m, int p, String desc) {
        for (List<AnnotationNode>[] all : Arrays.asList(m.invisibleParameterAnnotations, m.visibleParameterAnnotations)) {
            if (all == null || p >= all.length || all[p] == null) continue;
            for (AnnotationNode a : all[p]) if (desc.equals(a.desc)) return a;
        }
        return null;
    }

    /** The new method makes the call under another shape, which a {@code W} row of that method gives the handler: the selector moves here, the call with its row. */
    private static boolean reshapedThere(TargetRemap.Scoped s, String target) {
        Matcher m = AT_TARGET.matcher(target);
        CallShape1201.Row row = m.matches() && m.group(3) != null ? TargetRemap.callShape(m.group(1), m.group(2), m.group(3)) : null;
        return row != null && row.scope() != null && List.of(row.scope().split("\\+")).contains(s.newName()) && row.target().equals(s.atNew());
    }

    /**
     * A {@code @Redirect} of a call 1.21.1 still makes, but in another method of the same class ({@code S} row whose new call is the old one): the
     * selector moves to that method and the point takes the row's ordinal there. The handler keeps its signature, since the call is the same. 1.18.2
     * {@code LoomScreen.containerChanged} cast the result's item to {@code BannerItem} for the preview's base colour; 1.21.1 casts it in {@code renderBg}.
     * A {@code @WrapOperation} or {@code @WrapWithCondition}, which takes nothing of the method but sugar, moves the same way.
     */
    static boolean scopedRedirect(MethodNode handler, AnnotationNode a, List<String> hosts, String hint, String id, Counts counts) {
        List<Object> methods = stringList(a, "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String sel)) return false;
        AnnotationNode at = singleAt(a);
        String target = at == null ? null : string(at, "target");
        Matcher m = SELECTOR.matcher(sel);
        if (target == null || !m.matches()) return false;
        String known = m.group(3) != null ? m.group(3) : hint;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        Integer oldOrdinal = intValue(at, "ordinal");
        for (String owner : owners) {
            // a bare name without a refmap: the one row of that name and call says which method it was
            List<TargetRemap.Scoped> rows = known != null ? List.of() : TargetRemap.scopedAll(owner, m.group(2), null, target, oldOrdinal);
            String desc = known != null ? known : rows.size() == 1 ? rows.get(0).oldDesc() : null;
            if (desc == null) continue;
            TargetRemap.Scoped s = TargetRemap.scoped(owner, m.group(2), desc, target, oldOrdinal);
            if (s == null || !s.atNew().equals(target) && !reshapedThere(s, target) || TargetRemap.injectOnly(s) || !TargetRemap.holds(s, counts.source, false)) continue;
            if (s.newName().equals(m.group(2)) && s.newDesc().equals(desc)) continue;
            // a handler that takes nothing but the call's operands does not see what became of the method's parameters
            int operands = target.indexOf('(') < 0 ? 0 : Type.getArgumentTypes(target.substring(target.indexOf('('))).length;
            int own = Type.getArgumentTypes(handler.desc).length - operands - (WRAP_OPERATION.equals(a.desc) ? 1 : 0);
            TargetRemap.Entry arguments = TargetRemap.argumentsOf(s);
            if (arguments == null && !REDIRECT.equals(a.desc) && readsOldParameters(handler)) continue;
            if (arguments != null && own > 1) {
                // what the handler takes of the old method, which Mixin would look for in the new one and refuse the whole mixin
                if (TargetRemap.movedSources(handler, Type.getArgumentTypes(handler.desc).length - own + 1, arguments) == null) continue;
                TargetRemap.moveArguments(a, arguments);
            }
            String newDesc = own <= 1 ? declaredDesc(owner, s) : s.newDesc();
            String prefix = m.group(1) == null ? "" : m.group(1);
            setList(a, "method", new ArrayList<>(List.of(s.anyLambda() ? s.lambdaSelector() : prefix + s.newName() + newDesc)));
            if (s.ordinal() != null) {
                for (int i = 0; at.values != null && i + 1 < at.values.size(); i += 2) {
                    if (!"ordinal".equals(at.values.get(i))) continue;
                    at.values.remove(i + 1);
                    at.values.remove(i);
                    break;
                }
                if (!"-".equals(s.ordinal())) {
                    if (at.values == null) at.values = new ArrayList<>();
                    at.values.addAll(List.of("ordinal", Integer.valueOf(s.ordinal())));
                }
            }
            counts.notes.add("Mixin " + id + ": @" + a.desc.substring(a.desc.lastIndexOf('/') + 1, a.desc.length() - 1) + " in " + sel + " moved with its call to " + s.newName() + newDesc);
            return true;
        }
        return false;
    }

    /** Whether a mixin class also injects at the head of the method. */
    private static boolean hooksHead(ClassNode node, String method) {
        for (MethodNode h : node.methods) {
            for (AnnotationNode a : injectorAnnotations(h)) {
                AnnotationNode at = INJECT.equals(a.desc) ? singleAt(a) : null;
                List<Object> methods = at == null || !"HEAD".equals(string(at, "value")) ? null : stringList(a, "method");
                if (methods == null) continue;
                for (Object s : methods) {
                    Matcher m = SELECTOR.matcher(String.valueOf(s));
                    if (m.matches() && m.group(2).equals(method)) return true;
                }
            }
        }
        return false;
    }

    /** The descriptor of a bare selector without a refmap entry (names written into the class): that of the one method the layer puts back under the name. */
    private static String onlyEmulated(String owner, String name) {
        List<String> put = TargetRemap.emulated(owner, name);
        return put.size() == 1 ? put.get(0) : null;
    }

    /** An {@code @Inject} handler that takes its callback alone: neither the target's parameters nor its locals. */
    static boolean capturesNothing(AnnotationNode a, MethodNode handler) {
        Type[] args = Type.getArgumentTypes(handler.desc);
        return args.length == 1 && args[0].getInternalName().startsWith("org/spongepowered/asm/mixin/injection/callback/CallbackInfo") && value(a, "locals") == null;
    }

    /**
     * An {@code @Inject} at a call 1.21.1 no longer makes, into a method whose old work the layer's own mixin runs in a put-back method of the same
     * parameters ({@code S} row with the old descriptor as new one): selector and call move together, the handler and its captured locals stay as they are
     * (the put-back method holds the locals the old method had at that call). The same row with the method's own name moves a point inside one
     * method: a field 1.21.1 removed whose write the method replaced by a call at the same place (1.19.2 {@code MerchantScreen.render} set
     * {@code ItemRenderer.blitOffset} where 1.21.1 pushes the pose), the FIELD point becoming an INVOKE one.
     */
    static boolean scopedInject(AnnotationNode a, List<String> hosts, String hint, String id, Counts counts) {
        return scopedInject(a, null, null, hosts, hint, id, counts, false);
    }

    private static final String SUGAR_LOCAL = "Lcom/llamalad7/mixinextras/sugar/Local;";

    /** The handler reads variables of the method it is injected into: Mixin's local capture, or a MixinExtras {@code @Local} that is not a parameter. */
    static boolean capturesLocals(MethodNode handler, AnnotationNode a) {
        for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2)
            if ("locals".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String[] v && !"NO_CAPTURE".equals(v[1]) && !"PRINT".equals(v[1])) return true;
        for (List<AnnotationNode>[] params : java.util.Arrays.asList(handler.visibleParameterAnnotations, handler.invisibleParameterAnnotations)) {
            if (params == null) continue;
            for (List<AnnotationNode> p : params) {
                if (p == null) continue;
                for (AnnotationNode n : p) {
                    if (!SUGAR_LOCAL.equals(n.desc)) continue;
                    int k = n.values == null ? -1 : n.values.indexOf("argsOnly");
                    if (k < 0 || !Boolean.TRUE.equals(n.values.get(k + 1))) return true;
                }
            }
        }
        return false;
    }

    static boolean scopedInject(AnnotationNode a, ClassNode node, MethodNode handler, List<String> hosts, String hint, String id, Counts counts,
            boolean capturesLocals) {
        List<Object> methods = stringList(a, "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String sel)) return false;
        AnnotationNode at = singleAt(a);
        String target = at == null ? null : string(at, "target");
        // the end of the old method (TAIL, RETURN) has no target; an S row calls it @END
        boolean end = target == null && at != null && ("TAIL".equals(string(at, "value")) || "RETURN".equals(string(at, "value")));
        if (end) target = "@END";
        Matcher m = SELECTOR.matcher(sel);
        if (target == null || !m.matches()) return false;
        // a name-only selector: the refmap's descriptor picks the row, and the selector stays (only a point inside the same method can move then), unless
        // the row moves the injection into a method the layer itself adds (E row), which the selector then names in full
        String known = m.group(3) != null ? m.group(3) : hint;
        String desc = known;
        // a handler that takes nothing but its callback fits any new parameter list (the callback's kind follows the return type, which must stay); rows opt in
        boolean capturesNothing = handler != null && capturesNothing(a, handler);
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        Integer oldOrdinal = intValue(at, "ordinal");
        // a mixin that pairs the end with the head of the same method (push and pop) keeps both where the head is
        if (end && node != null && hooksHead(node, m.group(2))) return false;
        for (String owner : owners) {
            TargetRemap.Scoped s = null;
            if (known == null) desc = onlyEmulated(owner, m.group(2));
            if (desc == null && !capturesNothing) continue;
            List<TargetRemap.Scoped> rows = TargetRemap.scopedAll(owner, m.group(2), desc, target, oldOrdinal);
            // without any descriptor the rows of two overloads cannot be told apart
            if (desc == null && rows.stream().map(TargetRemap.Scoped::oldDesc).distinct().count() > 1) continue;
            for (TargetRemap.Scoped r : rows) {
                if (!TargetRemap.holds(r, counts.source, capturesLocals)) continue;
                if (r.newDesc().equals(desc) || capturesNothing && TargetRemap.callbackOnly(r) && Type.getReturnType(r.newDesc()).equals(Type.getReturnType(r.oldDesc()))) {
                    s = r;
                    break;
                }
            }
            if (s == null) continue;
            boolean renamed = !s.newName().equals(m.group(2));
            if (m.group(3) == null && renamed && !TargetRemap.emulated(owner, s.newName()).contains(s.newDesc()) && !hostDeclares(owner, s.newName())) continue;
            String prefix = m.group(1) == null ? "" : m.group(1);
            if (m.group(3) != null || renamed) setList(a, "method", new ArrayList<>(List.of(prefix + s.newName() + s.newDesc())));
            if (renamed && unmappedOrSynthetic(s.newName()) && hostDeclares(owner, s.newName())) MOVED_INTO_HOST.put(a, Boolean.TRUE);
            if (s.head()) {
                // the new method is handed what the old one built at that point: the injection runs at its head, and the locals the handler captured
                // there come from its parameters (the wrapper of the M row makes them, TargetRemap.wrap)
                for (String key : List.of("target", "ordinal", "shift", "opcode", "by", "args")) {
                    for (int i = 0; at.values != null && i + 1 < at.values.size(); i += 2) {
                        if (!key.equals(at.values.get(i))) continue;
                        at.values.remove(i + 1);
                        at.values.remove(i);
                        break;
                    }
                }
                setString(at, "value", "HEAD");
                dropLocals(a);
                TargetRemap.captureAt(a, s);
                counts.notes.add("Mixin " + id + ": @Inject into " + sel + " at " + target + " moved to the head of " + s.newName()
                        + " (1.21.1 hands the method what the old one built there; the captured locals come from its parameters)");
                return true;
            }
            if (end) {
                counts.notes.add("Mixin " + id + ": @Inject at the end of " + sel + " moved to the end of " + s.newName() + " (1.21.1 does the last part of the old method there)");
                return true;
            }
            // several new points ("a|b"): 1.21.1 reaches one of them where 1.20.1 made the old call (the two branches of a condition); the copies
            // for the other points are made once the ordinal and shift below are set
            String[] points = s.atNew().split("\\|");
            setString(at, "target", points[0]);
            if (s.ordinal() != null) {
                for (int i = 0; at.values != null && i + 1 < at.values.size(); i += 2) {
                    if (!"ordinal".equals(at.values.get(i))) continue;
                    at.values.remove(i + 1);
                    at.values.remove(i);
                    break;
                }
                if (!"-".equals(s.ordinal())) at.values.addAll(List.of("ordinal", Integer.valueOf(s.ordinal())));
            }
            if (s.shift() != null) {
                for (int i = 0; at.values != null && i + 1 < at.values.size(); i += 2) {
                    if (!"shift".equals(at.values.get(i))) continue;
                    at.values.remove(i + 1);
                    at.values.remove(i);
                    break;
                }
                if (!"BEFORE".equals(s.shift())) {
                    if (at.values == null) at.values = new ArrayList<>();
                    at.values.addAll(List.of("shift", new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", s.shift()}));
                }
            }
            if (points.length > 1) addPoints(a, at, points);
            MOVED_POINT.put(a, points[0]);
            TargetRemap.Entry guard = TargetRemap.guardOf(s);
            if (guard != null) TargetRemap.guard(a, guard);
            TargetRemap.captureAt(a, s);
            if (s.fromParams() != null && !s.fromParams().isEmpty()) dropLocals(a); // the wrapper makes them from the parameters
            boolean toCall = "FIELD".equals(string(at, "value")) && s.atNew().contains("(");
            if (toCall) {
                // the row says the method holds the same locals at the call as it did at the field (a locals-capturing handler may follow a reshape)
                LOCALS_CHECKED.put(a, Boolean.TRUE);
                setString(at, "value", "INVOKE");
                for (int i = 0; at.values != null && i + 1 < at.values.size(); i += 2) {
                    if (!"opcode".equals(at.values.get(i))) continue;
                    at.values.remove(i + 1);
                    at.values.remove(i);
                    break;
                }
            }
            counts.notes.add("Mixin " + id + ": @Inject into " + sel + " at " + target + " moved " + (toCall ? "to the call " + s.atNew() + " made at the same place"
                    : "with its call to " + s.newName() + " at " + s.atNew() + " (the layer runs the old work there)"));
            return true;
        }
        return false;
    }

    /** The injector captures no locals of its target any more. */
    private static void dropLocals(AnnotationNode a) {
        for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) {
            if (!"locals".equals(a.values.get(i))) continue;
            a.values.remove(i + 1);
            a.values.remove(i);
            return;
        }
    }

    /**
     * A {@code @Redirect}, {@code @WrapOperation} or {@code @ModifyExpressionValue} of a call 1.21.1's method no longer makes, where the layer's own
     * mixin puts back a method that makes the same call ({@code S} row naming an {@code E} method, the same call as new point): the selector moves to
     * that method, the call and the handler stay as they are (1.20.1 {@code ChunkMap.getPlayers} asked each player's {@code getLastSectionPos}, which
     * camera mods redirect; 1.21.1 asks the player's tracking view, and the layer asks the put-back method for the section where that view says no).
     */
    static boolean scopedCall(AnnotationNode a, List<String> hosts, String hint, String id, Counts counts) {
        return scopedCall(null, a, hosts, hint, id, counts);
    }

    /**
     * With the {@code handler}, a put-back may also make the old instance call as a static call of the layer that takes the receiver first
     * ({@link #staticTwin}): the handler of a {@code @Redirect} or {@code @WrapOperation} gets the same operands from both. The point then names that call.
     */
    static boolean scopedCall(MethodNode handler, AnnotationNode a, List<String> hosts, String hint, String id, Counts counts) {
        List<Object> methods = stringList(a, "method");
        if (methods == null || methods.isEmpty()) return false;
        AnnotationNode at = singleAt(a);
        String target = at == null ? null : string(at, "target");
        if (target == null && at != null) target = jumpPoint(at);
        if (target == null) return false;
        // a selector list may name the method among others (a lambda, another mapping's name): each entry that moves is replaced in place
        List<Object> out = new ArrayList<>(methods);
        boolean moved = false;
        for (int i = 0; i < methods.size(); i++) {
            if (!(methods.get(i) instanceof String sel)) continue;
            Matcher m = SELECTOR.matcher(sel);
            if (!m.matches()) continue;
            // a name-only entry of a longer list has no hint of its own: any row for the name and call (null descriptor) answers
            String desc = m.group(3) != null ? m.group(3) : methods.size() == 1 ? hint : null;
            List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
            for (String owner : owners) {
                TargetRemap.Scoped s = null;
                for (TargetRemap.Scoped r : TargetRemap.scopedAll(owner, m.group(2), desc, target)) {
                    if (!r.newName().equals(m.group(2)) && !TargetRemap.injectOnly(r) && (r.atNew().equals(target) || staticTwin(handler, a, target, r.atNew()) && TargetRemap.holds(r, counts.source, false))
                            && TargetRemap.emulated(owner, r.newName()).contains(r.newDesc())) {
                        s = r;
                        break;
                    }
                }
                if (s == null) continue;
                String prefix = m.group(1) == null ? "" : m.group(1);
                out.set(i, prefix + s.newName() + s.newDesc());
                moved = true;
                if (!s.atNew().equals(target)) setString(at, "target", s.atNew());
                counts.notes.add("Mixin " + id + ": " + a.desc.substring(a.desc.lastIndexOf('/') + 1, a.desc.length() - 1) + " into " + sel + " at " + target
                        + " moved with its call to " + s.newName() + s.newDesc() + " (the layer makes the old call there)");
                break;
            }
        }
        if (moved) setList(a, "method", out);
        return moved;
    }

    /** Whether {@code now} are the receiver of the instance call {@code old} and then its arguments. */
    private static boolean receiverFirst(String old, Type[] oldArgs, Type[] now) {
        int semi = old.indexOf(';');
        return old.startsWith("L") && semi > 0 && semi < old.indexOf('(') && now.length == oldArgs.length + 1 && now[0].getDescriptor().equals(old.substring(0, semi + 1))
                && java.util.Arrays.equals(java.util.Arrays.copyOfRange(now, 1, now.length), oldArgs);
    }

    /** Whether the static call {@code now} takes the receiver of the instance call {@code old} and what the handler takes of that call, in that order. */
    private static boolean staticTwin(MethodNode handler, AnnotationNode a, String old, String now) {
        if (handler == null || !REDIRECT.equals(a.desc) && !WRAP_OPERATION.equals(a.desc)) return false;
        int was = old.indexOf('('), is = now.indexOf('('), semi = old.indexOf(';');
        if (was < 0 || is < 0 || !old.startsWith("L") || semi > was) return false;
        Type[] operands = Type.getArgumentTypes(now.substring(is)), taken = Type.getArgumentTypes(handler.desc);
        if (operands.length != Type.getArgumentTypes(old.substring(was)).length + 1 || taken.length < operands.length
                || !operands[0].getDescriptor().equals(old.substring(0, semi + 1)) || !Type.getReturnType(now.substring(is)).equals(Type.getReturnType(old.substring(was)))) return false;
        for (int i = 0; i < operands.length; i++) if (!operands[i].equals(taken[i])) return false;
        return true;
    }

    /** {@link #scopedCall} for a {@code @ModifyVariable}: not with an index (the put-back's slots are its own, unless the row says {@code slots}), and only when every row of the call keeps the old descriptor. */
    static boolean scopedVariable(AnnotationNode a, List<String> hosts, String hint, String id, Counts counts) {
        boolean byIndex = has(a, "index");
        List<Object> methods = stringList(a, "method");
        AnnotationNode at = singleAt(a);
        String target = at == null ? null : string(at, "target");
        if (byIndex && (target == null || STORE.equals(point(a)))) return false;
        if (STORE.equals(point(a))) return scopedStore(a, hosts, hint, id, counts);
        if (target == null || methods == null || methods.size() != 1 || !(methods.get(0) instanceof String sel)) return false;
        Matcher m = SELECTOR.matcher(sel);
        if (!m.matches()) return false;
        String desc = m.group(3) != null ? m.group(3) : hint;
        if (desc == null) return false;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        for (String owner : owners) {
            for (TargetRemap.Scoped r : TargetRemap.scopedAll(owner, m.group(2), desc, target)) {
                if (!r.newDesc().equals(desc) || byIndex && !TargetRemap.sameSlots(r)) return false;
            }
        }
        return scopedCall(a, hosts, hint, id, counts);
    }

    /**
     * A {@code @ModifyVariable} that names a variable of the method's body by its slot ({@code index}), where 1.21.1's body holds that variable in another one
     * ({@code slot} rows): often a variable of the same type stands in the old slot, and the handler would quietly change that one.
     */
    static boolean movedSlot(AnnotationNode a, MethodNode handler, List<String> hosts, String id, Counts counts) {
        Integer slot = intValue(a, "index");
        List<Object> methods = stringList(a, "method");
        Type[] args = Type.getArgumentTypes(handler.desc);
        if (slot == null || args.length == 0 || methods == null || methods.size() != 1 || !(methods.get(0) instanceof String sel)) return false;
        Matcher m = SELECTOR.matcher(sel);
        if (!m.matches()) return false;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        for (String owner : owners) {
            Integer now = TargetRemap.movedSlot(owner, m.group(2), slot, args[0].getDescriptor(), counts.source);
            if (now == null) continue;
            a.values.set(a.values.indexOf("index") + 1, now);
            counts.notes.add("Mixin " + id + ": @ModifyVariable in " + sel + ": the variable in slot " + slot + " of " + counts.source + " is in slot " + now + " in 1.21.1");
            return true;
        }
        return false;
    }

    /** How an {@code S} row names an {@code @At("JUMP")}: its opcode and ordinal ({@code @JUMP166#0}); null for another point or an incomplete one. */
    private static String jumpPoint(AnnotationNode at) {
        Integer opcode = intValue(at, "opcode"), ordinal = intValue(at, "ordinal");
        return "JUMP".equals(string(at, "value")) && opcode != null && ordinal != null ? "@JUMP" + opcode + "#" + ordinal : null;
    }

    /** The old point of an {@code S} row for a {@code @ModifyVariable} at the store of the local with the row's old ordinal among those of its type. */
    private static final String STORE = "@STORE";

    /** What an {@code S} row names the injector's one point by: its target, {@link #STORE} for a variable's store, else null. */
    public static String point(AnnotationNode a) {
        AnnotationNode at = singleAt(a);
        if (at == null) return null;
        String target = string(at, "target");
        return target == null && MODIFY_VARIABLE.equals(a.desc) && "STORE".equals(string(at, "value")) ? STORE : target;
    }

    /** The ordinal an {@code S} row's old ordinal is compared with: the point's, for a variable's store the variable's among those of its type. */
    public static Integer pointOrdinal(AnnotationNode a) {
        return STORE.equals(point(a)) ? intValue(a, "ordinal") : intValue(singleAt(a), "ordinal");
    }

    /**
     * A {@code @ModifyVariable} at the store of a local whose computation 1.21.1 does in another method, where the local has another ordinal among those of
     * its type ({@code S} row {@code @STORE}: column 8 the new ordinal, column 11 the old one). The caller has seen that the handler takes the value only.
     */
    private static boolean scopedStore(AnnotationNode a, List<String> hosts, String hint, String id, Counts counts) {
        List<Object> methods = stringList(a, "method");
        Integer ordinal = intValue(a, "ordinal");
        if (ordinal == null || methods == null || methods.size() != 1 || !(methods.get(0) instanceof String sel)) return false;
        Matcher m = SELECTOR.matcher(sel);
        if (!m.matches()) return false;
        String desc = m.group(3) != null ? m.group(3) : hint;
        if (desc == null) return false;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        for (String owner : owners) {
            TargetRemap.Scoped s = TargetRemap.scopedAll(owner, m.group(2), desc, STORE, ordinal).stream()
                    .filter(r -> r.oldOrdinal() != null && r.ordinal() != null && TargetRemap.holds(r, counts.source, false)).findFirst().orElse(null);
            if (s == null) continue;
            setList(a, "method", new ArrayList<>(List.of((m.group(1) == null ? "" : m.group(1)) + s.newName() + s.newDesc())));
            a.values.set(a.values.indexOf("ordinal") + 1, Integer.valueOf(s.ordinal()));
            counts.notes.add("Mixin " + id + ": @ModifyVariable in " + sel + " moved with the store of its local to " + s.newName() + s.newDesc());
            return true;
        }
        return false;
    }

    /**
     * The one selector of the list, or in a list naming a method once per mapping (a lambda: {@code method_34827}, {@code lambda$static$0}, its SRG id) the
     * one the hosts or an {@code S} row know; null when two different ones are known.
     */
    private static String onlySelector(List<Object> methods, List<String> hosts, String target) {
        if (methods == null || methods.isEmpty()) return null;
        if (methods.size() == 1) return methods.get(0) instanceof String s ? s : null;
        String found = null;
        for (Object o : methods) {
            if (!(o instanceof String s)) return null;
            Matcher m = SELECTOR.matcher(s);
            if (!m.matches()) return null;
            List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
            boolean known = false;
            for (String owner : owners) {
                known |= hostDeclares(owner, m.group(2))
                        || target != null && m.group(3) != null && !TargetRemap.scopedAll(owner, m.group(2), m.group(3), target).isEmpty();
            }
            if (!known || s.equals(found)) continue;
            if (found != null) return null;
            found = s;
        }
        return found;
    }

    /** Makes the injector's single {@code at} a list of points: {@code at} itself at the first target, a copy of it at each other. */
    private static void addPoints(AnnotationNode a, AnnotationNode at, String[] targets) {
        List<AnnotationNode> all = new ArrayList<>();
        all.add(at);
        for (int t = 1; t < targets.length; t++) {
            AnnotationNode copy = new AnnotationNode(at.desc);
            copy.values = at.values == null ? new ArrayList<>() : new ArrayList<>(at.values);
            setString(copy, "target", targets[t]);
            all.add(copy);
        }
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if ("at".equals(a.values.get(i))) {
                a.values.set(i + 1, all);
                return;
            }
        }
    }

    /**
     * Whether 1.21.1's {@code owner} declares a method named {@code name} (any descriptor): an S row may move a name-only selector into it (1.21.1 runs
     * the old method's work in a lambda of it, the debug overlay's text and charts), which the selector then names in full and the re-sign of its
     * parameters follows.
     */
    private static boolean hostDeclares(String owner, String name) {
        org.kylebeep.legacyconnector.loader.transform.McMembers1201.Members host = org.kylebeep.legacyconnector.loader.transform.McMembers1201.get(owner);
        if (host == null) return false;
        for (String m : host.methods()) if (m.startsWith(name + "(")) return true;
        return false;
    }

    private static final String COERCE = "Lorg/spongepowered/asm/mixin/injection/Coerce;";

    /**
     * Whether the handler's captured parameters are the target's: the same types, or a supertype where the parameter is marked {@code @Coerce} (Mixin's
     * {@code Injector.canCoerce}; a mod that runs on several game versions takes {@code @Coerce Object}).
     */
    private static boolean takes(HostIndex idx, MethodNode handler, List<Type> captured, Type[] target) {
        if (captured.size() != target.length) return false;
        for (int i = 0; i < target.length; i++) {
            Type c = captured.get(i), t = target[i];
            if (c.equals(t)) continue;
            if (!coerced(handler, i) || c.getSort() != Type.OBJECT || t.getSort() != Type.OBJECT) return false;
            if (!c.getInternalName().equals("java/lang/Object") && !idx.allSupers(t.getInternalName()).contains(c.getInternalName())) return false;
        }
        return true;
    }

    private static boolean coerced(MethodNode handler, int parameter) {
        for (List<AnnotationNode>[] all : java.util.Arrays.asList(handler.invisibleParameterAnnotations, handler.visibleParameterAnnotations)) {
            if (all == null || parameter >= all.length || all[parameter] == null) continue;
            for (AnnotationNode a : all[parameter]) if (COERCE.equals(a.desc)) return true;
        }
        return false;
    }

    static AnnotationNode singleAt(AnnotationNode a) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (!"at".equals(a.values.get(i))) continue;
            Object v = a.values.get(i + 1);
            if (v instanceof AnnotationNode n && AT.equals(n.desc)) return n;
            if (v instanceof List<?> l && l.size() == 1 && l.get(0) instanceof AnnotationNode n && AT.equals(n.desc)) return n;
        }
        return null;
    }

    static Integer intValue(AnnotationNode a, String key) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i)) && a.values.get(i + 1) instanceof Integer n) return n;
        return null;
    }

    // ---- handlers of targets that became static ------------------------------------------------------------------------------

    /** Whether the selector names only methods that are static in 1.21.1 (false when it cannot be resolved). */
    /** Whether the selector names only instance methods in 1.21.1 (false when it cannot be resolved). */
    static boolean instanceTarget(String selector, List<String> hosts, HostIndex idx) {
        Matcher m = SELECTOR.matcher(selector);
        if (!m.matches()) return false;
        String ownerPart = m.group(1);
        String name = m.group(2);
        String desc = m.group(3);
        if (desc != null && desc.indexOf(')') < 0) return false;
        if ("<clinit>".equals(name)) return false;
        List<String> owners = ownerPart != null ? List.of(ownerPart.substring(1, ownerPart.length() - 1)) : hosts;
        boolean any = false;
        for (String owner : owners) {
            if (!idx.hasClass(owner)) return false;
            String renamed = TargetRemap.renamed(owner, name, idx.allSupers(owner));
            HostIndex.Lookup lk = idx.methods(owner, renamed);
            if (lk == null) return false;
            List<String> candidates = desc != null ? (lk.declared().contains(desc) ? List.of(desc) : List.of()) : lk.declared();
            if (candidates.isEmpty()) return false;
            for (String d : candidates) if (!Boolean.FALSE.equals(idx.isStatic(owner, renamed, d))) return false;
            any = true;
        }
        return any;
    }

    /** A static method as an instance method with the same body: every local moves up one slot for the receiver, which the body never reads. */
    static void makeInstance(MethodNode handler) {
        handler.access &= ~Opcodes.ACC_STATIC;
        for (AbstractInsnNode insn : handler.instructions) {
            if (insn instanceof org.objectweb.asm.tree.VarInsnNode v) v.var++;
            else if (insn instanceof org.objectweb.asm.tree.IincInsnNode v) v.var++;
            else if (insn instanceof org.objectweb.asm.tree.FrameNode f && f.local != null && (f.type == Opcodes.F_NEW || f.type == Opcodes.F_FULL)) {
                List<Object> locals = new ArrayList<>(f.local);
                locals.add(0, "java/lang/Object");
                f.local = locals;
            }
        }
        if (handler.localVariables != null) for (var lv : handler.localVariables) lv.index++;
        for (var list : Arrays.asList(handler.visibleLocalVariableAnnotations, handler.invisibleLocalVariableAnnotations)) {
            if (list == null) continue;
            for (var a : list) a.index.replaceAll(i -> i + 1);
        }
        handler.maxLocals++;
    }

    static boolean staticTarget(String selector, List<String> hosts, HostIndex idx) {
        Matcher m = SELECTOR.matcher(selector);
        if (!m.matches()) return false;
        String ownerPart = m.group(1);
        String name = m.group(2);
        String desc = m.group(3);
        if (desc != null && desc.indexOf(')') < 0) return false;
        if ("<init>".equals(name) || "<clinit>".equals(name)) return false;
        List<String> owners = ownerPart != null ? List.of(ownerPart.substring(1, ownerPart.length() - 1)) : hosts;
        boolean any = false;
        for (String owner : owners) {
            if (!idx.hasClass(owner)) return false;
            String renamed = TargetRemap.renamed(owner, name, idx.allSupers(owner));
            HostIndex.Lookup lk = idx.methods(owner, renamed);
            if (lk == null) return false;
            List<String> candidates = desc != null ? (lk.declared().contains(desc) ? List.of(desc) : List.of()) : lk.declared();
            if (candidates.isEmpty()) return false;
            for (String d : candidates) if (!Boolean.TRUE.equals(idx.isStatic(owner, renamed, d))) return false;
            any = true;
        }
        return any;
    }

    /** Whether an instance method reads or writes its local 0 ({@code this}, so also any field or method of the mixin instance). */
    public static boolean readsThis(MethodNode handler) {
        for (AbstractInsnNode insn : handler.instructions) {
            if (insn instanceof org.objectweb.asm.tree.VarInsnNode v && v.var == 0) return true;
            if (insn instanceof org.objectweb.asm.tree.IincInsnNode v && v.var == 0) return true;
        }
        return false;
    }

    /** Makes an instance method that never uses {@code this} static: every local moves down one slot (frames are recomputed for changed handlers). */
    public static void makeStatic(MethodNode handler) {
        // Mixin refuses non-private static methods in a mixin; a handler is only called by the injection
        handler.access = (handler.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC;
        for (AbstractInsnNode insn : handler.instructions) {
            if (insn instanceof org.objectweb.asm.tree.VarInsnNode v) v.var--;
            else if (insn instanceof org.objectweb.asm.tree.IincInsnNode v) v.var--;
        }
        FrameLocals.drop(handler, 0, 1);
        if (handler.localVariables != null) {
            handler.localVariables.removeIf(lv -> lv.index == 0);
            for (var lv : handler.localVariables) lv.index--;
        }
        for (var list : Arrays.asList(handler.visibleLocalVariableAnnotations, handler.invisibleLocalVariableAnnotations)) {
            if (list == null) continue;
            for (var a : list) a.index.replaceAll(i -> i - 1);
        }
        handler.maxLocals = Math.max(0, handler.maxLocals - 1);
    }

    /**
     * A MixinExtras {@code @ModifyReturnValue} handler is {@code (value, captured target parameters...)}, and it may capture any prefix of the target's
     * parameters; so may {@code @ModifyExpressionValue} {@code (value, ...)} and {@code @WrapOperation} {@code (receiver, call arguments, Operation, ...)}.
     * An {@code @Inject} handler takes all of them, then its callback: a retyped one is converted back (never dropped). When 1.21.1 retyped trailing parameters (a {@code boolean} flag became a {@code Stream} of holders) and the handler never reads the ones it
     * captured there, they are dropped from the handler: it captures the prefix that still matches, and behaves exactly as before. A handler that reads
     * such a parameter is left to the proof below (no faithful value exists for it).
     */
    /**
     * A locals-capturing {@code @Inject} whose captured locals 1.21.1's target no longer stores ({@code L} rows of mixin-targets.tsv: 1.20.1's
     * {@code handleDisguisedChat} resolved the chat type into an {@code Optional} local, 1.21.1's packet carries it resolved): Mixin refuses the handler
     * ("Invalid descriptor"). The captured parameters go, the handler computes each value on entry with the row's helper from the target's parameters (into the
     * slot the parameter had), and the injector captures no locals. A helper token that ends in {@code @this} takes the target instance instead.
     */
    static boolean restoreLostLocals(MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx, String id, Counts counts) {
        if (injectors.size() != 1 || !INJECT.equals(injectors.get(0).desc) || !hasLocalsCapture(injectors.get(0))) return false;
        AnnotationNode a = injectors.get(0);
        List<Object> methods = stringList(a, "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String text)) return false;
        Matcher m = SELECTOR.matcher(text);
        if (!m.matches()) return false;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        if (owners.size() != 1) return false;
        String owner = owners.get(0);
        String target = m.group(3);
        if (target == null) {
            HostIndex.Lookup lk = idx.methods(owner, m.group(2));
            if (lk == null || lk.declared().size() != 1) return false;
            target = lk.declared().get(0);
        }
        List<String[]> lost = TargetRemap.lostLocals(owner, m.group(2), target);
        if (lost.isEmpty()) return false;
        Type[] ha, ta;
        try {
            ha = Type.getArgumentTypes(handler.desc);
            ta = Type.getArgumentTypes(target);
        } catch (RuntimeException e) {
            return false;
        }
        // the target's parameters, the callback, then exactly the lost locals
        if (ha.length != ta.length + 1 + lost.size()) return false;
        for (int i = 0; i < ta.length; i++) if (!ha[i].equals(ta[i])) return false;
        for (int i = 0; i < lost.size(); i++) if (!ha[ta.length + 1 + i].getDescriptor().equals(lost.get(i)[0])) return false;
        if (hasParamAnnotations(handler, ta.length + 1, ha.length)) return false;
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        if (isStatic && lost.stream().anyMatch(l -> l[1].endsWith("@this"))) return false;
        int[] slots = new int[ha.length];
        int slot = isStatic ? 0 : 1;
        for (int i = 0; i < ha.length; i++) {
            slots[i] = slot;
            slot += ha[i].getSize();
        }
        InsnList entry = new InsnList();
        for (int i = 0; i < lost.size(); i++) {
            String helper = lost.get(i)[1];
            int dot = helper.lastIndexOf('.');
            Type local = Type.getType(lost.get(i)[0]);
            if (helper.endsWith("@this")) {
                entry.add(new VarInsnNode(Opcodes.ALOAD, 0));
                entry.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helper.substring(0, dot), helper.substring(dot + 1, helper.length() - 5),
                        "(Ljava/lang/Object;)" + local.getDescriptor(), false));
            } else {
                for (int p = 0; p < ta.length; p++) entry.add(new VarInsnNode(ta[p].getOpcode(Opcodes.ILOAD), slots[p]));
                entry.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helper.substring(0, dot), helper.substring(dot + 1),
                        Type.getMethodDescriptor(local, ta), false));
            }
            entry.add(new VarInsnNode(local.getOpcode(Opcodes.ISTORE), slots[ta.length + 1 + i]));
        }
        handler.instructions.insert(entry);
        Type[] kept = Arrays.copyOf(ha, ta.length + 1);
        String newDesc = Type.getMethodDescriptor(Type.getReturnType(handler.desc), kept);
        handler.signature = SugarSignature.carry(handler.signature, handler.desc, newDesc);
        handler.desc = newDesc;
        handler.parameters = null;
        if (handler.invisibleParameterAnnotations != null) handler.invisibleParameterAnnotations = Arrays.copyOf(handler.invisibleParameterAnnotations, kept.length);
        if (handler.visibleParameterAnnotations != null) handler.visibleParameterAnnotations = Arrays.copyOf(handler.visibleParameterAnnotations, kept.length);
        if (handler.invisibleParameterAnnotations != null) handler.invisibleAnnotableParameterCount = kept.length;
        if (handler.visibleParameterAnnotations != null) handler.visibleAnnotableParameterCount = kept.length;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if ("locals".equals(a.values.get(i))) {
                a.values.remove(i + 1);
                a.values.remove(i);
                break;
            }
        }
        counts.repaired++;
        counts.handlersChanged++;
        counts.notes.add("Mixin " + id + ": injection into " + m.group(2) + " re-signed for 1.21.1: captured local(s) the method no longer stores ("
                + String.join(", ", lost.stream().map(l -> Type.getType(l[0]).getClassName()).toList()) + ") are computed on entry");
        return true;
    }

    /** The one method an injector's single selector names: {owner, name, descriptor}, or null when it names more or cannot be resolved. */
    private static String[] singleTarget(AnnotationNode a, List<String> hosts, HostIndex idx) {
        List<Object> methods = stringList(a, "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String text)) return null;
        Matcher m = SELECTOR.matcher(text);
        if (!m.matches()) return null;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        if (owners.size() != 1) return null;
        String target = m.group(3);
        if (target == null) {
            HostIndex.Lookup lk = idx.methods(owners.get(0), m.group(2));
            if (lk == null || lk.declared().size() != 1) return null;
            target = lk.declared().get(0);
        }
        return new String[] {owners.get(0), m.group(2), target};
    }

    /**
     * A {@code @ModifyVariable} of a local that 1.21.1's target holds as another type ({@code V} rows of mixin-targets.tsv: {@code SmithingMenu.createResult}
     * keeps {@code RecipeHolder}s where 1.20.1 kept the recipes): Mixin finds no local of the handler's type ("Implicit variable modifier injection failed"),
     * or one of the same erased type ({@code List}) with other contents. The injector moves to a wrapper of the new type, which hands the mod's handler the
     * value converted to the old type and converts its answer back (the original value when the handler left it alone). Only the plain form {@code (T)T},
     * selected by type and ordinal (not by index or name, which 1.21.1's locals do not keep).
     */
    static boolean retypedLocal(ClassNode node, MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx, String id, Counts counts) {
        if (injectors.size() != 1 || !MODIFY_VARIABLE.equals(injectors.get(0).desc)) return false;
        // the wrapper itself, judged again for its selector and point: a row of one erased type (List to List) would wrap it once more, without end
        if (handler.name.endsWith("$mcc1201local")) return false;
        AnnotationNode a = injectors.get(0);
        if (has(a, "name") || Boolean.TRUE.equals(value(a, "argsOnly"))) return false;
        if (localAsValue(handler, a, hosts, idx, id, counts)) return true;
        Object slot = value(a, "index");
        Type[] ha = Type.getArgumentTypes(handler.desc);
        Type ret = Type.getReturnType(handler.desc);
        if (ha.length != 1 || !ha[0].equals(ret) || ret.getSort() != Type.OBJECT) return false;
        String[] t = singleTarget(a, hosts, idx);
        if (t == null) return false;
        String[] row = null;
        for (String[] r : TargetRemap.retypedLocals(t[0], t[1], t[2])) if (r[2] != null && r[0].equals(ret.getDescriptor())) row = r;
        if (row == null || hasParamAnnotations(handler, 0, 1)) return false;
        // a variable named by its slot: only the slot the row gives (slot=old:new), as 1.21.1's slots are its own
        if (slot instanceof Integer && (row[4] == null || !row[4].startsWith(slot + ":"))) return false;
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        Type oldT = ret;
        Type newT = Type.getType(row[1]);
        String desc = "(" + newT.getDescriptor() + ")" + newT.getDescriptor();
        String name = handler.name + "$mcc1201local";
        for (MethodNode m : node.methods) if (m.name.equals(name) && m.desc.equals(desc)) return false;
        MethodNode w = new MethodNode(Opcodes.ACC_PRIVATE | (isStatic ? Opcodes.ACC_STATIC : 0), name, desc, null, null);
        int in = isStatic ? 0 : 1;
        int converted = in + 1;
        String toOld = row[2], toNew = row[3];
        InsnList il = w.instructions;
        il.add(new VarInsnNode(Opcodes.ALOAD, in));
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, toOld.substring(0, toOld.lastIndexOf('.')), toOld.substring(toOld.lastIndexOf('.') + 1),
                "(Ljava/lang/Object;)Ljava/lang/Object;", false));
        il.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, oldT.getInternalName()));
        il.add(new VarInsnNode(Opcodes.ASTORE, converted));
        if (!isStatic) il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        il.add(new VarInsnNode(Opcodes.ALOAD, converted));
        boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        il.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc, itf));
        il.add(new VarInsnNode(Opcodes.ALOAD, in));
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, toNew.substring(0, toNew.lastIndexOf('.')), toNew.substring(toNew.lastIndexOf('.') + 1),
                "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false));
        il.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, newT.getInternalName()));
        il.add(new InsnNode(Opcodes.ARETURN));
        w.maxLocals = converted + 1;
        w.maxStack = 3;
        boolean moved = false;
        if (handler.visibleAnnotations != null && handler.visibleAnnotations.remove(a)) {
            w.visibleAnnotations = new ArrayList<>(List.of(a));
            moved = true;
        } else if (handler.invisibleAnnotations != null && handler.invisibleAnnotations.remove(a)) {
            w.invisibleAnnotations = new ArrayList<>(List.of(a));
            moved = true;
        }
        if (!moved) return false;
        TargetRemap.retire(handler);
        node.methods.add(w);
        if (slot instanceof Integer) setValue(a, "index", Integer.parseInt(row[4].substring(row[4].indexOf(':') + 1).trim()));
        // the wrapper is not in the walk over the class's handlers: its injection point is proven here
        atProof(a, w, id, idx, counts, hosts);
        counts.repaired++;
        counts.handlersChanged++;
        counts.notes.add("Mixin " + id + ": @ModifyVariable of a " + oldT.getClassName() + " in " + t[1] + " goes through a wrapper of 1.21.1's "
                + newT.getClassName() + " (converted for the handler and back)");
        return true;
    }

    /**
     * A {@code @ModifyVariable} at the assignment of a call's answer, where 1.21.1 goes on with that answer without keeping it in a local ({@code V} row with
     * {@code value=<call>}: {@code ButtonBlock.checkPressed} kept the list of arrows until 1.19.2 and streams it at once now). The handler modifies the
     * call's answer itself ({@code @ModifyExpressionValue}: the value first, then the target's parameters, as here), so what it answers is what the method
     * goes on with. Only for the plain form that names no variable, of a target whose parameters are the old ones.
     */
    private static boolean localAsValue(MethodNode handler, AnnotationNode a, List<String> hosts, HostIndex idx, String id, Counts counts) {
        AnnotationNode at = singleAt(a);
        if (at == null || !"INVOKE_ASSIGN".equals(string(at, "value")) || has(a, "index") || has(a, "ordinal") || has(at, "shift") || has(at, "by")) return false;
        String call = string(at, "target");
        String[] t = singleTarget(a, hosts, idx);
        if (call == null || t == null) return false;
        String type = Type.getReturnType(handler.desc).getDescriptor();
        for (String[] r : TargetRemap.retypedLocals(t[0], t[1], t[2])) {
            if (r[2] != null || !r[0].equals(type) || !r[4].equals("value=" + call)) continue;
            setString(at, "value", "INVOKE");
            a.desc = MODIFY_EXPRESSION;
            counts.repaired++;
            counts.notes.add("Mixin " + id + ": @ModifyVariable of the local that kept the answer of " + call + " in " + t[1]
                    + " modifies that answer (@ModifyExpressionValue), as 1.21.1 keeps it in no local");
            return true;
        }
        return false;
    }

    /**
     * An {@code @Inject} handler of a method that only lost parameters since (1.16's {@code ThrownPotion.dowseFire(pos, direction)}: the direction went, as
     * vanilla never used it), when the handler never reads the lost ones: a wrapper takes the parameters 1.21.1 still passes and hands the handler a zero
     * or null for those it does not look at. One declared method of the name, one possible alignment and no table row for it, or nothing is changed.
     */
    private static boolean removedParameter(ClassNode node, MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx,
            Map<AnnotationNode, List<String>> hints, String id, Counts counts) {
        if (injectors.size() != 1 || hosts.size() != 1 || !INJECT.equals(injectors.get(0).desc)) return false;
        AnnotationNode a = injectors.get(0);
        List<Object> methods = stringList(a, "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String text)) return false;
        Matcher m = SELECTOR.matcher(text);
        String owner = hosts.get(0);
        if (!m.matches() || m.group(2).startsWith("<") || m.group(1) != null && !m.group(1).equals("L" + owner + ";")) return false;
        List<String> hs = hints.getOrDefault(a, List.of());
        String old = m.group(3) != null ? m.group(3) : hs.isEmpty() ? null : hs.get(0);
        String name = m.group(2);
        List<String> supers = idx.allSupers(owner);
        if (old == null || !name.equals(TargetRemap.renamed(owner, name, supers))) return false;
        HostIndex.Lookup lk = idx.methods(owner, name);
        if (lk == null || lk.declared().size() != 1 || lk.chain().contains(old) || !TargetRemap.emulated(owner, name).isEmpty()) return false;
        String now = lk.declared().iterator().next();
        List<ParamAlignment.Insert> lost = ParamAlignment.pureInsertions(now, old);
        Type[] before = ParamAlignment.args(old), ha = ParamAlignment.args(handler.desc);
        if (lost == null || before == null || ha == null || ha.length != before.length + 1 || HandlerResigner.callbackIndex(ha) != before.length
                || !Arrays.equals(before, Arrays.copyOf(ha, before.length)) || hasParamAnnotations(handler, 0, ha.length)) return false;
        if (TargetRemap.uniqueOldDescriptor(owner, name, Arrays.asList(before), supers) != null) return false;
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        if (isStatic != Boolean.TRUE.equals(idx.isStatic(owner, name, now))) return false;
        Type[] after = Type.getArgumentTypes(now);
        boolean[] gone = new boolean[before.length];
        for (int i = 0, kept = 0, l = 0; i < before.length; i++) {
            // the insertions are listed in order, each with the number of kept parameters in front of it
            if (l < lost.size() && lost.get(l).index() == kept && lost.get(l).desc().equals(before[i].getDescriptor())) {
                gone[i] = true;
                l++;
            } else {
                kept++;
            }
        }
        int slot = isStatic ? 0 : 1;
        for (int i = 0; i < before.length; slot += before[i++].getSize()) {
            if (!gone[i]) continue;
            for (AbstractInsnNode insn = handler.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                int v = insn instanceof VarInsnNode vi ? vi.var : insn instanceof org.objectweb.asm.tree.IincInsnNode ii ? ii.var : -1;
                if (v >= slot && v < slot + before[i].getSize()) return false;
            }
        }
        List<Type> args = new ArrayList<>(Arrays.asList(after));
        args.add(ha[before.length]);
        MethodNode w = new MethodNode(Opcodes.ACC_PRIVATE | (isStatic ? Opcodes.ACC_STATIC : 0), handler.name + "$lcLost",
                Type.getMethodDescriptor(Type.VOID_TYPE, args.toArray(new Type[0])), null, null);
        InsnList il = w.instructions;
        int in = 0;
        if (!isStatic) il.add(new VarInsnNode(Opcodes.ALOAD, in++));
        for (int i = 0; i < ha.length; i++) {
            if (i < gone.length && gone[i]) {
                il.add(new InsnNode(switch (ha[i].getSort()) {
                    case Type.OBJECT, Type.ARRAY -> Opcodes.ACONST_NULL;
                    case Type.LONG -> Opcodes.LCONST_0;
                    case Type.FLOAT -> Opcodes.FCONST_0;
                    case Type.DOUBLE -> Opcodes.DCONST_0;
                    default -> Opcodes.ICONST_0;
                }));
                continue;
            }
            il.add(new VarInsnNode(ha[i].getOpcode(Opcodes.ILOAD), in));
            in += ha[i].getSize();
        }
        il.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc, (node.access & Opcodes.ACC_INTERFACE) != 0));
        il.add(new InsnNode(Opcodes.RETURN));
        w.maxLocals = in;
        w.maxStack = 1 + 2 * ha.length;
        if (handler.visibleAnnotations != null && handler.visibleAnnotations.remove(a)) w.visibleAnnotations = new ArrayList<>(List.of(a));
        else if (handler.invisibleAnnotations != null && handler.invisibleAnnotations.remove(a)) w.invisibleAnnotations = new ArrayList<>(List.of(a));
        else return false;
        methods.set(0, name + now);
        TargetRemap.retire(handler);
        node.methods.add(w);
        counts.repaired++;
        counts.handlersChanged++;
        counts.notes.add("Mixin " + id + ": injection into " + text + " goes through a wrapper for 1.21.1's " + name + now
                + " (the parameters it lost are never read by the handler)");
        return true;
    }

    static boolean trimUnreadCaptures(MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx, String id, Counts counts) {
        if (injectors.size() != 1) return false;
        String injector = injectors.get(0).desc;
        if (!MODIFY_RETURN.equals(injector) && !MODIFY_EXPRESSION.equals(injector) && !WRAP_OPERATION.equals(injector) && !INJECT.equals(injector)) return false;
        List<Object> methods = stringList(injectors.get(0), "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String text)) return false;
        Matcher m = SELECTOR.matcher(text);
        if (!m.matches() || unmappedOrSynthetic(m.group(2))) return false;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        if (owners.size() != 1 || !idx.hasClass(owners.get(0))) return false;
        String owner = owners.get(0);
        HostIndex.Lookup lk = idx.methods(owner, TargetRemap.renamed(owner, m.group(2), idx.allSupers(owner)));
        if (lk == null) return false;
        // the 1.21.1 method itself: an overload the layer's own mixins put back for older mods (E rows) delegates to it and holds none of its code
        String renamedName = TargetRemap.renamed(owner, m.group(2), idx.allSupers(owner));
        List<String> own = new ArrayList<>(lk.declared());
        own.removeAll(TargetRemap.emulated(owner, renamedName));
        // a selector with a descriptor names the method itself: only one 1.21.1 declares exactly (the handler's parameters kept an older type,
        // such as a stand-in of a class 1.21.1 reshaped)
        if (m.group(3) != null) {
            if (!m.group(2).equals(renamedName) || !own.contains(m.group(3))) return false;
            own = new ArrayList<>(List.of(m.group(3)));
        }
        if (own.size() != 1) return false;
        if (INJECT.equals(injector)) {
            // a table row rebuilds the old arguments of this name for these captured parameters: its remap keeps the handler on the method it hooked
            // (1.16's renderEntityInInventory is 1.21.1's renderEntityInInventoryFollowsMouse, not the raw draw that kept the name)
            try {
                Type[] h = Type.getArgumentTypes(handler.desc);
                int cb = HandlerResigner.callbackIndex(h);
                if (cb > 0 && TargetRemap.uniqueOldDescriptor(owner, m.group(2), Arrays.asList(h).subList(0, cb), idx.allSupers(owner)) != null) return false;
            } catch (RuntimeException e) {
                return false;
            }
        }
        boolean pin = lk.declared().size() > 1;
        Type[] ha;
        try {
            ha = Type.getArgumentTypes(handler.desc);
        } catch (RuntimeException e) {
            return false;
        }
        String target = own.get(0);
        Type[] ta = Type.getArgumentTypes(target);
        // the parameters the injection point hands the handler before the captured ones: the value (@ModifyReturnValue, @ModifyExpressionValue), or the
        // wrapped call's receiver and arguments and the Operation (@WrapOperation)
        int lead;
        // past the captured parameters: an @Inject handler's CallbackInfo (it takes every target parameter, then the callback; no captured locals)
        int end = ha.length;
        if (INJECT.equals(injector)) {
            int c = -1;
            for (int i = 0; i < ha.length; i++) {
                String d = ha[i].getDescriptor();
                if (d.equals("Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;")
                        || d.equals("Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;")) { c = i; break; }
            }
            if (c != ha.length - 1) return false;
            if (c != ta.length) return dropAllCaptures(handler, ha, c, methods, m, pin, target, text, owner, id, counts);
            lead = 0;
            end = c;
        } else if (MODIFY_RETURN.equals(injector)) {
            if (ha.length < 2 || !ha[0].equals(Type.getReturnType(target)) || !ha[0].equals(Type.getReturnType(handler.desc))) return false;
            lead = 1;
        } else if (MODIFY_EXPRESSION.equals(injector)) {
            if (ha.length < 2 || !ha[0].equals(Type.getReturnType(handler.desc))) return false;
            lead = 1;
        } else {
            int n = invokeNatural(idx, singleAt(injectors.get(0)), true);
            if (n < 0 || ha.length < n + 2 || !ha[n].getDescriptor().equals("Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;")) return false;
            lead = n + 1;
        }
        int captured = end - lead;
        int keep = 0;
        while (keep < captured && keep < ta.length && ha[lead + keep].equals(ta[keep])) keep++;
        if (keep == captured) return false; // already a valid prefix
        if (convertRetypedCaptures(handler, ha, ta, lead, end, keep, text, owner, m.group(2), target, id, counts)) {
            // the bare name also picks the layer's overload, whose parameters the re-signed handler no longer fits
            if (pin) methods.set(0, (m.group(1) != null ? m.group(1) : "") + m.group(2) + target);
            return true;
        }
        // an @Inject takes every target parameter or none: one that reads none of them drops them all
        if (INJECT.equals(injector)) return dropAllCaptures(handler, ha, end, methods, m, pin, target, text, owner, id, counts);
        if (hasParamAnnotations(handler, lead + keep, ha.length)) return false;
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        int from = isStatic ? 0 : 1;
        for (int i = 0; i < lead + keep; i++) from += ha[i].getSize();
        int to = from;
        for (int i = lead + keep; i < ha.length; i++) to += ha[i].getSize();
        for (AbstractInsnNode insn = handler.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            int v = insn instanceof org.objectweb.asm.tree.VarInsnNode vi ? vi.var : insn instanceof org.objectweb.asm.tree.IincInsnNode ii ? ii.var : -1;
            if (v >= from && v < to) return false; // reads (or writes) a dropped parameter
        }
        for (var list : Arrays.asList(handler.visibleLocalVariableAnnotations, handler.invisibleLocalVariableAnnotations)) {
            if (list == null) continue;
            for (var a : list) for (int slot : a.index) if (slot >= from && slot < to) return false;
        }
        StringBuilder dropped = new StringBuilder();
        for (int i = lead + keep; i < ha.length; i++) dropped.append(dropped.length() == 0 ? "" : ", ").append(ha[i].getClassName());
        // the dropped slots become ordinary (unused) locals; nothing above them moves
        if (handler.localVariables != null) {
            final int f = from, t = to;
            handler.localVariables.removeIf(lv -> lv.index >= f && lv.index < t);
        }
        handler.visibleParameterAnnotations = truncate(handler.visibleParameterAnnotations, lead + keep);
        handler.invisibleParameterAnnotations = truncate(handler.invisibleParameterAnnotations, lead + keep);
        if (handler.visibleParameterAnnotations != null) handler.visibleAnnotableParameterCount = lead + keep;
        if (handler.invisibleParameterAnnotations != null) handler.invisibleAnnotableParameterCount = lead + keep;
        String newDesc = Type.getMethodDescriptor(Type.getReturnType(handler.desc), Arrays.copyOf(ha, lead + keep));
        handler.signature = SugarSignature.carry(handler.signature, handler.desc, newDesc);
        handler.desc = newDesc;
        handler.parameters = null;
        if (pin) methods.set(0, (m.group(1) != null ? m.group(1) : "") + m.group(2) + target);
        counts.repaired++;
        counts.handlersChanged++;
        counts.notes.add("Mixin " + id + ": injection into " + text + " re-signed for 1.21.1: captured parameter(s) " + dropped
                + " dropped from the handler (retyped in 1.21.1, never read by the handler), target is now " + owner.replace('/', '.') + "." + m.group(2) + target);
        return true;
    }

    /**
     * An {@code @Inject} handler of a method 1.21.1 reshaped that reads none of the target parameters it captures (Steam 'n' Rails' sprite constructor
     * hook registers {@code this} only): Mixin accepts a handler that takes all target parameters or none, so it takes just its {@code CallbackInfo}, which
     * fits the one 1.21.1 overload. The callback is copied into its old slot on entry; the dropped slots become unused locals. A {@code CallbackInfo}
     * only (a value-returning target's callback holds a value of the old type).
     */
    private static boolean dropAllCaptures(MethodNode handler, Type[] ha, int cb, List<Object> methods, Matcher m, boolean pin, String target, String text,
            String owner, String id, Counts counts) {
        if (cb <= 0 || cb != ha.length - 1 || !ha[cb].getDescriptor().equals("Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;")) return false;
        if (hasParamAnnotations(handler, 0, ha.length)) return false;
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        int from = isStatic ? 0 : 1;
        int to = from;
        for (int i = 0; i < cb; i++) to += ha[i].getSize();
        for (AbstractInsnNode insn = handler.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            int v = insn instanceof org.objectweb.asm.tree.VarInsnNode vi ? vi.var : insn instanceof org.objectweb.asm.tree.IincInsnNode ii ? ii.var : -1;
            if (v >= from && v < to) return false; // reads (or writes) a captured parameter
        }
        for (var list : Arrays.asList(handler.visibleLocalVariableAnnotations, handler.invisibleLocalVariableAnnotations)) {
            if (list == null) continue;
            for (var a : list) for (int slot : a.index) if (slot >= from && slot < to) return false;
        }
        StringBuilder dropped = new StringBuilder();
        for (int i = 0; i < cb; i++) dropped.append(dropped.length() == 0 ? "" : ", ").append(ha[i].getClassName());
        org.objectweb.asm.tree.InsnList entry = new org.objectweb.asm.tree.InsnList();
        entry.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, from));
        entry.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ASTORE, to));
        handler.instructions.insert(entry);
        if (handler.localVariables != null) {
            final int f = from, t = to;
            handler.localVariables.removeIf(lv -> lv.index >= f && lv.index < t);
        }
        handler.visibleParameterAnnotations = null;
        handler.invisibleParameterAnnotations = null;
        String newDesc = Type.getMethodDescriptor(Type.getReturnType(handler.desc), ha[cb]);
        handler.signature = SugarSignature.carry(handler.signature, handler.desc, newDesc);
        handler.desc = newDesc;
        handler.parameters = null;
        handler.maxLocals = Math.max(handler.maxLocals, to + 1);
        handler.maxStack = Math.max(handler.maxStack, 1);
        if (pin) methods.set(0, (m.group(1) != null ? m.group(1) : "") + m.group(2) + target);
        counts.repaired++;
        counts.handlersChanged++;
        counts.notes.add("Mixin " + id + ": injection into " + text + " re-signed for 1.21.1: captured parameter(s) " + dropped
                + " dropped from the handler (1.21.1 reshaped the method, the handler never reads them), target is now " + owner.replace('/', '.') + "." + m.group(2) + target);
        return true;
    }

    /**
     * A selector with the full old descriptor whose method 1.21.1 kept with some parameters retyped to a type that still carries the old value (an armor
     * material passed as its registry {@code Holder}: {@code HumanoidArmorLayer.renderTrim}), and no table row for it: the selector takes the one overload
     * that differs only there, and the handler converts its captured copies back on entry ({@link #convertRetypedCaptures}). Only an {@code @Inject} or a
     * {@code @ModifyVariable} of an unchanged parameter type at the head or among the arguments, with plain captures (no sugar).
     */
    static boolean retypedOverload(MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx, String id, Counts counts) {
        if (injectors.size() != 1) return false;
        AnnotationNode a = injectors.get(0);
        boolean modifyVariable = MODIFY_VARIABLE.equals(a.desc);
        if (!modifyVariable && !INJECT.equals(a.desc)) return false;
        List<Object> methods = stringList(a, "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String text)) return false;
        Matcher m = SELECTOR.matcher(text);
        if (!m.matches() || m.group(3) == null || unmappedOrSynthetic(m.group(2))) return false;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        if (owners.size() != 1 || !idx.hasClass(owners.get(0))) return false;
        String owner = owners.get(0);
        String name = m.group(2);
        String desc = m.group(3);
        List<String> supers = idx.allSupers(owner);
        if (!TargetRemap.renamed(owner, name, supers).equals(name) || TargetRemap.method(owner, name, desc, supers) != null) return false; // the tables decide
        HostIndex.Lookup lk = idx.methods(owner, name);
        if (lk == null || lk.gone() || lk.declared().contains(desc)) return false;
        Type[] ha;
        Type[] oldArgs;
        try {
            ha = Type.getArgumentTypes(handler.desc);
            oldArgs = Type.getArgumentTypes(desc);
        } catch (RuntimeException e) {
            return false;
        }
        int lead;
        int end;
        Type value = null;
        if (modifyVariable) {
            AnnotationNode at = singleAt(a);
            if (has(a, "index") || has(a, "name") || at == null || !("HEAD".equals(string(at, "value")) || Boolean.TRUE.equals(value(a, "argsOnly")))) return false;
            value = Type.getReturnType(handler.desc);
            if (ha.length < 2 || !ha[0].equals(value)) return false;
            lead = 1;
            end = ha.length;
        } else {
            int c = HandlerResigner.callbackIndex(ha);
            if (c < 0 || c != ha.length - 1) return false;
            lead = 0;
            end = c;
        }
        int captured = end - lead;
        if (captured == 0 || captured > oldArgs.length || hasParamAnnotations(handler, lead, ha.length)) return false;
        String found = null;
        for (String d : lk.declared()) {
            Type[] na = Type.getArgumentTypes(d);
            if (na.length != oldArgs.length || !Type.getReturnType(d).equals(Type.getReturnType(desc)) || TargetRemap.emulated(owner, name).contains(d)) continue;
            boolean fits = true;
            for (int i = 0; i < na.length && fits; i++) {
                if (oldArgs[i].equals(na[i])) continue;
                // a retyped parameter: the handler captures it and converts it back, and it is not the type the @ModifyVariable selects by
                fits = i < captured && conversion(na[i], ha[lead + i]) != null && (value == null || !value.equals(na[i]) && !value.equals(oldArgs[i]));
            }
            if (!fits) continue;
            if (found != null) return false; // two overloads fit: nothing proves which one the mod meant
            found = d;
        }
        if (found == null) return false;
        Type[] ta = Type.getArgumentTypes(found);
        int keep = 0;
        while (keep < captured && ha[lead + keep].equals(ta[keep])) keep++;
        if (!convertRetypedCaptures(handler, ha, ta, lead, end, keep, text, owner, name, found, id, counts)) return false;
        methods.set(0, (m.group(1) != null ? m.group(1) : "") + name + found);
        return true;
    }

    /**
     * A {@code @ModifyVariable} whose handler captures target parameters after the value, into a 1.19.2 GUI method that 1.20.1+ declares once with its
     * {@code PoseStack} parameters now {@code GuiGraphics} ({@code AbstractContainerScreen.renderSlot}: a container screen's slot item swapped for display).
     * The handler takes the graphics object and turns it back into its pose stack on entry ({@link #POSE_OF}, which also binds it as the current graphics
     * of the 1.19.2 GUI helpers), so Mixin accepts the handler. Both types take one local slot, so an {@code index} or {@code ordinal} still selects the
     * same variable; the selector is pinned to that overload. The value type must be neither of the two, so the variable selected by type is unchanged.
     */
    static boolean graphicsCaptures(MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx, String id, Counts counts) {
        if (injectors.size() != 1 || !MODIFY_VARIABLE.equals(injectors.get(0).desc)) return false;
        AnnotationNode a = injectors.get(0);
        List<Object> methods = stringList(a, "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String text)) return false;
        Matcher m = SELECTOR.matcher(text);
        if (!m.matches() || unmappedOrSynthetic(m.group(2))) return false;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        if (owners.size() != 1 || !idx.hasClass(owners.get(0))) return false;
        String owner = owners.get(0);
        String name = m.group(2);
        String desc = m.group(3);
        List<String> supers = idx.allSupers(owner);
        if (!TargetRemap.renamed(owner, name, supers).equals(name) || desc != null && TargetRemap.method(owner, name, desc, supers) != null) return false;
        HostIndex.Lookup lk = idx.methods(owner, name);
        if (lk == null || lk.gone() || lk.declared().size() != 1 || desc != null && lk.declared().contains(desc)) return false;
        String found = lk.declared().get(0);
        Type[] ha;
        Type[] na;
        try {
            ha = Type.getArgumentTypes(handler.desc);
            na = Type.getArgumentTypes(found);
        } catch (RuntimeException e) {
            return false;
        }
        Type value = Type.getReturnType(handler.desc);
        if (ha.length < 2 || !ha[0].equals(value) || value.getSort() == Type.OBJECT
                && (value.getInternalName().equals(POSE_STACK) || value.getInternalName().equals(GUI_GRAPHICS))) return false;
        int captured = ha.length - 1;
        if (captured > na.length || hasParamAnnotations(handler, 1, ha.length)) return false;
        if (desc != null) {
            // a full old descriptor: the overload is that one with PoseStack parameters now GuiGraphics, nothing else changed
            Type[] oa = Type.getArgumentTypes(desc);
            if (oa.length != na.length || !Type.getReturnType(desc).equals(Type.getReturnType(found))) return false;
            for (int i = 0; i < oa.length; i++) if (!oa[i].equals(na[i]) && !(isPose(oa[i]) && isGraphics(na[i]))) return false;
        }
        boolean any = false;
        for (int i = 0; i < captured; i++) {
            if (ha[1 + i].equals(na[i])) continue;
            if (!isPose(ha[1 + i]) || !isGraphics(na[i])) return false;
            any = true;
        }
        if (!any) return false;
        org.objectweb.asm.tree.InsnList entry = new org.objectweb.asm.tree.InsnList();
        int slot = (handler.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        slot += ha[0].getSize();
        Type[] next = ha.clone();
        int dot = POSE_OF.lastIndexOf('.');
        for (int i = 0; i < captured; i++) {
            if (!ha[1 + i].equals(na[i])) {
                entry.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, slot));
                entry.add(new MethodInsnNode(Opcodes.INVOKESTATIC, POSE_OF.substring(0, dot), POSE_OF.substring(dot + 1),
                        "(L" + GUI_GRAPHICS + ";)L" + POSE_STACK + ";", false));
                entry.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ASTORE, slot));
                next[1 + i] = na[i];
            }
            slot += ha[1 + i].getSize();
        }
        handler.instructions.insert(entry);
        handler.maxStack = Math.max(handler.maxStack, 1);
        String newDesc = Type.getMethodDescriptor(value, next);
        handler.signature = SugarSignature.carry(handler.signature, handler.desc, newDesc);
        handler.desc = newDesc;
        handler.parameters = null;
        methods.set(0, (m.group(1) != null ? m.group(1) : "") + name + found);
        counts.repaired++;
        counts.handlersChanged++;
        counts.notes.add("Mixin " + id + ": @ModifyVariable in " + text + " re-signed for 1.21.1: captured PoseStack taken as the GuiGraphics 1.20.1+ passes"
                + " (its pose on entry), target is now " + owner.replace('/', '.') + "." + name + found);
        return true;
    }

    private static boolean isPose(Type t) {
        return t.getSort() == Type.OBJECT && t.getInternalName().equals(POSE_STACK);
    }

    private static boolean isGraphics(Type t) {
        return t.getSort() == Type.OBJECT && t.getInternalName().equals(GUI_GRAPHICS);
    }

    /**
     * The captured parameters 1.21.1 retyped to a type that still carries the old value: the handler takes the new type and turns it back into the old one
     * on entry, into the same slot, so its body reads what it read in 1.20.1. A map id {@code int} is a {@code MapId} ({@code id()}); a registry object
     * passed directly is a {@code Holder} of it ({@code value()}); a skull owner's {@code GameProfile} is a {@code ResolvableProfile} ({@code gameProfile()},
     * null kept). All captured parameters past the matching prefix must convert; otherwise nothing changes.
     */
    private static boolean convertRetypedCaptures(MethodNode handler, Type[] ha, Type[] ta, int lead, int end, int keep, String text, String owner,
            String name, String target, String id, Counts counts) {
        int captured = end - lead;
        if (captured > ta.length) return false;
        for (int i = keep; i < captured; i++) if (!ha[lead + i].equals(ta[i]) && conversion(ta[i], ha[lead + i]) == null) return false;
        if (hasParamAnnotations(handler, lead + keep, ha.length)) return false;
        org.objectweb.asm.tree.InsnList entry = new org.objectweb.asm.tree.InsnList();
        int slot = (handler.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (int i = 0; i < lead + keep; i++) slot += ha[i].getSize();
        Type[] next = ha.clone();
        StringBuilder converted = new StringBuilder();
        for (int i = keep; i < captured; i++) {
            Type was = ha[lead + i];
            if (!was.equals(ta[i])) {
                entry.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, slot));
                entry.add(conversion(ta[i], was));
                if (was.getSort() == Type.OBJECT) entry.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, was.getInternalName()));
                entry.add(new org.objectweb.asm.tree.VarInsnNode(was.getOpcode(Opcodes.ISTORE), slot));
                next[lead + i] = ta[i];
                converted.append(converted.length() == 0 ? "" : ", ").append(was.getClassName()).append(" <- ").append(ta[i].getClassName());
            }
            slot += was.getSize();
        }
        handler.instructions.insert(entry);
        handler.maxStack = Math.max(handler.maxStack, 1);
        String newDesc = Type.getMethodDescriptor(Type.getReturnType(handler.desc), next);
        handler.signature = SugarSignature.carry(handler.signature, handler.desc, newDesc);
        handler.desc = newDesc;
        handler.parameters = null;
        counts.repaired++;
        counts.handlersChanged++;
        counts.notes.add("Mixin " + id + ": injection into " + text + " re-signed for 1.21.1: captured parameter(s) " + converted
                + " converted back on entry (retyped in 1.21.1), target is now " + owner.replace('/', '.') + "." + name + target);
        return true;
    }

    /** The call that turns a 1.21.1 parameter of type {@code now} into the 1.20.1 value of type {@code was} (same slot size), or null when there is none. */
    private static MethodInsnNode conversion(Type now, Type was) {
        // 1.21.1 RepositorySource (one method, no pack constructor) where the handler takes the 1.16-1.19.2 shape's stand-in (PackRepository's
        // constructor sources): a view of the same source in the old shape
        if (now.getDescriptor().equals("[" + MODERN_SOURCE) && was.getDescriptor().equals("[" + LEGACY_SOURCE)) {
            return new MethodInsnNode(Opcodes.INVOKESTATIC, PACKS_1192, "legacySources", "([" + MODERN_SOURCE + ")[" + LEGACY_SOURCE, false);
        }
        if (now.getDescriptor().equals(MODERN_SOURCE) && was.getDescriptor().equals(LEGACY_SOURCE)) {
            return new MethodInsnNode(Opcodes.INVOKESTATIC, PACKS_1192, "legacySource", "(" + MODERN_SOURCE + ")" + LEGACY_SOURCE, false);
        }
        if (now.getSort() != Type.OBJECT) return null;
        if (now.getInternalName().equals("net/minecraft/core/HolderLookup$Provider") && was.getDescriptor().equals("Lnet/minecraft/core/RegistryAccess;")) {
            // 1.21.1 recipes take the lookup provider where 1.20.1 took the registry access (the provider is the access in a running game)
            return new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/RetypedCaptures1201", "registryAccess",
                    "(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/core/RegistryAccess;", false);
        }
        if (now.getInternalName().equals("net/minecraft/world/level/saveddata/maps/MapId") && was.getSort() == Type.INT) {
            return new MethodInsnNode(Opcodes.INVOKEVIRTUAL, now.getInternalName(), "id", "()I", false);
        }
        if (now.getInternalName().equals("net/minecraft/world/item/component/ResolvableProfile") && was.getDescriptor().equals("Lcom/mojang/authlib/GameProfile;")) {
            // a nullable parameter (a skull without an owner): null stays null
            return new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/RetypedCaptures1201", "gameProfile",
                    "(Lnet/minecraft/world/item/component/ResolvableProfile;)Lcom/mojang/authlib/GameProfile;", false);
        }
        if (now.getInternalName().equals("net/minecraft/world/level/storage/loot/LootParams$Builder")
                && was.getInternalName().equals("org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyLootContextBuilder1192")) {
            // 1.19.2 getDrops(state, LootContext.Builder) takes LootParams.Builder since 1.20: the handler gets the old builder over the same parameters
            return new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_19_2/migrate/Loot1192", "wrap",
                    "(Lnet/minecraft/world/level/storage/loot/LootParams$Builder;)Lorg/kylebeep/legacyconnector/v1_19_2/migrate/LegacyLootContextBuilder1192;", false);
        }
        if (now.getInternalName().equals("net/minecraft/core/Holder") && was.getSort() == Type.OBJECT && !was.getInternalName().equals("java/lang/Object")
                && !was.getInternalName().equals("net/minecraft/core/Holder")) {
            // a 1.20.1 type the layer stands in with a view of the registry entry (Enchantment is LegacyEnchantment, one view per entry, of the stand-in
            // class 1.20.1 had for it): the view, never the entry's value, which is another class (ClassCastException in the handler: AE2's enchantment hook)
            String w = was.getInternalName();
            if (w.startsWith(MIGRATE) && w.endsWith("Enchantment") && w.substring(MIGRATE.length()).startsWith("Legacy")) {
                return new MethodInsnNode(Opcodes.INVOKESTATIC, MIGRATE + "LegacyEnchantment", "of", "(Lnet/minecraft/core/Holder;)L" + MIGRATE + "LegacyEnchantment;", false);
            }
            if (w.equals(MIGRATE + "LegacyMapDecorationType")) {
                return new MethodInsnNode(Opcodes.INVOKESTATIC, w, "of", "(Lnet/minecraft/core/Holder;)L" + w + ";", false);
            }
            if (w.equals(MIGRATE + "LegacyArmorMaterial")) {
                // Create's trim texture hook: 1.21.1 passes the material entry, 1.20.1 the mod's material
                return new MethodInsnNode(Opcodes.INVOKESTATIC, MIGRATE + "ArmorCompat", "material", "(Lnet/minecraft/core/Holder;)L" + w + ";", false);
            }
            // other layer types: no known view of a holder, so no conversion (the handler stays as it was)
            if (w.startsWith("org/kylebeep/") || w.startsWith("legacyconnector/")) return null;
            // a holder is an entry of a registry: any other old type means another overload (new ItemStack(Holder<Item>) is not new ItemStack(CompoundTag),
            // whose handler got an item for its tag: ClassCastException in every recipe)
            if (!HOLDER_VALUES.contains(w)) return null;
            return new MethodInsnNode(Opcodes.INVOKEINTERFACE, now.getInternalName(), "value", "()Ljava/lang/Object;", true);
        }
        return null;
    }

    /** The game's registry entry classes that 1.21.1 passes as a {@code Holder} somewhere: {@code Holder.value()} of one is the old parameter. */
    private static final Set<String> HOLDER_VALUES = Set.of(
            "net/minecraft/sounds/SoundEvent", "net/minecraft/world/damagesource/DamageType", "net/minecraft/world/effect/MobEffect",
            "net/minecraft/world/entity/EntityType", "net/minecraft/world/entity/ai/attributes/Attribute",
            "net/minecraft/world/entity/ai/village/poi/PoiType", "net/minecraft/world/entity/decoration/PaintingVariant",
            "net/minecraft/world/item/ArmorMaterial", "net/minecraft/world/item/Instrument", "net/minecraft/world/item/Item",
            "net/minecraft/world/item/JukeboxSong", "net/minecraft/world/item/alchemy/Potion", "net/minecraft/world/item/armortrim/TrimMaterial",
            "net/minecraft/world/item/armortrim/TrimPattern", "net/minecraft/world/item/enchantment/Enchantment", "net/minecraft/world/level/biome/Biome",
            "net/minecraft/world/level/biome/MultiNoiseBiomeSourceParameterList", "net/minecraft/world/level/block/Block",
            "net/minecraft/world/level/block/entity/BannerPattern", "net/minecraft/world/level/block/entity/BlockEntityType",
            "net/minecraft/world/level/dimension/DimensionType", "net/minecraft/world/level/gameevent/GameEvent",
            "net/minecraft/world/level/levelgen/DensityFunction", "net/minecraft/world/level/levelgen/NoiseGeneratorSettings",
            "net/minecraft/world/level/levelgen/carver/ConfiguredWorldCarver", "net/minecraft/world/level/levelgen/feature/ConfiguredFeature",
            "net/minecraft/world/level/levelgen/flat/FlatLevelGeneratorPreset", "net/minecraft/world/level/levelgen/placement/PlacedFeature",
            "net/minecraft/world/level/levelgen/presets/WorldPreset", "net/minecraft/world/level/levelgen/structure/Structure",
            "net/minecraft/world/level/levelgen/structure/StructureSet", "net/minecraft/world/level/levelgen/structure/pools/StructureTemplatePool",
            "net/minecraft/world/level/levelgen/structure/templatesystem/StructureProcessorList",
            "net/minecraft/world/level/levelgen/synth/NormalNoise$NoiseParameters", "net/minecraft/world/level/material/Fluid",
            "net/minecraft/world/level/saveddata/maps/MapDecorationType", "net/minecraft/world/level/storage/loot/LootTable",
            "net/minecraft/network/chat/ChatType");

    private static final String MIGRATE = "org/kylebeep/legacyconnector/v1_20_1/migrate/";
    private static final String PACKS_1192 = "org/kylebeep/legacyconnector/v1_19_2/migrate/Packs1192";
    private static final String MODERN_SOURCE = "Lnet/minecraft/server/packs/repository/RepositorySource;";
    private static final String LEGACY_SOURCE = "Lorg/kylebeep/legacyconnector/v1_19_2/migrate/RepositorySource1192;";

    private static boolean hasParamAnnotations(MethodNode handler, int fromIndex, int count) {
        for (List<AnnotationNode>[] p : Arrays.asList(handler.visibleParameterAnnotations, handler.invisibleParameterAnnotations)) {
            if (p == null) continue;
            if (p.length != count) return true; // abbreviated table: not a shape we know
            // only Mixin's and MixinExtras' own annotations (@Local, @Share, ...) change what a parameter receives; @Nullable and the like do not
            for (int i = fromIndex; i < p.length; i++) {
                if (p[i] == null) continue;
                for (AnnotationNode a : p[i]) if (a.desc.startsWith("Lcom/llamalad7/") || a.desc.startsWith("Lorg/spongepowered/")) return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static List<AnnotationNode>[] truncate(List<AnnotationNode>[] p, int n) {
        return p == null ? null : (List<AnnotationNode>[]) Arrays.copyOf(p, n);
    }

    // ---- method selectors ---------------------------------------------------------------------------------------------------

    /** Whether the row for the selected old method says the new one no longer makes the call the injector hooks ({@code gone=}). */
    private static boolean hooksGoneCall(AnnotationNode a, String selector, List<String> hosts, HostIndex idx) {
        AnnotationNode point = singleAt(a);
        String target = point == null ? null : string(point, "target");
        Matcher m = SELECTOR.matcher(selector);
        if (target == null || !m.matches() || m.group(3) == null) return false;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        for (String owner : owners) {
            TargetRemap.Entry re = TargetRemap.method(owner, m.group(2), m.group(3), idx.allSupers(owner));
            if (re != null && re.lacksCall(target)) return true;
        }
        return false;
    }

    private static Outcome selectorOutcome(AnnotationNode a, MethodNode handler, String text, String hint, List<String> hosts, HostIndex idx, boolean movedIntoHost) {
        Matcher m = SELECTOR.matcher(text);
        if (!m.matches()) return Outcome.KEEP;
        String ownerPart = m.group(1);
        String name = m.group(2);
        String desc = m.group(3);
        if (desc != null && desc.indexOf(')') < 0) return Outcome.KEEP;
        List<String> owners = ownerPart != null ? List.of(ownerPart.substring(1, ownerPart.length() - 1)) : hosts;
        // a compiler-named method (lambda$new$5) keeps its selector, unless a table row names its 1.21.1 counterpart for the handler's arguments
        if (unmappedOrSynthetic(name) && !movedIntoHost && !syntheticRow(owners, name, desc != null ? desc : hint != null ? hint : capturedVoidDesc(handler), idx)) return goneLambda(owners, name, desc != null ? desc : hint, idx);
        List<Outcome> outs = new ArrayList<>();
        for (String owner : owners) {
            HostIndex.Lookup lk = idx.hasClass(owner) ? idx.methods(owner, TargetRemap.renamed(owner, name, idx.allSupers(owner))) : null;
            if (lk == null) {
                // an owner the index lacks is a class 1.21.1 no longer has only when it is a Minecraft class
                outs.add(ownerPart != null && owner.startsWith("net/minecraft/") ? Outcome.dead("class " + owner.replace('/', '.') + " does not exist in 1.21.1").at(owner + "." + name) : Outcome.KEEP);
            } else {
                outs.add(one(idx, a.desc, handler, owner, ownerPart, name, desc, hint, lk, a));
            }
        }
        return combine(outs);
    }

    /**
     * A compiler-named method keeps its selector either way (another mixin may supply it, and nothing says where its work went), but when every target class is
     * known and none declares it, the injection applies nowhere, and the report says so: Mixin itself is silent unless the mod asks for a count. A name whose
     * descriptor is not known counts as there when any method has it. Lambdas are numbered anew per version: one that is there may still be another one.
     */
    private static Outcome goneLambda(List<String> owners, String name, String desc, HostIndex idx) {
        if (!name.startsWith("lambda$") || owners.isEmpty()) return Outcome.KEEP;
        for (String owner : owners) {
            HostIndex.Lookup lk = idx.hasClass(owner) ? idx.methods(owner, name) : null;
            if (lk == null || (desc == null ? !lk.declared().isEmpty() : lk.declared().contains(desc))) return Outcome.KEEP;
        }
        return Outcome.silent(owners.get(0).replace('/', '.') + " has no method " + name + (desc == null ? "" : desc) + " (a lambda of the old version)")
                .at(owners.get(0) + "." + name + (desc == null ? "" : desc));
    }

    private static final Pattern UNMAPPED = Pattern.compile("^(m|f)_\\d+_$|^(method|field)_\\d+$|^func_\\d+_\\w+$");

    /** Names the proof does not judge: synthetic members of vanilla, and SRG or intermediary names that no table moved (a name that is not Mojang's proves nothing). */
    private static boolean syntheticRow(List<String> owners, String name, String oldDesc, HostIndex idx) {
        if (oldDesc == null || !name.startsWith("lambda$")) return false;
        for (String owner : owners) if (idx.hasClass(owner) && TargetRemap.method(owner, name, oldDesc, idx.allSupers(owner)) != null) return true;
        return false;
    }

    private static boolean unmappedOrSynthetic(String name) {
        return name.startsWith("lambda$") || name.startsWith("access$") || UNMAPPED.matcher(name).matches();
    }

    private static Outcome combine(List<Outcome> outs) {
        List<Outcome> alive = new ArrayList<>();
        for (Outcome o : outs) if (o.kind != Kind.DEAD) alive.add(o);
        if (alive.isEmpty()) return outs.get(0);
        if (alive.size() == 1) return alive.get(0);
        Outcome first = alive.get(0);
        for (Outcome o : alive) if (o.kind != first.kind || o.kind == Kind.REPAIR && !(o.selector.equals(first.selector) && o.inserts.equals(first.inserts))) return Outcome.KEEP;
        return first;
    }


    private static Outcome one(HostIndex idx, String injector, MethodNode handler, String owner, String ownerPart, String name, String desc, String hint, HostIndex.Lookup lk, AnnotationNode a) {
        // a constructor 1.21.1 no longer has, whose work point the layer puts back as a method with the same descriptor (K rows of mixin-targets.tsv)
        if ("<init>".equals(name) && INJECT.equals(injector)) {
            String old = desc != null ? desc : hint != null ? hint : capturedVoidDesc(handler);
            String moved = TargetRemap.movedConstructor(owner, old);
            if (moved == null && desc != null && namesAnUnknownClass(idx, desc)) {
                // a selector left in another mapping's names (<init>(Lnet/minecraft/nbt/NbtCompound;)V): the handler's own types were translated
                old = capturedVoidDesc(handler);
                moved = TargetRemap.movedConstructor(owner, old);
            }
            if (moved != null && (lk.gone() || !lk.declared().contains(old))) return Outcome.repair((ownerPart == null ? "" : ownerPart) + moved + old, List.of());
        }
        Outcome o = oneInner(idx, injector, handler, owner, ownerPart, name, desc, hint, lk, a);
        // a renamed target is reachable only through its table remap (any other repair would keep the old name)
        String renamed = TargetRemap.renamed(owner, name, idx.allSupers(owner));
        if (!renamed.equals(name) && o.kind != Kind.DEAD && o.kind != Kind.REMAP) {
            // a pure rename (same descriptor, the proof found the method under its new name): the selector takes the new name; anything else needs an M row
            String prefix = ownerPart == null ? "" : ownerPart;
            // a rename that also inverted or retyped the value (1.17 ChunkMap.noPlayersCloseForSpawning is 1.18's anyPlayerCloseEnoughForSpawning): the
            // M row of the old name converts what the handler reads and sets, through a wrapper
            String od = desc != null ? desc : hint != null ? hint : TargetRemap.uniqueOldDescriptor(owner, name, List.of(), idx.allSupers(owner));
            TargetRemap.Entry vr = od == null || !(INJECT.equals(injector) || MODIFY_RETURN.equals(injector)) ? null
                    : TargetRemap.method(owner, name, od, idx.allSupers(owner));
            if (vr != null && (vr.valueAdapted() || vr.voidCancel() != null) && lk.declared().contains(vr.newDesc()))
                return Outcome.remap(prefix + renamed + vr.newDesc(), vr);
            // already pinned to an overload of the new name by its row
            if (o.kind == Kind.REPAIR && o.selector.startsWith(prefix + renamed + "(")) return o;
            if (o.kind == Kind.EXACT || o.kind == Kind.KEEP) o = Outcome.repair(prefix + renamed + (desc == null ? "" : desc), List.of());
            else if (o.kind == Kind.REPAIR && o.selector.startsWith(prefix + name)) o = Outcome.repair(prefix + renamed + o.selector.substring((prefix + name).length()), o.inserts);
            else o = Outcome.dead("method " + name + " was renamed to " + renamed + " in 1.21.1 and no table row rebuilds its old parameters");
        }
        return o.kind == Kind.DEAD ? o.at(owner + "." + name + (desc != null ? desc : hint != null ? hint : "")) : o;
    }

    private static boolean namesAnUnknownClass(HostIndex idx, String desc) {
        for (Type t : Type.getArgumentTypes(desc)) {
            Type e = t.getSort() == Type.ARRAY ? t.getElementType() : t;
            if (e.getSort() == Type.OBJECT && e.getInternalName().startsWith("net/minecraft/") && !idx.hasClass(e.getInternalName())) return true;
        }
        return false;
    }

    /** The descriptor of a void method taking the parameters an @Inject handler captures (those before its callback), or null without a callback. */
    /**
     * Whether a value handler {@code (value, captured parameters...)} of the old method {@code old} fits the method {@code now} unchanged: the same value,
     * and what it captures are the first parameters of both.
     */
    static boolean keepsCaptured(MethodNode handler, String old, String now) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        Type[] before = Type.getArgumentTypes(old);
        Type[] after = Type.getArgumentTypes(now);
        if (ha.length < 2 || !Type.getReturnType(old).equals(Type.getReturnType(now)) || !Type.getReturnType(handler.desc).equals(Type.getReturnType(now))) return false;
        if (ha.length - 1 > Math.min(before.length, after.length)) return false;
        for (int i = 1; i < ha.length; i++) if (!ha[i].equals(before[i - 1]) || !ha[i].equals(after[i - 1])) return false;
        return true;
    }

    private static String capturedVoidDesc(MethodNode handler) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int cb = HandlerResigner.callbackIndex(ha);
        if (cb < 0) return null;
        return Type.getMethodDescriptor(Type.VOID_TYPE, Arrays.copyOfRange(ha, 0, cb));
    }

    /**
     * An {@code @Inject} into a method 1.21.1 removed, whose table row (M with {@code name=}) names the new method that does its work: 1.16's
     * {@code GlStateManager._drawArrays} (every buffer draw of 1.16) is 1.21.1's {@code _drawElements}. A row whose new method returns void and that gives
     * the old return type takes a {@code CallbackInfoReturnable} handler, as for a target that kept its name. Null when no such row fits the handler.
     */
    private static Outcome renamedByRow(HostIndex idx, MethodNode handler, String owner, String prefix, String name, String old, AnnotationNode a) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int cb = HandlerResigner.callbackIndex(ha);
        if (cb < 0) return null;
        List<Type> captured = new ArrayList<>(Arrays.asList(ha).subList(0, cb));
        boolean voidCb = ha[cb].getInternalName().endsWith("CallbackInfo");
        String o = old != null ? old : TargetRemap.uniqueOldDescriptor(owner, name, captured, idx.allSupers(owner));
        if (o == null) return null;
        TargetRemap.Entry re = TargetRemap.method(owner, name, o, idx.allSupers(owner));
        if (re == null || re.newName() == null || hasLocalsCapture(a) && !re.keepsLocals()) return null;
        HostIndex.Lookup at = idx.methods(owner, re.newName());
        if (at == null) return null;
        // the new method is only inherited: an injection at its edges gets the override that calls it, as in inheritedByRow
        String from = !at.declared().contains(re.newDesc()) && at.chain().contains(re.newDesc()) && atEdges(a) && !hasLocalsCapture(a)
                ? idx.overridableFrom(owner, re.newName(), re.newDesc()) : null;
        if (!at.declared().contains(re.newDesc()) && from == null || !isPrefix(captured, Arrays.asList(Type.getArgumentTypes(o)))
                || !(re.returnConverted() ? !voidCb && Type.getReturnType(re.newDesc()).getSort() == Type.VOID : callbackFits(voidCb, re.newDesc()))
                || captured.size() > re.argMap().size()) return null;
        if (from != null) INHERITED_OVERRIDES.put(a, owner + "." + re.newName() + re.newDesc() + "\t" + from);
        return Outcome.remap(prefix + re.newName() + re.newDesc(), re);
    }

    /**
     * An {@code @Inject} at the edges of an old signature that an M row (no {@code name=}) retypes, into a class that only inherits the new one: the
     * injection follows the row (its wrapper handler rebuilds the old arguments and return value) and the class gets the override that calls the inherited
     * method ({@link #INHERITED_OVERRIDES}). Null when no row fits the handler, the new method is not inherited there, or it cannot be overridden.
     */
    private static Outcome inheritedByRow(HostIndex idx, MethodNode handler, String owner, String prefix, String name, String old, HostIndex.Lookup lk,
            AnnotationNode a) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int cb = HandlerResigner.callbackIndex(ha);
        if (cb < 0 || hasLocalsCapture(a)) return null;
        List<Type> captured = new ArrayList<>(Arrays.asList(ha).subList(0, cb));
        boolean voidCb = ha[cb].getInternalName().endsWith("CallbackInfo");
        TargetRemap.Entry re = TargetRemap.method(owner, name, old, idx.allSupers(owner));
        if (re == null) re = bridgedOverride(idx, old, lk.chain());
        if (re == null || re.newName() != null || !lk.chain().contains(re.newDesc()) || !isPrefix(captured, Arrays.asList(Type.getArgumentTypes(old)))
                || captured.size() > re.argMap().size()
                || !(re.returnConverted() ? !voidCb && Type.getReturnType(re.newDesc()).getSort() == Type.VOID : callbackFits(voidCb, re.newDesc()))) return null;
        String from = idx.overridableFrom(owner, name, re.newDesc());
        if (from == null) return null;
        INHERITED_OVERRIDES.put(a, owner + "." + name + re.newDesc() + "\t" + from);
        return Outcome.remap(prefix + name + re.newDesc(), re);
    }

    /**
     * The entry for an old override with narrower parameters ({@code MobRenderer.render(Mob, ..)}) of a method the class only inherits now
     * ({@code LivingEntityRenderer.render(LivingEntity, ..)}): the narrowed ones are cast, as the old override's bridge method did. Of several inherited
     * signatures (a class declares the erased one as a bridge) the one with the narrowest parameters counts; null when none is.
     */
    private static TargetRemap.Entry bridgedOverride(HostIndex idx, String old, List<String> chain) {
        String best = null;
        for (String d : new LinkedHashSet<>(chain)) {
            if (!narrows(idx, old, d)) continue;
            if (best == null || narrows(idx, d, best)) best = d;
            else if (!narrows(idx, best, d)) return null;
        }
        if (best == null) return null;
        Type[] from = Type.getArgumentTypes(best), to = Type.getArgumentTypes(old);
        List<String> map = new ArrayList<>();
        for (int i = 0; i < to.length; i++) map.add(from[i].equals(to[i]) ? String.valueOf(i) : i + TargetRemap.CAST);
        return new TargetRemap.Entry(best, map, "");
    }

    /** Whether {@code narrow} differs from {@code wide} only in parameters that are subclasses of the other's. */
    private static boolean narrows(HostIndex idx, String narrow, String wide) {
        Type[] n = Type.getArgumentTypes(narrow), w = Type.getArgumentTypes(wide);
        if (narrow.equals(wide) || n.length != w.length || !Type.getReturnType(narrow).equals(Type.getReturnType(wide))) return false;
        for (int i = 0; i < n.length; i++) {
            if (!n[i].equals(w[i]) && (n[i].getSort() != Type.OBJECT || w[i].getSort() != Type.OBJECT
                    || !idx.allSupers(n[i].getInternalName()).contains(w[i].getInternalName()))) return false;
        }
        return true;
    }

    private static final String WRAP_METHOD = "Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;";

    /** Whether a {@code @WrapMethod} handler (the method's parameters, then the operation) has the shape of one of the methods; Mixin refuses the class otherwise. */
    private static boolean wrapsAny(MethodNode handler, java.util.Collection<String> declared) {
        String shape = wrappedShape(handler);
        return shape == null || declared.contains(shape);
    }

    /** The descriptor of the method a {@code @WrapMethod} handler wraps; null when its parameters do not say. */
    private static String wrappedShape(MethodNode handler) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int op = 0;
        while (op < ha.length && !ha[op].getDescriptor().equals("Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;")) op++;
        if (op == ha.length || hasParamAnnotations(handler, 0, op)) return null;
        return Type.getMethodDescriptor(Type.getReturnType(handler.desc), Arrays.copyOf(ha, op));
    }

    /**
     * Whether a {@code @ModifyReturnValue} handler takes a prefix of the parameters of {@code old} after the value and reads one that the row rebuilds. One
     * it does not read needs no wrapper: the parameter is dropped from the handler.
     */
    private static boolean readsRebuilt(MethodNode handler, String old, TargetRemap.Entry re) {
        if (re.overwriteOnly() || re.onlyIf() != null || re.instance() || re.newName() != null || !re.oldReturn().isEmpty()
                || !Type.getReturnType(old).equals(Type.getReturnType(re.newDesc()))) return false;
        Type[] ha = Type.getArgumentTypes(handler.desc), was = Type.getArgumentTypes(old);
        if (ha.length < 2 || ha.length - 1 > was.length || re.argMap().size() != was.length || hasParamAnnotations(handler, 0, ha.length)) return false;
        boolean reads = false;
        int slot = ((handler.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1) + ha[0].getSize();
        for (int i = 1; i < ha.length; i++) {
            if (!ha[i].equals(was[i - 1])) return false;
            reads |= re.argMap().get(i - 1).indexOf('@') >= 0 && TargetRemap.readsSlot(handler, slot);
            slot += ha[i].getSize();
        }
        return reads;
    }

    private static Outcome oneInner(HostIndex idx, String injector, MethodNode handler, String owner, String ownerPart, String name, String desc, String hint, HostIndex.Lookup lk, AnnotationNode a) {
        // NeoForge may keep the old overload beside the one the game calls now (HumanoidArmorLayer.renderArmorPiece): an injection there would never run
        String uncalled = TargetRemap.uncalledOverload(owner, name, lk.declared(), idx.allSupers(owner));
        if (uncalled != null && (desc == null ? hint == null || hint.equals(uncalled) : desc.equals(uncalled))) {
            List<String> called = new ArrayList<>(lk.declared());
            called.remove(uncalled);
            // an injector without a callback, into the same method with parameters appended: its handler (sugar included, a value it shares with another
            // hook of the mixin) fits as it is. Any number of them, the row names the overload
            TargetRemap.Entry row = TargetRemap.method(owner, name, uncalled, idx.allSupers(owner));
            String now = row.newDesc();
            if (row.newName() != null) {
                // the work is another method's: one of the same shape takes a hook at its head or returns as it is, the rest is judged as for a removed method
                if (now.equals(uncalled) && atEdges(a)) return Outcome.repair((ownerPart == null ? "" : ownerPart) + row.newName() + now, List.of());
                return oneInner(idx, injector, handler, owner, ownerPart, name, uncalled, hint, new HostIndex.Lookup(List.of(), List.of(), true), a);
            }
            List<ParamAlignment.Insert> ins = INJECT.equals(injector) || WRAP_METHOD.equals(injector) ? null : appended(uncalled, now);
            if (ins != null && !(MODIFY_VARIABLE.equals(injector) && (has(a, "index") || mirrorsType(handler, ins))) && HandlerResigner.localsSurvive(handler, ins))
                return Outcome.repair((ownerPart == null ? "" : ownerPart) + name + now, List.of());
            return oneInner(idx, injector, handler, owner, ownerPart, name, uncalled, hint, new HostIndex.Lookup(called, lk.chain(), lk.chainComplete()), a);
        }
        String prefix = ownerPart == null ? "" : ownerPart;
        String original = prefix + name + (desc == null ? "" : desc);
        if (lk.gone()) {
            // a method 1.21.1 no longer has whose work another one does (a row with name=): the injection follows it there
            Outcome moved = INJECT.equals(injector) ? renamedByRow(idx, handler, owner, prefix, name, desc != null ? desc : hint, a)
                    : movedByTable(idx, injector, handler, a, owner, prefix, name, desc, lk);
            if (moved != null) return moved;
            return Outcome.dead("method " + name + " does not exist in " + owner.replace('/', '.') + " (1.21.1)");
        }
        if (lk.declared().isEmpty()) {
            // above the class stands one this side does not know (NeoForge's BaseMappedRegistry above MappedRegistry): a row with name= is true all the same
            if (!lk.chainComplete() && INJECT.equals(injector)) {
                Outcome moved = renamedByRow(idx, handler, owner, prefix, name, desc != null ? desc : hint, a);
                if (moved != null) return moved;
            }
            // only inherited (Mixin does not inject there) or the chain is unknown. A method the class declared in 1.20.1 and only inherits now (1.19.2
            // Player.getDimensions; 1.21.1 LivingEntity.getDimensions is final) follows a table row naming the one that does its work; without one the
            // injection applies nowhere unless another mixin adds the method there
            if (lk.chainComplete() && !lk.chain().isEmpty()) {
                Outcome moved = INJECT.equals(injector) ? renamedByRow(idx, handler, owner, prefix, name, desc != null ? desc : hint, a) : null;
                if (moved != null) return moved;
                // an @Inject at the method's edges (head, returns) runs the same in an override that only calls the inherited method: the layer adds
                // that override to the class beside the mod's mixin (Mixin1201.inheritedOverrides), where 1.16-1.20 declared the method itself
                String d = desc != null ? desc : hint;
                String from = INJECT.equals(injector) && d != null && lk.chain().contains(d) && atEdges(a) ? idx.overridableFrom(owner, name, d) : null;
                if (from != null && TargetRemap.emulated(owner, name).isEmpty()) {
                    INHERITED_OVERRIDES.put(a, owner + "." + name + d + "\t" + from);
                    return Outcome.KEEP;
                }
                // the same, for an old signature an M row of the same name retypes (1.16 getMobsAt(Biome) -> List is getMobsAt(Holder) ->
                // WeightedRandomList, which 1.21.1's noise generator only inherits): the row's wrapper handler lands in the override of the new one
                Outcome retyped = INJECT.equals(injector) && d != null && !lk.chain().contains(d) && atEdges(a) && TargetRemap.emulated(owner, name).isEmpty()
                        ? inheritedByRow(idx, handler, owner, prefix, name, d, lk, a) : null;
                if (retyped != null) return retyped;
                // a point inside the body (a call): the class gets a copy of the inherited method's 1.21.1 body, made at run time where Mixin reads the
                // class above (LegacyMixinPlugin, inherited bodies), so the body's own calls are there to inject at. Only where an S row placed the point
                // in that body (MOVED_POINT): the loader does not read 1.21.1 bodies, and an old call kept as it is may not be in the new one. A body
                // the copy cannot carry (private members, super calls, lambdas) is refused at run time with a log line
                String fromBody = d != null && lk.chain().contains(d) && MOVED_POINT.containsKey(a) && TargetRemap.emulated(owner, name).isEmpty()
                        ? idx.overridableFrom(owner, name, d) : null;
                if (fromBody != null) {
                    INHERITED_OVERRIDES.put(a, owner + "." + name + d + "\t" + fromBody + "\t" + COPY);
                    return Outcome.KEEP;
                }
                if (TargetRemap.emulated(owner, name).isEmpty())
                    return Outcome.silent(owner.replace('/', '.') + " only inherits " + name + " (Mixin injects only into methods a class declares"
                            + (d == null || !lk.chain().contains(d) ? "" : idx.overridableFrom(owner, name, d) == null
                                    ? "; the inherited one is final, static or not visible there, so the class cannot declare it"
                                    : INJECT.equals(injector) ? "; the point lies inside the body and no row places it in the inherited 1.21.1 body"
                                    : "; a call or constant inside the body, which no row places in the inherited 1.21.1 body")
                            + ")").at(owner + "." + name + (desc != null ? desc : hint != null ? hint : ""));
            }
            return Outcome.KEEP;
        }
        if (WRAP_METHOD.equals(injector) && !wrapsAny(handler, lk.declared())) {
            // the shape an M row gives the 1.21.1 parameters of: a wrapper of the new shape runs the handler with the old ones (TargetRemap.wrapMethod)
            String shape = wrappedShape(handler);
            TargetRemap.Entry re = shape == null ? null : TargetRemap.method(owner, name, shape, idx.allSupers(owner));
            if (re != null && lk.declared().contains(re.newDesc()) && TargetRemap.wrapsMethod(re, shape))
                return Outcome.remap(prefix + TargetRemap.renamed(owner, name, idx.allSupers(owner)) + re.newDesc(), re);
            return Outcome.dead("the parameters or the value of " + name + " changed in 1.21.1 and the method wrapper " + handler.name + " takes the old ones");
        }
        // a static target needs a static handler; an instance target takes either
        List<String> decl = new ArrayList<>();
        for (String d : lk.declared()) if (!Boolean.TRUE.equals(idx.isStatic(owner, name, d)) || (handler.access & Opcodes.ACC_STATIC) != 0) decl.add(d);
        // a target whose descriptor 1.21.1 kept but whose argument now holds other things (RenderBuffers.put's map of BufferBuilders is one of their
        // memory): an M row flagged adapt hands the handler an adapted argument through a wrapper
        if (INJECT.equals(injector)) {
            String same = desc != null ? desc : lk.declared().size() == 1 ? lk.declared().get(0) : null;
            TargetRemap.Entry re = same == null || !lk.declared().contains(same) ? null : TargetRemap.method(owner, name, same, idx.allSupers(owner));
            if (re != null && re.adapt() && re.newDesc().equals(same)) return Outcome.remap(prefix + TargetRemap.renamed(owner, name, idx.allSupers(owner)) + same, re);
        }
        // the same for a method wrapper whose row only narrows when the handler runs (Screen.renderDirtBackground over a world)
        if (WRAP_METHOD.equals(injector)) {
            String shape = wrappedShape(handler);
            TargetRemap.Entry re = shape == null || !lk.declared().contains(shape) ? null : TargetRemap.method(owner, name, shape, idx.allSupers(owner));
            if (re != null && re.adapt() && re.newDesc().equals(shape) && TargetRemap.wrapsMethod(re, shape))
                return Outcome.remap(prefix + TargetRemap.renamed(owner, name, idx.allSupers(owner)) + shape, re);
        }
        // (a point an S row moved to where the body holds other locals: a handler that captures them needs the wrapper below, whatever the selector says)
        if (desc != null && lk.declared().contains(desc) && !(INJECT.equals(injector) && hasLocalsCapture(a) && TargetRemap.capturesMoved(a))) return Outcome.EXACT;
        boolean inject = INJECT.equals(injector);
        if (inject && desc == null && lk.declared().size() > 1) {
            // a name-only @Inject into a method the host overloads (the 1.19.2 LootTables.apply(json, resources, profiler) the loot stand-in keeps beside
            // 1.20.1's apply(collected)): Mixin takes the first overload, and a handler that captures the target's arguments then fails "Invalid
            // descriptor". A callback takes all target arguments or none, so the arguments before its CallbackInfo name the one overload meant
            String fit = overloadOfCallback(handler, lk.declared());
            if (fit != null) return Outcome.repair(prefix + name + fit, List.of());
        }
        if (MODIFY_RETURN.equals(injector)) {
            // a target whose return type changed (double -> Vec3): the table's value adapter wraps the handler
            String o = desc != null ? desc : hint != null ? hint : TargetRemap.uniqueOldDescriptor(owner, name, List.of(), idx.allSupers(owner));
            TargetRemap.Entry re = o == null ? null : TargetRemap.method(owner, name, o, idx.allSupers(owner));
            if (re != null && re.valueAdapted() && lk.declared().contains(re.newDesc()))
                return Outcome.remap(prefix + TargetRemap.renamed(owner, name, idx.allSupers(owner)) + re.newDesc(), re);
            // the value is the same, and the handler reads an old parameter 1.21.1 reshaped: a wrapper rebuilds it from the row, as a @Redirect's does
            if (re != null && readsRebuilt(handler, o, re) && lk.declared().contains(re.newDesc()) && !lk.declared().contains(o))
                return Outcome.remap(prefix + name + re.newDesc(), re.capturing(1));
            // the value is the same and the handler reads only leading parameters 1.21.1 kept in place (the enchantment list's level and stack): it fits as it is
            if (re != null && lk.declared().contains(re.newDesc()) && !lk.declared().contains(o) && keepsCaptured(handler, o, re.newDesc()))
                return Outcome.repair(prefix + TargetRemap.renamed(owner, name, idx.allSupers(owner)) + re.newDesc(), List.of());
        }
        if (!inject) {
            // a name-only selector of a method 1.21.1 overloads: the translated jar has no refmap, so Mixin would take the first overload; the refmap's
            // descriptor, when 1.21.1 declares it, pins the one the mod meant (1.20 added LootTable.getRandomItemsRaw(LootParams, ..) beside (LootContext, ..))
            if (desc == null) {
                // a @Redirect or @WrapOperation handler that also captures the target's old parameters is refused by 1.21.1's (Valkyrien Skies' block damage in
                // renderLevel); one that takes the call's values alone fits as it is
                String o = hint != null ? hint : TargetRemap.uniqueOldDescriptor(owner, name, List.of(), idx.allSupers(owner));
                // a selector of a renamed method (an R row: Forge 36's renderModelSmooth is tesselateWithAO): the M rows are keyed by the new name
                String row = name;
                if (o == null) {
                    row = TargetRemap.renamed(owner, name, idx.allSupers(owner));
                    if (!row.equals(name)) o = TargetRemap.uniqueOldDescriptor(owner, row, List.of(), idx.allSupers(owner));
                }
                boolean variable = MODIFY_VARIABLE.equals(injector) && Type.getArgumentTypes(handler.desc).length > 1;
                if ((REDIRECT.equals(injector) || WRAP_OPERATION.equals(injector) || variable) && o != null && !lk.declared().contains(o)) {
                    Outcome moved = movedByTable(idx, injector, handler, a, owner, prefix, row, o, lk);
                    // one that takes the call's values alone needs no wrapper, but Mixin takes the first of several overloads (NeoForge's delegating
                    // tesselateWithAO): the row names the one
                    if (moved != null && (moved.entry() != null ? moved.entry().capture() >= 0 : lk.declared().size() > 1)) return moved;
                }
                if (hint != null && lk.declared().size() > 1 && lk.declared().contains(hint)) return Outcome.repair(prefix + name + hint, List.of());
                // no refmap entry either (a Forge method, remap=false): a @ModifyConstant handler takes the target's leading parameters after the value, and
                // the one overload they fit is the one the mod meant (a put-back 1.20.1 method beside 1.21.1's: Forge's Sheep.onSheared(.., fortune) and
                // IShearable.onSheared(..))
                String fit = MODIFY_CONSTANT.equals(injector) && lk.declared().size() > 1 ? overloadOfCaptured(handler, lk.declared()) : null;
                return fit != null ? Outcome.repair(prefix + name + fit, List.of()) : Outcome.EXACT;
            }
            List<String> c = additions(desc, decl);
            if (c.size() != 1) {
                Outcome moved = movedByTable(idx, injector, handler, a, owner, prefix, name, desc, lk);
                if (moved != null) return moved;
                // a @ModifyConstant / @ModifyVariable(argsOnly) that captures no target parameter, or a prefix 1.21.1 kept, never sees the changed ones:
                // it follows the one overload with that prefix and the old return type (BannerDuplicateRecipe.matches(CraftingContainer, Level) ->
                // matches(CraftingInput, Level))
                String kept = keptPrefixOverload(injector, handler, a, desc, decl, idx::allSupers);
                if (kept != null) return Outcome.repair(prefix + name + kept, List.of());
                String widened = widenedOverload(injector, handler, desc, decl, idx::allSupers);
                if (widened != null) return Outcome.repair(prefix + name + widened, List.of());
                String drawn = seesNoGraphics(handler) ? graphicsOverload(desc, decl, Type.getReturnType(desc).getSort() == Type.VOID) : null;
                if (drawn != null) return Outcome.repair(prefix + name + drawn, List.of());
                return Outcome.dead("signature of " + name + desc + " changed in 1.21.1 and no overload is the old one with parameters added");
            }
            List<ParamAlignment.Insert> ins = ParamAlignment.pureInsertions(desc, c.get(0));
            if (MODIFY_VARIABLE.equals(injector) && (has(a, "index") || mirrorsType(handler, ins))) return Outcome.dead("signature of " + name + desc + " changed (added parameter) and the local variable selection would move");
            if (!HandlerResigner.localsSurvive(handler, ins)) return Outcome.dead("signature of " + name + desc + " changed (added parameter) and a @Local capture would select another variable");
            return Outcome.repair(prefix + name + c.get(0), List.of());
        }
        // @Inject: the handler is (captured target parameters..., CallbackInfo[Returnable], captured locals / sugar...)
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int cb = HandlerResigner.callbackIndex(ha);
        if (cb < 0) return Outcome.KEEP;
        boolean localsCapture = hasLocalsCapture(a);
        List<Type> captured = new ArrayList<>(Arrays.asList(ha).subList(0, cb));
        boolean voidCb = ha[cb].getInternalName().endsWith("CallbackInfo");
        String old = desc != null ? desc : hint;
        // a name-only selector without a refmap: the table may know the one old signature the handler's parameters belong to
        // a handler capturing locals takes the table's row only when the row says the new body kept the old locals (Entry.keepsLocals)
        String remapOld = old;
        // a refmap descriptor 1.21.1 does not declare and no row names (it still holds a type of an earlier version whose stand-in the handler
        // takes: 1.19.2 GameEvent$Message in a refmap of a mixin that moved to 1.21.1's VibrationSystem$Listener): the handler's parameters decide, as without a refmap
        boolean staleHint = desc == null && old != null && !lk.declared().contains(old) && TargetRemap.method(owner, name, old, idx.allSupers(owner)) == null;
        if ((old == null || staleHint) && !captured.isEmpty() && !lk.declared().isEmpty() && lk.declared().stream().noneMatch(d -> captured.equals(Arrays.asList(Type.getArgumentTypes(d))) && callbackFits(voidCb, d))) {
            String unique = TargetRemap.uniqueOldDescriptor(owner, name, captured, idx.allSupers(owner));
            // the row of another version's method (1.16's void MapItemSavedData.load(tag) for a hook of 1.18.2's static one that answers the map)
            if (unique != null && !callbackFits(voidCb, unique)) unique = null;
            if (unique != null || !staleHint) {
                if (!localsCapture) old = unique;
                remapOld = unique;
            }
        }
        // no refmap, no captured parameter: the callback's old return type names the one old method, where every overload 1.21.1 has returns another type
        if (old == null && captured.isEmpty() && !voidCb && !localsCapture && !lk.declared().isEmpty()) {
            String returned = callbackReturnType(handler, cb);
            if (returned != null && lk.declared().stream().allMatch(d -> !callbackFits(false, d) || returnConflicts(idx, returned, Type.getReturnType(d)))) {
                String unique = TargetRemap.uniqueOldDescriptor(owner, name, captured, idx.allSupers(owner));
                if (unique != null && Type.getReturnType(unique).getSort() == Type.OBJECT && Type.getReturnType(unique).getInternalName().equals(returned)) old = remapOld = unique;
            }
        }
        if (remapOld != null) {
            // a vanilla method whose parameters 1.21.1 reordered or removed: the table gives the new descriptor and the sources of the old arguments
            AnnotationNode point = singleAt(a);
            List<TargetRemap.Entry> heads = point != null && "HEAD".equals(string(point, "value")) ? TargetRemap.methodsAtHead(owner, name, remapOld, idx.allSupers(owner)) : List.of();
            TargetRemap.Entry re = heads.isEmpty() ? null : heads.get(0);
            if (re == null) re = TargetRemap.method(owner, name, remapOld, idx.allSupers(owner));
            if (re != null && !re.holdsFor(idx.source())) re = null;
            // the method kept its signature, but an S row moved the point to where its body holds other locals: a wrapper hands the old ones on
            if (re == null && localsCapture && TargetRemap.capturesMoved(a) && lk.declared().contains(remapOld)) {
                List<String> same = new ArrayList<>();
                for (int i = 0; i < Type.getArgumentTypes(remapOld).length; i++) same.add(Integer.toString(i));
                re = new TargetRemap.Entry(remapOld, same, "", List.of("locals"));
            }
            // a row that also renames the target (name=) is proved against the new name's overloads
            HostIndex.Lookup at = re != null && re.newName() != null ? idx.methods(owner, re.newName()) : lk;
            // captured locals the handler never reads need not exist in the new body: it captures none, and the row applies as to any other handler
            // (also where the row keeps locals: a list no Y row knows would be refused)
            if (localsCapture && re != null && !LOCALS_CHECKED.containsKey(a) && at.declared().contains(re.newDesc())
                    && dropUnreadCaptures(handler, a, cb + 1)) localsCapture = false;
            // the handler's parameters take a stand-in where the selector keeps the old class name (HostIndex.classOf)
            if (re != null && (!localsCapture || re.keepsLocals()) && at.declared().contains(re.newDesc()) && (isPrefix(captured, Arrays.asList(Type.getArgumentTypes(remapOld))) || isPrefix(captured, standIns(Type.getArgumentTypes(remapOld), idx)))
                    && (re.returnConverted() ? !voidCb && Type.getReturnType(re.newDesc()).getSort() == Type.VOID
                            : callbackFits(voidCb, re.newDesc()) || voidCb && (re.voidCancel() != null || re.cancelHook() != null) && re.oldReturn().isEmpty())
                    && captured.size() <= re.argMap().size()) {
                // one annotation for several methods stays on the handler: one that takes nothing of the target needs no wrapper, only the selector
                List<Object> named = stringList(a, "method");
                if (named != null && named.size() > 1 && captured.isEmpty() && !localsCapture && re.flags().isEmpty() && re.oldReturn().isEmpty() && heads.isEmpty()
                        && callbackFits(voidCb, re.newDesc()) && TargetRemap.sugarOnly(handler, cb, ha.length))
                    return Outcome.repair(prefix + TargetRemap.renamed(owner, name, idx.allSupers(owner)) + re.newDesc(), List.of());
                if (heads.size() > 1 && re == heads.get(0)) EXTRA_HEADS.put(a, heads.subList(1, heads.size()));
                return Outcome.remap(prefix + (re.newName() != null ? re.newName() : TargetRemap.renamed(owner, name, idx.allSupers(owner))) + re.newDesc(), re);
            }
        }
        if (old == null && !voidCb && !localsCapture) {
            // a name-only selector: the handler's CallbackInfoReturnable<T> still names the 1.20.1 return type; a 1.21.1 target that returns an unrelated
            // type (Forge's PathPackResources, now a Pack.ResourcesSupplier) would make the handler's cast of getReturnValue() fail inside the target
            String oldRet = callbackReturnType(handler, cb);
            List<String> fitting = new ArrayList<>();
            for (String d : decl) if (callbackFits(voidCb, d) && !returnConflicts(idx, oldRet, Type.getReturnType(d))) fitting.add(d);
            if (oldRet != null && !decl.isEmpty() && fitting.isEmpty())
                return Outcome.dead("return type of " + name + " changed in 1.21.1 (the handler reads " + oldRet.replace('/', '.') + ", the method now returns "
                        + Type.getReturnType(decl.get(0)).getClassName() + ")");
        }
        if (old == null) {
            if (captured.isEmpty()) return Outcome.EXACT;
            for (String d : decl) if (callbackFits(voidCb, d) && takes(idx, handler, captured, Type.getArgumentTypes(d))) {
                // Mixin takes all target parameters or none: a prefix is no valid handler. A name-only selector that 1.21.1 made ambiguous (a new overload,
                // ClientLevel.playLocalSound(Entity, SoundEvent, ...) next to the old (double, double, double, ...)) would hit the overload the handler does not
                // fit and fail the whole class: pin the one overload the handler captures.
                List<String> fitting = new ArrayList<>();
                for (String e : decl) if (callbackFits(voidCb, e) && takes(idx, handler, captured, Type.getArgumentTypes(e))) fitting.add(e);
                return decl.size() > 1 && fitting.size() == 1 ? finish(original, prefix + name + d, List.of()) : Outcome.EXACT;
            }
            List<String> cands = new ArrayList<>();
            List<ParamAlignment.Insert> ins = null;
            for (String d : decl) {
                if (!callbackFits(voidCb, d)) continue;
                List<Type> na = Arrays.asList(Type.getArgumentTypes(d));
                if (na.size() <= captured.size()) continue;
                List<ParamAlignment.Insert> i = ParamAlignment.insertions(captured, na);
                if (i == null || i.isEmpty() || i.size() > ParamAlignment.MAX_INSERTED) continue;
                cands.add(d);
                ins = i;
            }
            if (cands.isEmpty() && !localsCapture) {
                // a name-only selector into a 1.19.2 GUI method that now takes a GuiGraphics where the handler captures a PoseStack (AbstractWidget.renderButton,
                // ChatComponent.render, which also gained parameters): as with a full descriptor, the handler gets the graphics object's pose stack
                String graphics = null;
                List<String> args = null;
                for (String d : decl) {
                    if (!callbackFits(voidCb, d)) continue;
                    List<String> aligned = graphicsAlignment(captured, Type.getArgumentTypes(d));
                    if (aligned == null) continue;
                    if (graphics != null) {
                        graphics = null;
                        break;
                    }
                    graphics = d;
                    args = aligned;
                }
                if (graphics != null) return Outcome.remap(prefix + name + graphics, new TargetRemap.Entry(graphics, args, "", List.of("graphics")));
            }
            if (cands.size() != 1) return localsCapture ? Outcome.KEEP : Outcome.dead("no overload of " + name + " takes the handler's parameters " + paramText(captured) + " (the 1.21.1 signature differs and the change is not an added parameter)");
            return finish(original, decl.size() > 1 ? prefix + name + cands.get(0) : original, leading(ins, captured.size()));
        }
        // the old signature is known (descriptor in the annotation, or from the refmap)
        Type[] oldArgs = Type.getArgumentTypes(old);
        if (desc == null && lk.declared().contains(old)) {
            // a name-only selector takes the first method of that name: where 1.21.1 declares several, the refmap's descriptor pins the one meant
            // (the translated jar has no refmap)
            return lk.declared().size() > 1 ? Outcome.repair(prefix + name + old, List.of()) : Outcome.EXACT;
        }
        if (!isPrefix(captured, Arrays.asList(oldArgs))) {
            // the refmap names a type the handler's own parameters were moved from (TextureAtlasSprite.Info): a constructor no overload of which takes what the
            // handler takes cannot be hooked, and Mixin would leave out the whole class for it
            boolean fits = localsCapture || captured.isEmpty() || !"<init>".equals(name) || !INJECT.equals(injector);
            for (String d : lk.declared()) fits |= isPrefix(captured, Arrays.asList(Type.getArgumentTypes(d)));
            return fits ? Outcome.KEEP : Outcome.dead("no constructor of " + owner.replace('/', '.') + " takes the handler's parameters " + paramText(captured)
                    + " (1.21.1 builds it from other values)");
        }
        Type oldReturn = Type.getReturnType(old);
        if (captured.isEmpty()) {
            if (desc == null) return Outcome.EXACT;
            // a handler that captures nothing follows the one overload with the same return type (it never sees the parameters), e.g. a wider refactor
            List<String> only = new ArrayList<>();
            for (String d : decl) if (Type.getReturnType(d).equals(oldReturn) && callbackFits(voidCb, d)) only.add(d);
            if (only.size() != 1) return localsCapture ? Outcome.KEEP : Outcome.dead("signature of " + name + desc + " changed in 1.21.1 and no single overload keeps its return type");
            return finish(original, prefix + name + only.get(0), List.of());
        }
        List<String> c = new ArrayList<>();
        for (String d : additions(old, decl)) if (callbackFits(voidCb, d)) c.add(d);
        if (c.size() != 1) {
            // a handler capturing locals moves only to a point a table row checked against 1.21.1's locals (scopedInject)
            boolean localsChecked = localsCapture && LOCALS_CHECKED.containsKey(a);
            if (localsCapture && !localsChecked) return Outcome.KEEP;
            // the same parameters, some of them now a subclass of the old type (FriendlyByteBuf -> RegistryFriendlyByteBuf): the old handler takes the new arguments
            String narrowed = narrowedOverload(idx, old, decl, voidCb);
            if (narrowed != null) {
                List<String> identity = new ArrayList<>();
                for (int i = 0; i < oldArgs.length; i++) identity.add(Integer.toString(i));
                return Outcome.remap(prefix + name + narrowed, new TargetRemap.Entry(narrowed, identity, "", List.of("narrowed")));
            }
            // 1.19.2's GUI methods drew with a PoseStack where 1.20.1+ hands a GuiGraphics (BossHealthOverlay.render, Screen.render...): the old handler
            // gets the graphics object's pose stack, bound as the current graphics so the mod's legacy GUI calls draw into it
            String graphics = graphicsOverload(old, decl, voidCb);
            if (graphics != null) {
                Type[] na = Type.getArgumentTypes(graphics);
                List<String> args = new ArrayList<>();
                for (int i = 0; i < oldArgs.length; i++) args.add(na[i].equals(oldArgs[i]) ? Integer.toString(i) : POSE_OF + "@" + i);
                return Outcome.remap(prefix + name + graphics, new TargetRemap.Entry(graphics, args, "", localsChecked ? List.of("graphics", "locals") : List.of("graphics")));
            }
            return Outcome.dead("signature of " + name + old + " changed in 1.21.1 and is not the old one with parameters added");
        }
        List<ParamAlignment.Insert> needed = leading(ParamAlignment.pureInsertions(old, c.get(0)), captured.size());
        return finish(original, desc != null || decl.size() > 1 ? prefix + name + c.get(0) : original, needed);
    }

    private static final String MODIFY_CONSTANT = "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;";

    /** The one declared overload whose parameters begin with those a value handler ({@code (value, target parameters..)}) captures, or null. */
    /**
     * The overload of a name-only {@code @Inject}: the one whose arguments are exactly the handler's arguments before its {@code CallbackInfo}; null when
     * the handler captures none (any overload fits) or more than one fits.
     */
    static String overloadOfCallback(MethodNode handler, List<String> declared) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int ci = -1;
        for (int i = 0; i < ha.length && ci < 0; i++) {
            String n = ha[i].getSort() == Type.OBJECT ? ha[i].getInternalName() : "";
            if (n.equals("org/spongepowered/asm/mixin/injection/callback/CallbackInfo")
                    || n.equals("org/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable")) ci = i;
        }
        if (ci <= 0) return null;
        List<Type> captured = Arrays.asList(ha).subList(0, ci);
        String found = null;
        for (String d : declared) {
            if (!Arrays.asList(Type.getArgumentTypes(d)).equals(captured)) continue;
            if (found != null) return null;
            found = d;
        }
        return found;
    }

    static String overloadOfCaptured(MethodNode handler, List<String> declared) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        if (ha.length < 2) return null;
        List<Type> captured = Arrays.asList(ha).subList(1, ha.length);
        String found = null;
        for (String d : declared) {
            Type[] da = Type.getArgumentTypes(d);
            if (da.length < captured.size() || !Arrays.asList(da).subList(0, captured.size()).equals(captured)) continue;
            if (found != null) return null;
            found = d;
        }
        return found;
    }
    private static final String MODIFY_ARGS = "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;";
    private static final String MODIFY_EXPRESSION = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";
    private static final String WRAP_OPERATION = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;";

    /**
     * An injector without a callback ({@code @Redirect}, {@code @ModifyConstant}, {@code @ModifyArg}, MixinExtras' value and operation wrappers) into a vanilla
     * method whose parameters 1.21.1 reshaped (an M row of mixin-targets.tsv): it acts inside the body and never sees the target's parameters, so when the
     * handler takes only what its injection point hands it (no captured target arguments, no sugar) the selector just takes the new descriptor; the
     * injection point is proven as for any other injector (and, as all injectors of a translated mixin, applies where it still exists: require 0).
     * A {@code @ModifyVariable} at HEAD of a parameter was already handled by {@link #headCaptures}. A row with {@code name=} also moves an injector into
     * a method 1.21.1 removed. Null when this does not apply.
     */
    private static Outcome movedByTable(HostIndex idx, String injector, MethodNode handler, AnnotationNode a, String owner, String prefix, String name, String desc,
            HostIndex.Lookup lk) {
        // a selector that names no parameters means the one method of the name that has a row
        if (desc == null) desc = TargetRemap.uniqueOldDescriptor(owner, name, List.of(), idx.allSupers(owner));
        TargetRemap.Entry re = desc == null ? null : TargetRemap.method(owner, name, desc, idx.allSupers(owner));
        if (re == null) return null;
        // a row with name= moves the injector to that method (1.20.1 StructureBlockEntity.loadStructure(level, unlimited, template) is placeStructure)
        HostIndex.Lookup at0 = re.newName() != null ? idx.methods(owner, re.newName()) : lk;
        if (at0 == null || !at0.declared().contains(re.newDesc()) || re.instance() || re.argMap().size() != Type.getArgumentTypes(desc).length) return null;
        Type[] ha = Type.getArgumentTypes(handler.desc);
        String selector = prefix + (re.newName() != null ? re.newName() : name) + re.newDesc();
        // the layer's own copy of the old method (E row): only a class with a stand-in is spelled otherwise, so every point, local and capture is the old one
        if (re.newName() == null && inOrder(re) && TargetRemap.emulated(owner, name).contains(re.newDesc()) && standInDescriptor(desc, idx).equals(re.newDesc()))
            return Outcome.repair(selector, List.of());
        if (MODIFY_VARIABLE.equals(injector)) {
            if (headParameter(a, handler, desc, re)) return Outcome.repair(selector, List.of());
            Outcome followed = paramLocalsVariable(idx, handler, a, name, desc, re, selector);
            if (followed != null) return followed;
            // a @ModifyVariable of a value selected by type and ordinal only (no index, name or argsOnly; the handler takes the value alone) where the
            // row says the new body holds that type's variables in the old order (sameLocals): the same variable at the same point
            // a handler that also takes the old parameters gets them from a wrapper (TargetRemap.wrapCapture), as a @Redirect's does; whether its point
            // still exists (a call with a parameter added does) is judged with the other points
            int slot = value(a, "index") instanceof Integer old ? re.movedSlot(old) : -1;
            if (capturesOldParameters(handler, a, ha, desc, re)) {
                if (slot >= 0) setValue(a, "index", slot);
                return Outcome.remap(selector, re.capturing(1));
            }
            if (ha.length != 1 || has(a, "index") && slot < 0 || has(a, "name") || Boolean.TRUE.equals(value(a, "argsOnly")) || !re.sameLocals(ha[0])) return null;
            AnnotationNode mvAt = singleAt(a);
            String mvGone = callGone(idx, mvAt);
            // a call an A row names anew is followed with the other points
            if (mvGone != null && followedPoint(mvGone)) mvGone = null;
            if (mvGone != null) return Outcome.dead("signature of " + name + desc + " changed in 1.21.1, and the call " + mvGone + " the injector hooks is not made there");
            if (slot >= 0) setValue(a, "index", slot);
            return Outcome.repair(selector, List.of());
        }
        if (!Type.getReturnType(desc).equals(Type.getReturnType(re.newDesc())) && MODIFY_RETURN.equals(injector)) return null;
        AnnotationNode at = singleAt(a);
        String gone = callGone(idx, at);
        // a call with a W row is made in another shape: its wrapper is built once the selector has moved
        boolean condition = CallShape1201.WRAP_WITH_CONDITION.contains(injector);
        if (gone != null && (REDIRECT.equals(injector) || WRAP_OPERATION.equals(injector) || MODIFY_ARGS.equals(injector) || MODIFY_ARG.equals(injector) || condition
                || CallShape1201.MODIFY_RECEIVER.equals(injector))
                && callShapeNatural(injector, at, name, idx) >= 0) gone = null;
        if (gone != null) return Outcome.dead("signature of " + name + desc + " changed in 1.21.1, and the call " + gone + " the injector hooks is not made there");
        int natural = switch (injector) {
            case MODIFY_CONSTANT, MODIFY_ARGS, MODIFY_EXPRESSION, MODIFY_RETURN -> 1;
            case MODIFY_ARG -> ha.length == 1 ? 1 : invokeNatural(idx, at, false);
            case REDIRECT, CallShape1201.MODIFY_RECEIVER -> invokeNatural(idx, at, true);
            case WRAP_OPERATION -> {
                int n = invokeNatural(idx, at, true);
                yield n < 0 ? -1 : n + 1;
            }
            default -> -1;
        };
        if (natural < 0 && (REDIRECT.equals(injector) || WRAP_OPERATION.equals(injector) || condition || CallShape1201.MODIFY_RECEIVER.equals(injector)))
            natural = callShapeNatural(injector, at, name, idx);
        // a condition's wrapper hands over the call's own values only
        if (condition && ha.length != natural) return null;
        if (natural < 0 && WRAP_OPERATION.equals(injector)) natural = bareNewNatural(idx, at, ha);
        if (natural < 0 && (REDIRECT.equals(injector) || WRAP_OPERATION.equals(injector))) {
            natural = javaCallNatural(at, re);
            if (natural >= 0 && WRAP_OPERATION.equals(injector)) natural++;
        }
        if (natural < 0) return null;
        if (ha.length == natural) return Outcome.repair(selector, List.of());
        // captured parameters named by their type (@Local(argsOnly = true)): Mixin finds them in the new method as in the old one. No wrapper is made for them,
        // so a row that only holds under a condition or for an @Overwrite does not move them
        if (re.onlyIf() == null && !re.overwriteOnly() && argumentsByType(handler, natural, ha, Type.getArgumentTypes(desc), Type.getArgumentTypes(re.newDesc()), re.argMap())) return Outcome.repair(selector, List.of());
        // a @Redirect or @WrapOperation whose handler also captures the target's old parameters (handed over after the call's values, and after the
        // Operation): a wrapper of the new shape rebuilds them from the row (TargetRemap.wrapCapture); only plain captures of a prefix of the old parameters, no sugar
        Type[] oldArgs = Type.getArgumentTypes(desc);
        int captured = ha.length - natural;
        if (!REDIRECT.equals(injector) && !WRAP_OPERATION.equals(injector) || captured > oldArgs.length || handler.invisibleParameterAnnotations != null || handler.visibleParameterAnnotations != null) return null;
        for (int i = 0; i < captured; i++) if (!ha[natural + i].equals(oldArgs[i])) return null;
        return Outcome.remap(selector, re.capturing(natural));
    }

    /**
     * Whether every parameter of the handler from {@code first} on is a {@code @Local(argsOnly = true)} without index, name or ordinal whose type one old and
     * one new parameter have, and the row passes that old parameter on as that new one: the annotation picks the same value in the new method. A
     * {@code @Share} parameter fits any method.
     */
    private static boolean argumentsByType(MethodNode handler, int first, Type[] ha, Type[] old, Type[] now, List<String> argMap) {
        for (int p = first; p < ha.length; p++) {
            boolean named = false, shared = false;
            for (List<AnnotationNode>[] all : Arrays.asList(handler.invisibleParameterAnnotations, handler.visibleParameterAnnotations)) {
                if (all == null) continue;
                if (all.length != ha.length) return false;
                if (all[p] == null) continue;
                for (AnnotationNode a : all[p]) {
                    named |= SUGAR_LOCAL.equals(a.desc) && a.values != null && a.values.equals(List.of("argsOnly", Boolean.TRUE));
                    shared |= "Lcom/llamalad7/mixinextras/sugar/Share;".equals(a.desc);
                }
            }
            // a value the mixin's hooks share among themselves is none of the method's
            if (shared) continue;
            int from = onlyIndex(old, ha[p]), to = onlyIndex(now, ha[p]);
            if (!named || from < 0 || to < 0 || from >= argMap.size() || !argMap.get(from).trim().equals(String.valueOf(to))) return false;
        }
        return true;
    }

    /** The index of the one parameter of that type; -1 when there is none or several. */
    private static int onlyIndex(Type[] args, Type type) {
        int i = Arrays.asList(args).indexOf(type);
        return i == Arrays.asList(args).lastIndexOf(type) ? i : -1;
    }

    /**
     * A {@code @ModifyVariable} selecting a body variable by type and ordinal whose handler also takes a prefix of the target's old parameters
     * ({@code DispenserBlock.dispenseFrom}: the behaviour, then the level and the position, which 1.21.1 has the state between). The row must say that the
     * new body holds that type's variables in the old order (sameLocals), and no parameter may be of the type, so the selection cannot move. A selection by
     * slot ({@code index}) needs the row to name the slot's new place ({@code vars=}).
     */
    private static boolean capturesOldParameters(MethodNode handler, AnnotationNode a, Type[] ha, String desc, TargetRemap.Entry re) {
        Type[] old = Type.getArgumentTypes(desc);
        if (ha.length < 2 || ha.length - 1 > old.length || !ha[0].equals(Type.getReturnType(handler.desc)) || !re.sameLocals(ha[0])) return false;
        if (value(a, "index") instanceof Integer slot && slot >= 0 && re.movedSlot(slot) < 0) return false;
        if (has(a, "name") || Boolean.TRUE.equals(value(a, "argsOnly")) || hasParamAnnotations(handler, 0, ha.length)) return false;
        if (Arrays.asList(old).contains(ha[0]) || Arrays.asList(Type.getArgumentTypes(re.newDesc())).contains(ha[0])) return false;
        for (int i = 1; i < ha.length; i++) if (!ha[i].equals(old[i - 1])) return false;
        return true;
    }

    /**
     * A {@code @ModifyVariable} selecting a value by type and ordinal (no index, name or argsOnly, no sugar) in a target whose row maps that type's
     * variables through the argmap ({@link TargetRemap.Entry#paramLocals}): the ordinal is recounted for the new method (an old parameter the row passes on
     * keeps its variable, the body's own variables keep their order after the parameters), and one that selected a parameter 1.21.1 no longer takes is
     * dead (there is no such value to replace). The handler may also capture the target's old parameters after the value: Mixin accepts any prefix of the
     * target's parameters, so the ones the new method still passes in place stay and trailing ones the new method lacks are cut from the handler when its
     * body never reads them. Null when the row or the handler does not fit.
     */
    private static Outcome paramLocalsVariable(HostIndex idx, MethodNode handler, AnnotationNode a, String name, String desc, TargetRemap.Entry re,
            String selector) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        if (ha.length == 0 || has(a, "index") || has(a, "name") || Boolean.TRUE.equals(value(a, "argsOnly")) || !re.paramLocals(ha[0])) return null;
        if (!(value(a, "ordinal") instanceof Integer ordinal) || ordinal < 0) return null;
        if (handler.invisibleParameterAnnotations != null || handler.visibleParameterAnnotations != null) return null;
        Type t = ha[0];
        Type[] oldArgs = Type.getArgumentTypes(desc);
        Type[] newArgs = Type.getArgumentTypes(re.newDesc());
        List<Integer> oldOfType = new ArrayList<>();
        List<Integer> newOfType = new ArrayList<>();
        for (int i = 0; i < oldArgs.length; i++) if (oldArgs[i].equals(t)) oldOfType.add(i);
        for (int i = 0; i < newArgs.length; i++) if (newArgs[i].equals(t)) newOfType.add(i);
        int newOrdinal;
        if (ordinal < oldOfType.size()) {
            int p = oldOfType.get(ordinal);
            int j = re.passedAs(p);
            if (j < 0 || j >= newArgs.length || !newArgs[j].equals(t))
                return Outcome.dead("signature of " + name + desc + " changed in 1.21.1, and the variable the injector replaces is its parameter " + p
                        + ", which the new method no longer takes");
            newOrdinal = newOfType.indexOf(j);
        } else {
            newOrdinal = ordinal - oldOfType.size() + newOfType.size();
        }
        int captured = ha.length - 1;
        if (captured > oldArgs.length) return null;
        int keep = 0;
        while (keep < captured && keep < newArgs.length && ha[1 + keep].equals(oldArgs[keep]) && re.passedAs(keep) == keep && newArgs[keep].equals(oldArgs[keep])) keep++;
        for (int k = keep; k < captured; k++) if (!ha[1 + k].equals(oldArgs[k])) return null;
        if (keep < captured && !unreadTrailingParameters(handler, 1 + keep)) return null;
        String gone = callGone(idx, singleAt(a));
        if (gone != null) return Outcome.dead("signature of " + name + desc + " changed in 1.21.1, and the call " + gone + " the injector hooks is not made there");
        if (keep < captured) dropTrailingParameters(handler, 1 + keep);
        setValue(a, "ordinal", newOrdinal);
        return Outcome.repair(selector, List.of());
    }

    /** True when the handler's parameters from index {@code from} on are never read or written in its body (and carry no local annotations). */
    private static boolean unreadTrailingParameters(MethodNode handler, int from) {
        if (handler.instructions == null || handler.visibleLocalVariableAnnotations != null || handler.invisibleLocalVariableAnnotations != null) return false;
        int[] range = trailingSlots(handler, from);
        for (AbstractInsnNode in = handler.instructions.getFirst(); in != null; in = in.getNext()) {
            int v = in instanceof VarInsnNode var ? var.var : in instanceof org.objectweb.asm.tree.IincInsnNode inc ? inc.var : -1;
            if (v >= range[0] && v < range[1]) return false;
        }
        return true;
    }

    /** First slot of parameter {@code from} and the first slot after the last parameter. */
    private static int[] trailingSlots(MethodNode handler, int from) {
        Type[] args = Type.getArgumentTypes(handler.desc);
        int slot = (handler.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        int first = -1;
        for (int i = 0; i < args.length; i++) {
            if (i == from) first = slot;
            slot += args[i].getSize();
        }
        return new int[] {first < 0 ? slot : first, slot};
    }

    /** Ends the locals capture of an {@code @Inject} whose handler never reads what it captured (parameters from {@code from} on); false: it reads some. */
    private static boolean dropUnreadCaptures(MethodNode handler, AnnotationNode a, int from) {
        if (annotated(handler.visibleParameterAnnotations) || annotated(handler.invisibleParameterAnnotations) || !unreadTrailingParameters(handler, from)) return false;
        dropTrailingParameters(handler, from);
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (!"locals".equals(a.values.get(i))) continue;
            a.values.remove(i + 1);
            a.values.remove(i);
            break;
        }
        return true;
    }

    private static boolean annotated(List<AnnotationNode>[] parameters) {
        if (parameters != null) for (List<AnnotationNode> l : parameters) if (l != null && !l.isEmpty()) return true;
        return false;
    }

    /** Cuts the handler's parameters from index {@code from} on (unread, see {@link #unreadTrailingParameters}); its later locals move down. */
    private static void dropTrailingParameters(MethodNode handler, int from) {
        int[] range = trailingSlots(handler, from);
        int width = range[1] - range[0];
        for (AbstractInsnNode in = handler.instructions.getFirst(); in != null; in = in.getNext()) {
            if (in instanceof VarInsnNode var && var.var >= range[1]) var.var -= width;
            else if (in instanceof org.objectweb.asm.tree.IincInsnNode inc && inc.var >= range[1]) inc.var -= width;
        }
        if (handler.localVariables != null) {
            handler.localVariables.removeIf(lv -> lv.index >= range[0] && lv.index < range[1]);
            for (var lv : handler.localVariables) if (lv.index >= range[1]) lv.index -= width;
        }
        Type[] args = Type.getArgumentTypes(handler.desc);
        FrameLocals.drop(handler, ((handler.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1) + from, args.length - from);
        if (handler.parameters != null && handler.parameters.size() > from) handler.parameters.subList(from, handler.parameters.size()).clear();
        String newDesc = Type.getMethodDescriptor(Type.getReturnType(handler.desc), Arrays.copyOf(args, from));
        handler.signature = SugarSignature.carry(handler.signature, handler.desc, newDesc);
        handler.desc = newDesc;
    }

    /**
     * A {@code @WrapOperation} at {@code NEW} naming the class only (no constructor descriptor): the constructor's operands are the handler's parameters
     * before its {@code Operation}, so its count is known when 1.21.1's class still has that constructor (RepairItemRecipe.assemble's
     * {@code new ItemStack(ItemLike)}), else -1.
     */
    private static int bareNewNatural(HostIndex idx, AnnotationNode at, Type[] ha) {
        if (at == null || !"NEW".equals(string(at, "value"))) return -1;
        String target = string(at, "target");
        if (target == null || target.contains("(")) return -1;
        String cls = target.startsWith("L") && target.endsWith(";") ? target.substring(1, target.length() - 1) : target;
        int op = -1;
        for (int i = 0; i < ha.length; i++) if (ha[i].getDescriptor().equals("Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;")) { op = i; break; }
        if (op < 0 || !idx.hasClass(cls)) return -1;
        String ctor = Type.getMethodDescriptor(Type.VOID_TYPE, Arrays.copyOfRange(ha, 0, op));
        return idx.methods(cls, "<init>").declared().contains(ctor) ? op + 1 : -1;
    }

    /**
     * A {@code @ModifyVariable} at {@code HEAD} (where the only locals are the parameters) of a parameter the row passes on unchanged: the same
     * parameter, by type and ordinal, of the new method (1.19.2's {@code BlockModel.getMaterials(modelGetter, missing)} resolved the parents through
     * the getter, 1.21.1's {@code resolveParents(modelGetter)} does). No index or name selection, no sugar.
     */
    private static boolean headParameter(AnnotationNode a, MethodNode handler, String desc, TargetRemap.Entry re) {
        AnnotationNode at = singleAt(a);
        if (at == null || !"HEAD".equals(string(at, "value")) || value(a, "index") != null || value(a, "name") != null) return false;
        Type[] ha = Type.getArgumentTypes(handler.desc);
        if (ha.length != 1 || !ha[0].equals(Type.getReturnType(handler.desc)) || handler.visibleParameterAnnotations != null
                || handler.invisibleParameterAnnotations != null) return false;
        Integer ord = intValue(a, "ordinal");
        int ordinal = ord == null ? -1 : ord;
        int p = nthOfType(Type.getArgumentTypes(desc), ha[0], ordinal);
        if (p < 0) return false;
        String tok = re.argMap().get(p).trim();
        if (!tok.matches("\\d+")) return false;
        return nthOfType(Type.getArgumentTypes(re.newDesc()), ha[0], ordinal) == Integer.parseInt(tok);
    }

    /** An {@code A} row gives the call's 1.21.1 name. */
    private static boolean followedPoint(String target) {
        Matcher m = AT_TARGET.matcher(target);
        return m.matches() && m.group(3) != null && TargetRemap.at(m.group(1), m.group(2), m.group(3)) != null;
    }

    /** The target of an {@code INVOKE} point whose method is proven absent in 1.21.1 (no such descriptor on the owner or above), else null. */
    private static String callGone(HostIndex idx, AnnotationNode at) {
        if (at == null) return null;
        String value = string(at, "value");
        String target = string(at, "target");
        if (target == null || !("INVOKE".equals(value) || "INVOKE_ASSIGN".equals(value))) return null;
        Matcher m = AT_TARGET.matcher(target);
        if (!m.matches() || m.group(3) == null || !m.group(3).startsWith("(") || !idx.hasClass(m.group(1))) return null;
        HostIndex.Lookup l = idx.methods(m.group(1), m.group(2));
        return l != null && l.chainComplete() && !l.chain().contains(m.group(3)) ? target : null;
    }

    /**
     * The parameters a handler gets from an {@code INVOKE} or {@code NEW} point without capturing anything: the call's arguments, plus its receiver for a
     * call of an instance method ({@code receiver}); -1 when the point is another kind or whether the called method is static is not known.
     */
    private static int invokeNatural(HostIndex idx, AnnotationNode at, boolean receiver) {
        if (at == null) return -1;
        String value = string(at, "value");
        String target = string(at, "target");
        if (target == null) return -1;
        Matcher m = AT_TARGET.matcher(target);
        if (!m.matches() || m.group(3) == null || !m.group(3).startsWith("(")) return -1;
        int args = Type.getArgumentTypes(m.group(3)).length;
        if ("NEW".equals(value)) return args;
        if (!"INVOKE".equals(value) && !"INVOKE_ASSIGN".equals(value)) return -1;
        if (!receiver) return args;
        Boolean st = idx.hasClass(m.group(1)) ? idx.isStatic(m.group(1), m.group(2), m.group(3)) : null;
        // a call names the class it is made on, which may only inherit the method (LocalPlayer.isSpectator)
        if (st == null && idx.hasClass(m.group(1))) {
            for (String s : idx.allSupers(m.group(1))) {
                if (idx.hasClass(s) && (st = idx.isStatic(s, m.group(2), m.group(3))) != null) break;
            }
        }
        if (st == null) return -1;
        return st ? args : args + 1;
    }

    /**
     * {@link #invokeNatural} for a call of a Java class ({@code Iterator.next()}), which the host index does not hold: the receiver (of an instance method) and
     * the arguments. Only where the row says the new method makes the class's calls in the old order ({@link TargetRemap.Entry#sameCalls}); -1 otherwise.
     */
    private static int javaCallNatural(AnnotationNode at, TargetRemap.Entry re) {
        String target = at == null || !"INVOKE".equals(string(at, "value")) ? null : string(at, "target");
        Matcher m = target == null ? null : AT_TARGET.matcher(target);
        if (m == null || !m.matches() || m.group(3) == null || !m.group(3).startsWith("(") || !m.group(1).startsWith("java/") || !re.sameCalls(m.group(1))) return -1;
        try {
            for (java.lang.reflect.Method j : Class.forName(m.group(1).replace('/', '.'), false, null).getMethods()) {
                if (!j.getName().equals(m.group(2)) || !Type.getMethodDescriptor(j).equals(m.group(3))) continue;
                return j.getParameterCount() + (java.lang.reflect.Modifier.isStatic(j.getModifiers()) ? 0 : 1);
            }
        } catch (ClassNotFoundException e) {
            return -1;
        }
        return -1;
    }

    /** The index of the {@code ordinal}-th parameter of type {@code t} ({@code ordinal} -1: the only one), or -1. */
    private static int nthOfType(Type[] params, Type t, int ordinal) {
        int found = -1, n = 0;
        for (int i = 0; i < params.length; i++) {
            if (!params[i].equals(t)) continue;
            if (ordinal >= 0 && n == ordinal) return i;
            if (ordinal < 0) {
                if (found >= 0) return -1;
                found = i;
            }
            n++;
        }
        return ordinal < 0 ? found : -1;
    }

    /** A repair that changes neither the selector nor the handler is not a repair: the handler already fits (it captures a prefix of the new parameters). */
    private static Outcome finish(String original, String selector, List<ParamAlignment.Insert> needed) {
        return needed.isEmpty() && selector.equals(original) ? Outcome.EXACT : Outcome.repair(selector, needed);
    }

    /** The insertions that lie before the last captured parameter; a parameter added after it needs no handler change (the handler captures a prefix). */
    private static List<ParamAlignment.Insert> leading(List<ParamAlignment.Insert> ins, int capturedCount) {
        List<ParamAlignment.Insert> out = new ArrayList<>();
        for (ParamAlignment.Insert i : ins) if (i.index() <= capturedCount) out.add(i);
        return out;
    }

    /**
     * The one overload with the old parameter count and return type whose every parameter is the old type or a subclass of it (an object the old handler can
     * take as it is), at least one of them changed; else null.
     */
    static String narrowedOverload(HostIndex idx, String oldDesc, List<String> candidates, boolean voidCb) {
        Type[] o = Type.getArgumentTypes(oldDesc);
        String found = null;
        for (String d : candidates) {
            if (!callbackFits(voidCb, d) || !Type.getReturnType(d).equals(Type.getReturnType(oldDesc))) continue;
            Type[] n = Type.getArgumentTypes(d);
            if (n.length != o.length) continue;
            boolean ok = true, changed = false;
            for (int i = 0; i < n.length && ok; i++) {
                if (n[i].equals(o[i])) continue;
                changed = true;
                ok = n[i].getSort() == Type.OBJECT && o[i].getSort() == Type.OBJECT && idx.allSupers(n[i].getInternalName()).contains(o[i].getInternalName());
            }
            if (!ok || !changed) continue;
            if (found != null) return null;
            found = d;
        }
        return found;
    }


    /**
     * The one overload a value-modifying injector follows when 1.21.1 changed parameters it does not capture: {@code @ModifyConstant}, or
     * {@code @ModifyVariable(argsOnly = true)} selecting by type (the type occurs once among the old and the new parameters); the handler's captured
     * target parameters (after the value) are a prefix of both signatures; same return type. Null when not exactly one.
     */
    static String keptPrefixOverload(String injector, MethodNode handler, AnnotationNode a, String oldDesc, List<String> decl,
            java.util.function.Function<String, List<String>> supers) {
        boolean constant = MODIFY_CONSTANT.equals(injector);
        boolean variable = MODIFY_VARIABLE.equals(injector);
        if (!constant && !variable) return null;
        Type[] ha = Type.getArgumentTypes(handler.desc);
        if (ha.length == 0 || hasParamAnnotations(handler, 0, ha.length)) return null;
        Type value = ha[0];
        List<Type> captured = Arrays.asList(ha).subList(1, ha.length);
        Type[] oa = Type.getArgumentTypes(oldDesc);
        if (!isPrefix(captured, Arrays.asList(oa))) return null;
        if (variable) {
            if (!Boolean.TRUE.equals(value(a, "argsOnly")) || has(a, "index") || has(a, "ordinal") || has(a, "name")) return null;
            if (Arrays.stream(oa).filter(value::equals).count() != 1) return null;
        }
        List<String> found = new ArrayList<>();
        for (String d : decl) {
            if (d.equals(oldDesc) || !Type.getReturnType(d).equals(Type.getReturnType(oldDesc))) continue;
            Type[] na = Type.getArgumentTypes(d);
            if (!isPrefix(captured, Arrays.asList(na))) continue;
            if (variable && Arrays.stream(na).filter(value::equals).count() != 1) continue;
            found.add(d);
        }
        // a generic bridge (matches(RecipeInput, Level) next to matches(CraftingInput, Level)) takes supertypes of the real method's parameters
        if (found.size() > 1) found.removeIf(d -> found.stream().anyMatch(e -> !e.equals(d) && widens(d, e, supers)));
        return found.size() == 1 ? found.get(0) : null;
    }

    /** Injectors whose handler sees the arguments or the result of an inner call, never the target method's own parameters (unless a {@code @Local} says so). */
    private static final Set<String> INNER_CALL_INJECTORS = Set.of(REDIRECT, "Lorg/spongepowered/asm/mixin/injection/ModifyArg;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;", MODIFY_RETURN, "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;",
            "Lcom/llamalad7/mixinextras/injector/ModifyReceiver;", "Lcom/llamalad7/mixinextras/injector/WrapWithCondition;",
            "Lcom/llamalad7/mixinextras/injector/v2/WrapWithCondition;", "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;");

    /**
     * The one overload that is {@code oldDesc} with parameters widened to a supertype ({@code applySplash(List, Entity)} became {@code (Iterable, Entity)}),
     * same return type, for an injector whose handler never sees the target's parameters (it works on an inner call, no {@code @Local} capture), so the
     * wider type changes nothing it reads. Null when not exactly one.
     */
    static String widenedOverload(String injector, MethodNode handler, String oldDesc, List<String> decl, java.util.function.Function<String, List<String>> supers) {
        if (!INNER_CALL_INJECTORS.contains(injector)) return null;
        Type[] ha = Type.getArgumentTypes(handler.desc);
        if (hasParamAnnotations(handler, 0, ha.length)) return null;
        String found = null;
        for (String d : decl) {
            if (d.equals(oldDesc) || !Type.getReturnType(d).equals(Type.getReturnType(oldDesc)) || !widens(d, oldDesc, supers)) continue;
            if (found != null) return null;
            found = d;
        }
        return found;
    }

    /** Whether every parameter of {@code bridge} is the one of {@code real} or a supertype of it (and one differs). */
    static boolean widens(String bridge, String real, java.util.function.Function<String, List<String>> supers) {
        Type[] b = Type.getArgumentTypes(bridge);
        Type[] r = Type.getArgumentTypes(real);
        if (b.length != r.length || bridge.equals(real)) return false;
        for (int i = 0; i < b.length; i++) {
            if (b[i].equals(r[i])) continue;
            if (b[i].getSort() != Type.OBJECT || r[i].getSort() != Type.OBJECT) return false;
            if (!b[i].getInternalName().equals("java/lang/Object") && !supers.apply(r[i].getInternalName()).contains(b[i].getInternalName())) return false;
        }
        return true;
    }

    static final String POSE_STACK = "com/mojang/blaze3d/vertex/PoseStack";
    static final String GUI_GRAPHICS = "net/minecraft/client/gui/GuiGraphics";
    /** Injectors whose point an S row moved inside the same method, with the locals checked there (weak: the annotations of one translation). */
    private static final Map<AnnotationNode, Boolean> LOCALS_CHECKED = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    /**
     * Injectors an S row moved into a lambda the host declares ({@link #hostDeclares}): the selector names it with the old method's descriptor, and the
     * proof judges it like any vanilla method (the re-sign of a PoseStack parameter to the lambda's GuiGraphics), where other lambda names stay unjudged.
     */
    /**
     * Injections kept for a method the 1.21.1 class only inherits: annotation to "owner.name+desc TAB the class it inherits it from". The class gets an
     * override calling the inherited method beside the mod's mixin ({@link #inheritedOverride}).
     */
    private static final Map<AnnotationNode, String> INHERITED_OVERRIDES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** The override an injection kept by {@code INHERITED_OVERRIDES} needs ("owner.name+desc TAB inherited from"), or null. */
    public static String inheritedOverride(AnnotationNode injector) {
        return INHERITED_OVERRIDES.get(injector);
    }

    /** The third field of an {@link #inheritedOverride} entry whose point lies inside the body: the class needs a copy of the inherited body, not a super call. */
    public static final String COPY = "copy";

    /** Every point of the injector is the method's head, a return or its tail: places an override that only calls the inherited method also has. */
    static boolean atEdges(AnnotationNode a) {
        Object v = null;
        for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) if ("at".equals(a.values.get(i))) v = a.values.get(i + 1);
        List<Object> ats = v instanceof AnnotationNode single ? List.of(single) : v instanceof List<?> l ? new ArrayList<>(l) : List.of();
        if (ats.isEmpty()) return false;
        for (Object o : ats) {
            if (!(o instanceof AnnotationNode at)) return false;
            String kind = string(at, "value");
            if (!"HEAD".equals(kind) && !"RETURN".equals(kind) && !"TAIL".equals(kind)) return false;
        }
        return true;
    }

    /** {@code @Inject}s whose point an {@code S} row moved inside the method, with the new point's call: their slices follow ({@link #slicesFollowMovedPoints}). */
    private static final Map<AnnotationNode, String> MOVED_POINT = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * The slice of an injection whose point a row moved: a bound at a call 1.21.1 no longer has anywhere (the method is gone from the class and every
     * class above it) cannot match, and Mixin then does not widen the slice: a {@code to} that finds nothing ends the slice at its start, a {@code from}
     * that finds nothing starts it at its end (MethodSlice.find hands back the fail value), so the moved point falls outside and the injection applies
     * nowhere. The old point lay between the bounds, so such a bound becomes the new point itself (a 1.16 world-render hook sliced from the block
     * outline's {@code getBlockPos} to {@code RenderSystem.multMatrix}, around {@code pushMatrix}; 1.21.1 has no matrix stack calls there and draws the
     * debug renderer where the hook moved). A bound 1.21.1 still has stays as it is.
     */
    private static boolean slicesFollowMovedPoints(List<AnnotationNode> injectors, HostIndex idx, String id, Counts counts) {
        boolean changed = false;
        for (AnnotationNode a : injectors) {
            String point = MOVED_POINT.get(a);
            Object v = point == null ? null : value(a, "slice");
            List<Object> slices = v instanceof AnnotationNode one ? List.of(one) : v instanceof List<?> l ? castList(l) : List.of();
            for (Object o : slices) {
                if (!(o instanceof AnnotationNode slice)) continue;
                for (String bound : List.of("from", "to")) {
                    if (!(value(slice, bound) instanceof AnnotationNode at) || !AT.equals(at.desc)) continue;
                    String target = string(at, "target");
                    String kind = string(at, "value");
                    if (target == null || !("INVOKE".equals(kind) || "INVOKE_ASSIGN".equals(kind))) continue;
                    Matcher m = AT_TARGET.matcher(target);
                    if (!m.matches() || m.group(3) == null || !m.group(3).startsWith("(") || !idx.hasClass(m.group(1))) continue;
                    HostIndex.Lookup l = idx.methods(m.group(1), m.group(2));
                    if (l == null || !l.chainComplete() || l.chain().contains(m.group(3))) continue;
                    at.values = new ArrayList<>(List.of("value", "INVOKE", "target", point));
                    counts.notes.add("Mixin " + id + ": slice " + bound + " " + target + " (gone in 1.21.1) is the moved point " + point);
                    changed = true;
                }
            }
        }
        return changed;
    }

    /**
     * The bounds of a slice name calls like an {@code @At}, and a bound that matches nothing leaves the slice empty: the injection applies nowhere and says
     * nothing (Veil starts its frame at a call between {@code RenderSystem.clear} and {@code GameRenderer.render(float, long, boolean)}, which takes a
     * {@code DeltaTracker} now: every frame ended without having begun). A bound only marks a place, so it follows the call to its 1.21.1 signature like the
     * point of an {@code @Inject} does, and also when the class has one method of that name left. A bound nothing answers for stays as it is.
     */
    private static boolean sliceBounds(MethodNode handler, List<AnnotationNode> injectors, HostIndex idx, String id, Counts counts) {
        boolean changed = false;
        for (AnnotationNode a : injectors) {
            Object v = value(a, "slice");
            List<Object> slices = v instanceof AnnotationNode one ? List.of(one) : v instanceof List<?> l ? castList(l) : List.of();
            for (Object o : slices) {
                if (!(o instanceof AnnotationNode slice)) continue;
                for (String bound : List.of("from", "to")) {
                    if (!(value(slice, bound) instanceof AnnotationNode at) || !AT.equals(at.desc)) continue;
                    String target = string(at, "target");
                    Outcome found = target == null ? Outcome.KEEP : atOutcome(INJECT, handler, at, idx);
                    String now = found.kind == Kind.REPAIR ? found.selector : found.kind == Kind.DEAD ? onlyOverload(target, idx) : null;
                    if (now == null || now.equals(target)) continue;
                    setString(at, "target", now);
                    counts.atRepaired++;
                    counts.notes.add("Mixin " + id + ": slice " + bound + " " + target + " is " + now + " in 1.21.1");
                    changed = true;
                }
            }
        }
        return changed;
    }

    /** The call of an {@code @At} target as the only method of that name 1.21.1 has on the class or above it, or null. */
    private static String onlyOverload(String target, HostIndex idx) {
        Matcher m = AT_TARGET.matcher(target);
        if (!m.matches() || m.group(3) == null || !m.group(3).startsWith("(") || !idx.hasClass(m.group(1))) return null;
        HostIndex.Lookup l = idx.methods(m.group(1), m.group(2));
        List<String> all = l == null || !l.chainComplete() ? List.of() : l.chain().stream().distinct().toList();
        return all.size() == 1 ? "L" + m.group(1) + ";" + m.group(2) + all.get(0) : null;
    }

    private static final Map<AnnotationNode, Boolean> MOVED_INTO_HOST = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    /** The pose stack of a {@code GuiGraphics}, made the current graphics of the 1.19.2 GUI helpers. */
    static final String POSE_OF = "org/kylebeep/legacyconnector/v1_19_2/migrate/Gui1192.pose";

    /**
     * The handler's captured parameters matched in order onto {@code na}: each is the same type or a {@code PoseStack} where {@code na} has a
     * {@code GuiGraphics} (at least one), and the parameters of {@code na} none matches are added ones (at most {@link ParamAlignment#MAX_INSERTED}).
     * Per captured parameter its new index, or {@link #POSE_OF}{@code @index} for a pose stack; null when they do not align so.
     */
    static List<String> graphicsAlignment(List<Type> captured, Type[] na) {
        if (captured.isEmpty() || na.length < captured.size() || na.length - captured.size() > ParamAlignment.MAX_INSERTED) return null;
        List<String> out = new ArrayList<>();
        boolean swapped = false;
        int j = 0;
        for (Type c : captured) {
            boolean matched = false;
            for (; j < na.length && !matched; j++) {
                boolean same = na[j].equals(c);
                boolean graphics = c.getSort() == Type.OBJECT && c.getInternalName().equals(POSE_STACK) && na[j].getSort() == Type.OBJECT
                        && na[j].getInternalName().equals(GUI_GRAPHICS);
                if (!same && !graphics) continue;
                out.add(same ? Integer.toString(j) : POSE_OF + "@" + j);
                swapped |= graphics;
                matched = true;
            }
            if (!matched) return null;
        }
        return swapped ? out : null;
    }

    /**
     * Neither a pose stack nor a graphics object among the handler's parameters: such an injector (a value, constant, call or variable of a 1.19.2 GUI method)
     * does not notice that the method's {@code PoseStack} is a {@code GuiGraphics} now. Both take one slot, so other variables keep theirs.
     */
    private static boolean seesNoGraphics(MethodNode handler) {
        for (Type t : Type.getArgumentTypes(handler.desc)) if (isPose(t) || isGraphics(t)) return false;
        return true;
    }

    /** The one overload that is {@code oldDesc} with some {@code PoseStack} parameters now {@code GuiGraphics}, or null. */
    public static String graphicsOverload(String oldDesc, List<String> candidates, boolean voidCb) {
        Type[] o = Type.getArgumentTypes(oldDesc);
        String found = null;
        for (String d : candidates) {
            if (!callbackFits(voidCb, d) || !Type.getReturnType(d).equals(Type.getReturnType(oldDesc))) continue;
            Type[] n = Type.getArgumentTypes(d);
            if (n.length != o.length) continue;
            boolean ok = true, changed = false;
            for (int i = 0; i < n.length && ok; i++) {
                if (n[i].equals(o[i])) continue;
                changed = true;
                ok = o[i].getSort() == Type.OBJECT && n[i].getSort() == Type.OBJECT && o[i].getInternalName().equals(POSE_STACK)
                        && n[i].getInternalName().equals(GUI_GRAPHICS);
            }
            if (!ok || !changed) continue;
            if (found != null) return null;
            found = d;
        }
        return found;
    }

    private static List<String> additions(String oldDesc, List<String> candidates) {
        List<String> out = new ArrayList<>();
        for (String d : candidates) if (ParamAlignment.pureInsertions(oldDesc, d) != null) out.add(d);
        return out;
    }

    /** The parameters {@code newDesc} has after all of {@code oldDesc}'s, or null when it is not the old descriptor with parameters appended. */
    private static List<ParamAlignment.Insert> appended(String oldDesc, String newDesc) {
        Type[] before = Type.getArgumentTypes(oldDesc);
        Type[] after = Type.getArgumentTypes(newDesc);
        if (after.length <= before.length || !Type.getReturnType(oldDesc).equals(Type.getReturnType(newDesc))
                || !Arrays.equals(before, Arrays.copyOf(after, before.length))) return null;
        List<ParamAlignment.Insert> out = new ArrayList<>();
        for (int i = before.length; i < after.length; i++) out.add(new ParamAlignment.Insert(before.length, after[i].getDescriptor()));
        return out;
    }

    private static boolean mirrorsType(MethodNode handler, List<ParamAlignment.Insert> ins) {
        Type[] a = Type.getArgumentTypes(handler.desc);
        if (a.length == 0) return false;
        for (ParamAlignment.Insert i : ins) if (i.desc().equals(a[0].getDescriptor())) return true;
        return false;
    }

    /** The {@code T} of the handler's {@code CallbackInfoReturnable<T>} parameter (internal name), from its generic signature; null when not a class type. */
    static String callbackReturnType(MethodNode handler, int cb) {
        if (handler.signature == null) return null;
        try {
            int[] param = {-1};
            String[] found = {null};
            new org.objectweb.asm.signature.SignatureReader(handler.signature).accept(new org.objectweb.asm.signature.SignatureVisitor(Opcodes.ASM9) {
                int depth;

                @Override
                public org.objectweb.asm.signature.SignatureVisitor visitParameterType() {
                    param[0]++;
                    return this;
                }

                @Override
                public org.objectweb.asm.signature.SignatureVisitor visitReturnType() {
                    param[0] = Integer.MIN_VALUE;
                    return this;
                }

                @Override
                public void visitClassType(String name) {
                    depth++;
                    if (depth == 2 && param[0] == cb && found[0] == null) found[0] = name;
                }

                @Override
                public org.objectweb.asm.signature.SignatureVisitor visitTypeArgument(char wildcard) {
                    return this;
                }

                @Override
                public void visitEnd() {
                    depth--;
                }
            });
            return found[0];
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Whether a handler that reads the return value as {@code oldRet} cannot take what the 1.21.1 target returns: both class types, the new one in the index,
     * neither the same nor a subtype of the old one, and not a supertype of it either. Nothing is claimed for primitives or classes outside the index.
     */
    static boolean returnConflicts(HostIndex idx, String oldRet, Type newRet) {
        if (oldRet == null || newRet.getSort() != Type.OBJECT) return false;
        String now = newRet.getInternalName();
        if (now.equals(oldRet) || oldRet.equals("java/lang/Object") || !idx.hasClass(now)) return false;
        if (idx.allSupers(now).contains(oldRet)) return false;
        return !idx.allSupers(oldRet).contains(now);
    }

    private static boolean callbackFits(boolean voidCallback, String targetDesc) {
        return voidCallback == (Type.getReturnType(targetDesc).getSort() == Type.VOID);
    }

    /** {@code args} with every class the host maps to a stand-in replaced by it ({@link HostIndex#classOf}). */
    private static List<Type> standIns(Type[] args, HostIndex idx) {
        List<Type> out = new ArrayList<>(args.length);
        for (Type t : args) {
            out.add(Type.getType(standInDescriptor(t.getDescriptor(), idx)));
        }
        return out;
    }

    /** Whether the row passes the new parameters as the old ones, each in its place. */
    private static boolean inOrder(TargetRemap.Entry e) {
        for (int i = 0; i < e.argMap().size(); i++) if (!String.valueOf(i).equals(e.argMap().get(i))) return false;
        return true;
    }

    /** {@code desc} (a method's, or {@code :type} of a field) with every class the host maps to a stand-in replaced by it, array elements included. */
    static String standInDescriptor(String desc, HostIndex idx) {
        return withClasses(desc, idx::classOf);
    }

    /** {@code desc} with every class {@code names} knows renamed; null from it leaves the class as it is. */
    private static String withClasses(String desc, java.util.function.UnaryOperator<String> names) {
        StringBuilder out = new StringBuilder(desc.length());
        for (int i = 0; i < desc.length(); ) {
            int semi = desc.charAt(i) == 'L' ? desc.indexOf(';', i) : -1;
            if (semi < 0) {
                out.append(desc.charAt(i++));
                continue;
            }
            String cls = desc.substring(i + 1, semi), standIn = names.apply(cls);
            out.append('L').append(standIn != null ? standIn : cls).append(';');
            i = semi + 1;
        }
        return out.toString();
    }

    private static boolean isPrefix(List<Type> captured, List<Type> args) {
        if (captured.size() > args.size()) return false;
        for (int i = 0; i < captured.size(); i++) if (!captured.get(i).equals(args.get(i))) return false;
        return true;
    }

    static boolean hasLocalsCapture(AnnotationNode a) {
        if (a.values == null) return false;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if ("locals".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String[] e && e.length == 2 && !"NO_CAPTURE".equals(e[1])) return true;
        }
        return false;
    }

    // ---- @At targets --------------------------------------------------------------------------------------------------------

    /** Repairs and prunes the {@code @At(target)} of an injector; returns true when something changed. */
    private static boolean callShape(ClassNode node, MethodNode handler, AnnotationNode injector, String id, HostIndex idx, Counts counts) {
        if (!CallShape1201.WRAP_OPERATION.equals(injector.desc) && !CallShape1201.REDIRECT.equals(injector.desc)
                && !CallShape1201.MODIFY_EXPRESSION.equals(injector.desc) && !CallShape1201.MODIFY_ARG.equals(injector.desc) && !MODIFY_ARGS.equals(injector.desc)
                && !CallShape1201.WRAP_WITH_CONDITION.contains(injector.desc) && !CallShape1201.MODIFY_RECEIVER.equals(injector.desc) || injector.values == null) return false;
        AnnotationNode at = null;
        for (int i = 0; i + 1 < injector.values.size(); i += 2) {
            if (!"at".equals(injector.values.get(i))) continue;
            Object v = injector.values.get(i + 1);
            if (v instanceof AnnotationNode a) at = a;
            else if (v instanceof List<?> l && l.size() == 1 && l.get(0) instanceof AnnotationNode a) at = a;
        }
        String target = at == null ? null : string(at, "target");
        // a redirected instanceof that 1.21.1 replaced with a call (X rows), found by the call it follows
        if (target != null && CallShape1201.REDIRECT.equals(injector.desc)) {
            List<Object> methods = stringList(injector, "method");
            Matcher sm = methods != null && methods.size() == 1 && methods.get(0) instanceof String text ? SELECTOR.matcher(text) : null;
            CallShape1201.InstanceofRow xrow = sm != null && sm.matches() ? TargetRemap.instanceofCall(sm.group(2), target) : null;
            if (xrow != null && CallShape1201.wrapInstanceof(node, handler, injector, xrow)) {
                counts.atRepaired++;
                counts.notes.add("Mixin " + id + ": the redirected instanceof " + xrow.type().replace('/', '.') + " in " + sm.group(2) + " is the call "
                        + xrow.newName() + xrow.newDesc() + " of " + xrow.newOwner().replace('/', '.') + " in 1.21.1: a wrapper of the call asks the handler");
                return true;
            }
        }
        if (idx != null && (CallShape1201.REDIRECT.equals(injector.desc) || CallShape1201.WRAP_OPERATION.equals(injector.desc))) {
            Type made = newPoint(at, injector.desc, handler);
            CallShape1201.Row held = made == null ? null : heldNew(made, idx);
            if (held != null) {
                String cls = held.newOwner(), was = standInDescriptor(made.getDescriptor(), idx);
                if (!CallShape1201.wrap(node, handler, injector, cls, was, held)) return false;
                counts.atRepaired++;
                counts.notes.add("Mixin " + id + ": the wrapped constructor " + was + " is " + held.newDesc()
                        + " in 1.21.1: a wrapper of the new one rebuilds the old operands for the handler");
                return true;
            }
        }
        Matcher m = target == null ? null : AT_TARGET.matcher(target);
        if (m == null || !m.matches() || m.group(3) == null) return false;
        String oldDesc = m.group(3);
        CallShape1201.Row row = TargetRemap.callShape(m.group(1), m.group(2), oldDesc);
        if (row == null && idx != null) {
            // the @At keeps the old name of a class the layer stands in for (Mixin1201.mapDescriptor); a row over the stand-in, which the handler takes, names it
            oldDesc = standInDescriptor(oldDesc, idx);
            row = TargetRemap.callShape(m.group(1), m.group(2), oldDesc);
        }
        if (row == null && idx != null && (CallShape1201.WRAP_OPERATION.equals(injector.desc) || CallShape1201.REDIRECT.equals(injector.desc)
                || CallShape1201.WRAP_WITH_CONDITION.contains(injector.desc))) row = gainedParameters(m.group(1), m.group(2), oldDesc, idx);
        if (idx != null && (row == null || row.scope() != null && !inScope(injector, row.scope())) && atCall(at)) {
            row = heldRow(m.group(1), m.group(2), m.group(3), idx);
            oldDesc = standInDescriptor(m.group(3), idx);
            if (row != null && CallShape1201.MODIFY_ARG.equals(injector.desc)) nameArgument(injector, handler, oldDesc);
        }
        if (row == null || row.scope() != null && !inScope(injector, row.scope())) return false;
        Integer kept = TargetRemap.keptCall(m.group(1), m.group(2), oldDesc);
        int ordinal = kept == null ? -1 : CallShape1201.ordinalOf(injector);
        if (kept != null && ordinal == kept) {
            // the only one left of the old shape
            CallShape1201.set(at, "ordinal", 0);
            counts.atRepaired++;
            counts.notes.add("Mixin " + id + ": the hook on call " + kept + " of " + m.group(2) + m.group(3) + " stands at the only one 1.21.1 still makes so");
            return true;
        }
        // a hook on every call: a second one for the call that is as it was, which the handler fits by itself (not when it takes locals or shares)
        AnnotationNode still = kept != null && ordinal < 0 && handler.visibleParameterAnnotations == null && handler.invisibleParameterAnnotations == null
                ? InstanceToStatic.copy(injector) : null;
        if (!CallShape1201.wrap(node, handler, injector, m.group(1), oldDesc, row)) return false;
        if (still != null) {
            keepHook(handler, still);
            requireAtMost(injector, kept);
            requireAtMost(still, 1);
        }
        counts.atRepaired++;
        counts.notes.add("Mixin " + id + ": the wrapped call " + m.group(2) + m.group(3) + " is " + row.newName() + row.newDesc() + " of "
                + row.newOwner().replace('/', '.') + " in 1.21.1: a wrapper of the new call rebuilds the old operands for the handler");
        return true;
    }

    /** Gives a handler whose hook went to a wrapper one of its own again; it is no left-over then. */
    private static void keepHook(MethodNode handler, AnnotationNode hook) {
        for (List<AnnotationNode> l : java.util.Arrays.asList(handler.invisibleAnnotations, handler.visibleAnnotations))
            if (l != null) l.removeIf(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Unique;"));
        if (handler.visibleAnnotations == null) handler.visibleAnnotations = new ArrayList<>();
        handler.visibleAnnotations.add(hook);
    }

    /** One hook became two, each of which finds only {@code calls} of its calls. */
    private static void requireAtMost(AnnotationNode injector, int calls) {
        for (int i = 0; i + 1 < injector.values.size(); i += 2)
            if (("require".equals(injector.values.get(i)) || "expect".equals(injector.values.get(i))) && injector.values.get(i + 1) instanceof Integer n && n > calls)
                injector.values.set(i + 1, calls);
    }

    /**
     * The {@code W} row of a call no table names whose method only gained parameters in 1.21.1, in one provable way ({@link ParamAlignment}): the handler gets
     * the operands it knows, the new ones go along unchanged. Null when the old call still exists or the new one is not that clear.
     */
    private static CallShape1201.Row gainedParameters(String owner, String name, String oldDesc, HostIndex idx) {
        if (!oldDesc.startsWith("(") || !owner.startsWith("net/minecraft/") && !owner.startsWith("com/mojang/blaze3d/") && !owner.startsWith("net/neoforged/neoforge/")) return null;
        if (unmappedOrSynthetic(name) || TargetRemap.standInCall(owner, name, oldDesc) != null || TargetRemap.at(owner, name, oldDesc) != null) return null;
        HostIndex.Lookup lk = idx.methods(owner, name);
        if (lk == null || lk.gone() || lk.chain().contains(oldDesc) || !lk.chainComplete()) return null;
        List<String> now = additions(oldDesc, lk.chain());
        if (now.size() != 1) return null;
        Boolean isStatic = isStatic(idx, owner, name, now.get(0));
        if (isStatic == null) return null;
        List<ParamAlignment.Insert> added = ParamAlignment.pureInsertions(oldDesc, now.get(0));
        if (added == null) return null;
        List<String> operands = new ArrayList<>();
        int receiver = isStatic ? 0 : 1;
        if (!isStatic) operands.add("0");
        for (int p = 0; p < Type.getArgumentTypes(oldDesc).length; p++) {
            int before = 0;
            for (ParamAlignment.Insert i : added) if (i.index() <= p) before++;
            operands.add(String.valueOf(receiver + p + before));
        }
        return CallShape1201.Row.gained(owner, name, now.get(0), operands, isStatic);
    }

    private static Boolean isStatic(HostIndex idx, String owner, String name, String desc) {
        Boolean isStatic = idx.isStatic(owner, name, desc);
        for (Iterator<String> up = idx.allSupers(owner).iterator(); isStatic == null && up.hasNext(); ) isStatic = idx.isStatic(up.next(), name, desc);
        return isStatic;
    }

    private static boolean atCall(AnnotationNode at) {
        String kind = string(at, "value");
        return "INVOKE".equals(kind) || "INVOKE_ASSIGN".equals(kind);
    }

    /**
     * The registry objects 1.20.1's methods took and answered themselves where 1.21.1's have them in a {@code Holder}, and the layer's classes for some of them.
     * Not every holder is one: a loot table's id or a wolf's texture became a {@code Holder} too, whose value is something else.
     */
    private static final Set<String> HELD_TYPES = Set.of("net/minecraft/world/entity/ai/attributes/Attribute", "net/minecraft/world/effect/MobEffect",
            "net/minecraft/world/item/enchantment/Enchantment", "net/minecraft/world/level/gameevent/GameEvent", "net/minecraft/sounds/SoundEvent",
            "net/minecraft/world/item/alchemy/Potion", "net/minecraft/world/item/ArmorMaterial", "net/minecraft/world/item/Item",
            "net/minecraft/world/entity/animal/CatVariant", "net/minecraft/world/entity/animal/FrogVariant", "net/minecraft/network/chat/ChatType",
            "net/minecraft/world/level/saveddata/maps/MapDecoration$Type", "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyEnchantment",
            "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyArmorMaterial", "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyMapDecorationType");

    private static boolean held(Type was, Type now) {
        return now.equals(CallShape1201.HOLDER) && was.getSort() == Type.OBJECT && HELD_TYPES.contains(was.getInternalName());
    }

    /** The one overload that differs from {@code old} only in a {@link #HELD_TYPES registry object} being in a {@code Holder}, taken or answered; or null. */
    static String heldOverload(String old, List<String> chain) {
        Type[] was = Type.getArgumentTypes(old);
        String found = null;
        for (String d : new LinkedHashSet<>(chain)) {
            Type[] now = Type.getArgumentTypes(d);
            Type is = Type.getReturnType(d), did = Type.getReturnType(old);
            if (now.length != was.length || d.equals(old) || !is.equals(did) && !held(did, is)) continue;
            boolean fits = true;
            for (int i = 0; fits && i < now.length; i++) fits = now[i].equals(was[i]) || held(was[i], now[i]);
            if (!fits) continue;
            if (found != null) return null;
            found = d;
        }
        return found;
    }

    /**
     * The {@code W} row of a call no table names that only has its registry objects (attribute, effect, enchantment, sound, game event, armour material...) in
     * a {@code Holder} now: the handler gets and answers the objects. Null when the old call still exists or the new one is not that clear.
     */
    private static CallShape1201.Row heldRow(String owner, String name, String oldDesc, HostIndex idx) {
        if (!oldDesc.startsWith("(") || !owner.startsWith("net/minecraft/") && !owner.startsWith("com/mojang/blaze3d/") && !owner.startsWith("net/neoforged/neoforge/")) return null;
        if (unmappedOrSynthetic(name) || TargetRemap.standInCall(owner, name, oldDesc) != null) return null;
        HostIndex.Lookup lk = idx.methods(owner, name);
        // a constructor is the class's own
        List<String> chain = lk == null ? null : name.equals("<init>") ? lk.declared() : lk.chain();
        if (lk == null || lk.gone() || chain.contains(oldDesc) || !lk.chainComplete()) return null;
        String now = heldOverload(oldDesc, chain);
        String row = TargetRemap.at(owner, name, oldDesc);
        if (now == null || row != null && !(row.equals(name + now) && TargetRemap.atOwner(owner, name, oldDesc).equals(owner))) return null;
        Boolean isStatic = isStatic(idx, owner, name, now);
        if (isStatic == null) return null;
        List<String> operands = new ArrayList<>();
        int receiver = isStatic ? 0 : 1;
        if (!isStatic) operands.add("0");
        Type[] was = Type.getArgumentTypes(oldDesc), is = Type.getArgumentTypes(now);
        for (int p = 0; p < was.length; p++) operands.add(was[p].equals(is[p]) ? String.valueOf(receiver + p) : CallShape1201.HELD_VALUE + "@" + (receiver + p));
        return CallShape1201.Row.held(owner, name, now, operands, isStatic, !Type.getReturnType(oldDesc).equals(Type.getReturnType(now)));
    }

    /** A {@code NEW} point's constructor, {@code (arguments)Lclass;}. */
    private static final Pattern NEW_TARGET = Pattern.compile("^\\([^)]*\\)L[^;()]+;$"), NEW_CLASS = Pattern.compile("^(?:L([^;()<>.]+);|([^;()<>.]+/[^;()<>.]+))$");

    /**
     * The constructor a {@code NEW} point means, as a method answering its class: written out, or for a point that names the class alone the one the
     * {@code @Redirect} or {@code @WrapOperation} handler mirrors ({@code handler} null: none). Null for any other point.
     */
    private static Type newPoint(AnnotationNode at, String injector, MethodNode handler) {
        String target = at == null || !"NEW".equals(string(at, "value")) ? null : string(at, "target");
        if (target == null) return null;
        if (NEW_TARGET.matcher(target).matches()) return Type.getMethodType(target);
        Matcher m = NEW_CLASS.matcher(target);
        if (handler == null || !m.matches()) return null;
        Type cls = Type.getObjectType(m.group(1) != null ? m.group(1) : m.group(2));
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int n = ha.length;
        if (WRAP_OPERATION.equals(injector)) {
            for (n = 0; n < ha.length && !ha[n].getDescriptor().equals("Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;"); ) n++;
            if (n == ha.length) return null;
        }
        return Type.getMethodType(cls, Arrays.copyOf(ha, n));
    }

    /** {@link #heldRow} for a {@code NEW} point: the constructor takes its registry object in a {@code Holder} now; its operands are its arguments alone. */
    private static CallShape1201.Row heldNew(Type made, HostIndex idx) {
        if (made.getReturnType().getSort() != Type.OBJECT) return null;
        String cls = made.getReturnType().getInternalName();
        CallShape1201.Row call = heldRow(cls, "<init>", Type.getMethodDescriptor(Type.VOID_TYPE, made.getArgumentTypes()), idx);
        if (call == null) return null;
        List<String> operands = new ArrayList<>();
        for (String o : call.operands().subList(1, call.operands().size())) {
            int place = o.indexOf('@') + 1;
            operands.add(o.substring(0, place) + (Integer.parseInt(o.substring(place)) - 1));
        }
        return CallShape1201.Row.held(cls, "<init>", Type.getMethodDescriptor(made.getReturnType(), Type.getArgumentTypes(call.newDesc())), operands, true, false);
    }

    /** Writes the {@code index} Mixin finds by itself for a {@code @ModifyArg} without one: the only argument of the type the handler answers. */
    private static void nameArgument(AnnotationNode injector, MethodNode handler, String oldDesc) {
        for (int i = 0; i + 1 < injector.values.size(); i += 2) if ("index".equals(injector.values.get(i))) return;
        int only = soleArgument(oldDesc, Type.getReturnType(handler.desc));
        if (only < 0) return;
        injector.values.add("index");
        injector.values.add(only);
    }

    /** True when every method the injector names is one of {@code scope} (a W row limited to those methods, joined by {@code +}). */
    private static boolean inScope(AnnotationNode injector, String scope) {
        List<Object> methods = stringList(injector, "method");
        if (methods == null || methods.isEmpty()) return false;
        for (Object o : methods) {
            Matcher sm = o instanceof String text ? SELECTOR.matcher(text) : null;
            if (sm == null || !sm.matches() || !List.of(scope.split("\\+")).contains(sm.group(2))) return false;
        }
        return true;
    }

    /**
     * The operands a {@code @Redirect}, {@code @WrapOperation} or {@code @WrapWithCondition} handler gets from a call with a W row (an instance call by
     * the row: receiver and arguments, and the {@code Operation} of a wrap), when the index cannot tell (the call's owner is not a game class); else -1.
     */
    private static int callShapeNatural(String injector, AnnotationNode at, String scopeMethod, HostIndex idx) {
        String target = at == null ? null : string(at, "target");
        Type made = newPoint(at, injector, null);
        if (made != null) {
            if (idx == null || !REDIRECT.equals(injector) && !WRAP_OPERATION.equals(injector) || heldNew(made, idx) == null) return -1;
            return made.getArgumentTypes().length + (WRAP_OPERATION.equals(injector) ? 1 : 0);
        }
        Matcher m = target == null ? null : AT_TARGET.matcher(target);
        if (m == null || !m.matches() || m.group(3) == null) return -1;
        CallShape1201.Row row = TargetRemap.callShape(m.group(1), m.group(2), m.group(3));
        if (row == null || row.scope() != null && (scopeMethod == null || !List.of(row.scope().split("\\+")).contains(scopeMethod)))
            row = idx != null && atCall(at) ? heldRow(m.group(1), m.group(2), m.group(3), idx) : null;
        if (row == null) return -1;
        if (!CallShape1201.serves(injector, m.group(3), row)) return -1;
        int n = (row.oldStatic() ? 0 : 1) + (m.group(3).startsWith(":") ? 0 : Type.getArgumentTypes(m.group(3)).length);
        return WRAP_OPERATION.equals(injector) ? n + 1 : n;
    }

    static boolean atProof(AnnotationNode injector, MethodNode handler, String id, HostIndex idx, Counts counts, List<String> hosts) {
        if (injector.values == null) return false;
        boolean changed = false;
        for (int i = 0; i + 1 < injector.values.size(); i += 2) {
            if (!"at".equals(injector.values.get(i))) continue;
            Object v = injector.values.get(i + 1);
            if (v instanceof AnnotationNode single && AT.equals(single.desc)) {
                // @Redirect, @ModifyArg, @ModifyVariable... take one @At, not an array: repaired and pinned the same way; an injector keeps its only point
                changed |= singleAtProof(injector, handler, single, id, idx, counts, hosts);
                continue;
            }
            List<Object> ats = v instanceof List<?> l ? castList(l) : null;
            if (ats == null) continue;
            for (Iterator<Object> it = ats.iterator(); it.hasNext(); ) {
                if (!(it.next() instanceof AnnotationNode at) || !AT.equals(at.desc)) continue;
                if (objectHolderSync(at)) {
                    counts.atRepaired++;
                    counts.notes.add("Mixin " + id + ": ObjectHolderRegistry.applyObjectHolders injection point moved to the end of each RegisterEvent dispatch");
                    changed = true;
                    continue;
                }
                if (calledOtherwise(injector, at, hosts)) {
                    counts.atRepaired++;
                    counts.notes.add("Mixin " + id + ": @At target repaired for 1.21.1: " + string(at, "target"));
                    changed = true;
                }
                if (pinOrdinal(injector, at, hosts)) {
                    counts.atRepaired++;
                    counts.notes.add("Mixin " + id + ": @At " + string(at, "target") + " pinned to the call 1.20.1 had (1.21.1 added more of it)");
                    changed = true;
                }
                Outcome o = atOutcome(injector.desc, handler, at, idx);
                switch (o.kind) {
                    case EXACT -> counts.atExact++;
                    case REPAIR -> {
                        counts.atRepaired++;
                        counts.notes.add("Mixin " + id + ": @At target repaired for 1.21.1: " + o.selector);
                        setString(at, "target", o.selector);
                        changed = true;
                    }
                    case DEAD -> {
                        String cover = coveredPoint(injector, handler, at, o);
                        if (cover != null) {
                            counts.covered++;
                            counts.notes.add("Mixin " + id + ": injection point at " + string(at, "target") + " removed, covered by 1.21.1 (" + cover + ")");
                            counts.coveredTargets.add("at " + (o.target != null ? o.target : string(at, "target")) + "\t" + cover);
                            it.remove();
                            changed = true;
                            break;
                        }
                        counts.atDropped++;
                        counts.notes.add("Mixin " + id + ": injection point dropped: " + o.reason);
                        counts.droppedTargets.add("at	" + (o.target != null ? o.target : string(at, "target")) + "	" + o.reason + "	" + injector.desc.substring(injector.desc.lastIndexOf('/') + 1));
                        it.remove();
                        changed = true;
                    }
                    default -> { }
                }
            }
            if (ats.isEmpty()) setList(injector, "at", ats);
        }
        return changed;
    }

    /** The proof of a {@code covered} row for a dead injection point: every method the injector names must have one ({@code in=method}). */
    private static String coveredPoint(AnnotationNode injector, MethodNode handler, AnnotationNode at, Outcome o) {
        String target = o.target;
        if (target == null) {
            Matcher m = string(at, "target") == null ? null : AT_TARGET.matcher(string(at, "target"));
            if (m == null || !m.matches()) return null;
            target = m.group(1) + "." + m.group(2) + (m.group(3) == null ? "" : m.group(3));
        }
        List<Object> methods = stringList(injector, "method");
        if (methods == null || methods.isEmpty()) return null;
        String proof = null;
        for (Object sel : methods) {
            Matcher m = SELECTOR.matcher(String.valueOf(sel));
            if (!m.matches() || (proof = TargetRemap.covered(target, m.group(2), handler)) == null) return null;
        }
        return proof;
    }

    private static boolean singleAtProof(AnnotationNode injector, MethodNode handler, AnnotationNode at, String id, HostIndex idx, Counts counts, List<String> hosts) {
        boolean changed = false;
        if (objectHolderSync(at)) {
            counts.atRepaired++;
            counts.notes.add("Mixin " + id + ": ObjectHolderRegistry.applyObjectHolders injection point moved to the end of each RegisterEvent dispatch");
            return true;
        }
        if (nameCountedCall(injector, at, hosts, counts.source)) {
            counts.atRepaired++;
            counts.notes.add("Mixin " + id + ": @At INVOKE counted all calls of the old method; it names the one it meant now, " + string(at, "target"));
            changed = true;
        }
        if (calledOtherwise(injector, at, hosts)) {
            counts.atRepaired++;
            counts.notes.add("Mixin " + id + ": @At target repaired for 1.21.1: " + string(at, "target"));
            changed = true;
        }
        if (pinOrdinal(injector, at, hosts)) {
            counts.atRepaired++;
            counts.notes.add("Mixin " + id + ": @At " + string(at, "target") + " pinned to the call 1.20.1 had (1.21.1 added more of it)");
            changed = true;
        }
        Outcome o = atOutcome(injector.desc, handler, at, idx);
        if (o.kind == Kind.EXACT) counts.atExact++;
        else if (o.kind == Kind.REPAIR) {
            counts.atRepaired++;
            counts.notes.add("Mixin " + id + ": @At target repaired for 1.21.1: " + o.selector);
            setString(at, "target", o.selector);
            changed = true;
        } else if (o.kind == Kind.DEAD) {
            // the injector keeps its only point, which finds nothing: say so
            counts.notes.add("Mixin " + id + ": injection point finds nothing: " + o.reason);
        }
        return changed;
    }

    /**
     * Forge's {@code GameData.postRegisterEvents} refills the {@code @ObjectHolder} fields after each registry's RegisterEvent
     * ({@code ObjectHolderRegistry.applyObjectHolders}); mods hook that call to fill their own holders (SuperMartijn642 core library's
     * {@code @RegistryEntryAcceptor}). NeoForge has no object holders: the same point is right after the event was dispatched to the mods.
     */
    private static boolean objectHolderSync(AnnotationNode at) {
        if (!"INVOKE".equals(string(at, "value"))) return false;
        String target = string(at, "target");
        if (target == null || !target.endsWith("/ObjectHolderRegistry;applyObjectHolders(Ljava/util/function/Predicate;)V")) return false;
        setString(at, "target", "Lnet/neoforged/fml/ModLoader;postEventWrapContainerInModOrder(Lnet/neoforged/bus/api/Event;)V");
        boolean shifted = false;
        for (int i = 0; i + 1 < at.values.size(); i += 2) {
            if ("shift".equals(at.values.get(i))) {
                at.values.set(i + 1, new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", "AFTER"});
                shifted = true;
            }
        }
        if (!shifted) at.visitEnum("shift", "Lorg/spongepowered/asm/mixin/injection/At$Shift;", "AFTER");
        return true;
    }

    /**
     * P rows of mixin-targets.tsv: an {@code @At("INVOKE")} without a target picks a call by its place among all calls of the method, which 1.21.1 changed
     * (NeoForge asks {@code canSustainPlant} first in {@code ChorusFlowerBlock.canSurvive}): a {@code @Redirect} there would meet a call its handler does not
     * fit, and Mixin would leave out the whole class.
     */
    static boolean nameCountedCall(AnnotationNode injector, AnnotationNode at, List<String> hosts, String source) {
        Integer place = intValue(at, "ordinal");
        if (place == null || has(at, "target") || !"INVOKE".equals(string(at, "value")) || hosts == null || hosts.size() != 1) return false;
        List<Object> methods = stringList(injector, "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String sel)) return false;
        Matcher m = SELECTOR.matcher(sel);
        String[] call = m.matches() ? TargetRemap.countedCall(hosts.get(0), m.group(2), place, source) : null;
        if (call == null) return false;
        setValue(at, "target", call[0]);
        setValue(at, "ordinal", Integer.valueOf(call[1]));
        return true;
    }

    /**
     * Q rows of mixin-targets.tsv: a call one class makes by another method now, which the game still has for its other callers (so no {@code A} row
     * can speak for it). Only an {@code @Inject} stands beside a call without seeing it.
     */
    static boolean calledOtherwise(AnnotationNode injector, AnnotationNode at, List<String> hosts) {
        String target = string(at, "target");
        if (target == null || hosts == null || !INJECT.equals(injector.desc)) return false;
        for (String host : hosts) {
            String now = TargetRemap.calledOtherwise(host, target);
            if (now != null) {
                setString(at, "target", now);
                return true;
            }
        }
        return false;
    }

    /** O rows of mixin-targets.tsv: an {@code @At} without an ordinal, in a method where 1.21.1 added calls of its target, gets the 1.20.1 call's ordinal. */
    static boolean pinOrdinal(AnnotationNode injector, AnnotationNode at, List<String> hosts) {
        if (has(at, "ordinal") || hosts == null || hosts.isEmpty()) return false;
        String target = string(at, "target");
        if (target == null) return false;
        List<Object> methods = stringList(injector, "method");
        if (methods == null) return false;
        Integer pinned = null;
        for (Object m : methods) {
            if (!(m instanceof String sel)) continue;
            String name = sel;
            int semi = name.indexOf(';');
            if (name.startsWith("L") && semi > 0) name = name.substring(semi + 1);   // Lowner;name(desc)
            int paren = name.indexOf('(');
            if (paren >= 0) name = name.substring(0, paren);
            for (String host : hosts) {
                Integer o = TargetRemap.pinnedOrdinal(host, name, target);
                if (o == null) continue;
                if (pinned != null && !pinned.equals(o)) return false;   // two methods, two answers: leave it
                pinned = o;
            }
        }
        if (pinned == null) return false;
        at.visit("ordinal", pinned);
        return true;
    }

    private static boolean isDeadByAt(AnnotationNode injector) {
        if (injector.values == null) return false;
        for (int i = 0; i + 1 < injector.values.size(); i += 2) {
            if ("at".equals(injector.values.get(i)) && injector.values.get(i + 1) instanceof List<?> l && l.isEmpty()) return true;
        }
        return false;
    }

    private static Outcome atOutcome(String injector, MethodNode handler, AnnotationNode at, HostIndex idx) {
        Outcome o = atOutcomeInner(injector, handler, at, idx);
        if (o.kind != Kind.DEAD) return o;
        String t = string(at, "target");
        Matcher m = t == null ? null : AT_TARGET.matcher(t);
        return m != null && m.matches() ? o.at(m.group(1) + "." + m.group(2) + (m.group(3) == null ? "" : m.group(3))) : o;
    }

    /**
     * An A row that only renames the called method (same descriptor) also fits an injector whose handler sees the call's arguments: a {@code @ModifyArg}
     * (one argument, by type), or a {@code @WrapOperation} whose parameters before its {@code Operation} are the arguments of a call of the same kind
     * as the new one (static: the arguments; instance: the receiver, then the arguments). 1.20.1 {@code ItemStack.isSameItemSameTags(a, b)} is 1.21.1
     * {@code isSameItemSameComponents(a, b)}.
     */
    private static boolean sameShapeCall(String injector, MethodNode handler, String owner, String oldDesc, String moved, HostIndex idx) {
        String newDesc = moved.substring(moved.indexOf('('));
        if (!newDesc.equals(oldDesc)) {
            // a @ModifyArg of one argument: the only one of its type, at the same place in both calls
            Type[] ha = Type.getArgumentTypes(handler.desc);
            return injector.equals(MODIFY_ARG) && ha.length == 1 && ha[0].equals(Type.getReturnType(handler.desc))
                    && soleArgument(oldDesc, ha[0]) >= 0 && soleArgument(oldDesc, ha[0]) == soleArgument(newDesc, ha[0]);
        }
        if (injector.equals("Lorg/spongepowered/asm/mixin/injection/ModifyArg;")) return true;
        if (!injector.equals(WRAP_OPERATION)) return false;
        Boolean isStatic = idx.isStatic(owner, moved.substring(0, moved.indexOf('(')), newDesc);
        if (isStatic == null) return false;
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int op = -1;
        for (int i = 0; i < ha.length; i++) if (ha[i].getSort() == Type.OBJECT && ha[i].getInternalName().equals("com/llamalad7/mixinextras/injector/wrapoperation/Operation")) { op = i; break; }
        return op == Type.getArgumentTypes(oldDesc).length + (isStatic ? 0 : 1);
    }

    private static final String HOLDER = "Lnet/minecraft/core/Holder;";

    /** The one overload that differs from {@code old} only in taking a {@code Holder} where {@code old} took a Minecraft object, or null. */
    static String holderOverload(String old, List<String> chain) {
        Type[] was = Type.getArgumentTypes(old);
        String found = null;
        for (String d : new LinkedHashSet<>(chain)) {
            Type[] now = Type.getArgumentTypes(d);
            if (now.length != was.length || !Type.getReturnType(d).equals(Type.getReturnType(old))) continue;
            boolean fits = true;
            for (int i = 0; fits && i < now.length; i++)
                fits = now[i].equals(was[i]) || now[i].getDescriptor().equals(HOLDER) && was[i].getDescriptor().startsWith("Lnet/minecraft/");
            if (!fits) continue;
            if (found != null) return null;
            found = d;
        }
        return found;
    }

    /** The place of the only argument of type {@code t}, or -1. */
    private static int soleArgument(String desc, Type t) {
        return nthOfType(Type.getArgumentTypes(desc), t, -1);
    }

    private static Outcome atOutcomeInner(String injector, MethodNode handler, AnnotationNode at, HostIndex idx) {
        String kind = string(at, "value");
        String target = string(at, "target");
        if (kind == null || target == null) return Outcome.KEEP;
        boolean call = kind.equals("INVOKE") || kind.equals("INVOKE_ASSIGN");
        boolean field = kind.equals("FIELD");
        if (kind.equals("NEW") && AT_SELECTOR_ONLY.contains(injector)) {
            // one that only stands at the constructor or takes the made object
            Type made = newPoint(at, injector, null);
            CallShape1201.Row held = made == null ? null : heldNew(made, idx);
            return held == null ? Outcome.KEEP : Outcome.repair(held.target(), List.of());
        }
        if (!call && !field) return Outcome.KEEP;
        Matcher m = AT_TARGET.matcher(target);
        if (!m.matches()) return Outcome.KEEP;
        String owner = m.group(1);
        String name = m.group(2);
        String rest = m.group(3);
        if (unmappedOrSynthetic(name)) return Outcome.KEEP;
        String standIn = call && rest != null && rest.startsWith("(") ? TargetRemap.standInCall(owner, name, rest) : null;
        if (standIn != null) {
            return STAND_IN_CALL_OK.contains(injector) ? Outcome.repair(standIn, List.of())
                    : Outcome.dead("call " + name + rest + " is made by the layer's stand-in as a static call (" + standIn + ") and this injector mirrors its receiver");
        }
        boolean mc = owner.startsWith("net/minecraft/") || owner.startsWith("com/mojang/blaze3d/") || owner.startsWith("net/neoforged/neoforge/");
        // the event bus is a library: only an A row speaks for its calls (post answers the event now)
        if (!mc) {
            String bus = call && rest != null && injector.equals("Lorg/spongepowered/asm/mixin/injection/ModifyArg;") ? TargetRemap.at(owner, name, rest) : null;
            return bus == null ? Outcome.KEEP : Outcome.repair("L" + owner + ";" + bus, List.of());
        }
        if (!idx.hasClass(owner) && !(call && rest != null && AT_SELECTOR_ONLY.contains(injector) && TargetRemap.at(owner, name, rest) != null)) return Outcome.dead("class " + owner.replace('/', '.') + " does not exist in 1.21.1 (@At target " + name + ")");
        if (field) {
            Boolean has = idx.hasField(owner, name);
            return Boolean.FALSE.equals(has) ? Outcome.dead("field " + name + " does not exist in " + owner.replace('/', '.') + " (1.21.1)") : Outcome.EXACT;
        }
        if (rest == null || !rest.startsWith("(")) return Outcome.KEEP;
        String moved = TargetRemap.at(owner, name, rest);
        // a row without a descriptor: every call of that name in the method, the old ones in their old order
        if (moved != null && moved.indexOf('(') < 0) {
            if (INJECT.equals(injector) || MODIFY_VARIABLE.equals(injector)) return Outcome.repair("L" + TargetRemap.atOwner(owner, name, rest) + ";" + moved, List.of());
            moved = null;
        }
        String movedOwner = moved == null ? owner : TargetRemap.atOwner(owner, name, rest);
        if (moved != null && AT_SELECTOR_ONLY.contains(injector)) {
            // a handler that takes the call's value (@ModifyExpressionValue) needs the value of the old type
            if (!injector.equals(INJECT) && !injector.equals(MODIFY_VARIABLE)
                    && !Type.getReturnType(rest).equals(Type.getReturnType(moved.substring(moved.indexOf('(')))))
                return Outcome.dead("call " + name + rest + " is " + moved + " in 1.21.1, whose value has another type than this injector's handler takes");
            return Outcome.repair("L" + movedOwner + ";" + moved, List.of());
        }
        if (moved != null && movedOwner.equals(owner) && sameShapeCall(injector, handler, owner, rest, moved, idx))
            return Outcome.repair("L" + owner + ";" + moved, List.of());
        HostIndex.Lookup lk = idx.methods(owner, name);
        if (lk == null) return Outcome.KEEP;
        if (lk.gone()) return Outcome.dead("method " + name + " does not exist in " + owner.replace('/', '.') + " (1.21.1)");
        if (lk.chain().contains(rest)) return Outcome.EXACT;
        if (!lk.chainComplete()) return Outcome.KEEP;
        // the call of a method an M row re-signs, on the class or one that inherits it (Cat.finalizeSpawn, CatSpawner hooks): an @Inject only stands
        // beside it. Captured locals that differ in the 1.21.1 body skip the injection, as every local capture is made FAILSOFT
        TargetRemap.Entry row = INJECT.equals(injector) ? TargetRemap.method(owner, name, rest, idx.allSupers(owner)) : null;
        if (row != null && lk.chain().contains(row.newDesc())) return Outcome.repair("L" + owner + ";" + name + row.newDesc(), List.of());
        // an injector that only stands at the call or takes its value: a registry value the call passes in a Holder now (gameEvent, hasEffect) moves nothing
        String held = AT_SELECTOR_ONLY.contains(injector) ? holderOverload(rest, lk.chain()) : null;
        // one that does not take the call's value stands at a call that answers a holder now as well (getEffect, getAttribute)
        if (held == null && (INJECT.equals(injector) || MODIFY_VARIABLE.equals(injector))) held = heldOverload(rest, lk.chain());
        // the same arguments with another answer (ChunkStorage.write returns its future now): a hook that only stands at the call takes neither
        if (held == null && kind.equals("INVOKE") && (INJECT.equals(injector) || MODIFY_VARIABLE.equals(injector))) {
            String arguments = rest.substring(0, rest.indexOf(')') + 1);
            List<String> same = lk.chain().stream().filter(d -> d.startsWith(arguments)).distinct().toList();
            if (same.size() == 1) held = same.get(0);
        }
        if (held != null) return Outcome.repair("L" + owner + ";" + name + held, List.of());
        List<String> c = additions(rest, lk.chain());
        if (c.size() != 1) return Outcome.dead("call " + name + rest + " has another signature in 1.21.1 and no overload is the old one with parameters added");
        String newTarget = "L" + owner + ";" + name + c.get(0);
        if (AT_SELECTOR_ONLY.contains(injector)) return Outcome.repair(newTarget, List.of());
        return Outcome.dead("call " + name + rest + " gained parameters in 1.21.1 and the handler of this injector mirrors the call");
    }

    // ---- helpers ------------------------------------------------------------------------------------------------------------

    /** The injector annotations of a handler (visible and invisible). */
    static List<AnnotationNode> injectorAnnotations(MethodNode m) {
        List<AnnotationNode> out = new ArrayList<>();
        for (List<AnnotationNode> l : Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) if (INJECTORS.contains(a.desc)) out.add(a);
        }
        return out;
    }

    private static boolean hasMixinAnnotation(MethodNode m) {
        for (List<AnnotationNode> l : Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) if (a.desc.startsWith("Lorg/spongepowered/asm/mixin/") || a.desc.startsWith("Lcom/llamalad7/mixinextras/")) {
                if (!a.desc.equals("Lorg/spongepowered/asm/mixin/Unique;")) return true;
            }
        }
        return false;
    }

    private static boolean referenced(ClassNode node, MethodNode target) {
        for (MethodNode m : node.methods) {
            if (m == target) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof MethodInsnNode mi && mi.owner.equals(node.name) && mi.name.equals(target.name) && mi.desc.equals(target.desc)) return true;
                if (in instanceof InvokeDynamicInsnNode d) {
                    for (Object arg : d.bsmArgs) {
                        if (arg instanceof Handle h && h.getOwner().equals(node.name) && h.getName().equals(target.name) && h.getDesc().equals(target.desc)) return true;
                    }
                }
            }
        }
        return false;
    }

    private static String describe(List<ParamAlignment.Insert> ins) {
        StringBuilder sb = new StringBuilder();
        for (ParamAlignment.Insert i : ins) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(Type.getType(i.desc()).getClassName()).append(" at ").append(i.index());
        }
        return sb.toString();
    }

    private static String paramText(List<Type> types) {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 0; i < types.size(); i++) sb.append(i > 0 ? ", " : "").append(types.get(i).getClassName());
        return sb.append(')').toString();
    }

    private static String simple(String desc) {
        return desc;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> castList(List<?> l) {
        return (List<Object>) l;
    }

    /** The mutable list value of an annotation key, or null (a single string is turned into a list). */
    static List<Object> stringList(AnnotationNode a, String key) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (!key.equals(a.values.get(i))) continue;
            Object v = a.values.get(i + 1);
            if (v instanceof List<?> l) return castList(l);
            if (v instanceof String s) {
                List<Object> l = new ArrayList<>(List.of(s));
                a.values.set(i + 1, l);
                return l;
            }
        }
        return null;
    }

    private static void setValue(AnnotationNode a, String key, Object value) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) {
            a.values.set(i + 1, value);
            return;
        }
        a.values.addAll(List.of(key, value));
    }

    static void setList(AnnotationNode a, String key, List<Object> value) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) a.values.set(i + 1, value);
    }

    private static boolean has(AnnotationNode a, String key) {
        if (a.values == null) return false;
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return true;
        return false;
    }

    static String string(AnnotationNode a, String key) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (!key.equals(a.values.get(i))) continue;
            Object v = a.values.get(i + 1);
            if (v instanceof String s) return s;
            if (v instanceof String[] e && e.length == 2) return e[1];
        }
        return null;
    }

    private static void setString(AnnotationNode a, String key, String value) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) a.values.set(i + 1, value);
    }
}
