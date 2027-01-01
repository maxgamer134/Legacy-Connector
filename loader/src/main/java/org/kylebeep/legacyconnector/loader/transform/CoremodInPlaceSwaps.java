package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.McpMappings;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * In-place swaps: a legacy coremod transformer that REPLACES a method of a Minecraft class (Player API turns {@code EntityPlayerSP.onUpdate()} into
 * {@code ClientPlayerAPI.onUpdate(this)} and keeps the original body as an added {@code localOnUpdate()}), applied to the shim class that models it, the way
 * a modern mod would: in the coremod mixin {@link CoremodAdditionMixins} generates for the change (legacy names, translated with the jar that owns it).
 *
 * <ul>
 * <li>The replaced method gets a HEAD injection that runs the transformer's new body (copied into the mixin as {@code mcc$api$<name>}) and returns its
 * result, so every caller of the shim method, the game's swap slots included, reaches the coremod's dispatch.</li>
 * <li>The added method that carries the original body (instruction for instruction) runs the shim's own method instead of the vanilla body: it arms a
 * one-shot guard ({@code CoremodSwapGuard}) and calls the method, whose injection consumes the guard and lets the shim's body run.</li>
 * </ul>
 * A change counts as a replacement when the original body moved into an added method, or when the new body keeps none of the old body's calls and field
 * accesses; an insertion into a body that stays is a hook ({@link CoremodHookDiscovery}, replayed at the run time's places), never a swap.
 *
 * <p>The same API treats a method the Minecraft class only inherits alike: it ADDS an override that calls the API and, beside it, methods whose whole body is
 * {@code super.X(...)} ({@code localRenderModel}, {@code superRenderModel}). Where the shim class has a body of its own for that method, the added override
 * would overwrite it; it is swapped in place instead, and those methods run the shim's own body.
 *
 * <p>Fail closed: a replaced method the shim class does not declare itself, or one whose moved original no other method carries, is left as it is and named
 * once per class in the log. Sites taken by a swap are keyed apart in the hook list ({@link #markSwapped}), so a dispatch never runs twice.
 */
public final class CoremodInPlaceSwaps {
    /** The run time's one-shot guard between a moved original and the injection of its method. */
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("Legacy Connector");
    static final String GUARD = "org/kylebeep/legacyconnector/v1_7_10/bridge/CoremodSwapGuard";
    static final String API_PREFIX = "mcc$api$";
    static final String HANDLER_PREFIX = "mcc$swap$";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String AT = "Lorg/spongepowered/asm/mixin/injection/At;";
    private static final String CI = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";
    private static final String CIR = "org/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable";
    private static volatile ShimIndex shim;

    private CoremodInPlaceSwaps() {}

    /** One replaced method ({@code name+desc}, SRG) and the added method that carries its original body ({@code name+desc}, or null). */
    /**
     * One replaced method. {@code inherited}: the shim class does not declare the method itself but inherits it from a shim superclass (the vanilla
     * class overrode it: Player API's {@code EntityPlayerSP.onLivingUpdate}); then the transformer's body is added as an override and the moved
     * original calls {@code super}, which is the shim's implementation.
     */
    public record Swap(String method, String moved, boolean inherited) {
        public Swap(String method, String moved) {
            this(method, moved, false);
        }

        String name() {
            return method.substring(0, method.indexOf('('));
        }

        String desc() {
            return method.substring(method.indexOf('('));
        }
    }

    /** The shim index of this start, for the hook scan's filter ({@link #markSwapped}); set by the locator before any coremod runs. */
    public static void useShim(ShimIndex index) {
        shim = index;
    }

    static ShimIndex shim() {
        return shim;
    }

    /**
     * The swaps of one change. {@code shimDeclares}: the shim class declares the method ({@code name+desc}, SRG) itself; {@code leftAlone} collects the
     * replaced methods that are not swapped, with the reason.
     */
    public static List<Swap> find(ClassNode before, ClassNode after, Predicate<String> shimDeclares, List<String> leftAlone) {
        return find(before, after, shimDeclares, m -> false, leftAlone);
    }

    /** {@link #find(ClassNode, ClassNode, Predicate, List)}; {@code shimInherits}: a shim superclass declares the method ({@code name+desc}, SRG). */
    public static List<Swap> find(ClassNode before, ClassNode after, Predicate<String> shimDeclares, Predicate<String> shimInherits, List<String> leftAlone) {
        Map<String, MethodNode> old = new HashMap<>();
        for (MethodNode m : before.methods) old.put(m.name + m.desc, m);
        Set<String> movedTaken = new HashSet<>();
        List<Swap> out = new ArrayList<>();
        for (MethodNode m : after.methods) {
            if (m.name.startsWith("<") || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;
            MethodNode was = old.get(m.name + m.desc);
            if (was == null || (was.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;
            List<String> wasText = CoremodHookDiscovery.text(was);
            List<String> nowText = CoremodHookDiscovery.text(m);
            if (wasText.equals(nowText)) continue;
            String moved = null;
            for (MethodNode a : after.methods) {
                String key = a.name + a.desc;
                if (old.containsKey(key) || a.name.startsWith("<") || (a.access & Opcodes.ACC_STATIC) != 0 || movedTaken.contains(key)) continue;
                if (a.desc.equals(m.desc) && CoremodHookDiscovery.text(a).equals(wasText)) {
                    moved = key;
                    break;
                }
            }
            if (moved == null && !keepsNothing(wasText, nowText)) continue; // an insertion: a hook
            boolean own = shimDeclares.test(m.name + m.desc);
            if (!own && !shimInherits.test(m.name + m.desc)) {
                leftAlone.add(m.name + m.desc + " (the shim class neither declares nor inherits it)");
                continue;
            }
            if (moved != null) movedTaken.add(moved);
            out.add(new Swap(m.name + m.desc, moved, !own));
        }
        for (MethodNode m : after.methods) {
            if (old.containsKey(m.name + m.desc) || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0 || !shimDeclares.test(m.name + m.desc)) continue;
            List<String> originals = superCallers(before, after, m.name + m.desc);
            if (!originals.isEmpty()) out.add(new Swap(m.name + m.desc, originals.get(0)));
        }
        return out;
    }

    /**
     * For an override the transformer added ({@code method}: {@code name+desc}, SRG): the added methods that do nothing but call the superclass's method of
     * that name with their own arguments. They stand for the original the override took the place of. Empty for a method the class had, and without one.
     */
    static List<String> superCallers(ClassNode before, ClassNode after, String method) {
        Set<String> old = new HashSet<>();
        for (MethodNode m : before.methods) old.add(m.name + m.desc);
        List<String> out = new ArrayList<>();
        if (old.contains(method) || method.startsWith("<")) return out;
        for (MethodNode a : after.methods) {
            String key = a.name + a.desc;
            if (!old.contains(key) && !key.equals(method) && method.endsWith(a.desc) && (a.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) == 0
                    && onlyCallsSuper(a, after.name, method)) out.add(key);
        }
        return out;
    }

    private static boolean onlyCallsSuper(MethodNode m, String owner, String method) {
        List<org.objectweb.asm.tree.AbstractInsnNode> code = new ArrayList<>();
        for (var insn : m.instructions) if (insn.getOpcode() >= 0) code.add(insn);
        Type[] args = Type.getArgumentTypes(m.desc);
        if (code.size() != args.length + 3) return false;
        int slot = 0;
        for (int i = 0; i <= args.length; i++) {
            int load = i == 0 ? Opcodes.ALOAD : args[i - 1].getOpcode(Opcodes.ILOAD);
            if (!(code.get(i) instanceof org.objectweb.asm.tree.VarInsnNode v) || v.getOpcode() != load || v.var != slot) return false;
            slot += i == 0 ? 1 : args[i - 1].getSize();
        }
        return code.get(args.length + 1) instanceof org.objectweb.asm.tree.MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL
                && !call.owner.equals(owner) && (call.name + call.desc).equals(method)
                && code.get(args.length + 2).getOpcode() == Type.getReturnType(m.desc).getOpcode(Opcodes.IRETURN);
    }

    /** The new body keeps none of the old body's calls and field accesses: the method was replaced, not hooked. */
    private static boolean keepsNothing(List<String> was, List<String> now) {
        Set<String> kept = new HashSet<>(now);
        for (String line : was) if (references(line) && kept.contains(line)) return false;
        return true;
    }

    private static boolean references(String line) {
        return line.startsWith("invoke") || line.startsWith("getfield") || line.startsWith("putfield") || line.startsWith("getstatic") || line.startsWith("putstatic");
    }

    /**
     * Adds a swap to {@code mixin}: the transformer's body as {@code mcc$api$<name>} and the HEAD injection {@code mcc$swap$<name>} that runs it, both
     * named after the shim method (the run time's swap slots find them by that name, {@code AbstractPlayerSwaps}). {@code target}: the injection
     * selector of the method as the translated shim class has it ({@code name(desc)}; mixin strings are not renamed by the translation).
     */
    static void apply(ClassNode mixin, ClassNode after, Swap swap, String target) {
        MethodNode body = null;
        for (MethodNode m : after.methods) if ((m.name + m.desc).equals(swap.method())) body = m;
        if (body == null) return;
        String name = target.indexOf('(') > 0 ? target.substring(0, target.indexOf('(')) : swap.name();
        String desc = swap.desc();
        MethodNode api = new MethodNode(Opcodes.ACC_PUBLIC, API_PREFIX + name, desc, body.signature,
                body.exceptions == null ? null : body.exceptions.toArray(new String[0]));
        body.accept(api);
        api.access = Opcodes.ACC_PUBLIC;
        api.maxStack += 2;
        mixin.methods.add(api);

        Type ret = Type.getReturnType(desc);
        Type[] args = Type.getArgumentTypes(desc);
        boolean isVoid = ret.getSort() == Type.VOID;
        StringBuilder handlerDesc = new StringBuilder("(");
        for (Type a : args) handlerDesc.append(a.getDescriptor());
        handlerDesc.append('L').append(isVoid ? CI : CIR).append(";)V");
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, HANDLER_PREFIX + name, handlerDesc.toString(), null, null);
        int ciSlot = 1;
        for (Type a : args) ciSlot += a.getSize();
        // a call from the moved original: the shim's own body runs
        h.visitVarInsn(Opcodes.ALOAD, 0);
        h.visitLdcInsn(swap.method());
        h.visitMethodInsn(Opcodes.INVOKESTATIC, GUARD, "consume", "(Ljava/lang/Object;Ljava/lang/String;)Z", false);
        Label dispatch = new Label();
        h.visitJumpInsn(Opcodes.IFEQ, dispatch);
        h.visitInsn(Opcodes.RETURN);
        h.visitLabel(dispatch);
        if (!isVoid) h.visitVarInsn(Opcodes.ALOAD, ciSlot);
        h.visitVarInsn(Opcodes.ALOAD, 0);
        int slot = 1;
        for (Type a : args) {
            h.visitVarInsn(a.getOpcode(Opcodes.ILOAD), slot);
            slot += a.getSize();
        }
        h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, mixin.name, API_PREFIX + name, desc, false);
        if (isVoid) {
            h.visitVarInsn(Opcodes.ALOAD, ciSlot);
            h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CI, "cancel", "()V", false);
        } else {
            box(h, ret);
            h.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CIR, "setReturnValue", "(Ljava/lang/Object;)V", false);
        }
        h.visitInsn(Opcodes.RETURN);
        h.visitMaxs(slot + 4, ciSlot + 1);
        AnnotationNode at = new AnnotationNode(AT);
        at.values = new ArrayList<>(List.of("value", "HEAD"));
        AnnotationNode inject = new AnnotationNode(INJECT);
        inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(target)), "at", new ArrayList<>(List.of(at)),
                "cancellable", Boolean.TRUE, "remap", Boolean.FALSE, "require", 0));
        h.visibleAnnotations = new ArrayList<>(List.of(inject));
        mixin.methods.add(h);
    }

    /**
     * The methods a transformer changed anywhere else than at their start and returns ({@code ends}: the mixin that took those, or null), in a class it was
     * shown as the run time has it: its bodies fit that class as they are, so each runs in the place of the old one. Null without any.
     */
    static ClassNode changedInside(ClassNode before, ClassNode after, String pkg, Predicate<String> declares, Function<String, String> selector, ClassNode ends, String transformer) {
        Map<String, MethodNode> old = new HashMap<>();
        for (MethodNode m : before.methods) old.put(m.name + m.desc, m);
        ClassNode mixin = new ClassNode();
        mixin.version = Opcodes.V1_6;
        mixin.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_SUPER;
        mixin.name = pkg + before.name.substring(before.name.lastIndexOf('/') + 1).replace('$', '_') + "Inside";
        mixin.superName = "java/lang/Object";
        AnnotationNode target = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        target.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType(before.name)))));
        mixin.invisibleAnnotations = new ArrayList<>(List.of(target));
        List<String> taken = new ArrayList<>(), left = new ArrayList<>();
        for (MethodNode m : after.methods) {
            String key = m.name + m.desc;
            MethodNode was = old.get(key);
            if (was == null || m.name.startsWith("<") || CoremodHookDiscovery.text(was).equals(CoremodHookDiscovery.text(m))) continue;
            String params = m.desc.substring(0, m.desc.indexOf(')'));
            if (ends != null && ends.methods.stream().anyMatch(h -> h.name.endsWith("$" + m.name) && h.desc.startsWith(params + "Lorg/spongepowered/"))) continue;
            if (((m.access | was.access) & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0 || !declares.test(key)) {
                left.add(key);
                continue;
            }
            apply(mixin, after, new Swap(key, null, false), selector.apply(key));
            taken.add(key);
        }
        if (!taken.isEmpty() || !left.isEmpty()) {
            LOG.info("Legacy Connector: coremod transformer {} changed {} inside: taken as a whole: {}{}", transformer, before.name, taken, left.isEmpty() ? "" : "; left alone: " + left);
        }
        return taken.isEmpty() ? null : mixin;
    }

    /** The moved original as the mixin carries it: arm the guard, call the (shim) method, disarm. {@code owner}: the Minecraft class (legacy name). */
    static MethodNode movedOriginal(MethodNode added, String owner, Swap swap) {
        MethodNode m = new MethodNode((added.access & ~(Opcodes.ACC_FINAL | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED | Opcodes.ACC_ABSTRACT)) | Opcodes.ACC_PUBLIC,
                added.name, added.desc, added.signature, added.exceptions == null ? null : added.exceptions.toArray(new String[0]));
        Type ret = Type.getReturnType(added.desc);
        Type[] args = Type.getArgumentTypes(added.desc);
        Label start = new Label(), end = new Label(), handler = new Label();
        m.visitTryCatchBlock(start, end, handler, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitLdcInsn(swap.method());
        m.visitMethodInsn(Opcodes.INVOKESTATIC, GUARD, "arm", "(Ljava/lang/Object;Ljava/lang/String;)V", false);
        m.visitLabel(start);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        int slot = 1;
        for (Type a : args) {
            m.visitVarInsn(a.getOpcode(Opcodes.ILOAD), slot);
            slot += a.getSize();
        }
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, swap.name(), swap.desc(), false);
        m.visitLabel(end);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, GUARD, "disarm", "()V", false);
        m.visitInsn(ret.getOpcode(Opcodes.IRETURN));
        m.visitLabel(handler);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, GUARD, "disarm", "()V", false);
        m.visitInsn(Opcodes.ATHROW);
        m.visitMaxs(slot + 2, slot);
        return m;
    }

    /** The moved original of an inherited swap: the shim superclass's method ({@code super.X(...)}; {@code superOwner}: the class's superclass, legacy name). */
    static MethodNode superCall(MethodNode added, String superOwner, Swap swap) {
        MethodNode m = new MethodNode((added.access & ~(Opcodes.ACC_FINAL | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED | Opcodes.ACC_ABSTRACT)) | Opcodes.ACC_PUBLIC,
                added.name, added.desc, added.signature, added.exceptions == null ? null : added.exceptions.toArray(new String[0]));
        Type[] args = Type.getArgumentTypes(added.desc);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        int slot = 1;
        for (Type a : args) {
            m.visitVarInsn(a.getOpcode(Opcodes.ILOAD), slot);
            slot += a.getSize();
        }
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, superOwner, swap.name(), swap.desc(), false);
        m.visitInsn(Type.getReturnType(added.desc).getOpcode(Opcodes.IRETURN));
        m.visitMaxs(slot + 1, slot);
        return m;
    }

    /**
     * The shim class does not declare the method ({@code name+desc}, SRG) itself but one of its shim superclasses does (same readable name and
     * arity), given the shim index.
     */
    static Predicate<String> inherits(ShimIndex index, LegacyVersion version, String className) {
        if (index == null) return m -> false;
        var info = index.get(shimClass(index, version, className));
        if (info == null) return m -> false;
        McpMappings mappings = McpMappings.forVersion(version);
        return m -> {
            String name = m.substring(0, m.indexOf('('));
            String mapped = mappings.method(name);
            return inheritsFromShim(index, info.superName, mapped != null ? mapped : name, Type.getArgumentTypes(m.substring(name.length())).length);
        };
    }

    private static void box(MethodNode h, Type t) {
        String owner = switch (t.getSort()) {
            case Type.BOOLEAN -> "java/lang/Boolean";
            case Type.BYTE -> "java/lang/Byte";
            case Type.CHAR -> "java/lang/Character";
            case Type.SHORT -> "java/lang/Short";
            case Type.INT -> "java/lang/Integer";
            case Type.LONG -> "java/lang/Long";
            case Type.FLOAT -> "java/lang/Float";
            case Type.DOUBLE -> "java/lang/Double";
            default -> null;
        };
        if (owner != null) h.visitMethodInsn(Opcodes.INVOKESTATIC, owner, "valueOf", "(" + t.getDescriptor() + ")L" + owner + ";", false);
    }

    /** The injection selector of a method in the translated shim class: the readable name and the descriptor in shim names. */
    static Function<String, String> selector(LegacyVersion version, ShimIndex index) {
        McpMappings mappings = McpMappings.forVersion(version);
        return method -> {
            String name = method.substring(0, method.indexOf('('));
            String mapped = mappings.method(name);
            String desc = method.substring(name.length());
            Type type = Type.getMethodType(desc);
            StringBuilder out = new StringBuilder(mapped != null ? mapped : name).append('(');
            for (Type a : type.getArgumentTypes()) out.append(shimType(a, version, index));
            return out.append(')').append(shimType(type.getReturnType(), version, index)).toString();
        };
    }

    private static String shimType(Type t, LegacyVersion version, ShimIndex index) {
        if (t.getSort() == Type.ARRAY) return "[".repeat(t.getDimensions()) + shimType(t.getElementType(), version, index);
        if (t.getSort() != Type.OBJECT) return t.getDescriptor();
        String n = t.getInternalName();
        if (index != null && index.contains(version.shimPrefix() + n)) return "L" + version.shimPrefix() + n + ";";
        if (n.startsWith("net/minecraft/")) return "L" + version.linkPrefix() + n + ";";
        return t.getDescriptor();
    }

    /** The shim class declares the method ({@code name+desc}, SRG) itself, by its readable name and arity (another overload is another method), given the shim index. */
    static Predicate<String> declares(ShimIndex index, LegacyVersion version, String className) {
        if (index == null) return n -> false;
        var info = index.get(shimClass(index, version, className));
        if (info == null) return n -> false;
        McpMappings mappings = McpMappings.forVersion(version);
        return m -> {
            String name = m.substring(0, m.indexOf('('));
            String mapped = mappings.method(name);
            String prefix = (mapped != null ? mapped : name) + "(";
            int arity = Type.getArgumentTypes(m.substring(name.length())).length;
            for (String key : info.methods.keySet()) {
                if (key.startsWith(prefix) && Type.getArgumentTypes(key.substring(prefix.length() - 1)).length == arity) return true;
            }
            return false;
        };
    }

    /** The methods swapped in place ({@code class.name+desc}, SRG), given this start's shim index; empty without one. */
    static Set<String> swapped(List<CoremodHookScan.Change> changes, String mc) {
        ShimIndex index = shim;
        LegacyVersion version = null;
        for (LegacyVersion v : LegacyVersion.values()) if (v.id().equals(mc)) version = v;
        Set<String> sites = new java.util.TreeSet<>();
        if (index == null || version == null) return sites;
        for (CoremodHookScan.Change c : changes) {
            try {
                for (Swap s : find(c.before(), c.after(), declares(index, version, c.before().name), inherits(index, version, c.before().name), new ArrayList<>())) {
                    sites.add(c.before().name + "." + s.method());
                }
            } catch (RuntimeException e) {
                // an unreadable change: no swap, its hooks stay
            }
        }
        return sites;
    }

    /**
     * The key prefix of a hook whose site is a method a swap takes. The swap's dispatch runs it wherever the shim method is called, so the places keyed by
     * the site do not take it (it would run twice); a place of the modern game that never calls the shim method (a mixin on the modern block class) lists
     * the prefixed key as well, and has the hook again where the modern game asks.
     */
    static final String SWAPPED = "swapped:";

    /** {@code hooks}, those whose site is a method a swap takes keyed {@link #SWAPPED} (their earlier key too); the rest unchanged. */
    static List<CoremodHookDiscovery.Hook> markSwapped(List<CoremodHookDiscovery.Hook> hooks, List<CoremodHookScan.Change> changes, String mc) {
        if (hooks.isEmpty()) return hooks;
        Set<String> sites = swapped(changes, mc);
        if (sites.isEmpty()) return hooks;
        List<CoremodHookDiscovery.Hook> out = new ArrayList<>();
        for (CoremodHookDiscovery.Hook h : hooks) {
            boolean taken = false;
            for (String s : sites) if (h.site().startsWith(s + "#")) taken = true;
            out.add(!taken ? h : new CoremodHookDiscovery.Hook(SWAPPED + h.site(), h.owner(), h.name(), h.desc(), h.added(), h.removed(),
                    h.raw() == null || h.raw().isEmpty() ? h.raw() : SWAPPED + h.raw(), h.via(), h.pushed(), h.ends()));
        }
        return out;
    }

    /**
     * The shim class a version's mods see for a Minecraft class: the version's own when its shim has one, else the host shim's (1.6.4, 1.5.2 and
     * 1.4.7 mods run on the 1.7.10 shim, so Player API 1.6.4's in-place swaps on the player classes were never found and never listed).
     */
    static String shimClass(ShimIndex index, LegacyVersion version, String className) {
        return index != null && index.contains(version.shimPrefix() + className) ? version.shimPrefix() + className : version.linkPrefix() + className;
    }

    /**
     * The methods of the Minecraft class that the run time's swap slots must reach on the shim class, as {@code name/arity} in the shim's (MCP) names:
     * the swapped ones and the overrides the transformer added of a method a shim superclass declares (Player API's {@code jump} on the client
     * player). Both live in the coremod mixin on the shim class.
     */
    static Set<String> slotMethods(CoremodHookScan.Change c, ShimIndex index, LegacyVersion version) {
        Set<String> out = new java.util.TreeSet<>();
        McpMappings mappings = McpMappings.forVersion(version);
        String shimClass = shimClass(index, version, c.before().name);
        if (index == null || index.get(shimClass) == null) return out;
        for (Swap s : find(c.before(), c.after(), declares(index, version, c.before().name), inherits(index, version, c.before().name), new ArrayList<>())) {
            String mapped = mappings.method(s.name());
            out.add((mapped != null ? mapped : s.name()) + "/" + Type.getArgumentTypes(s.desc()).length);
        }
        Set<String> had = new java.util.HashSet<>();
        for (MethodNode m : c.before().methods) had.add(m.name + m.desc);
        for (MethodNode m : c.after().methods) {
            if (had.contains(m.name + m.desc) || m.name.startsWith("<") || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0) continue;
            String mapped = mappings.method(m.name);
            String name = mapped != null ? mapped : m.name;
            int arity = Type.getArgumentTypes(m.desc).length;
            if (inheritsFromShim(index, index.get(shimClass).superName, name, arity)) out.add(name + "/" + arity);
        }
        return out;
    }

    /** Whether the shim class {@code cls} or one of its shim superclasses declares a method of that name and arity. */
    private static boolean inheritsFromShim(ShimIndex index, String cls, String name, int arity) {
        for (int depth = 0; cls != null && depth < 32; depth++) {
            var info = index.get(cls);
            if (info == null) return false;
            for (String key : info.methods.keySet()) {
                if (key.startsWith(name + "(") && Type.getArgumentTypes(key.substring(name.length())).length == arity) return true;
            }
            cls = info.superName;
        }
        return false;
    }

    /**
     * Adds the classes with in-place swaps to the class swap list, one line per method the swap slots reach ({@code inplace TAB class TAB - TAB
     * name/arity TAB -}, see {@link #slotMethods}); the run time ({@code ClassSwaps}, {@code AbstractPlayerSwaps}) dispatches those slots to the
     * shim class's methods, where the coremod mixin runs the transformer's code.
     */
    static void list(List<CoremodHookScan.Change> changes, java.nio.file.Path file, String mc) throws java.io.IOException {
        ShimIndex index = shim;
        LegacyVersion version = null;
        for (LegacyVersion v : LegacyVersion.values()) if (v.id().equals(mc)) version = v;
        if (index == null || version == null) return;
        StringBuilder text = new StringBuilder();
        Set<String> seen = new java.util.HashSet<>();
        for (CoremodHookScan.Change c : changes) {
            Set<String> methods;
            try {
                methods = slotMethods(c, index, version);
            } catch (RuntimeException e) {
                continue; // an unreadable change: no slots
            }
            for (String m : methods) if (seen.add(c.before().name + " " + m)) text.append("inplace\t").append(c.before().name).append("\t-\t").append(m).append("\t-\n");
        }
        if (text.isEmpty()) return;
        java.nio.file.Files.createDirectories(file.getParent());
        java.nio.file.Files.writeString(file, text, java.nio.charset.StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
    }
}
