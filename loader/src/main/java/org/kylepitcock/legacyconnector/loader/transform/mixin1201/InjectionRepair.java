package org.kylepitcock.legacyconnector.loader.transform.mixin1201;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Iterator;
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
import org.objectweb.asm.tree.MethodInsnNode;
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
    private static final Set<String> INJECTORS = Set.of(INJECT, REDIRECT, "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;",
            MODIFY_VARIABLE, "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;", "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;",
            "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", "Lcom/llamalad7/mixinextras/injector/ModifyReceiver;",
            "Lcom/llamalad7/mixinextras/injector/WrapWithCondition;", "Lcom/llamalad7/mixinextras/injector/v2/WrapWithCondition;",
            "Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;", "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;");
    private static final Pattern SELECTOR = Pattern.compile("^(L[^;]+;)?([A-Za-z0-9_$<>]+)(\\(.*)?$");
    private static final Pattern AT_TARGET = Pattern.compile("^L([^;]+);([A-Za-z0-9_$<>]+)(\\(.*|:.*)?$");

    /** What the proof found, summed over the mod. */
    public static final class Counts {
        public int exact;
        public int repaired;
        public int dropped;
        public int unproven;
        public int atExact;
        public int atRepaired;
        public int atDropped;
        /** Handlers that got parameters inserted (their class needs its frames recomputed). */
        public int handlersChanged;
        /** One line per repaired or dropped injection, for the compatibility report. */
        public final List<String> notes = new ArrayList<>();
        /** One entry per dropped injection or injection point: {@code kind TAB owner.name+descriptor TAB reason} (kind: method, at), for the census tool. */
        public final List<String> droppedTargets = new ArrayList<>();

        public String summary() {
            return exact + " injection selector(s) exact in 1.21.1, " + repaired + " re-signed for added parameters, " + dropped + " dropped (target gone or not repairable), "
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
        if (hosts.isEmpty()) return false;
        boolean changed = false;
        for (MethodNode handler : new ArrayList<>(node.methods)) {
            List<AnnotationNode> injectors = injectorAnnotations(handler);
            if (injectors.isEmpty()) continue;
            if (headCaptures(node, handler, injectors, hosts, idx, hints, counts)) {
                changed = true;
                injectors = injectorAnnotations(handler);
                if (injectors.isEmpty()) continue;
            }
            changed |= repairHandler(node, handler, injectors, hosts, idx, hints, counts);
        }
        return changed;
    }

    private static boolean repairHandler(ClassNode node, MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx,
            Map<AnnotationNode, List<String>> hints, Counts counts) {
        String id = node.name + "." + handler.name + simple(handler.desc);
        boolean trimmed = scopedRetarget(handler, injectors, hosts, id, counts);
        trimmed |= trimUnreadCaptures(handler, injectors, hosts, idx, id, counts);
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
                Outcome o = methods.get(i) instanceof String s ? selectorOutcome(a, handler, s, i < hs.size() ? hs.get(i) : null, hosts, idx) : Outcome.KEEP;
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
        boolean makeStatic = false;
        if ((handler.access & Opcodes.ACC_STATIC) == 0) {
            boolean usesThis = readsThis(handler);
            for (Item it : items) {
                for (int i = 0; i < it.outcomes.size(); i++) {
                    Outcome o = it.outcomes.get(i);
                    if (o.kind == Kind.DEAD || o.kind == Kind.REMAP) continue;
                    String sel = o.kind == Kind.REPAIR ? o.selector : it.methods.get(i) instanceof String s ? s : null;
                    if (sel == null || !staticTarget(sel, hosts, idx)) continue;
                    if (usesThis) it.outcomes.set(i, Outcome.dead("target " + sel + " is static in 1.21.1 and the handler " + handler.name + " reads the mixin instance"));
                    else makeStatic = true;
                }
            }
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
            if (!dead.contains(it.a) && callShape(node, handler, it.a, id, counts)) changed = true;
            // the injection points
            if (atProof(it.a, handler, id, idx, counts, hosts)) changed = true;
            if (isDeadByAt(it.a)) dead.add(it.a);
            TargetRemap.Entry re = remaps.get(it.a);
            if (re != null && !dead.contains(it.a) && (it.methods.size() != 1
                    || !TargetRemap.wrap(node, handler, it.a, re))) dead.add(it.a);
        }
        if (resign && changed && HandlerResigner.resign(handler, handlerInserts)) counts.handlersChanged++;
        // the mirror case: a static handler of a target 1.21.1 made an instance method (DamageSource.playerAttack is DamageSources.playerAttack):
        // a static handler never reads an instance, so it becomes an instance method of the same body (callback injectors need the same modifier)
        if ((handler.access & Opcodes.ACC_STATIC) != 0 && !makeStatic) {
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
        if (!dead.isEmpty() && !hasMixinAnnotation(handler) && !referenced(node, handler)) node.methods.remove(handler);
        return changed || trimmed;
    }

    // ---- a @ModifyVariable at HEAD of a parameter of a reshaped method ------------------------------------------------------------

    /**
     * A {@code @ModifyVariable} at {@code HEAD} that selects a parameter by its type (implicitly, or by {@code ordinal}; no index or name) of a method whose
     * parameters 1.21.1 changed ({@code M} row of mixin-targets.tsv). The one path for this case of every version that ends at stage D.
     * <ul>
     * <li>The row keeps the parameter, and the new parameters hold its type in the same order: the same selection picks it, so only the selector moves.</li>
     * <li>The row rebuilds it from the new parameters (a fresh PoseStack, the partial tick of a DeltaTracker; libraries keep the render pose and partial
     * tick of {@code LevelRenderer.renderLevel} that way): Mixin would fail the whole class ("implicit variable modifier injection failed"), so the
     * injection becomes an {@code @Inject} at the head of the new method. Its added handler ({@link TargetRemap#headCaptureWrapper}) calls the mod's
     * handler with the old value rebuilt by the row; the answer replaces nothing (the variable is gone), which the report notes. The {@code @Inject}
     * keeps the injector's {@code require} and is visible or invisible as the injector was.</li>
     * </ul>
     */
    static boolean headCaptures(ClassNode node, MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx,
            Map<AnnotationNode, List<String>> hints, Counts counts) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        Type ret = Type.getReturnType(handler.desc);
        if (ha.length != 1 || !ha[0].equals(ret)) return false;
        boolean changed = false;
        for (AnnotationNode a : injectors) {
            if (!MODIFY_VARIABLE.equals(a.desc) || has(a, "index") || has(a, "name")) continue;
            List<Object> methods = stringList(a, "method");
            AnnotationNode at = singleAt(a);
            if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String sel) || at == null || !"HEAD".equals(string(at, "value"))) continue;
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
                if (e == null || e.valueAdapted() || e.returnConverted()) continue;
                String newName = TargetRemap.renamed(owner, m.group(2), supers);
                HostIndex.Lookup lk = idx.methods(owner, newName);
                if (lk.gone() || !lk.declared().contains(e.newDesc())) continue;
                Type[] oldArgs = Type.getArgumentTypes(old);
                if (e.argMap().size() != oldArgs.length) continue;
                int p = nthOfType(oldArgs, ret, ord);
                if (p < 0) continue;
                String prefix = m.group(1) == null ? "" : m.group(1);
                String newSel = prefix + newName + e.newDesc();
                String tok = e.argMap().get(p).trim();
                String id = "Mixin " + node.name + "." + handler.name + ": @ModifyVariable at the head of " + sel;
                if (tok.indexOf('@') < 0) {
                    // the parameter is still there: the same selection picks it when the new parameters hold the type in the same order
                    Type[] na = Type.getArgumentTypes(e.newDesc());
                    int i = Integer.parseInt(tok);
                    if (i < 0 || i >= na.length || !na[i].equals(ret) || nthOfType(na, ret, ord) != i) continue;
                    setList(a, "method", new ArrayList<>(List.of(newSel)));
                    counts.repaired++;
                    counts.notes.add(id + " reads parameter " + p + " (" + ret.getClassName() + "), which 1.21.1 keeps as parameter " + i + "; it follows to " + newSel);
                    changed = true;
                    break;
                }
                MethodNode w = TargetRemap.headCaptureWrapper(node, handler, e, p);
                if (w == null) continue;
                AnnotationNode inject = new AnnotationNode(INJECT);
                inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(newSel)), "at", new ArrayList<>(List.of(atHead()))));
                Object require = value(a, "require");
                if (require != null) inject.values.addAll(List.of("require", require));
                boolean visible = handler.visibleAnnotations != null && handler.visibleAnnotations.remove(a);
                if (!visible && handler.invisibleAnnotations != null) handler.invisibleAnnotations.remove(a);
                if (visible) w.visibleAnnotations = new ArrayList<>(List.of(inject));
                else w.invisibleAnnotations = new ArrayList<>(List.of(inject));
                counts.repaired++;
                counts.notes.add(id + " read parameter " + p + " (" + ret.getClassName() + "), which 1.21.1 removed; it runs at the head of " + newSel
                        + " with the value rebuilt for it, and its answer replaces nothing");
                changed = true;
                break;
            }
        }
        return changed;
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
        boolean changed = false;
        Type modified = Type.getReturnType(handler.desc);
        for (AnnotationNode a : injectors) {
            if (INJECT.equals(a.desc)) {
                changed |= scopedInject(a, hosts, id, counts);
                continue;
            }
            if (!MODIFY_ARG.equals(a.desc)) continue;
            List<Object> methods = stringList(a, "method");
            if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String sel)) continue;
            AnnotationNode at = singleAt(a);
            Integer index = intValue(a, "index");
            if (at == null || index == null) continue;
            String target = string(at, "target");
            Matcher m = SELECTOR.matcher(sel);
            if (target == null || !m.matches() || m.group(3) == null) continue;
            List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
            for (String owner : owners) {
                TargetRemap.Scoped s = TargetRemap.scoped(owner, m.group(2), m.group(3), target);
                if (s == null) continue;
                int open = s.atNew().indexOf('(');
                if (open < 0) continue;
                Type[] args = Type.getArgumentTypes(s.atNew().substring(open));
                if (index < 0 || index >= args.length || !args[index].equals(modified)) continue;
                String prefix = m.group(1) == null ? "" : m.group(1);
                setList(a, "method", new ArrayList<>(List.of(prefix + s.newName() + s.newDesc())));
                setString(at, "target", s.atNew());
                counts.notes.add("Mixin " + id + ": @ModifyArg into " + sel + " moved with its call to " + s.newName() + s.newDesc() + " at " + s.atNew());
                changed = true;
                break;
            }
        }
        return changed;
    }

    /**
     * An {@code @Inject} at a call 1.21.1 no longer makes, into a method whose old work the layer's own mixin runs in a put-back method of the same
     * parameters ({@code S} row with the old descriptor as new one): selector and call move together, the handler and its captured locals stay as they are
     * (the put-back method holds the locals the old method had at that call).
     */
    private static boolean scopedInject(AnnotationNode a, List<String> hosts, String id, Counts counts) {
        List<Object> methods = stringList(a, "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String sel)) return false;
        AnnotationNode at = singleAt(a);
        String target = at == null ? null : string(at, "target");
        Matcher m = SELECTOR.matcher(sel);
        if (target == null || !m.matches() || m.group(3) == null) return false;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        for (String owner : owners) {
            TargetRemap.Scoped s = TargetRemap.scoped(owner, m.group(2), m.group(3), target);
            if (s == null || !s.newDesc().equals(m.group(3))) continue;
            String prefix = m.group(1) == null ? "" : m.group(1);
            setList(a, "method", new ArrayList<>(List.of(prefix + s.newName() + s.newDesc())));
            setString(at, "target", s.atNew());
            counts.notes.add("Mixin " + id + ": @Inject into " + sel + " at " + target + " moved with its call to " + s.newName() + " at " + s.atNew()
                    + " (the layer runs the old work there)");
            return true;
        }
        return false;
    }

    private static AnnotationNode singleAt(AnnotationNode a) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (!"at".equals(a.values.get(i))) continue;
            Object v = a.values.get(i + 1);
            if (v instanceof AnnotationNode n && AT.equals(n.desc)) return n;
            if (v instanceof List<?> l && l.size() == 1 && l.get(0) instanceof AnnotationNode n && AT.equals(n.desc)) return n;
        }
        return null;
    }

    private static Integer intValue(AnnotationNode a, String key) {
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
    static boolean readsThis(MethodNode handler) {
        for (AbstractInsnNode insn : handler.instructions) {
            if (insn instanceof org.objectweb.asm.tree.VarInsnNode v && v.var == 0) return true;
            if (insn instanceof org.objectweb.asm.tree.IincInsnNode v && v.var == 0) return true;
        }
        return false;
    }

    /** Makes an instance method that never uses {@code this} static: every local moves down one slot (frames are recomputed for changed handlers). */
    static void makeStatic(MethodNode handler) {
        // Mixin refuses non-private static methods in a mixin; a handler is only called by the injection
        handler.access = (handler.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC;
        for (AbstractInsnNode insn : handler.instructions) {
            if (insn instanceof org.objectweb.asm.tree.VarInsnNode v) v.var--;
            else if (insn instanceof org.objectweb.asm.tree.IincInsnNode v) v.var--;
        }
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
     * parameters. When 1.21.1 retyped trailing parameters (a {@code boolean} flag became a {@code Stream} of holders) and the handler never reads the ones it
     * captured there, they are dropped from the handler: it captures the prefix that still matches, and behaves exactly as before. A handler that reads
     * such a parameter is left to the proof below (no faithful value exists for it).
     */
    static boolean trimUnreadCaptures(MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx, String id, Counts counts) {
        if (injectors.size() != 1 || !MODIFY_RETURN.equals(injectors.get(0).desc)) return false;
        List<Object> methods = stringList(injectors.get(0), "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String text)) return false;
        Matcher m = SELECTOR.matcher(text);
        if (!m.matches() || m.group(3) != null || unmappedOrSynthetic(m.group(2))) return false;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        if (owners.size() != 1 || !idx.hasClass(owners.get(0))) return false;
        String owner = owners.get(0);
        HostIndex.Lookup lk = idx.methods(owner, TargetRemap.renamed(owner, m.group(2), idx.allSupers(owner)));
        if (lk == null || lk.declared().size() != 1) return false;
        Type[] ha;
        try {
            ha = Type.getArgumentTypes(handler.desc);
        } catch (RuntimeException e) {
            return false;
        }
        String target = lk.declared().get(0);
        Type[] ta = Type.getArgumentTypes(target);
        if (ha.length < 2 || !ha[0].equals(Type.getReturnType(target)) || !ha[0].equals(Type.getReturnType(handler.desc))) return false;
        int captured = ha.length - 1;
        int keep = 0;
        while (keep < captured && keep < ta.length && ha[1 + keep].equals(ta[keep])) keep++;
        if (keep == captured) return false; // already a valid prefix
        if (convertRetypedCaptures(handler, ha, ta, keep, text, owner, m.group(2), target, id, counts)) return true;
        if (hasParamAnnotations(handler, 1 + keep, ha.length)) return false;
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        int from = isStatic ? 0 : 1;
        for (int i = 0; i < 1 + keep; i++) from += ha[i].getSize();
        int to = from;
        for (int i = 1 + keep; i < ha.length; i++) to += ha[i].getSize();
        for (AbstractInsnNode insn = handler.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            int v = insn instanceof org.objectweb.asm.tree.VarInsnNode vi ? vi.var : insn instanceof org.objectweb.asm.tree.IincInsnNode ii ? ii.var : -1;
            if (v >= from && v < to) return false; // reads (or writes) a dropped parameter
        }
        for (var list : Arrays.asList(handler.visibleLocalVariableAnnotations, handler.invisibleLocalVariableAnnotations)) {
            if (list == null) continue;
            for (var a : list) for (int slot : a.index) if (slot >= from && slot < to) return false;
        }
        StringBuilder dropped = new StringBuilder();
        for (int i = 1 + keep; i < ha.length; i++) dropped.append(dropped.length() == 0 ? "" : ", ").append(ha[i].getClassName());
        // the dropped slots become ordinary (unused) locals; nothing above them moves
        if (handler.localVariables != null) {
            final int f = from, t = to;
            handler.localVariables.removeIf(lv -> lv.index >= f && lv.index < t);
        }
        handler.visibleParameterAnnotations = truncate(handler.visibleParameterAnnotations, 1 + keep);
        handler.invisibleParameterAnnotations = truncate(handler.invisibleParameterAnnotations, 1 + keep);
        if (handler.visibleParameterAnnotations != null) handler.visibleAnnotableParameterCount = 1 + keep;
        if (handler.invisibleParameterAnnotations != null) handler.invisibleAnnotableParameterCount = 1 + keep;
        handler.desc = Type.getMethodDescriptor(Type.getReturnType(handler.desc), Arrays.copyOf(ha, 1 + keep));
        handler.parameters = null;
        handler.signature = null;
        counts.repaired++;
        counts.handlersChanged++;
        counts.notes.add("Mixin " + id + ": injection into " + text + " re-signed for 1.21.1: captured parameter(s) " + dropped
                + " dropped from the handler (retyped in 1.21.1, never read by the handler), target is now " + owner.replace('/', '.') + "." + m.group(2) + target);
        return true;
    }

    /**
     * The captured parameters 1.21.1 retyped to a type that still carries the old value: the handler takes the new type and turns it back into the old one
     * on entry, into the same slot, so its body reads what it read in 1.20.1. A map id {@code int} is a {@code MapId} ({@code id()}); a registry object
     * passed directly is a {@code Holder} of it ({@code value()}). All captured parameters past the matching prefix must convert; otherwise nothing changes.
     */
    private static boolean convertRetypedCaptures(MethodNode handler, Type[] ha, Type[] ta, int keep, String text, String owner, String name, String target,
            String id, Counts counts) {
        int captured = ha.length - 1;
        if (captured > ta.length) return false;
        for (int i = keep; i < captured; i++) if (!ha[1 + i].equals(ta[i]) && conversion(ta[i], ha[1 + i]) == null) return false;
        if (hasParamAnnotations(handler, 1 + keep, ha.length)) return false;
        org.objectweb.asm.tree.InsnList entry = new org.objectweb.asm.tree.InsnList();
        int slot = (handler.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (int i = 0; i < 1 + keep; i++) slot += ha[i].getSize();
        Type[] next = ha.clone();
        StringBuilder converted = new StringBuilder();
        for (int i = keep; i < captured; i++) {
            Type was = ha[1 + i];
            if (!was.equals(ta[i])) {
                entry.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, slot));
                entry.add(conversion(ta[i], was));
                if (was.getSort() == Type.OBJECT) entry.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, was.getInternalName()));
                entry.add(new org.objectweb.asm.tree.VarInsnNode(was.getOpcode(Opcodes.ISTORE), slot));
                next[1 + i] = ta[i];
                converted.append(converted.length() == 0 ? "" : ", ").append(was.getClassName()).append(" <- ").append(ta[i].getClassName());
            }
            slot += was.getSize();
        }
        handler.instructions.insert(entry);
        handler.maxStack = Math.max(handler.maxStack, 1);
        handler.desc = Type.getMethodDescriptor(Type.getReturnType(handler.desc), next);
        handler.parameters = null;
        handler.signature = null;
        counts.repaired++;
        counts.handlersChanged++;
        counts.notes.add("Mixin " + id + ": injection into " + text + " re-signed for 1.21.1: captured parameter(s) " + converted
                + " converted back on entry (retyped in 1.21.1), target is now " + owner.replace('/', '.') + "." + name + target);
        return true;
    }

    /** The call that turns a 1.21.1 parameter of type {@code now} into the 1.20.1 value of type {@code was} (same slot size), or null when there is none. */
    private static MethodInsnNode conversion(Type now, Type was) {
        if (now.getSort() != Type.OBJECT) return null;
        if (now.getInternalName().equals("net/minecraft/world/level/saveddata/maps/MapId") && was.getSort() == Type.INT) {
            return new MethodInsnNode(Opcodes.INVOKEVIRTUAL, now.getInternalName(), "id", "()I", false);
        }
        if (now.getInternalName().equals("net/minecraft/core/Holder") && was.getSort() == Type.OBJECT && !was.getInternalName().equals("java/lang/Object")
                && !was.getInternalName().equals("net/minecraft/core/Holder")) {
            return new MethodInsnNode(Opcodes.INVOKEINTERFACE, now.getInternalName(), "value", "()Ljava/lang/Object;", true);
        }
        return null;
    }

    private static boolean hasParamAnnotations(MethodNode handler, int fromIndex, int count) {
        for (List<AnnotationNode>[] p : Arrays.asList(handler.visibleParameterAnnotations, handler.invisibleParameterAnnotations)) {
            if (p == null) continue;
            if (p.length != count) return true; // abbreviated table: not a shape we know
            for (int i = fromIndex; i < p.length; i++) if (p[i] != null && !p[i].isEmpty()) return true;
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static List<AnnotationNode>[] truncate(List<AnnotationNode>[] p, int n) {
        return p == null ? null : (List<AnnotationNode>[]) Arrays.copyOf(p, n);
    }

    // ---- method selectors ---------------------------------------------------------------------------------------------------

    private static Outcome selectorOutcome(AnnotationNode a, MethodNode handler, String text, String hint, List<String> hosts, HostIndex idx) {
        Matcher m = SELECTOR.matcher(text);
        if (!m.matches()) return Outcome.KEEP;
        String ownerPart = m.group(1);
        String name = m.group(2);
        String desc = m.group(3);
        if (desc != null && desc.indexOf(')') < 0) return Outcome.KEEP;
        if (unmappedOrSynthetic(name)) return Outcome.KEEP;
        List<String> owners = ownerPart != null ? List.of(ownerPart.substring(1, ownerPart.length() - 1)) : hosts;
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

    private static final Pattern UNMAPPED = Pattern.compile("^(m|f)_\\d+_$|^(method|field)_\\d+$|^func_\\d+_\\w+$");

    /** Names the proof does not judge: synthetic members of vanilla, and SRG or intermediary names that no table moved (a name that is not Mojang's proves nothing). */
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
            if (moved != null && (lk.gone() || !lk.declared().contains(old))) return Outcome.repair((ownerPart == null ? "" : ownerPart) + moved + old, List.of());
        }
        Outcome o = oneInner(idx, injector, handler, owner, ownerPart, name, desc, hint, lk, a);
        // a renamed target is reachable only through its table remap (any other repair would keep the old name)
        String renamed = TargetRemap.renamed(owner, name, idx.allSupers(owner));
        if (!renamed.equals(name) && o.kind != Kind.DEAD && o.kind != Kind.REMAP) {
            // a pure rename (same descriptor, the proof found the method under its new name): the selector takes the new name; anything else needs an M row
            String prefix = ownerPart == null ? "" : ownerPart;
            if (o.kind == Kind.EXACT || o.kind == Kind.KEEP) o = Outcome.repair(prefix + renamed + (desc == null ? "" : desc), List.of());
            else if (o.kind == Kind.REPAIR && o.selector.startsWith(prefix + name)) o = Outcome.repair(prefix + renamed + o.selector.substring((prefix + name).length()), o.inserts);
            else o = Outcome.dead("method " + name + " was renamed to " + renamed + " in 1.21.1 and no table row rebuilds its old parameters");
        }
        return o.kind == Kind.DEAD ? o.at(owner + "." + name + (desc != null ? desc : hint != null ? hint : "")) : o;
    }

    /** The descriptor of a void method taking the parameters an @Inject handler captures (those before its callback), or null without a callback. */
    private static String capturedVoidDesc(MethodNode handler) {
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int cb = HandlerResigner.callbackIndex(ha);
        if (cb < 0) return null;
        return Type.getMethodDescriptor(Type.VOID_TYPE, Arrays.copyOfRange(ha, 0, cb));
    }

    private static Outcome oneInner(HostIndex idx, String injector, MethodNode handler, String owner, String ownerPart, String name, String desc, String hint, HostIndex.Lookup lk, AnnotationNode a) {
        String prefix = ownerPart == null ? "" : ownerPart;
        String original = prefix + name + (desc == null ? "" : desc);
        if (lk.gone()) return Outcome.dead("method " + name + " does not exist in " + owner.replace('/', '.') + " (1.21.1)");
        if (lk.declared().isEmpty()) return Outcome.KEEP; // only inherited (Mixin does not inject there) or the chain is unknown: nothing provable
        // a static target needs a static handler; an instance target takes either
        List<String> decl = new ArrayList<>();
        for (String d : lk.declared()) if (!Boolean.TRUE.equals(idx.isStatic(owner, name, d)) || (handler.access & Opcodes.ACC_STATIC) != 0) decl.add(d);
        // a target whose descriptor 1.21.1 kept but whose argument now holds other things (RenderBuffers.put's map of BufferBuilders is one of their
        // memory): an M row flagged adapt hands the handler an adapted argument through a wrapper
        if (INJECT.equals(injector)) {
            String same = desc != null ? desc : lk.declared().size() == 1 ? lk.declared().get(0) : null;
            TargetRemap.Entry re = same == null || !lk.declared().contains(same) ? null : TargetRemap.method(owner, name, same, idx.allSupers(owner));
            if (re != null && re.adapt() && re.newDesc().equals(same)) return Outcome.remap(prefix + name + same, re);
        }
        if (desc != null && lk.declared().contains(desc)) return Outcome.EXACT;
        boolean inject = INJECT.equals(injector);
        if (MODIFY_RETURN.equals(injector)) {
            // a target whose return type changed (double -> Vec3): the table's value adapter wraps the handler
            String o = desc != null ? desc : hint != null ? hint : TargetRemap.uniqueOldDescriptor(owner, name, List.of(), idx.allSupers(owner));
            TargetRemap.Entry re = o == null ? null : TargetRemap.method(owner, name, o, idx.allSupers(owner));
            if (re != null && re.valueAdapted() && lk.declared().contains(re.newDesc()))
                return Outcome.remap(prefix + TargetRemap.renamed(owner, name, idx.allSupers(owner)) + re.newDesc(), re);
        }
        if (!inject) {
            if (desc == null) return Outcome.EXACT;
            List<String> c = additions(desc, decl);
            if (c.size() != 1) {
                Outcome moved = movedByTable(idx, injector, handler, a, owner, prefix, name, desc, lk);
                if (moved != null) return moved;
                // a @ModifyConstant / @ModifyVariable(argsOnly) that captures no target parameter, or a prefix 1.21.1 kept, never sees the changed ones:
                // it follows the one overload with that prefix and the old return type (BannerDuplicateRecipe.matches(CraftingContainer, Level) ->
                // matches(CraftingInput, Level))
                String kept = keptPrefixOverload(injector, handler, a, desc, decl, idx::allSupers);
                if (kept != null) return Outcome.repair(prefix + name + kept, List.of());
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
        if (old == null && !captured.isEmpty() && !lk.declared().isEmpty() && !localsCapture && lk.declared().stream().noneMatch(d -> captured.equals(Arrays.asList(Type.getArgumentTypes(d))))) old = TargetRemap.uniqueOldDescriptor(owner, name, captured, idx.allSupers(owner));
        if (old != null && !localsCapture) {
            // a vanilla method whose parameters 1.21.1 reordered or removed: the table gives the new descriptor and the sources of the old arguments
            TargetRemap.Entry re = TargetRemap.method(owner, name, old, idx.allSupers(owner));
            if (re != null && lk.declared().contains(re.newDesc()) && isPrefix(captured, Arrays.asList(Type.getArgumentTypes(old)))
                    && (re.returnConverted() ? !voidCb && Type.getReturnType(re.newDesc()).getSort() == Type.VOID : callbackFits(voidCb, re.newDesc()))
                    && captured.size() <= re.argMap().size()) {
                return Outcome.remap(prefix + TargetRemap.renamed(owner, name, idx.allSupers(owner)) + re.newDesc(), re);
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
            for (String d : decl) if (callbackFits(voidCb, d) && captured.equals(Arrays.asList(Type.getArgumentTypes(d)))) {
                // Mixin takes all target parameters or none: a prefix is no valid handler. A name-only selector that 1.21.1 made ambiguous (a new overload,
                // ClientLevel.playLocalSound(Entity, SoundEvent, ...) next to the old (double, double, double, ...)) would hit the overload the handler does not
                // fit and fail the whole class: pin the one overload the handler captures.
                List<String> fitting = new ArrayList<>();
                for (String e : decl) if (callbackFits(voidCb, e) && captured.equals(Arrays.asList(Type.getArgumentTypes(e)))) fitting.add(e);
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
            if (cands.size() != 1) return localsCapture ? Outcome.KEEP : Outcome.dead("no overload of " + name + " takes the handler's parameters " + paramText(captured) + " (the 1.21.1 signature differs and the change is not an added parameter)");
            return finish(original, decl.size() > 1 ? prefix + name + cands.get(0) : original, leading(ins, captured.size()));
        }
        // the old signature is known (descriptor in the annotation, or from the refmap)
        Type[] oldArgs = Type.getArgumentTypes(old);
        if (desc == null && lk.declared().contains(old)) return Outcome.EXACT;
        if (!isPrefix(captured, Arrays.asList(oldArgs))) return Outcome.KEEP;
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
            if (localsCapture) return Outcome.KEEP;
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
                return Outcome.remap(prefix + name + graphics, new TargetRemap.Entry(graphics, args, "", List.of("graphics")));
            }
            return Outcome.dead("signature of " + name + old + " changed in 1.21.1 and is not the old one with parameters added");
        }
        List<ParamAlignment.Insert> needed = leading(ParamAlignment.pureInsertions(old, c.get(0)), captured.size());
        return finish(original, desc != null || decl.size() > 1 ? prefix + name + c.get(0) : original, needed);
    }

    private static final String MODIFY_CONSTANT = "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;";
    private static final String MODIFY_ARGS = "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;";
    private static final String MODIFY_EXPRESSION = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";
    private static final String WRAP_OPERATION = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;";

    /**
     * An injector without a callback ({@code @Redirect}, {@code @ModifyConstant}, {@code @ModifyArg}, MixinExtras' value and operation wrappers) into a vanilla
     * method whose parameters 1.21.1 reshaped (an M row of mixin-targets.tsv): it acts inside the body and never sees the target's parameters, so when the
     * handler takes only what its injection point hands it (no captured target arguments, no sugar) the selector just takes the new descriptor; the
     * injection point is proven as for any other injector (and, as all injectors of a translated mixin, applies where it still exists: require 0).
     * A {@code @ModifyVariable} at HEAD of a parameter was already handled by {@link #headCaptures}. Null when this does not apply.
     */
    private static Outcome movedByTable(HostIndex idx, String injector, MethodNode handler, AnnotationNode a, String owner, String prefix, String name, String desc,
            HostIndex.Lookup lk) {
        TargetRemap.Entry re = TargetRemap.method(owner, name, desc, idx.allSupers(owner));
        if (re == null || !lk.declared().contains(re.newDesc()) || re.instance() || re.argMap().size() != Type.getArgumentTypes(desc).length) return null;
        Type[] ha = Type.getArgumentTypes(handler.desc);
        String selector = prefix + name + re.newDesc();
        if (MODIFY_VARIABLE.equals(injector)) return null;
        if (!Type.getReturnType(desc).equals(Type.getReturnType(re.newDesc())) && MODIFY_RETURN.equals(injector)) return null;
        AnnotationNode at = singleAt(a);
        String gone = callGone(idx, at);
        if (gone != null) return Outcome.dead("signature of " + name + desc + " changed in 1.21.1, and the call " + gone + " the injector hooks is not made there");
        int natural = switch (injector) {
            case MODIFY_CONSTANT, MODIFY_ARGS, MODIFY_EXPRESSION, MODIFY_RETURN -> 1;
            case MODIFY_ARG -> ha.length == 1 ? 1 : invokeNatural(idx, at, false);
            case REDIRECT -> invokeNatural(idx, at, true);
            case WRAP_OPERATION -> {
                int n = invokeNatural(idx, at, true);
                yield n < 0 ? -1 : n + 1;
            }
            default -> -1;
        };
        if (natural < 0 || ha.length != natural) return null;
        return Outcome.repair(selector, List.of());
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
        if (st == null) return -1;
        return st ? args : args + 1;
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
    /** The pose stack of a {@code GuiGraphics}, made the current graphics of the 1.19.2 GUI helpers. */
    static final String POSE_OF = "org/kylepitcock/legacyconnector/v1_19_2/migrate/Gui1192.pose";

    /** The one overload that is {@code oldDesc} with some {@code PoseStack} parameters now {@code GuiGraphics}, or null. */
    static String graphicsOverload(String oldDesc, List<String> candidates, boolean voidCb) {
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

    private static boolean isPrefix(List<Type> captured, List<Type> args) {
        if (captured.size() > args.size()) return false;
        for (int i = 0; i < captured.size(); i++) if (!captured.get(i).equals(args.get(i))) return false;
        return true;
    }

    private static boolean hasLocalsCapture(AnnotationNode a) {
        if (a.values == null) return false;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if ("locals".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String[] e && e.length == 2 && !"NO_CAPTURE".equals(e[1])) return true;
        }
        return false;
    }

    // ---- @At targets --------------------------------------------------------------------------------------------------------

    /** Repairs and prunes the {@code @At(target)} of an injector; returns true when something changed. */
    private static boolean callShape(ClassNode node, MethodNode handler, AnnotationNode injector, String id, Counts counts) {
        if (!CallShape1201.WRAP_OPERATION.equals(injector.desc) && !CallShape1201.REDIRECT.equals(injector.desc) || injector.values == null) return false;
        AnnotationNode at = null;
        for (int i = 0; i + 1 < injector.values.size(); i += 2) {
            if (!"at".equals(injector.values.get(i))) continue;
            Object v = injector.values.get(i + 1);
            if (v instanceof AnnotationNode a) at = a;
            else if (v instanceof List<?> l && l.size() == 1 && l.get(0) instanceof AnnotationNode a) at = a;
        }
        String target = at == null ? null : string(at, "target");
        Matcher m = target == null ? null : AT_TARGET.matcher(target);
        if (m == null || !m.matches() || m.group(3) == null || !m.group(3).startsWith("(")) return false;
        CallShape1201.Row row = TargetRemap.callShape(m.group(1), m.group(2), m.group(3));
        if (row == null || !CallShape1201.wrap(node, handler, injector, m.group(1), m.group(3), row)) return false;
        counts.atRepaired++;
        counts.notes.add("Mixin " + id + ": the wrapped call " + m.group(2) + m.group(3) + " is " + row.newName() + row.newDesc() + " of "
                + row.newOwner().replace('/', '.') + " in 1.21.1: a wrapper of the new call rebuilds the old operands for the handler");
        return true;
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

    private static boolean singleAtProof(AnnotationNode injector, MethodNode handler, AnnotationNode at, String id, HostIndex idx, Counts counts, List<String> hosts) {
        boolean changed = false;
        if (objectHolderSync(at)) {
            counts.atRepaired++;
            counts.notes.add("Mixin " + id + ": ObjectHolderRegistry.applyObjectHolders injection point moved to the end of each RegisterEvent dispatch");
            return true;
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

    private static Outcome atOutcomeInner(String injector, MethodNode handler, AnnotationNode at, HostIndex idx) {
        String kind = string(at, "value");
        String target = string(at, "target");
        if (kind == null || target == null) return Outcome.KEEP;
        boolean call = kind.equals("INVOKE") || kind.equals("INVOKE_ASSIGN");
        boolean field = kind.equals("FIELD");
        if (!call && !field) return Outcome.KEEP;
        Matcher m = AT_TARGET.matcher(target);
        if (!m.matches()) return Outcome.KEEP;
        String owner = m.group(1);
        String name = m.group(2);
        String rest = m.group(3);
        if (unmappedOrSynthetic(name)) return Outcome.KEEP;
        boolean mc = owner.startsWith("net/minecraft/") || owner.startsWith("com/mojang/blaze3d/") || owner.startsWith("net/neoforged/neoforge/");
        if (!mc) return Outcome.KEEP;
        if (!idx.hasClass(owner)) return Outcome.dead("class " + owner.replace('/', '.') + " does not exist in 1.21.1 (@At target " + name + ")");
        if (field) {
            Boolean has = idx.hasField(owner, name);
            return Boolean.FALSE.equals(has) ? Outcome.dead("field " + name + " does not exist in " + owner.replace('/', '.') + " (1.21.1)") : Outcome.EXACT;
        }
        if (rest == null || !rest.startsWith("(")) return Outcome.KEEP;
        String moved = TargetRemap.at(owner, name, rest);
        if (moved != null && AT_SELECTOR_ONLY.contains(injector)) return Outcome.repair("L" + owner + ";" + moved, List.of());
        HostIndex.Lookup lk = idx.methods(owner, name);
        if (lk == null) return Outcome.KEEP;
        if (lk.gone()) return Outcome.dead("method " + name + " does not exist in " + owner.replace('/', '.') + " (1.21.1)");
        if (lk.chain().contains(rest)) return Outcome.EXACT;
        if (!lk.chainComplete()) return Outcome.KEEP;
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
    private static List<Object> stringList(AnnotationNode a, String key) {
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

    private static void setList(AnnotationNode a, String key, List<Object> value) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) a.values.set(i + 1, value);
    }

    private static boolean has(AnnotationNode a, String key) {
        if (a.values == null) return false;
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return true;
        return false;
    }

    private static String string(AnnotationNode a, String key) {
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
