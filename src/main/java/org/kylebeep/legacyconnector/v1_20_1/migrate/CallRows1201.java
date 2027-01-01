package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The forward stages' call rows, read so that a method or constructor a mod looks up BY NAME answers as a direct call of it does; for methods what
 * {@link FieldAccessRows1201} is for fields. A mod that writes {@code new VillagerProfession(name, poi, items, blocks, sound)} is sent to a helper by a
 * row of {@code mc-calls.tsv}; the same mod asking {@code VillagerProfession.class.getDeclaredConstructor(...)} (the constructor was not public) found
 * nothing. The rows of {@code mc-calls.tsv} and {@code forge-call-rewrites.tsv} are read here, those of the asking mod's own version first, then of the
 * later ones, in the order the loader applies them.
 * <p>
 * A lookup answers a marker (a copy of {@link #legacy$call}, or of the constructor of {@link Built}); the mod's {@code Method.invoke},
 * {@code Constructor.newInstance} and {@code Lookup.unreflect} are routed through {@code Early1201} and come back here. The row is linked when it is
 * first called: a lookup may happen while Mixin prepares, when no game class may load, so nothing here names one and looking up loads none.
 * <p>
 * Rows that change the call in place are followed too: {@code =} (another name or descriptor), {@code =args}, {@code =pop}, {@code =swap},
 * {@code =post:}. The few others ({@code =ret}, {@code =retarg}, {@code =colour}, {@code =swappop}) and constructor helpers that take the building
 * object are not answered: the lookup fails as before.
 */
public final class CallRows1201 {
    /** A row: the stage's index, the member as the mod's version had it, and the row's helper columns. */
    record Row(int stage, String owner, String name, String desc, String helper, String helperName, String helperDesc) {
        boolean inPlace() {
            return helper.startsWith("=");
        }

        boolean answered() {
            if (!inPlace()) return !helperName.endsWith("@this");
            if (helper.equals("=")) return helperDesc != null || !helperName.equals("-") && !helperName.equals(name);   // else the row only says: as it is
            return helper.equals("=args") || helper.startsWith("=args:") || helper.equals("=pop") || helper.equals("=swap") || helper.startsWith("=post:");
        }
    }

    /** What a marker stands for; {@code handle} is made on the first call. */
    private static final class Member {
        final Class<?> owner;
        final Row row;
        private MethodHandle handle;
        private Throwable failure;

        Member(Class<?> owner, Row row) {
            this.owner = owner;
            this.row = row;
        }

        synchronized MethodHandle handle() throws InvocationTargetException {
            if (handle == null && failure == null) {
                try {
                    handle = link(owner, row, null);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    failure = e;
                }
            }
            if (handle != null) return handle;
            NoSuchMethodError missing = new NoSuchMethodError("Legacy Connector: " + symbol() + " has no counterpart that can be called");
            missing.initCause(failure);
            throw new InvocationTargetException(missing);
        }

        String symbol() {
            return row.owner().replace('/', '.') + "." + row.name() + row.desc();
        }
    }

    /** The constructor a looked-up constructor is answered with; {@code Constructor.newInstance} of it builds the class the mod asked for. */
    public static final class Built {
        public Built(Object... arguments) {
            throw new UnsupportedOperationException("Legacy Connector: a stand-in for a game constructor, called outside a translated mod");
        }
    }

    /** The method a looked-up method is answered with; {@code Method.invoke} of it calls the row's helper. */
    public static Object legacy$call(Object... arguments) {
        throw new UnsupportedOperationException("Legacy Connector: a stand-in for a game method, called outside a translated mod");
    }

    /** The member each handed-out marker stands for (weak identity keys: copies of a Method are equal to each other). */
    private static final Map<Object, Member> MEMBERS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private static final String SPECIAL = "@special";
    /** {@code Mc1201Tables.HELPER_PACKAGE}: the package of a token's helper class without one, whichever stage's row has it. */
    private static final String TOKEN_HELPERS = "org.kylebeep.legacyconnector.v1_20_1.migrate.";

    private static volatile Map<String, List<Row>> rows;

    private CallRows1201() {}

    /** Whether the layer has rows for classes of this name: the game's, NeoForge's and the layer's own stand-ins. */
    public static boolean ownerHasRows(String owner) {
        return owner.startsWith("net.minecraft.") || owner.startsWith("com.mojang.") || owner.startsWith("net.neoforged.") || owner.startsWith("legacyconnector.")
                || owner.startsWith("org.kylebeep.legacyconnector.");
    }

    /**
     * The marker of the method {@code owner.name(params)} that the class itself declared, or null when no row answers it. A row of a super class does not
     * count: a mod that asks a class for its own method often wants to know whether it overrides one.
     */
    public static Method declaredMethod(Class<?> owner, String name, Class<?>... params) {
        int stage = FieldAccessRows1201.callerStage();
        Row row = find(owner, name, params, stage);
        return marker(owner, row != null ? row : overridden(owner, name, params, stage));
    }

    /**
     * The in-place row of a super class's method that {@code owner} overrides in its new shape: the class declared the old one then, but the tables name only
     * the class that introduced it ({@code Mob.dropCustomDeathLoot(DamageSource, int, boolean)}, a row of {@code LivingEntity}). Else null.
     */
    static Row overridden(Class<?> owner, String name, Class<?>[] params, int stage) {
        if (owner == null || name == null || !ownerHasRows(owner.getName())) return null;
        for (Class<?> c : FieldAccessRows1201.withSupers(owner)) {
            Row row = c == owner ? null : find(c, name, params, stage);
            if (row == null) continue;
            if (!row.inPlace() || row.helperDesc() == null) return null;
            String now = row.helper().startsWith("=args:") ? row.helper().substring("=args:".length())
                    : row.helper().equals("=args") || row.helperName().equals("-") ? row.name() : row.helperName();
            return declares(owner, now, row.helperDesc().substring(0, row.helperDesc().indexOf(')') + 1)) ? row : null;
        }
        return null;
    }

    private static boolean declares(Class<?> owner, String name, String args) {
        try {
            for (Method m : owner.getDeclaredMethods()) {
                if (m.getName().equals(name) && !m.isBridge() && arguments(m.getParameterTypes()).equals(args)) return true;
            }
        } catch (LinkageError e) {
            // a method of a client class on a server: not known
        }
        return false;
    }

    /** As {@link #declaredMethod}, with the rows of the super classes and interfaces ({@code Class.getMethod}). */
    public static Method publicMethod(Class<?> owner, String name, Class<?>... params) {
        int stage = FieldAccessRows1201.callerStage();
        for (Class<?> c : FieldAccessRows1201.withSupers(owner)) {
            Row row = find(c, name, params, stage);
            if (row != null) return marker(c, row);
        }
        // Forge's ForgeRegistryEntry, a super class of the game's registry entries up to 1.18.2: its public methods are rows on Object
        if (stage <= FieldAccessRows1201.LAST_REGISTRY_ENTRIES && org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryEntryClasses1182.isEntry(owner)) {
            return marker(Object.class, first(key("java.lang.Object", name, arguments(params)), stage));
        }
        return null;
    }

    /**
     * The method a mod's lookup found in the running game, or the marker of the row for the one its version had: same name and parameters, another result
     * ({@code RecipeManager.byType} answered a map). With the same result too the found one stays: mods also look a method up to see which class declares it.
     */
    public static Method ofItsVersion(Method found) {
        Class<?> owner = found.getDeclaringClass();
        if (!ownerHasRows(owner.getName())) return found;
        if (!rows().containsKey(key(owner.getName(), found.getName(), arguments(found.getParameterTypes())))) return found;
        if (FieldAccessRows1201.callerSource().isEmpty()) return found;
        Row row = find(owner, found.getName(), found.getParameterTypes(), FieldAccessRows1201.callerStage());
        return row == null || row.desc().endsWith(")" + found.getReturnType().descriptorString()) ? found : marker(owner, row);
    }

    private static Method marker(Class<?> owner, Row row) {
        if (row == null) return null;
        try {
            Method marker = CallRows1201.class.getMethod("legacy$call", Object[].class);
            MEMBERS.put(marker, new Member(owner, row));
            return marker;
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The marker of the constructor {@code owner(params)}, or null when no row answers it. */
    public static Constructor<?> constructor(Class<?> owner, Class<?>... params) {
        Row row = find(owner, "<init>", params, FieldAccessRows1201.callerStage());
        if (row == null) return null;
        try {
            Constructor<?> marker = Built.class.getConstructor(Object[].class);
            MEMBERS.put(marker, new Member(owner, row));
            return marker;
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code Method.invoke} of a marker. The target of a static method is ignored, as {@code Method.invoke} does. */
    public static Object invoke(Method marker, Object target, Object[] args) throws InvocationTargetException {
        MethodHandle handle = member(marker).handle();
        Object[] given = args == null ? new Object[0] : args;
        if (handle.type().parameterCount() == given.length + 1) {
            if (target == null) throw new NullPointerException("Legacy Connector: " + member(marker).symbol() + " called without an object");
            Object[] all = new Object[given.length + 1];
            all[0] = target;
            System.arraycopy(given, 0, all, 1, given.length);
            given = all;
        }
        return call(handle, given);
    }

    /** {@code Constructor.newInstance} of a marker. */
    public static Object newInstance(Constructor<?> marker, Object[] args) throws InvocationTargetException {
        return call(member(marker).handle(), args == null ? new Object[0] : args);
    }

    private static Member member(Object marker) {
        Member member = MEMBERS.get(marker);
        if (member == null) throw new IllegalStateException("Legacy Connector: not a looked-up member");
        return member;
    }

    /** The call with what {@code Method.invoke} checks and throws: wrong arguments at once, a failure inside the method wrapped. */
    private static Object call(MethodHandle handle, Object[] args) throws InvocationTargetException {
        MethodType type = handle.type();
        if (type.parameterCount() != args.length) throw new IllegalArgumentException("wrong number of arguments: " + args.length + " expected: " + type.parameterCount());
        for (int i = 0; i < args.length; i++) {
            Class<?> p = type.parameterType(i);
            if (p.isPrimitive() ? args[i] == null : args[i] != null && !p.isInstance(args[i])) throw new IllegalArgumentException("argument type mismatch");
        }
        try {
            return handle.invokeWithArguments(args);
        } catch (Throwable t) {
            throw new InvocationTargetException(t);
        }
    }

    // ---- method handles

    /** {@code lookup.unreflect(method)}: a marker's own call, any other method as it is. */
    public static MethodHandle unreflect(MethodHandles.Lookup lookup, Method method) throws IllegalAccessException {
        return MEMBERS.containsKey(method) ? linked(method) : lookup.unreflect(method);
    }

    /** {@code lookup.unreflectConstructor(constructor)}, the same. */
    public static MethodHandle unreflectConstructor(MethodHandles.Lookup lookup, Constructor<?> constructor) throws IllegalAccessException {
        return MEMBERS.containsKey(constructor) ? linked(constructor) : lookup.unreflectConstructor(constructor);
    }

    private static MethodHandle linked(Object marker) throws IllegalAccessException {
        try {
            Member member = member(marker);
            MethodHandle handle = member.handle();
            boolean instance = marker instanceof Method
                    && handle.type().parameterCount() > asked(member.row.desc()).parameterCount();
            // the receiver has the type of the class asked, as unreflect gives it
            return instance ? handle.asType(handle.type().changeParameterType(0, member.owner)) : handle;
        } catch (InvocationTargetException e) {
            IllegalAccessException refused = new IllegalAccessException(e.getCause().getMessage());
            refused.initCause(e.getCause());
            throw refused;
        }
    }

    /** {@code lookup.findVirtual(owner, name, type)}. */
    public static MethodHandle findVirtual(MethodHandles.Lookup lookup, Class<?> owner, String name, MethodType type) throws NoSuchMethodException, IllegalAccessException {
        try {
            return lookup.findVirtual(owner, name, type);
        } catch (NoSuchMethodException e) {
            return answer(owner, name, type, type.insertParameterTypes(0, owner), true, e);
        }
    }

    /** {@code lookup.findStatic(owner, name, type)}. */
    public static MethodHandle findStatic(MethodHandles.Lookup lookup, Class<?> owner, String name, MethodType type) throws NoSuchMethodException, IllegalAccessException {
        try {
            return lookup.findStatic(owner, name, type);
        } catch (NoSuchMethodException e) {
            return answer(owner, name, type, type, true, e);
        }
    }

    /** {@code lookup.findConstructor(owner, type)}. */
    public static MethodHandle findConstructor(MethodHandles.Lookup lookup, Class<?> owner, MethodType type) throws NoSuchMethodException, IllegalAccessException {
        try {
            return lookup.findConstructor(owner, type);
        } catch (NoSuchMethodException e) {
            return answer(owner, "<init>", type, type.changeReturnType(owner), false, e);
        }
    }

    /** {@code lookup.findSpecial(owner, name, type, caller)}, a super call: the {@code @special} row, as a super call in the mod's code gets. */
    public static MethodHandle findSpecial(MethodHandles.Lookup lookup, Class<?> owner, String name, MethodType type, Class<?> caller)
            throws NoSuchMethodException, IllegalAccessException {
        try {
            return lookup.findSpecial(owner, name, type, caller);
        } catch (NoSuchMethodException e) {
            if (!ownerHasRows(owner.getName())) throw e;
            int stage = FieldAccessRows1201.callerStage();
            for (Class<?> c : FieldAccessRows1201.withSupers(owner)) {
                String special = key(c.getName(), name, arguments(type.parameterArray())) + SPECIAL;
                Row row = first(special, stage);
                // a row for super calls that is not answered leaves the call alone: the plain row's helper would call the object's own method again
                if (row == null && rows().getOrDefault(special, List.of()).stream().anyMatch(r -> r.stage() >= stage)) continue;
                if (row == null) row = find(c, name, type.parameterArray(), stage);
                if (row == null) continue;
                try {
                    return link(c, row, (n, t) -> lookup.findSpecial(owner, n, t, caller)).asType(type.insertParameterTypes(0, caller));
                } catch (ReflectiveOperationException | RuntimeException | LinkageError f) {
                    e.addSuppressed(f);
                }
            }
            throw e;
        }
    }

    private static MethodHandle answer(Class<?> owner, String name, MethodType asked, MethodType whole, boolean inherited, NoSuchMethodException failure)
            throws NoSuchMethodException {
        if (!ownerHasRows(owner.getName())) throw failure;
        int stage = FieldAccessRows1201.callerStage();
        for (Class<?> c : inherited ? FieldAccessRows1201.withSupers(owner) : List.<Class<?>>of(owner)) {
            Row row = find(c, name, asked.parameterArray(), stage);
            if (row == null) continue;
            try {
                MethodHandle handle = link(c, row, null);
                if (handle.type().parameterCount() == whole.parameterCount()) return handle.asType(whole);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                failure.addSuppressed(e);
            }
        }
        throw failure;
    }

    // ---- linking

    /** How the method at the end of a chain of in-place rows is reached; null: any way ({@link #real}). */
    interface Target {
        MethodHandle method(String name, MethodType type) throws ReflectiveOperationException;
    }

    /** The handle of a row, typed as the member the mod asked for (the receiver of an instance method first). */
    static MethodHandle link(Class<?> owner, Row row, Target target) throws ReflectiveOperationException {
        MethodType old = asked(row.desc());
        boolean constructor = row.name().equals("<init>");
        if (constructor) old = old.changeReturnType(owner);
        if (!row.inPlace()) return helper(owner, row, old, constructor);
        String token = row.helper();
        String desc = row.helperDesc() != null ? row.helperDesc() : row.desc();
        if (token.startsWith("=args")) {
            return arguments(owner, row, old, token.startsWith("=args:") ? token.substring("=args:".length()) : row.name(), desc, target);
        }
        MethodHandle now = next(owner, row.helperName().equals("-") ? row.name() : row.helperName(), desc, row.stage() + 1, target);
        int receiver = now.type().parameterCount() - MethodType.fromMethodDescriptorString(desc, CallRows1201.class.getClassLoader()).parameterCount();
        MethodType whole = receiver == 1 ? old.insertParameterTypes(0, now.type().parameterType(0)) : old;
        int count = whole.parameterCount();
        if (token.equals("=pop")) return MethodHandles.dropArguments(now, count - 1, whole.parameterType(count - 1)).asType(whole);
        if (token.equals("=swap")) {
            int[] order = new int[count];
            for (int i = 0; i < count; i++) order[i] = i;
            order[count - 2] = count - 1;
            order[count - 1] = count - 2;
            MethodType between = whole.changeParameterType(count - 2, whole.parameterType(count - 1)).changeParameterType(count - 1, whole.parameterType(count - 2));
            return MethodHandles.permuteArguments(now.asType(between), whole, order);
        }
        if (token.startsWith("=post:")) {
            // the new result to an object cast to the old type, or to the old primitive
            MethodHandle after = token(token.substring("=post:".length()), MethodType.methodType(old.returnType().isPrimitive() ? old.returnType() : Object.class, now.type().returnType()));
            return MethodHandles.filterReturnValue(now, after).asType(whole);
        }
        return now.asType(whole);
    }

    /**
     * The type of the member as the mod's version had it. A class that is not here (1.18.2's {@code RegistryAccess.Writable}, the result of
     * {@code builtinCopy()}) is Object: the mod gets the helper's result, as the direct call does.
     */
    private static MethodType asked(String desc) {
        org.objectweb.asm.Type type = org.objectweb.asm.Type.getMethodType(desc);
        List<Class<?>> params = new ArrayList<>();
        for (org.objectweb.asm.Type p : type.getArgumentTypes()) params.add(loaded(p));
        return MethodType.methodType(loaded(type.getReturnType()), params);
    }

    private static Class<?> loaded(org.objectweb.asm.Type type) {
        try {
            return MethodType.fromMethodDescriptorString("()" + type.getDescriptor(), CallRows1201.class.getClassLoader()).returnType();
        } catch (TypeNotPresentException e) {
            return Object.class;
        }
    }

    /** A row with a static helper: by its descriptor, or by the one the loader calls it with (the receiver first; a constructor's answers the object). */
    private static MethodHandle helper(Class<?> owner, Row row, MethodType old, boolean constructor) throws ReflectiveOperationException {
        Class<?> type = Class.forName(row.helper().replace('/', '.'), false, CallRows1201.class.getClassLoader());
        List<String> descs = row.helperDesc() != null ? List.of(row.helperDesc())
                : constructor ? List.of(row.desc().substring(0, row.desc().length() - 1) + "L" + row.owner() + ";")
                : List.of("(L" + row.owner() + ";" + row.desc().substring(1), row.desc());
        NoSuchMethodException none = null;
        for (String desc : descs) {
            MethodHandle found;
            try {
                found = MethodHandles.lookup().findStatic(type, row.helperName(), MethodType.fromMethodDescriptorString(desc, type.getClassLoader())).asFixedArity();
            } catch (NoSuchMethodException e) {
                none = e;
                continue;
            }
            int extra = found.type().parameterCount() - old.parameterCount();
            if (extra == 0) return found.asType(old);
            // a helper that takes any object is for a class of Forge's the game's own object no longer extends (its GUI)
            if (extra == 1 && !constructor) return found.asType(old.insertParameterTypes(0, found.type().parameterType(0) == Object.class ? Object.class : owner));
            throw new NoSuchMethodException(row + ": the helper takes " + found.type());
        }
        throw none;
    }

    /** The member an in-place row leads to: a later stage's row of it, else the member of the running game. */
    private static MethodHandle next(Class<?> owner, String name, String desc, int stage, Target target) throws ReflectiveOperationException {
        String args = desc.substring(0, desc.indexOf(')') + 1);
        for (Class<?> c : name.equals("<init>") ? List.<Class<?>>of(owner) : FieldAccessRows1201.withSupers(owner)) {
            String key = key(c.getName(), name, args);
            Row row = target == null ? null : first(key + SPECIAL, stage);
            if (row == null) row = first(key, stage);
            if (row != null) return link(c, row, target);
        }
        MethodType type = MethodType.fromMethodDescriptorString(desc, CallRows1201.class.getClassLoader());
        return target != null ? target.method(name, type) : real(owner, name, type);
    }

    private static MethodHandle real(Class<?> owner, String name, MethodType type) throws ReflectiveOperationException {
        if (name.equals("<init>")) {
            Constructor<?> c = owner.getDeclaredConstructor(type.parameterArray());
            c.setAccessible(true);
            return MethodHandles.lookup().unreflectConstructor(c).asFixedArity();
        }
        for (Class<?> c : FieldAccessRows1201.withSupers(owner)) {
            for (Method m : org.kylebeep.legacyconnector.util.Declared.methods(c)) {
                if (!m.getName().equals(name) || m.getReturnType() != type.returnType() || !Arrays.equals(m.getParameterTypes(), type.parameterArray())) continue;
                m.setAccessible(true);
                return MethodHandles.lookup().unreflect(m).asFixedArity();
            }
        }
        throw new NoSuchMethodException(owner.getName() + "." + name + type);
    }

    /**
     * An {@code =args} row: the new call's arguments made of the old ones, one token per new parameter (the loader's {@code Mc1201Migration.rewriteArgs}
     * describes them), then the hook after {@code ;} on the result (a method) or on the new object with some old arguments (a constructor).
     */
    private static MethodHandle arguments(Class<?> owner, Row row, MethodType old, String name, String desc, Target target) throws ReflectiveOperationException {
        boolean constructor = row.name().equals("<init>");
        MethodHandle call = next(owner, name, desc, row.stage() + 1, target);
        String spec = row.helperName();
        String post = null;
        int semi = spec.indexOf(';');
        if (semi >= 0) {
            post = spec.substring(semi + 1).strip();
            spec = spec.substring(0, semi);
        }
        String[] tokens = spec.isBlank() ? new String[0] : spec.split(",");
        int receiver = call.type().parameterCount() - tokens.length;
        if (receiver != 0 && receiver != 1) throw new NoSuchMethodException(row + ": " + tokens.length + " tokens for " + call.type());
        MethodType whole = receiver == 1 ? old.insertParameterTypes(0, call.type().parameterType(0)) : old;
        // from the last parameter on, so that the positions of those before it stay; "from" is what each parameter of the growing call is taken of
        List<Integer> from = new ArrayList<>();
        for (int j = tokens.length - 1; j >= 0; j--) {
            String token = tokens[j].strip();
            int at = receiver + j;
            Class<?> wanted = call.type().parameterType(at);
            List<Integer> uses = new ArrayList<>();
            if (token.equals("true") || token.equals("false")) {
                call = MethodHandles.insertArguments(call, at, token.equals("true"));
            } else if (token.equals("null")) {
                call = MethodHandles.insertArguments(call, at, new Object[] {null});
            } else if (token.matches("-?\\d+(\\.\\d+)?[Ff]")) {
                call = MethodHandles.insertArguments(call, at, Float.parseFloat(token.substring(0, token.length() - 1)));
            } else if (token.indexOf('>') > 0) {
                String of = token.substring(0, token.indexOf('>'));
                int use = of.equals("this") ? 0 : receiver + Integer.parseInt(of);
                call = MethodHandles.collectArguments(call, at, real(whole.parameterType(use), token.substring(token.indexOf('>') + 1), MethodType.methodType(wanted)));
                uses.add(use);
            } else if (token.indexOf('@') >= 0) {
                String of = token.substring(token.indexOf('@') + 1);
                List<Class<?>> types = new ArrayList<>();
                for (String a : of.isEmpty() ? new String[0] : of.split("\\+")) {
                    a = a.strip();
                    if (a.startsWith("this")) {
                        if (receiver == 0) throw new NoSuchMethodException(row + ": no receiver");
                        uses.add(0);
                        types.add(Class.forName((a.contains(":") ? a.substring(a.indexOf(':') + 1) : row.owner()).replace('/', '.'), false, CallRows1201.class.getClassLoader()));
                    } else {
                        uses.add(receiver + Integer.parseInt(a));
                        types.add(whole.parameterType(receiver + Integer.parseInt(a)));
                    }
                }
                call = MethodHandles.collectArguments(call, at, token(token.substring(0, token.indexOf('@')), MethodType.methodType(wanted, types)));
            } else {
                uses.add(receiver + Integer.parseInt(token));
            }
            from.addAll(0, uses);
        }
        if (receiver == 1) from.add(0, 0);
        if (post != null && constructor) {
            // the new object, then the old arguments the hook takes: (object, a, b) -> object, around the constructor
            List<Class<?>> types = new ArrayList<>(List.of(Object.class));
            for (String a : post.substring(post.indexOf('@') + 1).split("\\+")) {
                int use = Integer.parseInt(a.strip());
                from.add(use);
                types.add(whole.parameterType(use).isPrimitive() ? whole.parameterType(use) : Object.class);
            }
            MethodHandle hook = token(post.substring(0, post.indexOf('@')), MethodType.methodType(void.class, types));
            MethodHandle same = MethodHandles.dropArguments(MethodHandles.identity(Object.class), 1, types.subList(1, types.size()));
            call = MethodHandles.collectArguments(MethodHandles.foldArguments(same, hook), 0, call.asType(call.type().changeReturnType(Object.class)));
        }
        List<Class<?>> taken = new ArrayList<>();
        for (int use : from) taken.add(whole.parameterType(use));
        Class<?> result = call.type().returnType();
        call = MethodHandles.permuteArguments(call.asType(MethodType.methodType(result, taken)), whole.changeReturnType(result), from.stream().mapToInt(Integer::intValue).toArray());
        if (post != null && !constructor) call = MethodHandles.filterReturnValue(call, token(post, MethodType.methodType(old.returnType(), result)));
        return call.asType(whole);
    }

    /** A token's {@code Class.method}: the layer's static helper with exactly this type, as the loader calls it. */
    private static MethodHandle token(String helper, MethodType type) throws ReflectiveOperationException {
        String cls = helper.substring(0, helper.lastIndexOf('.'));
        cls = cls.contains("/") ? cls.replace('/', '.') : TOKEN_HELPERS + cls;
        return MethodHandles.lookup().findStatic(Class.forName(cls, false, CallRows1201.class.getClassLoader()), helper.substring(helper.lastIndexOf('.') + 1), type).asFixedArity();
    }

    // ---- the rows

    /** The row of {@code owner.name(params)} a mod of {@code stage} reaches, or null. */
    static Row find(Class<?> owner, String name, Class<?>[] params, int stage) {
        if (owner == null || name == null || !ownerHasRows(owner.getName())) return null;
        return first(key(owner.getName(), name, arguments(params)), stage);
    }

    /** The first row from {@code stage} on; null when it is of a kind that is not answered here. */
    private static Row first(String key, int stage) {
        for (Row row : rows().getOrDefault(key, List.of())) {
            if (row.stage() >= stage) return row.answered() ? row : null;
        }
        return null;
    }

    static String key(String owner, String name, String args) {
        return owner.replace('.', '/') + "." + name + args;
    }

    /** The parameters as a descriptor has them, with the parentheses. */
    static String arguments(Class<?>... params) {
        StringBuilder b = new StringBuilder("(");
        if (params != null) for (Class<?> p : params) b.append(p == null ? "?" : p.descriptorString());
        return b.append(')').toString();
    }

    /** Every row by {@code owner.name(arguments)} ({@code @special} rows with that tag), in the order of the stages. */
    static Map<String, List<Row>> rows() {
        Map<String, List<Row>> r = rows;
        if (r != null) return r;
        int unread = FieldAccessRows1201.unread();
        Map<String, List<Row>> map = new HashMap<>();
        for (int i = 0; i < FieldAccessRows1201.STAGES.size(); i++) {
            String[] stage = FieldAccessRows1201.STAGES.get(i);
            for (String[] p : FieldAccessRows1201.table(stage[0], "mc-calls.tsv")) game(map, i, stage[1], p);
            for (String[] p : FieldAccessRows1201.table(stage[0], "forge-call-rewrites.tsv")) forge(map, i, p);
        }
        if (unread == FieldAccessRows1201.unread()) rows = map;
        return map;
    }

    private static void game(Map<String, List<Row>> map, int stage, String helpers, String[] p) {
        boolean registryEntry = stage == FieldAccessRows1201.LAST_REGISTRY_ENTRIES && p[0].equals("java/lang/Object");
        if (p.length < 5 || p[0].startsWith("java/") && !registryEntry || p[1].startsWith("$")) return;
        String desc = p[2], tag = "";
        int at = desc.indexOf('@');
        if (at >= 0) {
            tag = desc.substring(at);
            desc = desc.substring(0, at);
        }
        // an instance call's own row (@virtual) is the one a looked-up method has; the other tags are for code of another kind
        if (!tag.isEmpty() && !tag.equals("@virtual") && !tag.equals(SPECIAL) || desc.indexOf(')') < 0) return;
        String helper = p[3].startsWith("=") || p[3].contains("/") ? p[3] : helpers.replace('.', '/') + p[3];
        add(map, new Row(stage, p[0], p[1], desc, helper, p[4], p.length > 5 && p[5].startsWith("(") ? p[5] : null), tag.equals(SPECIAL) ? SPECIAL : "");
    }

    /** {@code owner.name(arguments)result TAB helper}: the prefixes name the layer's helper classes as {@code ForgeApiRewrites1201} reads them. */
    private static void forge(Map<String, List<Row>> map, int stage, String[] p) {
        int paren = p[0].indexOf('('), dot = p[0].lastIndexOf('.', paren);
        if (p.length < 2 || paren < 0 || dot < 0 || p[0].startsWith("java/") || p[0].startsWith("*") || p[0].startsWith("@")) return;
        String helper = p[1], owner;
        if (helper.startsWith("TailClient.")) owner = "legacyconnector/v1_20_1/ForgeApiTailClient1201";
        else if (helper.startsWith("Tail.")) owner = "legacyconnector/v1_20_1/ForgeApiTail1201";
        else if (helper.startsWith("Early.")) owner = "legacyconnector/v1_20_1/Early1201";
        else if (helper.contains("/")) owner = helper.substring(0, helper.lastIndexOf('.'));
        else owner = helper.toLowerCase(java.util.Locale.ROOT).contains("getcapability") ? "legacyconnector/v1_20_1/Caps1201" : "legacyconnector/v1_20_1/ForgeApi1201";
        add(map, new Row(stage, p[0].substring(0, dot), p[0].substring(dot + 1, paren), p[0].substring(paren), owner, helper.substring(helper.lastIndexOf('.') + 1), null), "");
    }

    private static void add(Map<String, List<Row>> map, Row row, String tag) {
        String args = row.desc().substring(0, row.desc().indexOf(')') + 1);
        map.computeIfAbsent(row.owner() + "." + row.name() + args + tag, k -> new ArrayList<>(1)).add(row);
    }
}
