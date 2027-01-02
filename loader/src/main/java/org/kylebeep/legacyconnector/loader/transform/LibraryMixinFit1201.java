package org.kylebeep.legacyconnector.loader.transform;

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
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.kylebeep.legacyconnector.loader.transform.compat.EmbeddiumNames1201;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectionRepair;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Mixins into a class of an installed native library (Sodium, Create...), judged against that library's jar. The target proof of {@link InjectionRepair} only
 * knows Minecraft and NeoForge. A handler that no longer fits its method makes Mixin fail in the middle of the class: what was merged before stays, the
 * class does not verify and the game stops. Such a mixin is found here, before the game sees it:
 * <ul>
 *   <li>a mixin class with a hook, shadow or overwrite the library's class cannot take is given up as a whole ({@link #misfit});</li>
 *   <li>an accessor interface stays (the mod casts to it), without the methods whose member is gone ({@link #trimAccessors});</li>
 *   <li>a hook Mixin itself leaves out (its method is gone or has another descriptor, or its captured locals changed) does no harm: it is only reported
 *   ({@link #gone}).</li>
 * </ul>
 * What the jar does not say (an unknown class, a selector form not understood) is never held against a mixin.
 */
final class LibraryMixinFit1201 {
    private LibraryMixinFit1201() {}

    static final String INSTALLED = " in the installed 1.21.1 build of the library";
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/";
    private static final String EXTRAS = "Lcom/llamalad7/mixinextras/";
    private static final String INJECT = MIXIN + "injection/Inject;";
    private static final String OPERATION = EXTRAS + "injector/wrapoperation/Operation;";
    private static final String WRAP_METHOD = EXTRAS + "injector/wrapmethod/WrapMethod;";
    private static final String MODIFY_RETURN = EXTRAS + "injector/ModifyReturnValue;";
    private static final String CALLBACK = MIXIN + "injection/callback/CallbackInfo;";
    private static final String CALLBACK_RETURNABLE = MIXIN + "injection/callback/CallbackInfoReturnable;";
    /** Injectors whose handler takes one value of its own, then (optionally) the target method's first parameters. */
    private static final Set<String> VALUE_THEN_TARGET = Set.of(MIXIN + "injection/ModifyVariable;", MIXIN + "injection/ModifyConstant;", MIXIN + "injection/ModifyArgs;",
            MODIFY_RETURN, EXTRAS + "injector/ModifyExpressionValue;");
    /** Injectors that act on one call (its arguments, its result, whether it is made), not on the method around it. */
    private static final Set<String> OF_THE_CALL = Set.of(EXTRAS + "injector/wrapoperation/WrapOperation;", EXTRAS + "injector/ModifyExpressionValue;",
            MIXIN + "injection/Redirect;", MIXIN + "injection/ModifyArg;", MIXIN + "injection/ModifyArgs;");
    private static final Pattern SELECTOR = Pattern.compile("^(?:L([^;]+);)?([A-Za-z0-9_$<>]+)(\\(.*)?$");

    /** Why the mixin class cannot go into its library targets as it stands ({@code target.member: reason}), or null when nothing speaks against it. */
    static String misfit(ClassNode node, List<String> targets) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0) return null;
        for (String target : targets) {
            NativeClasses1201.Info info = info(target);
            if (info == null) continue;
            if (info.isInterface()) return target + " is an interface" + INSTALLED;
            for (MethodNode m : node.methods) {
                for (AnnotationNode a : annotations(m)) {
                    String why = InjectionRepair.isInjector(a.desc) ? hook(m, a, target, info) : member(m, a, info);
                    if (why != null) return target + "." + why;
                }
            }
            for (FieldNode f : node.fields) {
                for (AnnotationNode a : annotations(f.invisibleAnnotations, f.visibleAnnotations)) {
                    if (!a.desc.equals(MIXIN + "Shadow;") || value(a, "aliases") != null) continue;
                    if (!info.fields().contains(f.name + ":" + f.desc)) return target + "." + f.name + ": the @Shadow field is not" + INSTALLED;
                }
            }
        }
        return null;
    }

    /**
     * A mixin that only adds and overrides methods of an item or block of the library (no hook, {@code @Shadow} or accessor) and overwrites one the installed
     * build no longer declares in that class. Mixin would refuse it for that one annotation, and giving it up loses every other override (an enchanting addon's
     * glint and enchantability on Tinkers' tools went with one {@code canApplyAtEnchantingTable} no class has since 1.21). Such a method becomes one the mixin
     * adds, which overrides what the class inherits. Where the migration gave an old override its new form and the library declares that form itself, the
     * library's method stays and both of the mod's go: its body was written against the old one. Returns the notes; empty when the mixin is not of this kind.
     */
    static List<String> salvageOverwrites(ClassNode node, List<String> targets) {
        List<String> notes = new ArrayList<>();
        NativeClasses1201.Info info = targets.size() == 1 ? info(targets.get(0)) : null;
        if (info == null || info.isInterface() || (node.access & Opcodes.ACC_INTERFACE) != 0) return notes;
        for (FieldNode f : node.fields) {
            if (annotations(f.invisibleAnnotations, f.visibleAnnotations).stream().anyMatch(a -> a.desc.startsWith(MIXIN))) return notes;
        }
        List<MethodNode> gone = new ArrayList<>();
        for (MethodNode m : node.methods) {
            for (AnnotationNode a : annotations(m)) {
                if (a.desc.equals(MIXIN + "Overwrite;")) {
                    if (member(m, a, info) != null) gone.add(m);
                } else if (InjectionRepair.isInjector(a.desc) || a.desc.equals(MIXIN + "Shadow;") || a.desc.startsWith(MIXIN + "gen/")) {
                    return notes;
                }
            }
        }
        if (gone.isEmpty()) return notes;
        Map<String, MethodNode> own = new HashMap<>();
        for (MethodNode m : node.methods) own.put(m.name + m.desc, m);
        Set<MethodNode> left = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (MethodNode m : node.methods) {
            if (!info.methods().contains(m.name + m.desc) || !forwards(m)) continue;
            left.add(m);
            for (var i : m.instructions) {
                if (i instanceof MethodInsnNode c && c.owner.equals(node.name) && !info.methods().contains(c.name + c.desc) && own.containsKey(c.name + c.desc)) {
                    left.add(own.get(c.name + c.desc));
                }
            }
        }
        for (MethodNode m : left) notes.add(m.name + m.desc + ": the mod's override is left out, the library's own 1.21.1 method stays");
        node.methods.removeIf(left::contains);
        for (MethodNode m : gone) {
            if (left.contains(m)) continue;
            for (List<AnnotationNode> l : Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
                if (l != null) l.removeIf(a -> a.desc.equals(MIXIN + "Overwrite;"));
            }
            notes.add("@Overwrite " + m.name + m.desc + " is not declared by the library's class" + INSTALLED + ": added as an override instead");
        }
        return notes;
    }

    /** Whether the method is the new form the migration gave an old override ({@code SuperCalls.forward} at its start). */
    private static boolean forwards(MethodNode m) {
        for (var i : m.instructions) {
            if (i instanceof MethodInsnNode c && c.name.equals("forward") && c.owner.endsWith("/SuperCalls")) return true;
        }
        return false;
    }

    /** The hooks Mixin leaves out, their mixin otherwise applied: {@code target.method TAB injector TAB reason}. */
    static List<String> gone(ClassNode node, List<String> targets) {
        List<String> out = new ArrayList<>();
        for (String target : targets) {
            NativeClasses1201.Info info = info(target);
            if (info == null) continue;
            for (MethodNode m : node.methods) {
                for (AnnotationNode a : annotations(m)) {
                    if (!InjectionRepair.isInjector(a.desc)) continue;
                    List<Matcher> selectors = selectors(a).stream().filter(s -> s.group(1) == null || s.group(1).equals(target)).toList();
                    if (selectors.isEmpty()) continue;
                    Map<String, String> chosen = chosen(a, target, info);
                    String reason;
                    if (chosen.isEmpty()) reason = "finds no such method";
                    else if (chosen.entrySet().stream().noneMatch(e -> takes(m, a, e.getValue(), e.getKey().substring(e.getValue().length()), info))) reason = "does not fit the method";
                    else continue;
                    Matcher first = selectors.get(0);
                    out.add(target + "." + first.group(2) + (chosen.isEmpty() && first.group(3) != null && !named(info, first.group(2)).isEmpty() ? first.group(3) : "")
                            + "\t" + a.desc.substring(a.desc.lastIndexOf('/') + 1) + "\t" + reason);
                }
            }
        }
        return out;
    }

    /** Removes the {@code @Accessor}s and {@code @Invoker}s of an interface whose member the library's class lacks; the removed ones as {@code target.member}. */
    static List<String> trimAccessors(ClassNode node, List<String> targets) {
        List<String> out = new ArrayList<>();
        if ((node.access & Opcodes.ACC_INTERFACE) == 0) return out;
        for (String target : targets) {
            NativeClasses1201.Info info = info(target);
            if (info == null) continue;
            node.methods.removeIf(m -> {
                for (AnnotationNode a : annotations(m)) {
                    String missing = accessor(m, a, info);
                    if (missing == null) continue;
                    out.add(target + "." + missing);
                    return true;
                }
                return false;
            });
        }
        return out;
    }

    /**
     * The target of a mixin that names a class the installed library's 1.21.1 build does not have, when that library is recognised by the classes that moved
     * with it ({@code lib-classes.tsv}: Sodium's old package has rows, this class has none). Mixin skips such a mixin; null when the target may be there.
     */
    static String goneClass(List<String> targets, Mc1201Hierarchy h) {
        for (String target : targets) {
            String pkg = NativeClasses1201.packagePrefix(target, 4);
            String sibling = pkg == null ? null : MOVED.get(pkg);
            if (sibling != null && Mc1201Tables.besideEmbeddium() && target.startsWith("me/jellysquid/mods/sodium/client/")) {
                sibling = EmbeddiumNames1201.target("me/jellysquid/mods/sodium/client/render/chunk/RenderSection", sibling);
            }
            if (sibling == null || Mc1201Tables.ofFallbackLibrary(target) || h.knows(target)) return null;
            if (Boolean.TRUE.equals(NativeClasses1201.presence(target)) || !NativeClasses1201.inLibraryPackage(sibling)) return null;
        }
        return targets.isEmpty() ? null : targets.get(0);
    }

    /** First four package segments of a library's old classes to one of its 1.21.1 classes. */
    private static final Map<String, String> MOVED = moved();

    private static Map<String, String> moved() {
        Map<String, String> out = new HashMap<>();
        try (InputStream in = LibraryMixinFit1201.class.getClassLoader().getResourceAsStream("legacyconnector/forward/1.20.1/lib-classes.tsv")) {
            if (in == null) return out;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null; ) {
                String[] f = line.split("\t", -1);
                if (line.startsWith("#") || f.length < 2 || f[1].startsWith("org/kylebeep/")) continue;
                String from = NativeClasses1201.packagePrefix(f[0], 4), to = NativeClasses1201.packagePrefix(f[1], 4);
                if (from != null && !from.equals(to)) out.putIfAbsent(from, f[1].trim());
            }
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return Map.copyOf(out);
    }

    /** The library's class; null for Minecraft and NeoForge (proven elsewhere) and for a class no native jar holds. */
    private static NativeClasses1201.Info info(String target) {
        if (target.startsWith("net/minecraft/") || target.startsWith("com/mojang/") || target.startsWith("net/neoforged/")) return null;
        return NativeClasses1201.declared(target);
    }

    /** Why Mixin refuses the hook, and with it the whole mixin; null when it takes the hook or only skips it ({@link #gone} reports the skipped ones). */
    private static String hook(MethodNode handler, AnnotationNode a, String target, NativeClasses1201.Info info) {
        Map<String, String> chosen = chosen(a, target, info);
        for (var e : chosen.entrySet()) {
            String name = e.getValue(), desc = e.getKey().substring(name.length());
            boolean isStatic = info.statics().contains(e.getKey());
            if (!modifiersFit(handler, a.desc, name, isStatic) || !fits(handler, a.desc, desc) && !skipped(a, chosen.size())) {
                // an instance handler of a static method is refused before Mixin looks for the place
                boolean early = a.desc.equals(INJECT) && isStatic && !name.startsWith("<") && (handler.access & Opcodes.ACC_STATIC) == 0;
                if (!early && !reaches(a, target, e.getKey())) continue;
                return name + ": the hook " + handler.name + " does not fit the method" + INSTALLED;
            }
        }
        return null;
    }

    /**
     * Whether the injector finds a place in the method {@code name + desc}. Without one Mixin never compares the handler: a lambda's number that now belongs
     * to another lambda ({@code lambda$new$9}) has the call the hook sits on no more. False only when every {@code @At} names a call or field the method lacks.
     */
    private static boolean reaches(AnnotationNode a, String target, String method) {
        Object at = value(a, "at");
        List<?> all = at instanceof List<?> l ? l : at == null ? List.of() : List.of(at);
        for (Object o : all) {
            if (!(o instanceof AnnotationNode n) || !(value(n, "value") instanceof String kind) || !Set.of("INVOKE", "INVOKE_ASSIGN", "FIELD").contains(kind)
                    || !(value(n, "target") instanceof String member) || NativeClasses1201.calls(target, method, member)) return true;
        }
        return all.isEmpty();
    }

    /**
     * Whether Mixin leaves a hook out whose parameters do not fit, instead of refusing the mixin: an {@code @Inject} with more than one target method, or one
     * that captures locals (every capture is {@code CAPTURE_FAILSOFT} by now, see {@link Mixin1201}).
     */
    private static boolean skipped(AnnotationNode a, int targets) {
        return a.desc.equals(INJECT) && (targets > 1 || value(a, "locals") instanceof String[] e && e.length == 2 && !"NO_CAPTURE".equals(e[1]));
    }

    /**
     * The methods Mixin picks for the injector's selectors ({@code name + desc} to name): the one a descriptor spells out, or the first declared of a bare
     * name. A selector that matches none is no error, as no injector requires a match ({@code require} is 0 in every translated mixin).
     */
    private static Map<String, String> chosen(AnnotationNode a, String target, NativeClasses1201.Info info) {
        Map<String, String> out = new java.util.LinkedHashMap<>();
        for (Matcher s : selectors(a)) {
            if (s.group(1) != null && !s.group(1).equals(target)) continue;
            List<String> overloads = named(info, s.group(2));
            if (s.group(3) != null) {
                if (overloads.contains(s.group(3))) out.put(s.group(2) + s.group(3), s.group(2));
            } else if (!overloads.isEmpty()) {
                out.put(s.group(2) + overloads.get(0), s.group(2));
            }
        }
        return out;
    }

    /**
     * A bare name means the first declared overload to Mixin. When the library gained overloads and the hook fits another one (a renderer whose type
     * parameter got a narrower bound: the old signature is now the bridge method), the selector gets that one's descriptor. Returns the number changed.
     */
    @SuppressWarnings("unchecked")
    static int pickOverloads(ClassNode node, List<String> targets) {
        NativeClasses1201.Info info = targets.size() == 1 ? info(targets.get(0)) : null;
        if (info == null) return 0;
        int changed = 0;
        for (MethodNode m : node.methods) {
            for (AnnotationNode a : annotations(m)) {
                if (!InjectionRepair.isInjector(a.desc) || selectors(a).isEmpty() || !(value(a, "method") instanceof List<?> l)) continue;
                List<Object> names = (List<Object>) l;
                for (int i = 0; i < names.size(); i++) {
                    Matcher s = selectors(a).get(i);
                    if (s.group(3) != null || s.group(1) != null) continue;
                    String name = s.group(2);
                    List<String> overloads = named(info, name);
                    if (overloads.size() < 2 || takes(m, a, name, overloads.get(0), info)) continue;
                    List<String> fitting = overloads.stream().filter(d -> takes(m, a, name, d, info)).toList();
                    if (fitting.size() != 1) continue;
                    names.set(i, name + fitting.get(0));
                    changed++;
                }
            }
        }
        return changed;
    }

    /**
     * A hook on a call that its method makes no longer, while exactly one other method of the class does: it follows the call there (a settings screen that
     * made its pages in the constructor gets them from a static method now). Only injectors of the call itself, and only when the handler takes the new
     * method; for a static one it is made static, if it never reads the instance. Returns one line per hook that moved.
     */
    static List<String> followCalls(ClassNode node, List<String> targets) {
        List<String> moved = new ArrayList<>();
        NativeClasses1201.Info info = targets.size() == 1 && (node.access & Opcodes.ACC_INTERFACE) == 0 ? info(targets.get(0)) : null;
        if (info == null) return moved;
        String target = targets.get(0);
        for (MethodNode m : node.methods) {
            for (AnnotationNode a : annotations(m)) {
                if (!OF_THE_CALL.contains(a.desc) || selectors(a).size() != 1 || value(a, "slice") != null) continue;
                Map<String, String> chosen = chosen(a, target, info);
                String call = onlyCall(a);
                if (chosen.size() != 1 || call == null) continue;
                Set<String> now = NativeClasses1201.callers(target, call);
                if (now.size() != 1 || chosen.containsKey(now.iterator().next())) continue;
                String key = now.iterator().next(), name = key.substring(0, key.indexOf('('));
                boolean toStatic = info.statics().contains(key) && (m.access & Opcodes.ACC_STATIC) == 0;
                if (name.startsWith("<") || !fits(m, a.desc, key.substring(name.length())) || toStatic && InjectionRepair.readsThis(m)) continue;
                if (toStatic) InjectionRepair.makeStatic(m);
                a.values.set(a.values.indexOf("method") + 1, new ArrayList<Object>(List.of(key)));
                moved.add("the hook " + m.name + " follows its call from " + chosen.values().iterator().next() + " to " + key + INSTALLED);
            }
        }
        return moved;
    }

    /** The call the injector names as its only place; null when it has another kind of place, or more of them. */
    private static String onlyCall(AnnotationNode a) {
        Object at = value(a, "at");
        List<?> all = at instanceof List<?> l ? l : at == null ? List.of() : List.of(at);
        return all.size() == 1 && all.get(0) instanceof AnnotationNode n && "INVOKE".equals(value(n, "value")) && value(n, "target") instanceof String s ? s : null;
    }

    private static boolean takes(MethodNode handler, AnnotationNode a, String name, String desc, NativeClasses1201.Info info) {
        return modifiersFit(handler, a.desc, name, info.statics().contains(name + desc)) && fits(handler, a.desc, desc);
    }

    private static boolean modifiersFit(MethodNode handler, String injector, String name, boolean isStatic) {
        boolean handlerStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        return name.startsWith("<") || !(isStatic && !handlerStatic || injector.equals(INJECT) && isStatic != handlerStatic);
    }

    /** Whether the handler's parameters are the ones Mixin expects for a target method of this descriptor. */
    private static boolean fits(MethodNode handler, String injector, String desc) {
        Type[] target = Type.getArgumentTypes(desc);
        Type returns = Type.getReturnType(desc);
        Type[] all = Type.getArgumentTypes(handler.desc);
        int n = 0;
        while (n < all.length && !has(handler, n, EXTRAS + "sugar/")) n++;
        List<Type> args = Arrays.asList(all).subList(0, n);
        if (injector.equals(INJECT)) {
            int cb = 0;
            while (cb < n && !args.get(cb).getDescriptor().equals(CALLBACK) && !args.get(cb).getDescriptor().equals(CALLBACK_RETURNABLE)) cb++;
            if (cb == n) return true; // no callback parameter: not a shape to judge
            if (!args.get(cb).getDescriptor().equals(returns.getSort() == Type.VOID ? CALLBACK : CALLBACK_RETURNABLE)) return false;
            return cb == 0 || cb == target.length && prefix(handler, args, 0, cb, target);
        }
        int operation = 0;
        while (operation < n && !args.get(operation).getDescriptor().equals(OPERATION)) operation++;
        if (injector.equals(WRAP_METHOD)) {
            return operation == n || operation == target.length && prefix(handler, args, 0, operation, target)
                    && (returns.equals(Type.getReturnType(handler.desc)) || returns.getSort() >= Type.ARRAY);
        }
        if (operation < n) return prefix(handler, args, operation + 1, n, target);
        if (!VALUE_THEN_TARGET.contains(injector) || n == 0) return true;
        if (injector.equals(MODIFY_RETURN) && !returns.equals(args.get(0)) && !has(handler, 0, MIXIN + "injection/Coerce;")) return false;
        return prefix(handler, args, 1, n, target);
    }

    /** Whether the handler's parameters {@code from} to {@code to} are the first parameters of the target method. */
    private static boolean prefix(MethodNode handler, List<Type> args, int from, int to, Type[] target) {
        if (to - from > target.length) return false;
        for (int i = from; i < to; i++) {
            if (!args.get(i).equals(target[i - from]) && !has(handler, i, MIXIN + "injection/Coerce;")) return false;
        }
        return true;
    }

    /** A shadow, overwrite, accessor or invoker of a mixin class whose member the target lacks; null when it is there or not judged. */
    private static String member(MethodNode m, AnnotationNode a, NativeClasses1201.Info info) {
        String missing = accessor(m, a, info);
        if (missing != null) return missing + ": the member is not" + INSTALLED;
        boolean shadow = a.desc.equals(MIXIN + "Shadow;");
        if (!shadow && !a.desc.equals(MIXIN + "Overwrite;") || value(a, "aliases") != null) return null;
        String prefix = shadow ? value(a, "prefix") instanceof String p ? p : "shadow$" : "";
        String name = m.name.startsWith(prefix) ? m.name.substring(prefix.length()) : m.name;
        // Mixin looks for the member in the class itself, never above it
        if (info.methods().contains(name + m.desc)) return null;
        return name + ": the " + (shadow ? "@Shadow" : "@Overwrite") + " method is not" + INSTALLED;
    }

    /** The member an {@code @Accessor}/{@code @Invoker} names, when the target lacks it with that type; else null. */
    private static String accessor(MethodNode m, AnnotationNode a, NativeClasses1201.Info info) {
        boolean invoker = a.desc.equals(MIXIN + "gen/Invoker;");
        if (!invoker && !a.desc.equals(MIXIN + "gen/Accessor;")) return null;
        String name = value(a, "value") instanceof String s && !s.isEmpty() ? s : Mixin1201.impliedName(m.name, invoker);
        if (name == null || !name.matches("[A-Za-z0-9_$<>]+")) return null;
        if (invoker) {
            String desc = name.equals("<init>") ? m.desc.substring(0, m.desc.indexOf(')') + 1) + "V" : m.desc;
            return info.methods().contains(name + desc) ? null : name;
        }
        Type[] args = Type.getArgumentTypes(m.desc);
        Type type = args.length == 1 ? args[0] : Type.getReturnType(m.desc);
        return args.length > 1 || type.getSort() == Type.VOID || info.fields().contains(name + ":" + type.getDescriptor()) ? null : name;
    }

    private static List<String> named(NativeClasses1201.Info info, String name) {
        List<String> out = new ArrayList<>();
        for (String m : info.methods()) if (m.startsWith(name + "(")) out.add(m.substring(name.length()));
        return out;
    }

    /** The injector's method selectors; empty when one of them is of a form not judged here (a pattern, a quantifier). */
    private static List<Matcher> selectors(AnnotationNode a) {
        List<Matcher> out = new ArrayList<>();
        Object v = value(a, "method");
        for (Object o : v instanceof List<?> l ? l : v == null ? List.of() : List.of(v)) {
            Matcher m = SELECTOR.matcher(String.valueOf(o));
            if (!m.matches()) return List.of();
            out.add(m);
        }
        return out;
    }

    private static Object value(AnnotationNode a, String key) {
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    private static List<AnnotationNode> annotations(MethodNode m) {
        return annotations(m.invisibleAnnotations, m.visibleAnnotations);
    }

    private static List<AnnotationNode> annotations(List<AnnotationNode> a, List<AnnotationNode> b) {
        List<AnnotationNode> out = new ArrayList<>();
        if (a != null) out.addAll(a);
        if (b != null) out.addAll(b);
        return out;
    }

    private static boolean has(MethodNode m, int parameter, String prefix) {
        for (List<AnnotationNode>[] all : Arrays.asList(m.invisibleParameterAnnotations, m.visibleParameterAnnotations)) {
            if (all == null || parameter >= all.length || all[parameter] == null) continue;
            for (AnnotationNode a : all[parameter]) if (a.desc.startsWith(prefix)) return true;
        }
        return false;
    }
}
