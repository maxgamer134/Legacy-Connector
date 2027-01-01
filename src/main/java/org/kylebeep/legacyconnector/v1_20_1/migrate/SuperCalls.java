package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.LakeFeature;
import net.minecraft.world.level.levelgen.feature.RandomPatchFeature;
import net.minecraft.world.level.levelgen.feature.configurations.BlockStateConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Super calls of 1.20.1 methods whose signature 1.21.1 changed. {@code super.getCloneItemStack(getter, pos, state)} in a mod class is redirected to a static
 * helper that converts the arguments and calls the 1.21.1 method on the object; that call is virtual, so it lands in the bridge the loader added to the same
 * class, which runs the mod's old method again, endlessly. The loader marks such a call ({@link #enter}, {@link #exit}); the bridges it reaches then pass it on
 * to their superclass ({@link #forward}) up to and including the class that made the super call, which ends the marking: Minecraft's own method runs.
 */
public final class SuperCalls {
    private SuperCalls() {}

    private static final class Pending {
        private final Object self;
        private final String key;
        private final String caller;

        private Pending(Object self, String key, String caller) {
            this.self = self;
            this.key = key;
            this.caller = caller;
        }
    }

    private static final ThreadLocal<Pending> PENDING = new ThreadLocal<>();

    /** Before the redirected super call {@code super.<key>} of class {@code caller} on {@code self}. */
    public static void enter(Object self, String key, String caller) {
        PENDING.set(new Pending(self, key, caller));
    }

    /** The same in a mixin's code, which runs as part of its target: Mixin turns the class constant into that class, a name it would leave alone. */
    public static void enter(Object self, String key, Class<?> caller) {
        PENDING.set(new Pending(self, key, caller.getName().replace('.', '/')));
    }

    /** After it (also clears a mark no bridge consumed: the helper did not dispatch). */
    public static void exit() {
        PENDING.set(null);
    }

    /**
     * For a helper that dispatches a redirected super call itself (no bridge in between): the class that made the super call {@code super.<key>} on
     * {@code self}, which ends the marking, or null when no such call is pending.
     */
    public static String consume(Object self, String key) {
        Pending p = PENDING.get();
        if (p == null || p.self != self || !p.key.equals(key)) return null;
        PENDING.set(null);
        return p.caller;
    }

    /**
     * The class whose {@code super.<key>} on {@code self} a helper is answering, as {@link #superMethod} wants it: the marked one ({@link #consume}), else
     * (another method's super call, a static accessor made for a nested class) the class that called the helper; its parent may be a library's class with
     * a method of its own, or Minecraft's when a mixin's code was merged into it. Else the mod's class right below Minecraft's.
     */
    public static String superCaller(Object self, String key) {
        String marked = consume(self, key);
        if (marked != null) return marked;
        Class<?> asking = Stack.WALKER.walk(frames -> frames.<Class<?>>map(StackWalker.StackFrame::getDeclaringClass)
                .filter(k -> !k.getName().startsWith("org.kylebeep.legacyconnector.")).findFirst().orElse(null));
        if (asking != null && asking.isInstance(self)) return asking.getName().replace('.', '/');
        Class<?> c = self.getClass();
        while (c.getSuperclass() != null && !c.getSuperclass().getName().startsWith("net.minecraft.")) c = c.getSuperclass();
        return c.getName().replace('.', '/');
    }

    private static final class Stack {
        static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    }

    /**
     * For a helper that answers a {@link #consume consumed} super call itself: {@code super.<name>} of the class named {@code caller} (an internal name,
     * a class of {@code self}'s hierarchy) as an {@code invokespecial} from that class, bound to {@code self}; null when the super class neither declares
     * nor inherits such a method (the helper then tries the next shape, the 1.21.1 one).
     */
    public static MethodHandle superMethod(Object self, String caller, String name, MethodType type) {
        Class<?> callerClass = self.getClass();
        String binary = caller.replace('/', '.');
        while (callerClass != null && !callerClass.getName().equals(binary)) callerClass = callerClass.getSuperclass();
        if (callerClass == null || callerClass.getSuperclass() == null) throw new AbstractMethodError("super." + name + type + " of " + binary + ": not a class of " + self.getClass().getName());
        try {
            SuperCalls.class.getModule().addReads(callerClass.getModule());
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(callerClass, MethodHandles.lookup());
            return lookup.findSpecial(callerClass.getSuperclass(), name, type, callerClass).bindTo(self);
        } catch (NoSuchMethodException e) {
            return null;
        } catch (IllegalAccessException e) {
            throw new AbstractMethodError("super." + name + type + " of " + binary + ": " + e);
        }
    }

    /** What a super method threw, for a helper to throw on: an unchecked one as it is. */
    static RuntimeException unchecked(Throwable t) {
        if (t instanceof RuntimeException r) return r;
        if (t instanceof Error e) throw e;
        return new IllegalStateException(t);
    }

    /**
     * For a helper that answers a redirected {@code super.<name><type>} whose super class still has that old method (a mixin put it back, or a stand-in
     * declares it) and whose 1.21.1 method is answered through it: the old method itself, bound to {@code self}, and the mark is used up. Calling the 1.21.1
     * method instead came back to the mod's override: its bridge used the mark up, and the super class then asked the object for its old method, without end.
     * Null when no such call is pending or the super class has no such method; the mark then stays for the bridges.
     */
    public static MethodHandle oldSuper(Object self, String name, MethodType type) {
        Pending p = PENDING.get();
        if (p == null || p.self != self || !p.key.equals(name + type.toMethodDescriptorString())) return null;
        MethodHandle old = superMethod(self, p.caller, name, type);
        if (old != null) PENDING.set(null);
        return old;
    }

    /** Runs what {@link #oldSuper} found, throwing what it throws. */
    @SuppressWarnings("unchecked")
    public static <T> T run(MethodHandle old, Object... args) {
        try {
            return (T) old.invokeWithArguments(args);
        } catch (Throwable t) {
            throw SuperCalls.<RuntimeException>asItIs(t);
        }
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> E asItIs(Throwable t) throws E {
        throw (E) t;
    }

    /**
     * At the start of a mod method whose redirected super call has its own name and descriptor (the loader's guard): true when that super call of class
     * {@code caller} on {@code self} is pending, so this entry is the helper dispatching back to the override; the mark is consumed and the method answers
     * through {@link #invokeSuper}.
     */
    public static boolean reentered(Object self, String key, String caller) {
        Pending p = PENDING.get();
        if (p == null || p.self != self || !p.key.equals(key) || !p.caller.equals(caller)) return false;
        PENDING.set(null);
        return true;
    }

    /** The same in a mixin's method ({@link #enter(Object, String, Class)}). */
    public static boolean reentered(Object self, String key, Class<?> caller) {
        return pending(self, key) && reentered(self, key, caller.getName().replace('.', '/'));
    }

    /**
     * {@code super.<name>(args)} of class {@code caller} on {@code self}: an invokespecial of the method the super class declares or inherits. A super class
     * without one (the method left Minecraft with the version change and only the mod's override has it) is reported as an error naming the method, never
     * answered by the override again.
     */
    public static Object invokeSuper(Object self, Class<?> caller, String name, MethodType type, Object[] args) throws Throwable {
        Class<?> sup = caller.getSuperclass();
        MethodHandle h;
        try {
            SuperCalls.class.getModule().addReads(caller.getModule());
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(caller, MethodHandles.lookup());
            h = lookup.findSpecial(sup, name, type, caller);
        } catch (NoSuchMethodException | IllegalAccessException e) {
            if (e instanceof NoSuchMethodException && oldFeaturePlace(sup, name, type)) return placeAsSuper(self, caller, args);
            throw new AbstractMethodError("super." + name + type + " of " + caller.getName() + ": " + (sup == null ? "no super class" : sup.getName())
                    + " has no such method in this version (" + e + ")");
        }
        return h.bindTo(self).invokeWithArguments(args);
    }

    /**
     * {@code Feature.place(level, generator, random, pos, config)} of 1.13 to 1.16, which every feature of the game had: a mod's feature that
     * overrides it (to ask for its dimension first) ends in {@code super.place} of whichever vanilla feature it extends.
     */
    static boolean oldFeaturePlace(Class<?> sup, String name, MethodType type) {
        if (sup == null || !name.equals("place") || type.returnType() != boolean.class || type.parameterCount() != 5) return false;
        return type.parameterType(2) == java.util.Random.class && type.parameterType(3) == BlockPos.class
                && net.minecraft.world.level.LevelAccessor.class.isAssignableFrom(type.parameterType(0))
                && FeatureConfiguration.class.isAssignableFrom(type.parameterType(4)) && Feature.class.isAssignableFrom(sup);
    }

    /** That super call as the game has it now: the super class's {@code place(FeaturePlaceContext)}, invoked specially from {@code caller}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean placeAsSuper(Object self, Class<?> caller, Object[] args) throws Throwable {
        if (!(args[0] instanceof WorldGenLevel level)) return false;
        // a patch or lake configuration of the old form is placed by the layer's conversion of it; the feature of the game itself cannot read it
        Feature<?> converting = convertedSuper(caller.getSuperclass(), args[4]);
        if (converting != null) return org.kylebeep.legacyconnector.v1_16_5.world.Features1165.place(converting, level, (ChunkGenerator) args[1],
                (java.util.Random) args[2], (BlockPos) args[3], (FeatureConfiguration) args[4]);
        MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(caller, MethodHandles.lookup());
        MethodHandle place = lookup.findSpecial(caller.getSuperclass(), "place", MethodType.methodType(boolean.class, FeaturePlaceContext.class), caller);
        FeaturePlaceContext context = new FeaturePlaceContext(java.util.Optional.empty(), level, (ChunkGenerator) args[1],
                org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(args[2]), (BlockPos) args[3], (FeatureConfiguration) args[4]);
        return (boolean) place.bindTo(self).invokeWithArguments(context);
    }

    /** The game's patch or lake feature when a mod's subclass of it super-places a configuration in the old form, else null. */
    private static Feature<?> convertedSuper(Class<?> sup, Object config) {
        if (RandomPatchFeature.class.isAssignableFrom(sup) && config instanceof org.kylebeep.legacyconnector.v1_17_1.world.RandomPatchConfiguration1171) {
            return Feature.RANDOM_PATCH;
        }
        if (LakeFeature.class.isAssignableFrom(sup) && config instanceof BlockStateConfiguration) return Feature.LAKE;
        return null;
    }

    /**
     * For a helper that must answer as the super class's own body would before it dispatches: true while the super call {@code super.<key>} on
     * {@code self} is pending (the mark stays for the bridge it reaches).
     */
    public static boolean pending(Object self, String key) {
        Pending p = PENDING.get();
        return p != null && p.self == self && p.key.equals(key);
    }

    /** At the start of a bridge of class {@code bridge}: true when the bridge must hand the call to its superclass instead of running the old method. */
    public static boolean forward(Object self, String key, String bridge) {
        Pending p = PENDING.get();
        if (p == null || p.self != self || !p.key.equals(key)) return false;
        if (p.caller.equals(bridge)) PENDING.set(null);
        return true;
    }

    /** The same in a mixin's bridge ({@link #enter(Object, String, Class)}). */
    public static boolean forward(Object self, String key, Class<?> bridge) {
        return pending(self, key) && forward(self, key, bridge.getName().replace('.', '/'));
    }
}
